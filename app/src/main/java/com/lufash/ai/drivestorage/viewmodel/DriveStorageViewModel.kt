package com.lufash.ai.drivestorage.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lufash.ai.drivestorage.data.DriveStorageRepository
import com.lufash.ai.drivestorage.model.DriveConnectionStatus
import com.lufash.ai.drivestorage.model.DriveModelPackage
import com.lufash.ai.drivestorage.model.DrivePersistedConfig
import com.lufash.ai.drivestorage.model.DriveStorageUiState
import com.lufash.ai.drivestorage.model.DriveTransferState
import com.lufash.ai.photostudio.data.PhotoStudioStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class DriveStorageViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = DriveStorageRepository(application)
    private val photoStore = PhotoStudioStore(application)

    private val _uiState = MutableStateFlow(DriveStorageUiState())
    val uiState: StateFlow<DriveStorageUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var activePauseFlag: AtomicBoolean? = null
    private var pausedPackage: DriveModelPackage? = null

    init {
        refreshAll()
    }

    override fun onCleared() {
        activePauseFlag?.set(true)
        activeJob?.cancel()
        super.onCleared()
    }

    fun refreshAll() {
        val config = repo.loadConfig()
        val exportable = repo.listExportableLocalModels()
        val selectedExport = _uiState.value.selectedExportModelId?.takeIf { id ->
            exportable.any { it.modelId == id }
        } ?: exportable.firstOrNull()?.modelId

        _uiState.update {
            it.copy(
                connectionStatus = DriveConnectionStatus.CHECKING,
                driveAppInstalled = repo.isGoogleDriveInstalled(),
                documentsProviderCount = repo.countDocumentsProviders(),
                isNetworkConnected = repo.isNetworkConnected(),
                config = config,
                localExportableModels = exportable,
                selectedExportModelId = selectedExport,
                phoneFreeBytes = repo.getPhoneFreeBytes(),
                driveCacheBytes = repo.getCacheSizeBytes(),
                otherLocalModelsBytes = repo.getOtherLocalModelsBytes(),
                driveCachePath = repo.getCacheDirPath(),
                isCachedModelRunnable = repo.isCachedModelRunnable(),
                cachedModelName = repo.getSavedCachedModelName(),
                cachedModelShaSummary = repo.getSavedShaSummary(),
                directAccessReport = repo.assessRuntimeDirectCloudAccess(),
                transferState = if (it.transferState is DriveTransferState.Idle) {
                    DriveTransferState.Scanning("Checking cloud access & selected model files…")
                } else {
                    it.transferState
                },
            )
        }

        viewModelScope.launch {
            val probe = repo.verifyAccess(config)
            val packages = if (probe.status == DriveConnectionStatus.CONNECTED) {
                runCatching { repo.scanConfiguredPackages(config) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val updatedConfig = config.copy(
                lastVerifiedAtMillis = if (probe.status == DriveConnectionStatus.CONNECTED) {
                    System.currentTimeMillis()
                } else {
                    config.lastVerifiedAtMillis
                },
                lastErrorMessage = if (probe.status == DriveConnectionStatus.ERROR || probe.status == DriveConnectionStatus.PERMISSION_DENIED) {
                    probe.detail
                } else {
                    ""
                },
            )
            repo.saveConfig(updatedConfig)
            _uiState.update {
                it.copy(
                    connectionStatus = probe.status,
                    statusDetail = probe.detail,
                    config = updatedConfig,
                    packages = packages,
                    transferState = if (it.transferState is DriveTransferState.Scanning) {
                        DriveTransferState.Idle
                    } else {
                        it.transferState
                    },
                )
            }
        }
    }

    fun onFolderSelected(treeUri: Uri) {
        val persisted = repo.takePersistableReadPermission(treeUri)
        val displayName = repo.resolveTreeDisplayName(treeUri)
        val current = repo.loadConfig()
        val updated = current.copy(
            treeUri = treeUri.toString(),
            treeDisplayName = displayName,
        )
        repo.saveConfig(updated)
        showNotice(
            if (persisted) {
                "Connected folder \"$displayName\" with persisted SAF access."
            } else {
                "Connected folder \"$displayName\" (temporary access — provider did not persist permission)."
            }
        )
        refreshAll()
    }

    fun onFilesSelected(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val current = repo.loadConfig()
        val newUris = current.pinnedFileUris.toMutableList()
        val newNames = current.pinnedDisplayNames.toMutableList()
        uris.forEach { uri ->
            repo.takePersistableReadPermission(uri)
            val raw = uri.toString()
            if (raw !in newUris) {
                newUris.add(raw)
                newNames.add(repo.resolveFileDisplayName(uri))
            }
        }
        repo.saveConfig(current.copy(pinnedFileUris = newUris, pinnedDisplayNames = newNames))
        showNotice("Added ${uris.size} file${if (uris.size == 1) "" else "s"} from the system picker.")
        refreshAll()
    }

    fun requestCachePackage(pkg: DriveModelPackage) {
        // Never silently download/cache multi-GB model files without explicit confirmation
        _uiState.update { it.copy(pendingCachePackage = pkg) }
    }

    fun dismissCacheConfirm() {
        _uiState.update { it.copy(pendingCachePackage = null) }
    }

    fun confirmAndCachePendingPackage() {
        val pkg = _uiState.value.pendingCachePackage ?: return
        _uiState.update { it.copy(pendingCachePackage = null) }
        startCachingPackage(pkg)
    }

    fun resumePausedCache() {
        val pkg = pausedPackage ?: return
        startCachingPackage(pkg)
    }

    private fun startCachingPackage(pkg: DriveModelPackage) {
        activePauseFlag?.set(true)
        activeJob?.cancel()
        val pauseFlag = AtomicBoolean(false)
        activePauseFlag = pauseFlag
        pausedPackage = pkg

        _uiState.update {
            it.copy(
                transferState = DriveTransferState.Caching(
                    modelName = pkg.name,
                    currentFileName = "Preparing local cache…",
                    bytesCopied = 0L,
                    totalBytes = pkg.totalSizeBytes,
                    isPaused = false,
                    message = "Reading only selected model from Google Drive…",
                )
            )
        }

        activeJob = viewModelScope.launch {
            runCatching {
                repo.cachePackageLocally(pkg, pauseFlag) { fileName, copied, total ->
                    _uiState.update {
                        it.copy(
                            transferState = DriveTransferState.Caching(
                                modelName = pkg.name,
                                currentFileName = fileName,
                                bytesCopied = copied,
                                totalBytes = total,
                                isPaused = false,
                                message = "Copying to temporary local cache (Drive originals stay untouched)…",
                            )
                        )
                    }
                }
            }.onSuccess { result ->
                pausedPackage = null
                _uiState.update {
                    it.copy(
                        transferState = DriveTransferState.Completed(
                            "Cached \"${pkg.name}\" (${DriveStorageRepository.formatBytes(result.totalCachedBytes)}). ${result.sha256Summary}"
                        ),
                        driveCacheBytes = repo.getCacheSizeBytes(),
                        phoneFreeBytes = repo.getPhoneFreeBytes(),
                        isCachedModelRunnable = true,
                        cachedModelName = pkg.name,
                        cachedModelShaSummary = result.sha256Summary,
                    )
                }
                refreshAll()
            }.onFailure { err ->
                if (err is CancellationException && err.message == "PAUSED_BY_USER") {
                    _uiState.update {
                        it.copy(
                            transferState = DriveTransferState.Caching(
                                modelName = pkg.name,
                                currentFileName = "Paused",
                                bytesCopied = (it.transferState as? DriveTransferState.Caching)?.bytesCopied ?: 0L,
                                totalBytes = pkg.totalSizeBytes,
                                isPaused = true,
                                message = "Transfer paused. Tap Resume to continue or Cancel to stop.",
                            )
                        )
                    }
                } else if (err is CancellationException) {
                    pausedPackage = null
                    _uiState.update {
                        it.copy(transferState = DriveTransferState.Cancelled("Transfer cancelled. Drive originals were not modified."))
                    }
                } else {
                    pausedPackage = null
                    _uiState.update {
                        it.copy(
                            transferState = DriveTransferState.Error(
                                message = err.message ?: "Could not cache model locally.",
                                recoveryHint = "Verify your internet connection, Drive sign-in, and available device storage, then retry.",
                            )
                        )
                    }
                }
            }
        }
    }

    fun pauseTransfer() {
        activePauseFlag?.set(true)
    }

    fun cancelTransfer() {
        pausedPackage = null
        activePauseFlag?.set(true)
        activeJob?.cancel()
        activeJob = null
        _uiState.update {
            it.copy(transferState = DriveTransferState.Cancelled("Transfer cancelled."))
        }
    }

    fun verifyCachedModel() {
        val cachedName = _uiState.value.cachedModelName.ifBlank { "Cached Drive Model" }
        _uiState.update {
            it.copy(transferState = DriveTransferState.Verifying(cachedName, "Checking SHA-256 digests and ONNX components…"))
        }
        viewModelScope.launch {
            val (ok, detail) = repo.verifyCachedModelIntegrity()
            _uiState.update {
                it.copy(
                    isCachedModelRunnable = ok,
                    transferState = if (ok) {
                        DriveTransferState.Completed("Verified: $detail")
                    } else {
                        DriveTransferState.Error(
                            message = detail,
                            recoveryHint = "Re-cache the model from Google Drive or clear the local cache.",
                        )
                    },
                )
            }
        }
    }

    fun selectExportModel(modelId: String) {
        _uiState.update { it.copy(selectedExportModelId = modelId) }
    }

    fun exportSelectedModelToUri(destUri: Uri) {
        val selected = _uiState.value.localExportableModels.firstOrNull {
            it.modelId == _uiState.value.selectedExportModelId
        } ?: _uiState.value.localExportableModels.firstOrNull()
        if (selected == null) {
            showNotice("No installed local Photo Studio model is available to export.")
            return
        }

        activeJob?.cancel()
        _uiState.update {
            it.copy(
                transferState = DriveTransferState.Exporting(
                    sourceModelName = selected.displayName,
                    bytesWritten = 0L,
                    totalBytes = selected.sizeBytes,
                    message = "Packing ZIP archive into selected Google Drive destination…",
                )
            )
        }
        activeJob = viewModelScope.launch {
            runCatching {
                repo.exportLocalModelToDocumentUri(selected.modelId, destUri) { written, total, fileName ->
                    _uiState.update {
                        it.copy(
                            transferState = DriveTransferState.Exporting(
                                sourceModelName = selected.displayName,
                                bytesWritten = written,
                                totalBytes = total,
                                message = "Archiving $fileName…",
                            )
                        )
                    }
                }
            }.onSuccess { bytesWritten ->
                _uiState.update {
                    it.copy(
                        transferState = DriveTransferState.Completed(
                            "Exported \"${selected.displayName}\" (${DriveStorageRepository.formatBytes(bytesWritten)}) to your selected Drive location."
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        transferState = DriveTransferState.Error(
                            message = err.message ?: "Export failed.",
                            recoveryHint = "Ensure the chosen Drive destination has enough free space and try again.",
                        )
                    )
                }
            }
        }
    }

    fun markCachedModelActiveForStudio() {
        photoStore.setSelectedModelId(DriveStorageRepository.DRIVE_CACHE_MODEL_ID)
        showNotice("Selected cached Google Drive model for offline Photo Studio inference.")
    }

    fun requestClearLocalCache() {
        _uiState.update { it.copy(showClearCacheConfirm = true) }
    }

    fun dismissClearLocalCache() {
        _uiState.update { it.copy(showClearCacheConfirm = false) }
    }

    fun confirmClearLocalCache() {
        repo.clearLocalCacheOnly()
        _uiState.update {
            it.copy(
                showClearCacheConfirm = false,
                driveCacheBytes = 0L,
                phoneFreeBytes = repo.getPhoneFreeBytes(),
                isCachedModelRunnable = false,
                cachedModelName = "",
                cachedModelShaSummary = "",
                transferState = DriveTransferState.Completed("Local cache cleared. Original Google Drive files were not touched."),
            )
        }
        refreshAll()
    }

    fun requestDisconnect() {
        _uiState.update { it.copy(showDisconnectConfirm = true) }
    }

    fun dismissDisconnect() {
        _uiState.update { it.copy(showDisconnectConfirm = false) }
    }

    fun confirmDisconnect() {
        val current = repo.loadConfig()
        repo.releaseAllPersistedPermissions(current)
        repo.saveConfig(DrivePersistedConfig())
        _uiState.update {
            it.copy(
                showDisconnectConfirm = false,
                connectionStatus = DriveConnectionStatus.DISCONNECTED,
                config = DrivePersistedConfig(),
                packages = emptyList(),
                statusDetail = "Disconnected. Persisted SAF permissions released. Your Drive files and local cache remain intact.",
                transferState = DriveTransferState.Idle,
            )
        }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    fun dismissTransferBanner() {
        _uiState.update { it.copy(transferState = DriveTransferState.Idle) }
    }

    private fun showNotice(msg: String) {
        _uiState.update { it.copy(statusNotice = msg) }
    }
}
