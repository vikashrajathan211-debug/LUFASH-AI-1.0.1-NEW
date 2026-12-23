package com.lufash.ai.photostudio.ui

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lufash.ai.photostudio.engine.LocalPromptEngine
import com.lufash.ai.photostudio.engine.PromptCategoryGroup
import com.lufash.ai.photostudio.model.PhotoAspectRatio
import com.lufash.ai.photostudio.model.PhotoGenerationMode
import com.lufash.ai.photostudio.model.PhotoGenerationStatus
import com.lufash.ai.photostudio.model.PhotoQualityPreset
import com.lufash.ai.photostudio.model.PhotoResolutionOption
import com.lufash.ai.photostudio.model.PhotoSchedulerType
import com.lufash.ai.photostudio.model.PhotoStudioTab
import com.lufash.ai.photostudio.viewmodel.PhotoStudioUiState
import com.lufash.ai.photostudio.viewmodel.PhotoStudioViewModel
import com.lufash.ai.ui.components.LocalUriImage
import com.lufash.ai.ui.theme.LufashColors
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoCreateTab(
    state: PhotoStudioUiState,
    viewModel: PhotoStudioViewModel,
) {
    val p = LocalPhotoGlass.current
    val context = LocalContext.current
    var showAdvanced by remember { mutableStateOf(false) }
    var showPromptPreview by remember { mutableStateOf(false) }
    var showAdultNoticeDialog by remember { mutableStateOf(false) }

    val pickRefImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setReferenceImage(uri)
    }

    val selectedEntry = state.selectedModel?.entry
    val isRunning = state.generationStatus is PhotoGenerationStatus.Running
    val activePresets = if (state.categoryGroup == PromptCategoryGroup.ADULT_SENSUAL) {
        LocalPromptEngine.ADULT_SENSUAL_PRESETS
    } else {
        LocalPromptEngine.CREATIVE_PRESETS
    }

    if (showAdultNoticeDialog) {
        AlertDialog(
            onDismissRequest = { showAdultNoticeDialog = false },
            containerColor = if (p.isDark) Color(0xFF280E4A) else Color.White,
            title = {
                Text(
                    "Adult & Sensual (Non-Graphic)",
                    color = p.inkPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    "This category includes 10 adult-only editorial and fine-art styles (glamour, boudoir, lingerie fashion, swimsuit, romantic portraits, and non-graphic figure studies). " +
                        "All depicted subjects must be clearly adults (18+). Explicit pornographic acts, sexual imagery involving minors, and non-consensual imagery are strictly blocked. " +
                        "Actual output quality depends on the installed on-device model and has not been pre-tested on this device.",
                    color = p.inkSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAdultNoticeDialog = false
                        viewModel.confirmAdultNotice()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.accentSecondary),
                ) {
                    Text("Continue (18+ Editorial)", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdultNoticeDialog = false }) {
                    Text("Cancel", color = p.inkMuted)
                }
            },
        )
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 700.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Model Status Card (Honest offline state)
            PhotoGlassPanel(active = state.isSelectedModelInstalled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedEntry?.name ?: "No Model Selected",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = p.inkPrimary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (state.isSelectedModelInstalled) {
                                "Installed locally · Works in Airplane Mode · ${state.deviceReport.preferredExecutionProvider}"
                            } else {
                                "Model not installed yet. Download or import weights in Models tab."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted,
                        )
                    }
                    PhotoTagBadge(
                        text = if (state.isSelectedModelInstalled) "OFFLINE READY" else "MODEL NEEDED",
                        color = if (state.isSelectedModelInstalled) LufashColors.StatusSuccess else LufashColors.StatusWarning,
                    )
                }
                if (!state.isSelectedModelInstalled) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { viewModel.selectTab(PhotoStudioTab.MODELS) },
                        colors = ButtonDefaults.buttonColors(containerColor = p.accentPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("photo_open_models_cta"),
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Model Manager")
                    }
                } else if (state.models.count { it.manifest?.isRunnableForTextToImage == true } > 1) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.models.filter { it.manifest?.isRunnableForTextToImage == true }.forEach { m ->
                            PhotoGlassChip(
                                label = m.entry.name,
                                selected = m.entry.id == state.selectedModelId,
                                onClick = { viewModel.selectModel(m.entry.id) },
                            )
                        }
                    }
                }
            }

            // Generation Mode Selector (Text to Image / Image to Image)
            PhotoGlassPanel(contentPadding = PaddingValues(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PhotoGlassChip(
                        label = "Text to Image",
                        selected = state.mode == PhotoGenerationMode.TEXT_TO_IMAGE,
                        onClick = { viewModel.selectMode(PhotoGenerationMode.TEXT_TO_IMAGE) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("photo_mode_t2i"),
                    )
                    PhotoGlassChip(
                        label = if (state.isSelectedModelImg2ImgReady) "Image to Image" else "Image to Image (VAE req.)",
                        selected = state.mode == PhotoGenerationMode.IMAGE_TO_IMAGE,
                        enabled = !state.isSelectedModelInstalled || state.isSelectedModelImg2ImgReady,
                        onClick = {
                            if (state.isSelectedModelInstalled && !state.isSelectedModelImg2ImgReady) {
                                viewModel.showNotice("Installed model lacks vae_encoder/model.onnx needed for Image-to-Image.")
                            } else {
                                viewModel.selectMode(PhotoGenerationMode.IMAGE_TO_IMAGE)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("photo_mode_i2i"),
                    )
                }
            }

            // Reference Image & Strength (shown in Image-to-Image mode)
            AnimatedVisibility(visible = state.mode == PhotoGenerationMode.IMAGE_TO_IMAGE) {
                PhotoGlassPanel {
                    Text(
                        text = "Reference Image & Transformation Strength",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = p.inkPrimary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (state.referenceImageUri != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LocalUriImage(
                                uriString = state.referenceImageUri,
                                contentDescription = "Selected reference image",
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, p.border, RoundedCornerShape(12.dp)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = {
                                        pickRefImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Change Photo", color = p.inkPrimary)
                                }
                                TextButton(onClick = { viewModel.setReferenceImage(null) }) {
                                    Text("Remove", color = LufashColors.StatusError)
                                }
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                pickRefImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("photo_pick_ref_button"),
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Choose Photo via Android Photo Picker")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Transformation Strength: ${String.format(Locale.US, "%.2f", state.strength)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = p.inkSecondary,
                    )
                    Slider(
                        value = state.strength,
                        onValueChange = { viewModel.updateStrength(it) },
                        valueRange = 0.15f..0.95f,
                    )
                    if (state.characters.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Quick Character Reference:", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PhotoGlassChip(
                                label = "None",
                                selected = state.selectedCharacterId == null,
                                onClick = { viewModel.selectCharacter(null) },
                            )
                            state.characters.forEach { ch ->
                                PhotoGlassChip(
                                    label = ch.name,
                                    selected = state.selectedCharacterId == ch.id,
                                    onClick = { viewModel.selectCharacter(ch) },
                                )
                            }
                        }
                    }
                }
            }

            // Style Category Selector (Creative & Cinema + Adult & Sensual Non-Graphic)
            PhotoGlassPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Style Category",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = p.inkPrimary,
                    )
                    if (state.categoryGroup == PromptCategoryGroup.ADULT_SENSUAL) {
                        PhotoTagBadge(text = "18+ NON-GRAPHIC · UNTESTED", color = LufashColors.StatusWarning)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PhotoGlassChip(
                        label = "Creative & Cinema",
                        selected = state.categoryGroup == PromptCategoryGroup.CREATIVE,
                        onClick = { viewModel.selectCategoryGroup(PromptCategoryGroup.CREATIVE) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("photo_cat_creative"),
                    )
                    PhotoGlassChip(
                        label = "Adult & Sensual",
                        selected = state.categoryGroup == PromptCategoryGroup.ADULT_SENSUAL,
                        enabled = state.isSelectedModelInstalled,
                        onClick = {
                            if (!state.isSelectedModelInstalled) {
                                viewModel.showNotice("Install a compatible local ONNX model first to unlock Adult & Sensual editorial presets.")
                            } else if (!state.adultNoticeConfirmedForSession) {
                                showAdultNoticeDialog = true
                            } else {
                                viewModel.selectCategoryGroup(PromptCategoryGroup.ADULT_SENSUAL)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("photo_cat_adult_sensual"),
                    )
                }
                if (state.categoryGroup == PromptCategoryGroup.ADULT_SENSUAL) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "All subjects must be clearly adults (18+). Explicit sexual acts and non-consensual content are blocked. Output depends on the installed local model and has not been pre-tested on this device.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.StatusWarning,
                    )
                }
                if (!state.isSelectedModelInstalled) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Only categories supported by an installed local model can be confirmed. Install a model in the Models tab first.",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.inkMuted,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    activePresets.forEach { preset ->
                        PhotoGlassChip(
                            label = preset.label,
                            selected = state.selectedStylePresetId == preset.id,
                            onClick = { viewModel.selectStylePreset(preset.id) },
                        )
                    }
                }
            }

            // Prompt & Local Prompt Enhancer
            PhotoGlassPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Prompt",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = p.inkPrimary,
                    )
                    if (state.promptText.isNotEmpty()) {
                        TextButton(onClick = { viewModel.updatePrompt("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                }
                OutlinedTextField(
                    value = state.promptText,
                    onValueChange = { viewModel.updatePrompt(it) },
                    placeholder = {
                        Text("Describe your scene, subject, lighting, mood, and composition…", color = p.inkMuted)
                    },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = p.inkPrimary,
                        unfocusedTextColor = p.inkPrimary,
                        focusedContainerColor = p.fieldBg,
                        unfocusedContainerColor = p.fieldBg,
                        focusedBorderColor = p.accentSecondary,
                        unfocusedBorderColor = p.border,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("photo_prompt_input"),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Local Prompt Enhancer", style = MaterialTheme.typography.labelLarge, color = p.inkPrimary)
                        Text("Offline rule-based style & detail expansion (no API)", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                    }
                    Switch(
                        checked = state.enhancePromptEnabled,
                        onCheckedChange = { viewModel.setEnhancePromptEnabled(it) },
                    )
                }
                if (state.promptText.isNotBlank() && state.enhancePromptEnabled) {
                    TextButton(onClick = { showPromptPreview = !showPromptPreview }) {
                        Text(if (showPromptPreview) "Hide Prepared Prompt" else "View / Edit Prepared Prompt", color = p.accentInfo)
                    }
                    AnimatedVisibility(visible = showPromptPreview) {
                        OutlinedTextField(
                            value = viewModel.getPreviewPreparedPrompt(),
                            onValueChange = { viewModel.updatePreparedPromptOverride(it) },
                            label = { Text("Final Prompt Sent to Local Model") },
                            minLines = 2,
                            maxLines = 5,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = p.inkPrimary,
                                unfocusedTextColor = p.inkPrimary,
                                focusedContainerColor = p.fieldBg,
                                unfocusedContainerColor = p.fieldBg,
                                focusedBorderColor = p.accentInfo,
                                unfocusedBorderColor = p.border,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (selectedEntry?.supportsNegativePrompt == true) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.negativePromptText,
                        onValueChange = { viewModel.updateNegativePrompt(it) },
                        label = { Text("Negative Prompt (supported by ${selectedEntry.name})") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = p.inkPrimary,
                            unfocusedTextColor = p.inkPrimary,
                            focusedContainerColor = p.fieldBg,
                            unfocusedContainerColor = p.fieldBg,
                            focusedBorderColor = p.accentPrimary,
                            unfocusedBorderColor = p.border,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Quality, Resolution & Aspect Ratio
            PhotoGlassPanel {
                Text(
                    text = "Quality & Resolution",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = p.inkPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PhotoQualityPreset.entries.forEach { preset ->
                        PhotoGlassChip(
                            label = preset.label,
                            selected = state.qualityPreset == preset,
                            onClick = { viewModel.selectQualityPreset(preset) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Aspect Ratio", style = MaterialTheme.typography.labelMedium, color = p.inkSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PhotoAspectRatio.entries.forEach { ratio ->
                        PhotoGlassChip(
                            label = ratio.label,
                            selected = state.aspectRatio == ratio,
                            onClick = { viewModel.selectAspectRatio(ratio) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Output Resolution", style = MaterialTheme.typography.labelMedium, color = p.inkSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PhotoResolutionOption.entries.forEach { res ->
                        val ramOk = state.deviceReport.totalRamBytes == 0L ||
                            state.deviceReport.totalRamGb + 0.4 >= res.minRecommendedRamGb
                        PhotoGlassChip(
                            label = if (res.requiresLocalUpscaleFrom512) "${res.label}*" else res.label,
                            selected = state.resolution == res,
                            enabled = ramOk,
                            onClick = {
                                if (ramOk) viewModel.selectResolution(res)
                                else viewModel.showNotice("${res.label} requires ~${res.minRecommendedRamGb} GB RAM.")
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Text(
                    text = "*768×768 and 1024×1024 render natively at 512px max side then apply local Bicubic + Unsharp upscaling to avoid OOM crashes.",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.inkMuted,
                )
            }

            // Collapsible Model-Specific Parameters
            PhotoGlassPanel {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { showAdvanced = !showAdvanced },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Model Parameters & Hardware",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = p.inkPrimary,
                    )
                    Icon(
                        imageVector = if (showAdvanced) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = p.inkPrimary,
                    )
                }
                AnimatedVisibility(visible = showAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val minSteps = selectedEntry?.minSteps ?: 2
                        val maxSteps = selectedEntry?.maxSteps ?: 12
                        Text("Sampling Steps: ${state.steps} (range $minSteps–$maxSteps)", style = MaterialTheme.typography.labelMedium, color = p.inkSecondary)
                        Slider(
                            value = state.steps.toFloat(),
                            onValueChange = { viewModel.updateSteps(it.toInt()) },
                            valueRange = minSteps.toFloat()..maxSteps.toFloat(),
                        )

                        if (selectedEntry?.supportsGuidanceScale != false) {
                            val minCfg = selectedEntry?.minGuidanceScale ?: 1f
                            val maxCfg = selectedEntry?.maxGuidanceScale ?: 4f
                            Text(
                                "Guidance Scale (CFG): ${String.format(Locale.US, "%.1f", state.guidanceScale)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = p.inkSecondary,
                            )
                            Slider(
                                value = state.guidanceScale,
                                onValueChange = { viewModel.updateGuidanceScale(it) },
                                valueRange = minCfg..maxCfg,
                            )
                        }

                        if (selectedEntry?.id == "sd15_onnx" || selectedEntry?.isCustomImport == true) {
                            Text("Scheduler", style = MaterialTheme.typography.labelMedium, color = p.inkSecondary)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                PhotoSchedulerType.entries.forEach { sched ->
                                    PhotoGlassChip(
                                        label = sched.label,
                                        selected = state.scheduler == sched,
                                        onClick = { viewModel.selectScheduler(sched) },
                                    )
                                }
                            }
                        }

                        Text("Number of Images: ${state.imageCount}", style = MaterialTheme.typography.labelMedium, color = p.inkSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (1..4).forEach { count ->
                                PhotoGlassChip(
                                    label = "$count",
                                    selected = state.imageCount == count,
                                    onClick = { viewModel.updateImageCount(count) },
                                )
                            }
                        }

                        OutlinedTextField(
                            value = state.seedInput,
                            onValueChange = { viewModel.updateSeed(it) },
                            label = { Text("Seed (blank = random)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = p.inkPrimary,
                                unfocusedTextColor = p.inkPrimary,
                                focusedContainerColor = p.fieldBg,
                                unfocusedContainerColor = p.fieldBg,
                                focusedBorderColor = p.accentPrimary,
                                unfocusedBorderColor = p.border,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Prefer NNAPI Acceleration", style = MaterialTheme.typography.labelMedium, color = p.inkPrimary)
                                Text("Automatically falls back to CPU if unsupported", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                            }
                            Switch(checked = state.useNnapi, onCheckedChange = { viewModel.setUseNnapi(it) })
                        }

                        if (state.isModelLoadedInMemory) {
                            OutlinedButton(
                                onClick = { viewModel.unloadLoadedModel() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Filled.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Unload Model from RAM")
                            }
                        }
                    }
                }
            }

            // Primary Generate Button
            val shape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .clip(shape)
                    .background(
                        Brush.horizontalGradient(listOf(p.accentPrimary, p.accentSecondary)),
                        shape,
                        alpha = if (isRunning) 0.6f else 1f,
                    )
                    .border(1.2.dp, Color.White.copy(alpha = 0.6f), shape)
                    .clickable(enabled = !isRunning) { viewModel.generateImages() }
                    .padding(vertical = 14.dp)
                    .testTag("photo_generate_button"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Text(
                        text = if (isRunning) "Generating Locally…" else "Generate Image (100% Offline)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
            }

            // Real Pipeline Status & Result Output
            when (val gs = state.generationStatus) {
                is PhotoGenerationStatus.Running -> {
                    PhotoGlassPanel(active = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Stage ${gs.stage.index}/10 · ${gs.stage.label}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = p.inkPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            if (gs.isApproximate) {
                                PhotoTagBadge(text = "APPROX.", color = p.accentInfo)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(gs.detail, style = MaterialTheme.typography.bodySmall, color = p.inkSecondary)
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { gs.fraction },
                            modifier = Modifier.fillMaxWidth(),
                            color = p.accentSecondary,
                            trackColor = p.border,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Elapsed: ${String.format(Locale.US, "%.1f", gs.elapsedMs / 1000.0)}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkMuted,
                        )
                        gs.memoryWarning?.let { warn ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = LufashColors.StatusWarning, modifier = Modifier.size(16.dp))
                                Text(warn, style = MaterialTheme.typography.labelSmall, color = LufashColors.StatusWarning)
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { viewModel.cancelGeneration() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("photo_cancel_generation"),
                        ) {
                            Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cancel Generation")
                        }
                    }
                }

                is PhotoGenerationStatus.Error -> {
                    PhotoGlassPanel {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = LufashColors.StatusError)
                            Text(gs.message, style = MaterialTheme.typography.bodySmall, color = LufashColors.StatusError)
                        }
                        if (gs.isModelMissing) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = { viewModel.selectTab(PhotoStudioTab.MODELS) },
                                colors = ButtonDefaults.buttonColors(containerColor = p.accentPrimary),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) {
                                Text("Go to Model Manager", color = Color.White)
                            }
                        }
                    }
                }

                is PhotoGenerationStatus.Cancelled -> {
                    PhotoGlassPanel {
                        Text("Generation cancelled. Model memory released.", style = MaterialTheme.typography.bodySmall, color = p.inkSecondary)
                    }
                }

                is PhotoGenerationStatus.Completed -> {
                    gs.items.forEach { item ->
                        val bitmap = remember(item.filePath) {
                            runCatching { BitmapFactory.decodeFile(File(item.filePath).absolutePath) }.getOrNull()
                        }
                        PhotoGlassPanel(active = true) {
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(item.width.toFloat() / item.height.coerceAtLeast(1).toFloat())
                                        .clip(RoundedCornerShape(14.dp)),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            Text(
                                text = "${item.width}×${item.height} · ${item.steps} steps · seed ${item.seed} · ${String.format(Locale.US, "%.1f", item.generationDurationMs / 1000.0)}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = p.inkSecondary,
                            )
                            Text(
                                text = "${item.modelName} · ${item.executionProvider}${if (item.enhancedLocally) " · Local Upscale/Sharpen" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = p.inkMuted,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { viewModel.exportToDeviceGallery(item) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Save")
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.buildShareIntent(item)?.let { intent ->
                                            context.startActivity(Intent.createChooser(intent, "Share Lufash Creation"))
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Share")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.generateImages(forceSeed = item.seed) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Regenerate")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.generateImages(forceSeed = -1L) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Variation")
                                }
                                val isFav = state.gallery.firstOrNull { it.id == item.id }?.isFavorite == true
                                OutlinedButton(onClick = { viewModel.toggleFavorite(item.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isFav) "Favorited" else "Favorite")
                                }
                            }
                        }
                    }
                }

                PhotoGenerationStatus.Idle -> Unit
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
