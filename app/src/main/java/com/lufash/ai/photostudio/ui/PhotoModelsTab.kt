package com.lufash.ai.photostudio.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lufash.ai.photostudio.data.PhotoModelRepository
import com.lufash.ai.photostudio.model.ModelInstallStatus
import com.lufash.ai.photostudio.viewmodel.PhotoStudioUiState
import com.lufash.ai.photostudio.viewmodel.PhotoStudioViewModel
import com.lufash.ai.ui.theme.LufashColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoModelsTab(
    state: PhotoStudioUiState,
    viewModel: PhotoStudioViewModel,
    onOpenDriveStorage: () -> Unit = {},
) {
    val p = LocalPhotoGlass.current
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.importLocalModelFolder(uri)
    }

    val report = state.deviceReport

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 700.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Device Compatibility Profile Card
            PhotoGlassPanel(active = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Memory, contentDescription = null, tint = p.accentInfo)
                        Text(
                            text = "Device Compatibility",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = p.inkPrimary,
                        )
                    }
                    PhotoTagBadge(
                        text = "${report.profile.label} PROFILE",
                        color = when (report.profile.label) {
                            "HIGH" -> LufashColors.StatusSuccess
                            "BALANCED" -> p.accentInfo
                            else -> LufashColors.StatusWarning
                        },
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${report.deviceModel} · ${report.androidVersion}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = p.inkSecondary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "RAM: ${String.format(Locale.US, "%.1f", report.totalRamGb)} GB total (${String.format(Locale.US, "%.1f", report.availableRamGb)} GB free) · " +
                        "Storage: ${String.format(Locale.US, "%.1f", report.availableStorageGb)} GB free",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.inkMuted,
                )
                Text(
                    text = "CPU: ${report.cpuCores} cores (${report.abis.joinToString().ifBlank { "unknown" }}) · " +
                        "Vulkan: ${if (report.vulkanSupported) "Yes" else "No"} · NNAPI: ${if (report.nnapiAvailable) "Available" else "CPU only"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.inkMuted,
                )
                Text(
                    text = "Battery: ${report.batteryPercent?.let { "$it%" } ?: "Unknown"}${if (report.isCharging) " (charging)" else ""} · Thermal: ${report.thermalStateLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.inkMuted,
                )
                Text(
                    text = "Installed models storage: ${PhotoModelRepository.formatBytes(state.totalModelStorageBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.inkSecondary,
                )
                report.warnings.forEach { w ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = LufashColors.StatusWarning, modifier = Modifier.size(14.dp))
                        Text(w, style = MaterialTheme.typography.labelSmall, color = LufashColors.StatusWarning)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { viewModel.refreshDeviceAndModels() },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("photo_rescan_device"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.isScanningDevice) "Scanning…" else "Re-Scan Device")
                    }
                    OutlinedButton(
                        onClick = onOpenDriveStorage,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("photo_open_drive_storage"),
                    ) {
                        Icon(Icons.Filled.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Google Drive Storage")
                    }
                }
            }

            Text(
                text = "Model weights download directly over HTTPS from Hugging Face only when you tap Download. Nothing is embedded inside the APK, and generation works fully offline afterward.",
                style = MaterialTheme.typography.labelSmall,
                color = p.inkMuted,
            )

            // Model Cards
            state.models.forEach { runtime ->
                val entry = runtime.entry
                val isSelected = state.selectedModelId == entry.id
                val statusColor = when (runtime.status) {
                    ModelInstallStatus.INSTALLED -> LufashColors.StatusSuccess
                    ModelInstallStatus.DOWNLOADING, ModelInstallStatus.INSPECTING, ModelInstallStatus.VERIFYING -> p.accentInfo
                    ModelInstallStatus.UPDATE_AVAILABLE, ModelInstallStatus.PAUSED -> LufashColors.StatusWarning
                    ModelInstallStatus.ERROR, ModelInstallStatus.CORRUPTED -> LufashColors.StatusError
                    ModelInstallStatus.NOT_INSTALLED -> p.inkMuted
                }

                PhotoGlassPanel(active = isSelected) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = p.inkPrimary,
                            )
                            Text(
                                text = "${entry.architecture} · ${entry.approximateSizeLabel} · Min ${entry.minRamGb} GB RAM",
                                style = MaterialTheme.typography.labelSmall,
                                color = p.inkMuted,
                            )
                        }
                        PhotoTagBadge(text = runtime.status.label.uppercase(), color = statusColor)
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(entry.description, style = MaterialTheme.typography.bodySmall, color = p.inkSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("License: ${entry.licenseName} — ${entry.licenseNote}", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (runtime.isCompatibleWithDevice) "Compatibility: ${runtime.compatibilityReason}"
                        else "Not Recommended: ${runtime.compatibilityReason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (runtime.isCompatibleWithDevice) LufashColors.StatusSuccess else LufashColors.StatusWarning,
                    )

                    if (runtime.statusMessage.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(runtime.statusMessage, style = MaterialTheme.typography.labelSmall, color = statusColor)
                    }

                    if (runtime.status == ModelInstallStatus.DOWNLOADING || runtime.status == ModelInstallStatus.VERIFYING || runtime.status == ModelInstallStatus.PAUSED) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { runtime.progressFraction },
                            modifier = Modifier.fillMaxWidth(),
                            color = p.accentSecondary,
                            trackColor = p.border,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val speedStr = if (runtime.speedBytesPerSec > 0L) " · ${PhotoModelRepository.formatBytes(runtime.speedBytesPerSec)}/s" else ""
                        Text(
                            text = "${PhotoModelRepository.formatBytes(runtime.downloadedBytes)} / ${PhotoModelRepository.formatBytes(runtime.totalBytes)}$speedStr",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkMuted,
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when {
                            entry.id == "drive_cached_onnx" && runtime.status != ModelInstallStatus.INSTALLED -> {
                                Button(
                                    onClick = onOpenDriveStorage,
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentPrimary),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("photo_manage_drive_model"),
                                ) {
                                    Icon(Icons.Filled.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Google Drive Storage", color = Color.White)
                                }
                            }
                            entry.isCustomImport && runtime.status != ModelInstallStatus.INSTALLED -> {
                                Button(
                                    onClick = { folderPicker.launch(null) },
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentPrimary),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("photo_import_custom_model"),
                                ) {
                                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Select Local Folder", color = Color.White)
                                }
                            }
                            runtime.status == ModelInstallStatus.DOWNLOADING || runtime.status == ModelInstallStatus.INSPECTING -> {
                                OutlinedButton(
                                    onClick = { viewModel.pauseModelDownload(entry.id) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Pause")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.cancelModelDownload(entry.id) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Cancel")
                                }
                            }
                            runtime.status == ModelInstallStatus.PAUSED -> {
                                Button(
                                    onClick = { viewModel.startOrResumeModelDownload(entry.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentPrimary),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Resume", color = Color.White)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.cancelModelDownload(entry.id) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Cancel")
                                }
                            }
                            runtime.status == ModelInstallStatus.INSTALLED || runtime.status == ModelInstallStatus.UPDATE_AVAILABLE || runtime.status == ModelInstallStatus.CORRUPTED -> {
                                if (!isSelected) {
                                    Button(
                                        onClick = { viewModel.selectModel(entry.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = p.accentPrimary),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Use Model", color = Color.White)
                                    }
                                } else {
                                    PhotoTagBadge(text = "ACTIVE", color = LufashColors.StatusSuccess)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.verifyModelIntegrity(entry.id) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Verify")
                                }
                                if (!entry.isCustomImport) {
                                    OutlinedButton(
                                        onClick = {
                                            if (runtime.status == ModelInstallStatus.UPDATE_AVAILABLE || runtime.status == ModelInstallStatus.CORRUPTED) {
                                                viewModel.startOrResumeModelDownload(entry.id)
                                            } else {
                                                viewModel.checkModelUpdate(entry.id)
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Icon(Icons.Filled.Update, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (runtime.status == ModelInstallStatus.UPDATE_AVAILABLE) "Update Now" else "Check Update")
                                    }
                                }
                                OutlinedButton(
                                    onClick = { viewModel.deleteModel(entry.id) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = null, tint = LufashColors.StatusError, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Delete", color = LufashColors.StatusError)
                                }
                            }
                            else -> {
                                Button(
                                    onClick = { viewModel.startOrResumeModelDownload(entry.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentPrimary),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("photo_download_${entry.id}"),
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Download & Verify", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
