package com.lufash.ai.drivestorage.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lufash.ai.drivestorage.data.DriveStorageRepository
import com.lufash.ai.drivestorage.model.DriveConnectionStatus
import com.lufash.ai.drivestorage.model.DriveModelPackage
import com.lufash.ai.drivestorage.model.DrivePackageCompatibility
import com.lufash.ai.drivestorage.model.DriveTransferState
import com.lufash.ai.drivestorage.viewmodel.DriveStorageViewModel
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassChipPill
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassModal
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoogleDriveStorageScreen(
    onBack: () -> Unit,
    onOpenPhotoStudio: () -> Unit,
    driveViewModel: DriveStorageViewModel = viewModel(),
) {
    val state by driveViewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) driveViewModel.onFolderSelected(uri)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) driveViewModel.onFilesSelected(uris)
    }

    val createZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) driveViewModel.exportSelectedModelToUri(uri)
    }

    val connectionTone = when (state.connectionStatus) {
        DriveConnectionStatus.CONNECTED -> BadgeTone.Success
        DriveConnectionStatus.CHECKING -> BadgeTone.Info
        DriveConnectionStatus.PERMISSION_DENIED, DriveConnectionStatus.ERROR -> BadgeTone.Error
        DriveConnectionStatus.UNAVAILABLE -> BadgeTone.Warning
        DriveConnectionStatus.DISCONNECTED -> BadgeTone.Neutral
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = "Back",
                modifier = Modifier.testTag("drive_storage_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Google Drive Storage",
                    style = MaterialTheme.typography.titleMedium,
                    color = LufashColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Native Android SAF · Local On-Device Inference",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusBadge(text = state.connectionStatus.label, tone = connectionTone, showDot = true)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Transfer Progress / Error / Completion Banner
                item {
                    androidx.compose.animation.AnimatedVisibility(visible = state.transferState !is DriveTransferState.Idle) {
                        TransferBanner(
                            transferState = state.transferState,
                            onPause = { driveViewModel.pauseTransfer() },
                            onResume = { driveViewModel.resumePausedCache() },
                            onCancel = { driveViewModel.cancelTransfer() },
                            onDismiss = { driveViewModel.dismissTransferBanner() },
                        )
                    }
                }

                // Inline Notice
                state.statusNotice?.let { notice ->
                    item {
                        GlassCard(variant = GlassCardVariant.Active, contentPadding = PaddingValues(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.Info, contentDescription = null, tint = LufashColors.AccentBlueSoft, modifier = Modifier.size(18.dp))
                                Text(
                                    text = notice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.InkPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                GlassIconChipButton(
                                    onClick = { driveViewModel.dismissNotice() },
                                    contentDescription = "Dismiss notice",
                                ) {
                                    Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                // 1. Google Drive Connection Card (SAF)
                item {
                    GlassCard(variant = GlassCardVariant.Active) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (state.connectionStatus == DriveConnectionStatus.CONNECTED) {
                                    Icons.Filled.Cloud
                                } else {
                                    Icons.Filled.CloudOff
                                },
                                contentDescription = null,
                                tint = if (state.connectionStatus == DriveConnectionStatus.CONNECTED) {
                                    LufashColors.StatusSuccess
                                } else {
                                    LufashColors.AccentPinkSoft
                                },
                                modifier = Modifier.size(26.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "A. Cloud Model Connection (SAF)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LufashColors.InkPrimary,
                                )
                                Text(
                                    text = "Drive app: ${if (state.driveAppInstalled) "Detected" else "Not detected"} · " +
                                        "Providers: ${state.documentsProviderCount} · " +
                                        "Network: ${if (state.isNetworkConnected) "Online" else "Offline"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LufashColors.InkMuted,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.statusDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.InkSecondary,
                        )
                        if (state.config.treeDisplayName.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Selected folder: ${state.config.treeDisplayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.AccentBlueSoft,
                            )
                        }
                        if (state.config.pinnedDisplayNames.isNotEmpty()) {
                            Text(
                                text = "Selected files: ${state.config.pinnedDisplayNames.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.AccentBlueSoft,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlassGradientButton(
                                onClick = { folderPickerLauncher.launch(null) },
                                modifier = Modifier.testTag("drive_select_folder_button"),
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(if (state.config.treeUri.isNullOrBlank()) "Connect Google Drive Folder" else "Change Folder")
                            }
                            GlassGradientButton(
                                onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                                variant = GlassButtonVariant.Subtle,
                                modifier = Modifier.testTag("drive_select_files_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Import Model File / ZIP")
                            }
                            OutlinedButton(
                                onClick = { driveViewModel.refreshAll() },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("drive_refresh_button"),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Browse / Refresh")
                            }
                            if (state.connectionStatus != DriveConnectionStatus.DISCONNECTED ||
                                !state.config.treeUri.isNullOrBlank() ||
                                state.config.pinnedFileUris.isNotEmpty()
                            ) {
                                OutlinedButton(
                                    onClick = { driveViewModel.requestDisconnect() },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("drive_disconnect_button"),
                                ) {
                                    Icon(Icons.Filled.LinkOff, contentDescription = null, tint = LufashColors.StatusError, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Disconnect", color = LufashColors.StatusError)
                                }
                            }
                        }
                    }
                }

                // 2. Smart Model Access & Runtime Capability Disclosure Card
                item {
                    val report = state.directAccessReport
                    GlassCard(variant = GlassCardVariant.Admin) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Memory, contentDescription = null, tint = LufashColors.AccentBlueSoft, modifier = Modifier.size(20.dp))
                            Text(
                                text = report.verdictTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.InkPrimary,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = report.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.InkSecondary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusBadge(text = "Content URI: No", tone = BadgeTone.Warning)
                            StatusBadge(text = "Local Seekable File: Yes", tone = BadgeTone.Success)
                            StatusBadge(text = "Storage Only · No Cloud GPU", tone = BadgeTone.Info)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "No Google Drive REST API, API keys, custom OAuth login, or full-Drive account scans are used. Prompts and generated images stay on device.",
                            style = MaterialTheme.typography.labelSmall,
                            color = LufashColors.InkMuted,
                        )
                    }
                }

                // 3. Temporary Local Cache & Storage Card
                item {
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Storage, contentDescription = null, tint = LufashColors.AccentViolet, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "B. Temporary Local Cache",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LufashColors.InkPrimary,
                                )
                            }
                            StatusBadge(
                                text = if (state.isCachedModelRunnable) "Ready Offline" else "Empty",
                                tone = if (state.isCachedModelRunnable) BadgeTone.Success else BadgeTone.Neutral,
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        StorageStatRow("Phone free storage", DriveStorageRepository.formatBytes(state.phoneFreeBytes))
                        StorageStatRow("Temporary Drive cache", DriveStorageRepository.formatBytes(state.driveCacheBytes))
                        StorageStatRow("Other local Photo models", DriveStorageRepository.formatBytes(state.otherLocalModelsBytes))
                        StorageStatRow("Available Drive storage", state.driveFreeSpaceLabel)
                        if (state.cachedModelName.isNotBlank()) {
                            StorageStatRow("Cached model", state.cachedModelName)
                        }
                        if (state.cachedModelShaSummary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(state.cachedModelShaSummary, style = MaterialTheme.typography.labelSmall, color = LufashColors.StatusSuccess)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Cache location: ${state.driveCachePath}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LufashColors.InkMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.isCachedModelRunnable) {
                                GlassGradientButton(
                                    onClick = {
                                        driveViewModel.markCachedModelActiveForStudio()
                                        onOpenPhotoStudio()
                                    },
                                    variant = GlassButtonVariant.Success,
                                    modifier = Modifier.testTag("drive_load_in_studio_button"),
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Load in Photo Studio")
                                }
                                OutlinedButton(
                                    onClick = { driveViewModel.verifyCachedModel() },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("drive_verify_cache_button"),
                                ) {
                                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Verify SHA-256")
                                }
                            }
                            if (state.driveCacheBytes > 0L) {
                                OutlinedButton(
                                    onClick = { driveViewModel.requestClearLocalCache() },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("drive_clear_cache_button"),
                                ) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = LufashColors.StatusWarning, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Remove Local Cache", color = LufashColors.StatusWarning)
                                }
                            }
                        }
                    }
                }

                // 4. Store Local Model in Google Drive (Export ZIP via ACTION_CREATE_DOCUMENT)
                if (state.localExportableModels.isNotEmpty()) {
                    item {
                        GlassCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = LufashColors.AccentPinkSoft, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "Store Local Model in Google Drive",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LufashColors.InkPrimary,
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Archive an installed local Photo Studio model as a .zip file and save it into Google Drive using Android's system document saver.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                state.localExportableModels.forEach { localModel ->
                                    GlassChipPill(
                                        label = "${localModel.displayName} (${DriveStorageRepository.formatBytes(localModel.sizeBytes)})",
                                        active = localModel.modelId == state.selectedExportModelId,
                                        onClick = { driveViewModel.selectExportModel(localModel.modelId) },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            GlassGradientButton(
                                onClick = {
                                    val chosen = state.localExportableModels.firstOrNull {
                                        it.modelId == state.selectedExportModelId
                                    } ?: state.localExportableModels.first()
                                    val fileName = "${DriveStorageRepository.sanitizeSegment(chosen.displayName)}.zip"
                                    createZipLauncher.launch(fileName)
                                },
                                variant = GlassButtonVariant.Subtle,
                                modifier = Modifier.testTag("drive_export_model_button"),
                            ) {
                                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Save ZIP to Google Drive")
                            }
                        }
                    }
                }

                // 5. Cloud Model Library Section Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Cloud Model Library (${state.packages.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LufashColors.InkPrimary,
                        )
                        if (state.packages.isNotEmpty()) {
                            Text(
                                text = "Original files stay in Drive",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkMuted,
                            )
                        }
                    }
                }

                if (state.packages.isEmpty()) {
                    item {
                        GlassCard {
                            Text(
                                text = if (state.connectionStatus == DriveConnectionStatus.CONNECTED) {
                                    "No compatible ONNX diffusion folders or .zip model archives were found in your selected folder."
                                } else {
                                    "Connect a Google Drive folder or select model files above to inspect compatibility, file sizes, and cache a model locally."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                            )
                        }
                    }
                } else {
                    items(state.packages, key = { it.id }) { pkg ->
                        DrivePackageCard(
                            pkg = pkg,
                            onCacheClick = { driveViewModel.requestCachePackage(pkg) },
                            onVerifyClick = { driveViewModel.verifyCachedModel() },
                            onUseInStudio = {
                                driveViewModel.markCachedModelActiveForStudio()
                                onOpenPhotoStudio()
                            },
                        )
                    }
                }
            }
        }
    }

    // Explicit Pre-Cache Storage Confirmation Dialog (never silently downloads multi-GB files)
    state.pendingCachePackage?.let { pkg ->
        val needed = if (pkg.sourceType == com.lufash.ai.drivestorage.model.DrivePackageSourceType.ZIP_ARCHIVE) {
            (pkg.totalSizeBytes * 115L / 100L) + 150L * 1024L * 1024L
        } else {
            pkg.totalSizeBytes + 150L * 1024L * 1024L
        }
        val enoughSpace = pkg.totalSizeBytes == 0L || state.phoneFreeBytes >= needed
        GlassModal(
            title = "Cache Model Locally?",
            subtitle = pkg.name,
            onDismiss = { driveViewModel.dismissCacheConfirm() },
        ) {
            Text(
                text = "Because ONNX Runtime requires local seekable files, Lufash AI will copy this model into temporary app-private storage. Your original Google Drive files will never be changed or deleted.",
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.InkSecondary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            StorageStatRow("Model size", if (pkg.totalSizeBytes > 0L) DriveStorageRepository.formatBytes(pkg.totalSizeBytes) else "Unknown")
            StorageStatRow("Estimated space needed", DriveStorageRepository.formatBytes(needed))
            StorageStatRow("Device free space", DriveStorageRepository.formatBytes(state.phoneFreeBytes))
            if (!enoughSpace) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Insufficient local storage to cache this model safely.",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.StatusError,
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { driveViewModel.dismissCacheConfirm() },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text("Cancel")
                }
                GlassGradientButton(
                    onClick = { driveViewModel.confirmAndCachePendingPackage() },
                    enabled = enoughSpace,
                    modifier = Modifier.weight(1f).testTag("drive_confirm_cache_button"),
                ) {
                    Text("Cache & Verify")
                }
            }
        }
    }

    if (state.showClearCacheConfirm) {
        GlassModal(
            title = "Remove Local Cache?",
            subtitle = "Google Drive originals stay untouched",
            onDismiss = { driveViewModel.dismissClearLocalCache() },
        ) {
            Text(
                text = "This removes ${DriveStorageRepository.formatBytes(state.driveCacheBytes)} from app-private storage. Your original model files in Google Drive will NOT be deleted.",
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.InkSecondary,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { driveViewModel.dismissClearLocalCache() },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text("Keep Cache")
                }
                GlassGradientButton(
                    onClick = { driveViewModel.confirmClearLocalCache() },
                    modifier = Modifier.weight(1f).testTag("drive_confirm_clear_cache_button"),
                ) {
                    Text("Remove Cache")
                }
            }
        }
    }

    if (state.showDisconnectConfirm) {
        GlassModal(
            title = "Disconnect Google Drive?",
            subtitle = "Releases SAF permissions only",
            onDismiss = { driveViewModel.dismissDisconnect() },
        ) {
            Text(
                text = "Lufash AI will release persisted read permissions for your selected folder and files. Neither your Drive originals nor your local cached model will be deleted.",
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.InkSecondary,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { driveViewModel.dismissDisconnect() },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text("Cancel")
                }
                GlassGradientButton(
                    onClick = { driveViewModel.confirmDisconnect() },
                    modifier = Modifier.weight(1f).testTag("drive_confirm_disconnect_button"),
                ) {
                    Text("Disconnect")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DrivePackageCard(
    pkg: DriveModelPackage,
    onCacheClick: () -> Unit,
    onVerifyClick: () -> Unit,
    onUseInStudio: () -> Unit,
) {
    val compatTone = when (pkg.compatibility) {
        DrivePackageCompatibility.COMPATIBLE_T2I_I2I,
        DrivePackageCompatibility.COMPATIBLE_T2I -> BadgeTone.Success
        DrivePackageCompatibility.MISSING_COMPONENTS -> BadgeTone.Warning
        DrivePackageCompatibility.UNSUPPORTED_FORMAT -> BadgeTone.Error
    }

    GlassCard(variant = if (pkg.isCachedLocally) GlassCardVariant.Active else GlassCardVariant.Default) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pkg.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LufashColors.InkPrimary,
                )
                Text(
                    text = "${pkg.locationLabel} · ${if (pkg.totalSizeBytes > 0L) DriveStorageRepository.formatBytes(pkg.totalSizeBytes) else "Size unknown"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            StatusBadge(text = if (pkg.isCachedLocally) "Cached" else pkg.compatibility.label, tone = compatTone)
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = pkg.compatibilitySummary,
            style = MaterialTheme.typography.bodySmall,
            color = LufashColors.InkSecondary,
        )

        if (pkg.sourceType == com.lufash.ai.drivestorage.model.DrivePackageSourceType.FOLDER_PACKAGE) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ComponentPill("UNet Weights", pkg.hasUnetWeights)
                ComponentPill("Text Encoder", pkg.hasTextEncoder)
                ComponentPill("VAE Decoder", pkg.hasVaeDecoder)
                ComponentPill("VAE Encoder", pkg.hasVaeEncoder, optional = true)
                ComponentPill("Tokenizer", pkg.hasTokenizer)
                ComponentPill("Scheduler", pkg.hasScheduler, optional = true)
                ComponentPill("Config", pkg.hasConfig, optional = true)
            }
        }

        if (pkg.isCachedLocally && pkg.lastVerifiedSha256Summary.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(pkg.lastVerifiedSha256Summary, style = MaterialTheme.typography.labelSmall, color = LufashColors.StatusSuccess)
        }

        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (pkg.isCachedLocally) {
                GlassGradientButton(onClick = onUseInStudio, variant = GlassButtonVariant.Success) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Use in Studio")
                }
                OutlinedButton(onClick = onVerifyClick, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Verify SHA-256")
                }
                OutlinedButton(onClick = onCacheClick, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Re-Verify Cache")
                }
            } else if (pkg.isRunnable) {
                GlassGradientButton(onClick = onCacheClick) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Cache Locally")
                }
            } else {
                StatusBadge(text = "Not Runnable", tone = BadgeTone.Warning)
            }
        }
    }
}

