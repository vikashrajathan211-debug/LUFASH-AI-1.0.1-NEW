package com.lufash.ai.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lufash.ai.R
import com.lufash.ai.data.VideoModels
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassModal
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors
import com.lufash.ai.viewmodel.StudioUiState
import com.lufash.ai.viewmodel.StudioViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalModelsScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    onOpenDeviceScan: () -> Unit,
) {
    var urlModalModelId by remember { mutableStateOf<String?>(null) }
    var urlInput by remember { mutableStateOf("") }
    var consentChecked by remember { mutableStateOf(false) }
    var confirmRemoveId by remember { mutableStateOf<String?>(null) }
    var pendingWeightModelId by remember { mutableStateOf<String?>(null) }

    val openWeightPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val mid = pendingWeightModelId
        if (uri != null && mid != null) {
            viewModel.verifyModelWeights(mid, uri)
        }
        pendingWeightModelId = null
    }

    val ramBytes = state.compatibilityReport?.totalRamBytes
    val freeStorageBytes = state.compatibilityReport?.availableStorageBytes

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.back_content_description),
                modifier = Modifier.testTag("models_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.local_model_manager), style = MaterialTheme.typography.titleMedium, color = LufashColors.InkPrimary)
                Text("Verified Weights & Runtime Compatibility", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
            }
            GlassGradientButton(
                onClick = onOpenDeviceScan,
                variant = GlassButtonVariant.Subtle,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Filled.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("Scan")
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "feasibility") {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Hardware Feasibility Check", style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "A model is never marked runnable until both its weight files and a compatible local inference runtime are verified.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.InkSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusBadge(text = "NO RUNTIME", tone = BadgeTone.Warning)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FeasibilityTile("PHYSICAL RAM", VideoModels.formatBytes(ramBytes), Modifier.weight(1f))
                            FeasibilityTile("FREE STORAGE", VideoModels.formatBytes(freeStorageBytes), Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FeasibilityTile("VULKAN", if (state.compatibilityReport?.vulkanSupported == true) "Reported" else "Unavailable", Modifier.weight(1f))
                            FeasibilityTile("SAFE AI BUDGET", VideoModels.formatBytes(state.compatibilityReport?.safeAiBudgetBytes), Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LufashColors.StatusWarningBg)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = LufashColors.StatusWarning, modifier = Modifier.size(16.dp))
                            Text(
                                "Selecting a model configures supported Studio modes (T2V, I2V, or First/Last Frame). Native Vulkan/ONNX runtime integration is required to run inference.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.StatusWarning,
                            )
                        }
                    }
                }

                items(VideoModels.LOCAL_MODEL_CATALOG, key = { it.id }) { model ->
                    val record = state.installedModels[model.id]
                    val isActive = state.activeLocalModelId == model.id
                    val meetsRam = ramBytes != null && ramBytes >= model.minRamBytes
                    val meetsStorage = freeStorageBytes != null && freeStorageBytes >= model.minFreeStorageBytes
                    val (badgeText, badgeTone) = when {
                        record?.runtimeVerified == true -> "VERIFIED & READY" to BadgeTone.Success
                        meetsRam && meetsStorage -> "RUNTIME MISSING" to BadgeTone.Warning
                        else -> "EXCEEDS DEVICE" to BadgeTone.Error
                    }

                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        variant = if (isActive) GlassCardVariant.Active else GlassCardVariant.Default,
                    ) {
                        Text(model.displayName, style = MaterialTheme.typography.titleMedium, color = LufashColors.InkPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            StatusBadge(text = badgeText, tone = badgeTone)
                            if (isActive) StatusBadge(text = "SELECTED TARGET", tone = BadgeTone.Info)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text("Format: ${model.format}", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                            Text("Size: ${VideoModels.formatBytes(model.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                            Text("License: ${model.license}", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(model.description, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkSecondary)
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            InfoChip("Modes: ${model.supportedModes.joinToString { it.name.removeSuffix("_TO_VIDEO") }}")
                            InfoChip("Min RAM: ${VideoModels.formatBytes(model.minRamBytes)}")
                            InfoChip("Min Storage: ${VideoModels.formatBytes(model.minFreeStorageBytes)}")
                            InfoChip("Res: ${model.supportedResolutions.joinToString("/") { it.label }}")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        NoteBox("CPU: ", model.cpuCompatibilityNote)
                        Spacer(modifier = Modifier.height(6.dp))
                        NoteBox("GPU: ", model.gpuCompatibilityNote)

                        if (record != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(LufashColors.StatusWarningBg.copy(alpha = 0.7f))
                                    .border(1.dp, LufashColors.StatusWarningBorder, RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = LufashColors.StatusSuccess, modifier = Modifier.size(16.dp))
                                    Text(
                                        "Recorded: ${record.fileName} (runtimeVerified: ${record.runtimeVerified})",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = LufashColors.InkPrimary,
                                    )
                                }
                                Text(
                                    "SHA-256: ${record.sha256}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LufashColors.InkSecondary,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlassGradientButton(
                                onClick = { viewModel.selectActiveLocalModel(model.id) },
                                variant = if (isActive) GlassButtonVariant.Success else GlassButtonVariant.Subtle,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                if (isActive) Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(if (isActive) "Target" else "Select")
                            }
                            GlassGradientButton(
                                onClick = {
                                    pendingWeightModelId = model.id
                                    openWeightPicker.launch(arrayOf("*/*"))
                                },
                                variant = GlassButtonVariant.Subtle,
                                enabled = state.hashingModelId != model.id,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(if (state.hashingModelId == model.id) "Hashing…" else "Verify Weights")
                            }
                            GlassGradientButton(
                                onClick = {
                                    urlModalModelId = model.id
                                    urlInput = ""
                                    consentChecked = false
                                },
                                variant = GlassButtonVariant.Subtle,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, tint = LufashColors.AccentBlue, modifier = Modifier.size(16.dp))
                                Text("Source URL", color = LufashColors.AccentBlue)
                            }
                            if (record != null) {
                                GlassIconChipButton(
                                    onClick = { confirmRemoveId = model.id },
                                    contentDescription = "Remove ${model.displayName} record",
                                    tint = LufashColors.StatusError,
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                item(key = "footer") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(Icons.Filled.Storage, contentDescription = null, tint = LufashColors.AccentViolet, modifier = Modifier.size(18.dp))
                            Text(
                                "Zero cloud inference is performed. After a compatible native runtime and verified model weights are installed, generation runs strictly offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                            )
                        }
                    }
                }
            }
        }
    }

    val urlMid = urlModalModelId
    if (urlMid != null) {
        GlassModal(
            title = "Register Model Source URL",
            subtitle = "Requires explicit user consent — no automatic downloads occur.",
            onDismiss = { urlModalModelId = null },
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                placeholder = { Text("https://huggingface.co/.../model.gguf") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.clickable { consentChecked = !consentChecked },
            ) {
                Checkbox(
                    checked = consentChecked,
                    onCheckedChange = { consentChecked = it },
                    colors = CheckboxDefaults.colors(checkedColor = LufashColors.AccentViolet),
                )
                Text(
                    "I understand this stores an HTTPS reference only and does not install a runnable neural diffusion runtime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LufashColors.InkSecondary,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassGradientButton(
                    onClick = { urlModalModelId = null },
                    variant = GlassButtonVariant.Subtle,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel")
                }
                GlassGradientButton(
                    onClick = {
                        if (viewModel.registerModelSourceUrl(urlMid, urlInput, consentChecked)) {
                            urlModalModelId = null
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save Reference")
                }
            }
        }
    }

    val remId = confirmRemoveId
    if (remId != null) {
        GlassModal(
            title = "Remove Local Model Record",
            onDismiss = { confirmRemoveId = null },
        ) {
            Text(
                "Remove this verified file metadata record from local device storage?",
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.InkSecondary,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassGradientButton(
                    onClick = { confirmRemoveId = null },
                    variant = GlassButtonVariant.Subtle,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel")
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(LufashColors.StatusError)
                        .clickable {
                            viewModel.removeLocalModelRecord(remId)
                            confirmRemoveId = null
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Remove", style = MaterialTheme.typography.labelLarge, color = LufashColors.GlassWhite)
                }
            }
        }
    }
}

@Composable
private fun FeasibilityTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(LufashColors.GlassWhite.copy(alpha = 0.85f))
            .padding(10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
        Text(value, style = MaterialTheme.typography.labelLarge, color = LufashColors.InkPrimary)
    }
}

@Composable
private fun InfoChip(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = LufashColors.InkMuted,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(LufashColors.GlassWhite.copy(alpha = 0.9f))
            .border(1.dp, LufashColors.SlateBorder.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
private fun NoteBox(prefix: String, body: String) {
    Text(
        text = "$prefix$body",
        style = MaterialTheme.typography.bodySmall,
        color = LufashColors.InkSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(LufashColors.GlassWhite.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
    )
}
