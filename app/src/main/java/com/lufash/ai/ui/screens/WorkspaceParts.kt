package com.lufash.ai.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.data.DirectorPlan
import com.lufash.ai.data.VideoModels
import com.lufash.ai.model.GenerationModeMeta
import com.lufash.ai.model.LocalVideoVerificationResult
import com.lufash.ai.model.ModeDraftState
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.LocalUriImage
import com.lufash.ai.ui.theme.LufashColors
import java.util.Locale

@Composable
internal fun ReferenceMediaSlots(
    modeMeta: GenerationModeMeta,
    draft: ModeDraftState,
    onPickFirstFrame: () -> Unit,
    onClearFirstFrame: () -> Unit,
    onPickLastFrame: () -> Unit,
    onClearLastFrame: () -> Unit,
    onPickReferenceImages: () -> Unit,
    onRemoveReferenceImage: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (modeMeta.supportsFirstFrame) {
            FrameSlotBox(
                title = if (modeMeta.supportsLastFrame) "First Frame" else "Source Reference Image",
                uriString = draft.firstFrameUri,
                fileName = draft.firstFrameName,
                hint = "Stays strictly on your device — never uploaded to a server",
                accentTint = LufashColors.AccentViolet,
                onPick = onPickFirstFrame,
                onClear = onClearFirstFrame,
                testTag = "pick_first_frame_button",
            )
        }
        if (modeMeta.supportsLastFrame) {
            FrameSlotBox(
                title = "Last Frame",
                uriString = draft.lastFrameUri,
                fileName = draft.lastFrameName,
                hint = "Ending keyframe target",
                accentTint = LufashColors.AccentBlue,
                onPick = onPickLastFrame,
                onClear = onClearLastFrame,
                testTag = "pick_last_frame_button",
            )
        }
        if (modeMeta.supportsReferenceImages) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Reference Images (${draft.referenceImages.size}/${VideoModels.MAX_REFERENCE_IMAGES})",
                    style = MaterialTheme.typography.titleSmall,
                    color = LufashColors.InkPrimary,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(draft.referenceImages, key = { it.id }) { item ->
                        Box(
                            modifier = Modifier
                                .size(width = 104.dp, height = 104.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(LufashColors.GlassWhite)
                                .border(1.dp, LufashColors.AccentBorderIndigo, RoundedCornerShape(14.dp)),
                        ) {
                            LocalUriImage(
                                uriString = item.uriString,
                                contentDescription = item.name,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(48.dp)
                                    .clickable { onRemoveReferenceImage(item.id) }
                                    .padding(8.dp),
                                contentAlignment = Alignment.TopEnd,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(LufashColors.GlassWhite),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove ${item.name}",
                                        tint = LufashColors.StatusError,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (draft.referenceImages.size < VideoModels.MAX_REFERENCE_IMAGES) {
                        item(key = "add_ref") {
                            Column(
                                modifier = Modifier
                                    .size(width = 104.dp, height = 104.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LufashColors.GlassWhite.copy(alpha = 0.72f))
                                    .border(1.dp, LufashColors.AccentBorderIndigo, RoundedCornerShape(14.dp))
                                    .clickable { onPickReferenceImages() }
                                    .testTag("add_reference_image_button"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = LufashColors.AccentViolet)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Add", style = MaterialTheme.typography.labelLarge, color = LufashColors.InkPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FrameSlotBox(
    title: String,
    uriString: String?,
    fileName: String?,
    hint: String,
    accentTint: Color,
    onPick: () -> Unit,
    onClear: () -> Unit,
    testTag: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
            Text("Required", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
        }
        val shape = RoundedCornerShape(16.dp)
        if (uriString != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(shape)
                    .background(LufashColors.GlassWhite)
                    .border(1.dp, LufashColors.AccentBorderIndigo, shape),
            ) {
                LocalUriImage(
                    uriString = uriString,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LufashColors.GlassCool.copy(alpha = 0.4f)),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LufashColors.GlassWhite.copy(alpha = 0.92f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = fileName ?: "Selected image",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    GlassGradientButton(
                        onClick = onPick,
                        variant = GlassButtonVariant.Subtle,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text("Replace")
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    GlassIconChipButton(
                        onClick = onClear,
                        contentDescription = "Remove $title",
                        tint = LufashColors.StatusError,
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
                    .clip(shape)
                    .background(LufashColors.GlassWhite.copy(alpha = 0.7f))
                    .border(1.dp, LufashColors.AccentBorderIndigo, shape)
                    .clickable { onPick() }
                    .testTag(testTag)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Filled.Upload, contentDescription = null, tint = accentTint, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Select $title From Device",
                    style = MaterialTheme.typography.titleSmall,
                    color = LufashColors.InkPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = LufashColors.InkMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun DirectorPlanCard(
    plan: DirectorPlan,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LufashColors.GlassWhite.copy(alpha = 0.78f))
            .border(1.dp, LufashColors.AccentBorderIndigo.copy(alpha = 0.8f), shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() }
                .testTag("toggle_director_plan")
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = LufashColors.AccentViolet, modifier = Modifier.size(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Advanced Prompt Intelligence",
                        style = MaterialTheme.typography.titleSmall,
                        color = LufashColors.InkPrimary,
                    )
                    Text(
                        text = "${plan.sceneType} · ${plan.totalTargetFrames} frames @ 24fps",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.InkMuted,
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Collapse plan" else "Expand plan",
                tint = LufashColors.InkSecondary,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HorizontalDivider(color = LufashColors.IndigoHairline)
                DirectorMetricRow("ENVIRONMENT", plan.details.sceneEnvironment, LufashColors.GlassCool)
                DirectorMetricRow(
                    "SUBJECTS & IDENTITY",
                    buildString {
                        append("${plan.detectedCharacterCount} detected")
                        if (plan.details.characterAppearance.isNotEmpty()) {
                            append(" (${plan.details.characterAppearance.joinToString()})")
                        }
                    },
                    LufashColors.GlassLavender,
                )
                DirectorMetricRow("LIGHTING & SHADOWS", plan.lightingAtmosphere, LufashColors.GlassRose)
                DirectorMetricRow(
                    "CLOTHING / PROPS",
                    plan.details.clothingAndAccessories.joinToString().ifEmpty { "None specified" },
                    LufashColors.GlassWhite,
                )
                DirectorMetricRow(
                    "EXPRESSIONS & MOTION",
                    (plan.details.facialExpressions + plan.details.bodyMovements).joinToString().ifEmpty { "Prompt-default" },
                    LufashColors.GlassWhite,
                )
                DirectorMetricRow(
                    "CAMERA & DIALOGUE",
                    plan.cameraFraming + if (plan.details.lipSyncRequired) " · Lip-sync requested" else "",
                    LufashColors.GlassWhite,
                )
                if (plan.details.continuityNotes.isNotEmpty()) {
                    Text(
                        text = plan.details.continuityNotes.joinToString(" "),
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(LufashColors.GlassCool.copy(alpha = 0.65f))
                            .padding(10.dp),
                    )
                }
                plan.segments.forEach { seg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(LufashColors.GlassWhite)
                            .border(1.dp, LufashColors.SlateBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${seg.startSeconds}s–${seg.endSeconds}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.AccentViolet,
                            )
                            Text(
                                text = seg.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkPrimary,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "f${seg.startFrame}–f${seg.endFrame}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LufashColors.InkMuted,
                        )
                    }
                }
                plan.warnings.forEach { warning ->
                    Text(
                        text = warning,
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.StatusWarning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(LufashColors.StatusWarningBg)
                            .padding(10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectorMetricRow(label: String, value: String, background: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = LufashColors.InkPrimary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LocalMp4VerifierCard(
    durationSeconds: Int,
    verifying: Boolean,
    result: LocalVideoVerificationResult?,
    onPickVideo: () -> Unit,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(LufashColors.GlassSky),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.FactCheck, contentDescription = null, tint = LufashColors.AccentBlue, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Local MP4 Export Verifier", style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                Text(
                    "Verify any local video's playability, dimensions, and exact duration against ${durationSeconds}s.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LufashColors.InkSecondary,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        GlassGradientButton(
            onClick = onPickVideo,
            variant = GlassButtonVariant.Subtle,
            enabled = !verifying,
            fullWidth = true,
            modifier = Modifier.testTag("verify_local_video_button"),
        ) {
            Text(if (verifying) "Decoding metadata…" else "Verify Local Video")
        }
        if (result != null) {
            Spacer(modifier = Modifier.height(10.dp))
            val ok = result.playable
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (ok) LufashColors.StatusSuccessBg else LufashColors.StatusErrorBg)
                    .border(
                        1.dp,
                        if (ok) LufashColors.StatusSuccessBorder else LufashColors.StatusErrorBorder,
                        RoundedCornerShape(12.dp),
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = if (ok) LufashColors.StatusSuccess else LufashColors.StatusError,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = result.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = LufashColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (result.error != null) {
                    Text(result.error, style = MaterialTheme.typography.bodySmall, color = LufashColors.StatusError)
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (result.width != null && result.height != null) {
                            Text("${result.width}×${result.height}", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkPrimary)
                        }
                        if (result.durationSeconds != null) {
                            Text(
                                "Duration: ${String.format(Locale.US, "%.2f", result.durationSeconds)}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkPrimary,
                            )
                        }
                        if (result.frameRate != null) {
                            Text(
                                "${String.format(Locale.US, "%.1f", result.frameRate)} fps",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkPrimary,
                            )
                        }
                        if (result.fileSizeBytes > 0) {
                            Text(
                                "Size: ${VideoModels.formatBytes(result.fileSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkPrimary,
                            )
                        }
                        if (result.hasAudio != null) {
                            Text(
                                if (result.hasAudio) "Audio: Present" else "Audio: Silent",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkPrimary,
                            )
                        }
                        if (result.durationMatches != null) {
                            Text(
                                if (result.durationMatches) "Duration matches" else "Duration mismatch",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (result.durationMatches) LufashColors.StatusSuccess else LufashColors.StatusWarning,
                            )
                        }
                    }
                }
                result.warnings.forEach { w ->
                    Text(w, style = MaterialTheme.typography.bodySmall, color = LufashColors.StatusWarning)
                }
            }
        }
    }
}
