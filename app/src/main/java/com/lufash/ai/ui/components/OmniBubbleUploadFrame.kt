package com.lufash.ai.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.filmstudio.data.ReferenceImageManager
import com.lufash.ai.filmstudio.model.FilmStudioImageItem
import com.lufash.ai.ui.theme.LufashColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class BubbleSpec(
    val x: Float,
    val y: Float,
    val radiusDp: Float,
    val speed: Float,
    val phase: Float,
    val tint: Color,
)

/**
 * Upgraded animated floating-bubble 3D Liquid Glass upload frame shown in OMNI REFERENCE mode.
 * Supports:
 * - Native Android Photo Picker (multiple selection) + File Picker fallback
 * - Real image previews with format / pixel dimensions / file size metadata
 * - Add More, Replace, Remove, Reorder (left/right)
 * - Import progress bar & clear error reporting
 * - Optional separate First Frame & Last Frame upload slots
 */
@Composable
fun OmniBubbleUploadFrame(
    images: List<FilmStudioImageItem>,
    maxImages: Int?,
    isModelConnected: Boolean,
    onPickImages: () -> Unit,
    onRemoveImage: (String) -> Unit,
    modifier: Modifier = Modifier,
    onPickFiles: (() -> Unit)? = null,
    onReplaceImage: ((String) -> Unit)? = null,
    onMoveImage: ((Int, Int) -> Unit)? = null,
    firstFrame: FilmStudioImageItem? = null,
    lastFrame: FilmStudioImageItem? = null,
    showFirstFrameSlot: Boolean = false,
    showLastFrameSlot: Boolean = false,
    onPickFirstFrame: (() -> Unit)? = null,
    onClearFirstFrame: (() -> Unit)? = null,
    onPickLastFrame: (() -> Unit)? = null,
    onClearLastFrame: (() -> Unit)? = null,
    isImporting: Boolean = false,
    importProgress: Float = 0f,
    importError: String? = null,
    onDismissError: (() -> Unit)? = null,
) {
    val bubbles = remember {
        listOf(
            BubbleSpec(0.14f, 0.28f, 22f, 0.45f, 0.3f, LufashColors.AccentBlue.copy(alpha = 0.22f)),
            BubbleSpec(0.84f, 0.22f, 28f, 0.38f, 1.8f, LufashColors.AccentViolet.copy(alpha = 0.22f)),
            BubbleSpec(0.76f, 0.78f, 20f, 0.52f, 3.2f, LufashColors.AccentPink.copy(alpha = 0.24f)),
            BubbleSpec(0.24f, 0.74f, 16f, 0.48f, 4.7f, LufashColors.AccentCyan.copy(alpha = 0.20f)),
            BubbleSpec(0.52f, 0.16f, 14f, 0.42f, 2.5f, LufashColors.AccentLavender.copy(alpha = 0.24f)),
            BubbleSpec(0.42f, 0.86f, 18f, 0.36f, 5.4f, LufashColors.AccentBlueSoft.copy(alpha = 0.18f)),
        )
    }

    val transition = rememberInfiniteTransition(label = "omni_bubbles")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "bubble_phase",
    )

    val bubble = LocalBubbleFeedback.current
    val shape = RoundedCornerShape(22.dp)
    val modelMax = maxImages?.takeIf { it > 0 }
    val effectiveLimitLabel = when {
        modelMax != null -> "${images.size} / $modelMax image(s)"
        isModelConnected -> "${images.size} selected (website limit)"
        else -> "${images.size} selected · Gallery ready"
    }
    val canAdd = modelMax == null || images.size < modelMax

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        variant = GlassCardVariant.Active,
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "OMNI REFERENCE IMAGES",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = LufashColors.InkPrimary,
            )
            StatusBadge(
                text = effectiveLimitLabel,
                tone = if (canAdd || images.isNotEmpty()) BadgeTone.Info else BadgeTone.Warning,
                showDot = canAdd,
            )
        }

        // Separate First Frame & Last Frame controls (hidden when unsupported by selected model)
        if (showFirstFrameSlot || showLastFrameSlot) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showFirstFrameSlot) {
                    KeyframeSlotCard(
                        label = "First Frame",
                        item = firstFrame,
                        onPick = { onPickFirstFrame?.invoke() },
                        onClear = { onClearFirstFrame?.invoke() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("omni_first_frame_slot"),
                    )
                }
                if (showLastFrameSlot) {
                    KeyframeSlotCard(
                        label = "Last Frame",
                        item = lastFrame,
                        onPick = { onPickLastFrame?.invoke() },
                        onClear = { onClearLastFrame?.invoke() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("omni_last_frame_slot"),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (images.isEmpty()) 146.dp else 104.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = shape,
                    ambientColor = LufashColors.CardGlow,
                    spotColor = LufashColors.AccentPink.copy(alpha = 0.42f),
                )
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xC94C187B),
                            Color(0xC465196F),
                            Color(0xC4351162),
                        )
                    ),
                    shape,
                )
                .border(
                    BorderStroke(
                        1.5.dp,
                        Brush.linearGradient(
                            listOf(
                                LufashColors.GlassWhite.copy(alpha = 0.55f),
                                LufashColors.AccentPink.copy(alpha = 0.78f),
                                LufashColors.AccentViolet.copy(alpha = 0.72f),
                                LufashColors.AccentBlueSoft.copy(alpha = 0.58f),
                            )
                        ),
                    ),
                    shape,
                )
                .clickable(
                    enabled = canAdd && !isImporting,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = LufashColors.AccentPinkSoft.copy(alpha = 0.30f)),
                    onClick = {
                        bubble?.playSound(BubbleSoundKind.SELECT)
                        onPickImages()
                    },
                )
                .testTag("omni_bubble_upload_frame"),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                for (b in bubbles) {
                    val cx = (b.x + sin((phase * b.speed + b.phase).toDouble()).toFloat() * 0.045f) * w
                    val cy = (b.y + cos((phase * b.speed * 1.15f + b.phase).toDouble()).toFloat() * 0.08f) * h
                    val r = b.radiusDp * density
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                LufashColors.GlassWhite.copy(alpha = 0.40f),
                                b.tint.copy(alpha = 0.36f),
                                Color.Transparent,
                            ),
                            center = Offset(cx - r * 0.25f, cy - r * 0.25f),
                            radius = r,
                        ),
                        radius = r,
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = LufashColors.AccentPinkSoft.copy(alpha = 0.40f),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(LufashColors.AccentBlue, LufashColors.AccentViolet, LufashColors.AccentPink)
                            )
                        )
                        .border(1.5.dp, LufashColors.GlassWhite.copy(alpha = 0.8f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddPhotoAlternate,
                        contentDescription = "Add reference images from Gallery",
                        tint = LufashColors.GlassWhite,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = when {
                        isImporting -> "Importing selected image(s)…"
                        !canAdd -> "Maximum Limit Reached ($modelMax)"
                        images.isEmpty() -> "Tap to Pick Reference Images from Gallery"
                        else -> "Add More Images"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LufashColors.InkPrimary,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Gallery + File Picker quick actions
        if (onPickFiles != null && canAdd) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassGradientButton(
                    onClick = onPickImages,
                    enabled = !isImporting,
                    variant = GlassButtonVariant.Subtle,
                    minHeight = 48.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("omni_pick_gallery_button"),
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Gallery", maxLines = 1)
                }
                GlassGradientButton(
                    onClick = onPickFiles,
                    enabled = !isImporting,
                    variant = GlassButtonVariant.Subtle,
                    minHeight = 48.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("omni_pick_files_button"),
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Files", maxLines = 1)
                }
            }
        }

        if (isImporting) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { importProgress.coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape),
                color = LufashColors.AccentCyan,
                trackColor = LufashColors.SlateBorder,
            )
        }

        if (!importError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(LufashColors.StatusErrorBg)
                    .border(1.dp, LufashColors.StatusErrorBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = importError,
                    style = MaterialTheme.typography.bodySmall,
                    color = LufashColors.InkPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (onDismissError != null) {
                    IconButton(onClick = onDismissError) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss image error", tint = LufashColors.InkSecondary)
                    }
                }
            }
        }

        // Selected reference image list with preview, metadata, reorder, replace, remove
        if (images.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                images.forEachIndexed { idx, img ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LufashColors.GlassCool.copy(alpha = 0.78f))
                            .border(1.dp, LufashColors.AccentBorderIndigo, RoundedCornerShape(14.dp))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LocalUriImage(
                            uriString = img.uriString,
                            contentDescription = img.displayName,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, LufashColors.AccentBorderViolet, RoundedCornerShape(10.dp)),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "#${idx + 1} · ${img.displayName}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = LufashColors.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = buildList {
                                if (img.formatLabel.isNotBlank()) add(img.formatLabel)
                                if (img.widthPx > 0 && img.heightPx > 0) add("${img.widthPx}×${img.heightPx}")
                                val sz = ReferenceImageManager.formatSize(img.sizeBytes)
                                if (sz.isNotBlank()) add(sz)
                            }.joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LufashColors.InkMuted,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (onMoveImage != null && images.size > 1) {
                            IconButton(
                                onClick = { onMoveImage(idx, -1) },
                                enabled = idx > 0,
                                modifier = Modifier.testTag("omni_move_up_${img.id}"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Move image earlier")
                            }
                            IconButton(
                                onClick = { onMoveImage(idx, 1) },
                                enabled = idx < images.lastIndex,
                                modifier = Modifier.testTag("omni_move_down_${img.id}"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Move image later")
                            }
                        }
                        if (onReplaceImage != null) {
                            IconButton(
                                onClick = { onReplaceImage(img.id) },
                                modifier = Modifier.testTag("omni_replace_image_${img.id}"),
                            ) {
                                Icon(Icons.Filled.SwapHoriz, contentDescription = "Replace image", tint = LufashColors.AccentCyan)
                            }
                        }
                        IconButton(
                            onClick = { onRemoveImage(img.id) },
                            modifier = Modifier.testTag("omni_remove_image_${img.id}"),
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove image", tint = LufashColors.StatusError)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyframeSlotCard(
    label: String,
    item: FilmStudioImageItem?,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(LufashColors.GlassCool.copy(alpha = 0.72f))
            .border(1.dp, LufashColors.AccentBorderIndigo, RoundedCornerShape(14.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = LufashColors.InkPrimary,
        )
        if (item != null) {
            LocalUriImage(
                uriString = item.uriString,
                contentDescription = label,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
            val meta = buildList {
                if (item.formatLabel.isNotBlank()) add(item.formatLabel)
                val sz = ReferenceImageManager.formatSize(item.sizeBytes)
                if (sz.isNotBlank()) add(sz)
            }.joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted, maxLines = 1)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GlassGradientButton(
                    onClick = onPick,
                    variant = GlassButtonVariant.Subtle,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Replace", maxLines = 1)
                }
                GlassGradientButton(
                    onClick = onClear,
                    variant = GlassButtonVariant.Subtle,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Remove", color = LufashColors.StatusError, maxLines = 1)
                }
            }
        } else {
            GlassGradientButton(
                onClick = onPick,
                variant = GlassButtonVariant.Subtle,
                fullWidth = true,
                minHeight = 48.dp,
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("Select")
            }
        }
    }
}