@Composable
private fun ComponentPill(label: String, present: Boolean, optional: Boolean = false) {
    val (bg, fg) = when {
        present -> LufashColors.StatusSuccessBg to LufashColors.StatusSuccess
        optional -> LufashColors.DisabledSurface to LufashColors.InkMuted
        else -> LufashColors.StatusWarningBg to LufashColors.StatusWarning
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = "${if (present) "✓" else if (optional) "○" else "!"} $label",
            style = MaterialTheme.typography.labelSmall,
            color = fg,
        )
    }
}

@Composable
private fun StorageStatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
        Text(value, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = LufashColors.InkPrimary)
    }
}

@Composable
private fun TransferBanner(
    transferState: DriveTransferState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (transferState) {
        is DriveTransferState.Idle -> Unit
        is DriveTransferState.Scanning -> {
            GlassCard(contentPadding = PaddingValues(12.dp)) {
                Text(transferState.message, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = LufashColors.AccentBlueSoft,
                    trackColor = LufashColors.SlateTrack,
                )
            }
        }
        is DriveTransferState.Caching -> {
            GlassCard(variant = GlassCardVariant.Active, contentPadding = PaddingValues(14.dp)) {
                Text(
                    text = if (transferState.isPaused) "Paused: ${transferState.modelName}" else "Caching: ${transferState.modelName}",
                    style = MaterialTheme.typography.labelLarge,
                    color = LufashColors.InkPrimary,
                )
                Text(transferState.currentFileName, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { transferState.fraction },
                    modifier = Modifier.fillMaxWidth(),
                    color = LufashColors.AccentPink,
                    trackColor = LufashColors.SlateTrack,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${DriveStorageRepository.formatBytes(transferState.bytesCopied)} / ${DriveStorageRepository.formatBytes(transferState.totalBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (transferState.isPaused) {
                        OutlinedButton(onClick = onResume, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Resume")
                        }
                    } else {
                        OutlinedButton(onClick = onPause, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pause")
                        }
                    }
                    OutlinedButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cancel")
                    }
                }
            }
        }
        is DriveTransferState.Verifying -> {
            GlassCard(contentPadding = PaddingValues(12.dp)) {
                Text("Verifying ${transferState.modelName}", style = MaterialTheme.typography.labelLarge, color = LufashColors.InkPrimary)
                Text(transferState.message, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = LufashColors.AccentViolet)
            }
        }
        is DriveTransferState.Exporting -> {
            GlassCard(variant = GlassCardVariant.Active, contentPadding = PaddingValues(14.dp)) {
                Text("Exporting: ${transferState.sourceModelName}", style = MaterialTheme.typography.labelLarge, color = LufashColors.InkPrimary)
                Text(transferState.message, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { transferState.fraction },
                    modifier = Modifier.fillMaxWidth(),
                    color = LufashColors.AccentBlueSoft,
                    trackColor = LufashColors.SlateTrack,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${DriveStorageRepository.formatBytes(transferState.bytesWritten)} / ${DriveStorageRepository.formatBytes(transferState.totalBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel Export")
                }
            }
        }
        is DriveTransferState.Completed -> {
            GlassCard(variant = GlassCardVariant.Active, contentPadding = PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = LufashColors.StatusSuccess, modifier = Modifier.size(18.dp))
                    Text(transferState.message, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkPrimary, modifier = Modifier.weight(1f))
                    GlassIconChipButton(onClick = onDismiss, contentDescription = "Dismiss") {
                        Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        is DriveTransferState.Cancelled -> {
            GlassCard(contentPadding = PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = LufashColors.InkSecondary, modifier = Modifier.size(18.dp))
                    Text(transferState.message, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkSecondary, modifier = Modifier.weight(1f))
                    GlassIconChipButton(onClick = onDismiss, contentDescription = "Dismiss") {
                        Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        is DriveTransferState.Error -> {
            GlassCard(variant = GlassCardVariant.Error, contentPadding = PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = LufashColors.StatusError, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(transferState.message, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkPrimary)
                        if (transferState.recoveryHint.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(transferState.recoveryHint, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkSecondary)
                        }
                    }
                    GlassIconChipButton(onClick = onDismiss, contentDescription = "Dismiss error") {
                        Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
