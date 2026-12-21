package com.lufash.ai.filmstudio.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lufash.ai.data.DeviceScanner
import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.filmstudio.model.FilmStudioDownloadRecord
import com.lufash.ai.filmstudio.model.FilmStudioImageItem
import com.lufash.ai.filmstudio.model.FilmStudioJob
import com.lufash.ai.filmstudio.model.FilmStudioJobStatus
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.FilmStudioProjectItem
import com.lufash.ai.filmstudio.model.FilmStudioSubRoute
import com.lufash.ai.filmstudio.model.FilmStudioUiState
import com.lufash.ai.filmstudio.model.defaultScanStages
import com.lufash.ai.filmstudio.network.ProviderAdapterFactory
import com.lufash.ai.filmstudio.network.ScanOutcome
import com.lufash.ai.filmstudio.network.UrlSecurityValidator
import com.lufash.ai.filmstudio.network.UrlValidationResult
import com.lufash.ai.filmstudio.network.WebsiteScanner
import com.lufash.ai.filmstudio.security.SecureCredentialStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class FilmStudioViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SecureCredentialStore(application)
    private var scanJob: Job? = null
    private var pollJob: Job? = null
    private var toastJob: Job? = null

    private val _uiState = MutableStateFlow(FilmStudioUiState())
    val uiState: StateFlow<FilmStudioUiState> = _uiState.asStateFlow()

    init {
        restoreSavedState()
    }

    private fun restoreSavedState() {
        val savedConn = store.loadConnection()
        val savedModels = store.loadDiscoveredModels()
        val savedKey = store.loadApiKey()
        val jobs = store.loadJobsHistory()
        val library = store.loadProjectLibrary()
        val downloads = store.loadDownloadHistory()

        if (savedConn != null && savedModels.isNotEmpty() && !savedKey.isNullOrBlank()) {
            val firstModel = savedModels.first()
            _uiState.update {
                it.copy(
                    initialized = true,
                    subRoute = FilmStudioSubRoute.WORKSPACE,
                    connection = savedConn,
                    websiteUrlInput = savedConn.websiteUrl,
                    proxyUrlInput = savedConn.proxyUrl,
                    models = savedModels,
                    jobsHistory = jobs,
                    projectLibrary = library,
                    downloadHistory = downloads,
                ).applyModelSelection(firstModel)
            }
        } else if (savedConn != null && savedKey.isNullOrBlank()) {
            // Encrypted key unreadable (e.g. device restored or key invalidated) -> require reconnect honestly.
            val degraded = savedConn.copy(
                health = ConnectionHealth.ISSUE,
                authStatus = "Key Missing — Reconnect Required",
                lastErrorMessage = "Saved API key could not be unlocked from Android Keystore. Re-enter your key to reconnect.",
            )
            store.saveConnection(degraded)
            _uiState.update {
                it.copy(
                    initialized = true,
                    subRoute = FilmStudioSubRoute.CONNECTION,
                    connection = degraded,
                    websiteUrlInput = savedConn.websiteUrl,
                    proxyUrlInput = savedConn.proxyUrl,
                    jobsHistory = jobs,
                    projectLibrary = library,
                    downloadHistory = downloads,
                    scanError = degraded.lastErrorMessage,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    initialized = true,
                    subRoute = FilmStudioSubRoute.CONNECTION,
                    jobsHistory = jobs,
                    projectLibrary = library,
                    downloadHistory = downloads,
                )
            }
        }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(statusToast = message) }
        toastJob = viewModelScope.launch {
            delay(3600L)
            _uiState.update { it.copy(statusToast = null) }
        }
    }

    fun dismissToast() {
        toastJob?.cancel()
        _uiState.update { it.copy(statusToast = null) }
    }

    fun updateWebsiteUrl(value: String) {
        _uiState.update { it.copy(websiteUrlInput = value, scanError = null) }
    }

    fun updateApiKey(value: String) {
        _uiState.update { it.copy(apiKeyInput = value, scanError = null) }
    }

    fun clearApiKey() {
        _uiState.update { it.copy(apiKeyInput = "", scanError = null) }
    }

    fun updateProxyUrl(value: String) {
        _uiState.update { it.copy(proxyUrlInput = value, scanError = null) }
    }

    fun toggleConnectionSheet(show: Boolean) {
        _uiState.update { it.copy(showConnectionSheet = show) }
    }

    fun openSubRoute(route: FilmStudioSubRoute) {
        _uiState.update { it.copy(subRoute = route, showConnectionSheet = false) }
    }

    fun connectAndScan(overrideApiKey: String? = null) {
        if (_uiState.value.isScanning) return
        val snap = _uiState.value
        val keyToUse = overrideApiKey?.trim()?.takeIf { it.isNotEmpty() }
            ?: snap.apiKeyInput.trim().takeIf { it.isNotEmpty() }
            ?: store.loadApiKey().orEmpty()

        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    scanError = null,
                    scanStages = defaultScanStages(),
                )
            }
            when (
                val outcome = WebsiteScanner.runScan(
                    rawWebsiteUrl = snap.websiteUrlInput,
                    rawApiKey = keyToUse,
                    rawProxyUrl = snap.proxyUrlInput,
                    store = store,
                    onStagesUpdated = { updatedStages ->
                        _uiState.update { it.copy(scanStages = updatedStages) }
                    },
                )
            ) {
                is ScanOutcome.Success -> {
                    val firstModel = outcome.models.firstOrNull()
                    _uiState.update { cur ->
                        val base = cur.copy(
                            isScanning = false,
                            scanError = null,
                            connection = outcome.connection,
                            models = outcome.models,
                            apiKeyInput = "", // Wipe plaintext input after encrypting into Keystore.
                            subRoute = FilmStudioSubRoute.WORKSPACE,
                            showConnectionSheet = false,
                        )
                        if (firstModel != null) base.applyModelSelection(firstModel) else base
                    }
                    showToast("Connected to ${outcome.connection.providerName} (${outcome.models.size} model(s)).")
                }

                is ScanOutcome.Failure -> {
                    val existing = _uiState.value.connection
                    if (existing != null) {
                        val degraded = existing.copy(
                            health = ConnectionHealth.ISSUE,
                            authStatus = "Reconnect Failed",
                            lastErrorMessage = outcome.reason,
                        )
                        store.saveConnection(degraded)
                        _uiState.update {
                            it.copy(
                                isScanning = false,
                                scanError = outcome.reason,
                                connection = degraded,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isScanning = false,
                                scanError = outcome.reason,
                            )
                        }
                    }
                }
            }
        }
    }

    fun reconnectSavedConnection() {
        val conn = _uiState.value.connection ?: return
        val savedKey = store.loadApiKey()
        if (savedKey.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    showConnectionSheet = false,
                    subRoute = FilmStudioSubRoute.CONNECTION,
                    websiteUrlInput = conn.websiteUrl,
                    proxyUrlInput = conn.proxyUrl,
                    scanError = "Enter your API key again to reconnect.",
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                showConnectionSheet = false,
                subRoute = FilmStudioSubRoute.CONNECTION,
                websiteUrlInput = conn.websiteUrl,
                proxyUrlInput = conn.proxyUrl,
            )
        }
        connectAndScan(overrideApiKey = savedKey)
    }

    fun openChangeWebsite() {
        _uiState.update {
            it.copy(
                showConnectionSheet = false,
                subRoute = FilmStudioSubRoute.CONNECTION,
                apiKeyInput = "",
                scanError = null,
                scanStages = defaultScanStages(),
            )
        }
    }

    fun disconnect() {
        pollJob?.cancel()
        scanJob?.cancel()
        store.clearConnectionAndSecret()
        _uiState.update {
            it.copy(
                connection = null,
                models = emptyList(),
                selectedModelId = null,
                referenceImages = emptyList(),
                firstFrame = null,
                lastFrame = null,
                apiKeyInput = "",
                scanError = null,
                scanStages = defaultScanStages(),
                showConnectionSheet = false,
                subRoute = FilmStudioSubRoute.CONNECTION,
                activeJob = null,
            )
        }
        showToast("Disconnected and wiped encrypted API key.")
    }

    fun selectModel(modelId: String) {
        val model = _uiState.value.models.firstOrNull { it.id == modelId } ?: return
        _uiState.update { it.applyModelSelection(model) }
    }

    fun setGenerationMode(mode: String) {
        _uiState.update { it.copy(generationMode = mode) }
    }

    fun addReferenceImages(uris: List<Uri>) {
        val model = _uiState.value.selectedModel ?: return
        val max = model.maxReferenceImages
        if (max <= 0) {
            showToast("${model.name} does not support reference images.")
            return
        }
        val current = _uiState.value.referenceImages
        val available = max - current.size
        if (available <= 0) {
            showToast("Maximum $max reference image(s) allowed for ${model.name}.")
            return
        }
        val ctx = getApplication<Application>()
        val added = uris.take(available).map { uri ->
            FilmStudioImageItem(
                id = "fs_ref_${UUID.randomUUID().toString().take(8)}",
                uriString = uri.toString(),
                displayName = DeviceScanner.queryDisplayName(ctx, uri),
            )
        }
        _uiState.update { it.copy(referenceImages = (it.referenceImages + added).take(max)) }
    }

    fun removeReferenceImage(id: String) {
        _uiState.update { it.copy(referenceImages = it.referenceImages.filterNot { item -> item.id == id }) }
    }

    fun moveReferenceImage(index: Int, delta: Int) {
        _uiState.update { state ->
            val list = state.referenceImages.toMutableList()
            val target = index + delta
            if (index !in list.indices || target !in list.indices) return@update state
            val tmp = list[index]
            list[index] = list[target]
            list[target] = tmp
            state.copy(referenceImages = list)
        }
    }

    fun setFirstFrame(uri: Uri) {
        val name = DeviceScanner.queryDisplayName(getApplication(), uri)
        _uiState.update {
            it.copy(firstFrame = FilmStudioImageItem("fs_first_${System.currentTimeMillis()}", uri.toString(), name))
        }
    }

    fun clearFirstFrame() {
        _uiState.update { it.copy(firstFrame = null) }
    }

    fun setLastFrame(uri: Uri) {
        val name = DeviceScanner.queryDisplayName(getApplication(), uri)
        _uiState.update {
            it.copy(lastFrame = FilmStudioImageItem("fs_last_${System.currentTimeMillis()}", uri.toString(), name))
        }
    }

    fun clearLastFrame() {
        _uiState.update { it.copy(lastFrame = null) }
    }

    fun updatePrompt(value: String) = _uiState.update { it.copy(mainPrompt = value, generationError = null) }
    fun clearPrompt() = _uiState.update {
        it.copy(
            mainPrompt = "",
            negativePrompt = "",
            cameraMovement = "",
            actionDescription = "",
            sceneDescription = "",
            seedInput = "",
            generationError = null,
        )
    }

    fun updateNegativePrompt(value: String) = _uiState.update { it.copy(negativePrompt = value) }
    fun updateCameraMovement(value: String) = _uiState.update { it.copy(cameraMovement = value) }
    fun updateActionDescription(value: String) = _uiState.update { it.copy(actionDescription = value) }
    fun updateSceneDescription(value: String) = _uiState.update { it.copy(sceneDescription = value) }
    fun updateSeed(value: String) = _uiState.update { it.copy(seedInput = value.filter { ch -> ch.isDigit() }.take(12)) }
    fun selectDuration(seconds: Int) = _uiState.update { it.copy(selectedDuration = seconds) }
    fun selectResolution(resolution: String) = _uiState.update { it.copy(selectedResolution = resolution) }
    fun selectAspectRatio(ratio: String) = _uiState.update { it.copy(selectedAspectRatio = ratio) }
    fun selectFps(fps: Int) = _uiState.update { it.copy(selectedFps = fps) }
    fun selectOutputFormat(format: String) = _uiState.update { it.copy(selectedOutputFormat = format) }

    fun generateCinematicVideo() {
        val snap = _uiState.value
        val conn = snap.connection
        val model = snap.selectedModel
        if (conn == null || model == null) {
            _uiState.update { it.copy(generationError = "Connect to a provider and select an available model first.") }
            return
        }
        val apiKey = store.loadApiKey()
        if (apiKey.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    connection = conn.copy(health = ConnectionHealth.ISSUE, authStatus = "Key Missing"),
                    generationError = "API key missing from Keystore. Open Connection settings and reconnect.",
                )
            }
            return
        }

        val combinedPrompt = buildString {
            append(snap.mainPrompt.trim())
            if (snap.sceneDescription.isNotBlank()) append(". Scene: ${snap.sceneDescription.trim()}")
            if (snap.actionDescription.isNotBlank()) append(". Action: ${snap.actionDescription.trim()}")
            if (snap.cameraMovement.isNotBlank()) append(". Camera: ${snap.cameraMovement.trim()}")
        }.trim()

        if (combinedPrompt.length < 3) {
            _uiState.update { it.copy(generationError = "Describe your video before generating.") }
            return
        }
        if (!model.supportsTextToVideo && model.supportsImageToVideo && snap.firstFrame == null && snap.referenceImages.isEmpty()) {
            _uiState.update { it.copy(generationError = "${model.name} requires a first frame or reference image.") }
            return
        }

        val localId = "fs_job_${System.currentTimeMillis()}"
        val seedVal = if (model.supportsSeed) snap.seedInput.toLongOrNull() else null
        val initialJob = FilmStudioJob(
            localId = localId,
            providerName = conn.providerName,
            providerType = conn.providerType,
            modelId = model.id,
            modelName = model.name,
            modeLabel = snap.generationMode,
            prompt = combinedPrompt,
            negativePrompt = if (model.supportsNegativePrompt) snap.negativePrompt.trim() else "",
            cameraMovement = snap.cameraMovement.trim(),
            actionDescription = snap.actionDescription.trim(),
            sceneDescription = snap.sceneDescription.trim(),
            seed = seedVal,
            durationSeconds = snap.selectedDuration,
            resolution = snap.selectedResolution,
            aspectRatio = snap.selectedAspectRatio,
            fps = snap.selectedFps,
            outputFormat = snap.selectedOutputFormat,
            referenceImageUris = snap.referenceImages.map { it.uriString },
            firstFrameUri = snap.firstFrame?.uriString,
            lastFrameUri = snap.lastFrame?.uriString,
            status = FilmStudioJobStatus.UPLOADING_IMAGES,
            statusDetail = "Validating inputs and submitting to ${conn.providerName}…",
        )

        _uiState.update {
            it.copy(
                activeJob = initialJob,
                generationError = null,
            )
        }

        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            val adapter = ProviderAdapterFactory.getAdapter(conn.providerType)
            val submitResult = adapter.submitJob(
                context = getApplication(),
                apiBaseUrl = conn.apiBaseUrl,
                apiKey = apiKey,
                model = model,
                job = initialJob,
            )

            val submitted = submitResult.getOrElse { err ->
                val failedJob = initialJob.copy(
                    status = FilmStudioJobStatus.FAILED,
                    statusDetail = "Submission failed",
                    errorMessage = err.message ?: "Provider rejected generation request.",
                    updatedAtMillis = System.currentTimeMillis(),
                )
                persistJob(failedJob)
                _uiState.update {
                    it.copy(
                        activeJob = null,
                        generationError = failedJob.errorMessage,
                    )
                }
                return@launch
            }

            var currentJob = initialJob.copy(
                remoteJobId = submitted.remoteJobId,
                status = submitted.status,
                statusDetail = submitted.statusDetail,
                videoUrl = submitted.videoUrl,
                updatedAtMillis = System.currentTimeMillis(),
            )
            persistJob(currentJob)
            _uiState.update { it.copy(activeJob = currentJob) }

            if (currentJob.status == FilmStudioJobStatus.COMPLETED && currentJob.videoUrl.isNotBlank()) {
                _uiState.update {
                    it.copy(
                        activeJob = null,
                        resultJob = currentJob,
                        subRoute = FilmStudioSubRoute.RESULT,
                    )
                }
                return@launch
            }

            // Real status polling (max ~4 min in 4s intervals)
            repeat(60) {
                delay(4000L)
                val poll = adapter.pollStatus(conn.apiBaseUrl, apiKey, currentJob.remoteJobId)
                    .getOrElse { err ->
                        val failed = currentJob.copy(
                            status = FilmStudioJobStatus.FAILED,
                            errorMessage = err.message ?: "Failed polling job status.",
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                        persistJob(failed)
                        _uiState.update {
                            it.copy(
                                activeJob = null,
                                generationError = failed.errorMessage,
                            )
                        }
                        return@launch
                    }

                currentJob = currentJob.copy(
                    status = poll.status,
                    statusDetail = poll.statusDetail,
                    providerProgressPercent = poll.providerProgressPercent,
                    videoUrl = poll.videoUrl.ifBlank { currentJob.videoUrl },
                    errorMessage = poll.errorMessage,
                    updatedAtMillis = System.currentTimeMillis(),
                )
                persistJob(currentJob)
                _uiState.update { it.copy(activeJob = currentJob) }

                when (currentJob.status) {
                    FilmStudioJobStatus.COMPLETED -> {
                        if (currentJob.videoUrl.isBlank()) {
                            _uiState.update {
                                it.copy(
                                    activeJob = null,
                                    generationError = "Provider marked job complete without returning a video URL.",
                                )
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    activeJob = null,
                                    resultJob = currentJob,
                                    subRoute = FilmStudioSubRoute.RESULT,
                                )
                            }
                        }
                        return@launch
                    }

                    FilmStudioJobStatus.FAILED, FilmStudioJobStatus.CANCELLED -> {
                        _uiState.update {
                            it.copy(
                                activeJob = null,
                                generationError = currentJob.errorMessage.ifBlank { "Generation ${currentJob.status.name.lowercase()}." },
                            )
                        }
                        return@launch
                    }

                    else -> Unit
                }
            }

            _uiState.update {
                it.copy(
                    activeJob = null,
                    generationError = "Polling timed out while waiting for job ${currentJob.remoteJobId}. Check provider status or try again.",
                )
            }
        }
    }

    fun cancelActiveJobPolling() {
        pollJob?.cancel()
        val active = _uiState.value.activeJob
        if (active != null) {
            val cancelled = active.copy(
                status = FilmStudioJobStatus.CANCELLED,
                statusDetail = "Stopped polling on device",
                updatedAtMillis = System.currentTimeMillis(),
            )
            persistJob(cancelled)
        }
        _uiState.update { it.copy(activeJob = null) }
        showToast("Stopped watching remote generation job.")
    }

    fun saveJobToLibrary(job: FilmStudioJob) {
        val current = _uiState.value.projectLibrary
        if (current.any { it.id == job.localId }) {
            showToast("Already saved in Project Library.")
            return
        }
        val item = FilmStudioProjectItem(
            id = job.localId,
            remoteJobId = job.remoteJobId,
            title = job.prompt.take(56).ifBlank { job.modelName },
            prompt = job.prompt,
            modelName = job.modelName,
            providerName = job.providerName,
            durationSeconds = job.durationSeconds,
            resolution = job.resolution,
            aspectRatio = job.aspectRatio,
            videoUrl = job.videoUrl,
            referenceImageUris = job.referenceImageUris,
        )
        val next = (listOf(item) + current).take(100)
        store.saveProjectLibrary(next)
        _uiState.update { it.copy(projectLibrary = next) }
        showToast("Saved to Film Studio Project Library.")
    }

    fun deleteProjectItem(id: String) {
        val next = _uiState.value.projectLibrary.filterNot { it.id == id }
        store.saveProjectLibrary(next)
        _uiState.update { it.copy(projectLibrary = next) }
        showToast("Removed from Project Library.")
    }

    fun openProjectItemInPlayer(item: FilmStudioProjectItem) {
        val pseudoJob = FilmStudioJob(
            localId = item.id,
            remoteJobId = item.remoteJobId,
            providerName = item.providerName,
            providerType = _uiState.value.connection?.providerType ?: com.lufash.ai.filmstudio.model.ProviderType.OPENAI_COMPAT,
            modelId = item.id,
            modelName = item.modelName,
            modeLabel = "SAVED",
            prompt = item.prompt,
            durationSeconds = item.durationSeconds,
            resolution = item.resolution,
            aspectRatio = item.aspectRatio,
            videoUrl = item.videoUrl,
            referenceImageUris = item.referenceImageUris,
            status = FilmStudioJobStatus.COMPLETED,
            createdAtMillis = item.savedAtMillis,
            updatedAtMillis = item.savedAtMillis,
        )
        _uiState.update { it.copy(resultJob = pseudoJob, subRoute = FilmStudioSubRoute.RESULT) }
    }

    fun downloadVideo(job: FilmStudioJob) {
        val check = UrlSecurityValidator.validateHttpsUrl(job.videoUrl)
        if (check is UrlValidationResult.Invalid) {
            showToast("Cannot download video: ${check.reason}")
            return
        }
        val fileName = "lufash_film_${System.currentTimeMillis()}.mp4"
        runCatching {
            val dm = getApplication<Application>().getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(job.videoUrl))
                .setTitle(job.modelName)
                .setDescription("Downloading Lufash AI Film Studio video")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            val id = dm.enqueue(req)
            val rec = FilmStudioDownloadRecord(
                id = "dl_${System.currentTimeMillis()}",
                fileName = fileName,
                modelName = job.modelName,
                videoUrl = job.videoUrl,
                systemDownloadId = id,
            )
            val next = (listOf(rec) + _uiState.value.downloadHistory).take(100)
            store.saveDownloadHistory(next)
            _uiState.update { it.copy(downloadHistory = next) }
            showToast("Download started: $fileName")
        }.onFailure {
            showToast("Could not start download: ${it.message ?: "DownloadManager unavailable"}")
        }
    }

    private fun persistJob(job: FilmStudioJob) {
        val existing = _uiState.value.jobsHistory.filterNot { it.localId == job.localId }
        val next = (listOf(job) + existing).take(50)
        store.saveJobsHistory(next)
        _uiState.update { it.copy(jobsHistory = next) }
    }

    private fun FilmStudioUiState.applyModelSelection(model: FilmStudioModel): FilmStudioUiState {
        val nextRefs = if (model.maxReferenceImages <= 0) emptyList() else referenceImages.take(model.maxReferenceImages)
        val nextFirst = if (model.supportsFirstFrame || model.supportsImageToVideo) firstFrame else null
        val nextLast = if (model.supportsLastFrame) lastFrame else null
        val nextMode = when {
            model.supportsTextToVideo -> "TEXT_TO_VIDEO"
            model.supportsImageToVideo -> "IMAGE_TO_VIDEO"
            else -> "TEXT_TO_VIDEO"
        }
        return copy(
            selectedModelId = model.id,
            generationMode = nextMode,
            referenceImages = nextRefs,
            firstFrame = nextFirst,
            lastFrame = nextLast,
            selectedDuration = model.supportedDurationsSeconds.firstOrNull(),
            selectedResolution = model.supportedResolutions.firstOrNull().orEmpty(),
            selectedAspectRatio = model.supportedAspectRatios.firstOrNull().orEmpty(),
            selectedFps = model.supportedFps.firstOrNull(),
            selectedOutputFormat = model.supportedOutputFormats.firstOrNull().orEmpty(),
            generationError = null,
        )
    }
}
