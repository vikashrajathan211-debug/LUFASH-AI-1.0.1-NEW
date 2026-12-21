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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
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
 * Animated floating-bubble 3D Liquid Glass upload frame shown ONLY in OMNI REFERENCE mode.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OmniBubbleUploadFrame(
    images: List<FilmStudioImageItem>,
    maxImages: Int?,
    isModelConnected: Boolean,
    onPickImages: () -> Unit,
    onRemoveImage: (String) -> Unit,
    modifier: Modifier = Modifier,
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
    val effectiveLimitLabel = when {
        !isModelConnected -> "Connect API to read model limit"
        maxImages == null || maxImages <= 0 -> "Not supported by selected model"
        else -> "${images.size} / $maxImages image(s)"
    }
    val canAdd = when {
        !isModelConnected -> images.isEmpty() // Honest preview before connecting
        maxImages == null || maxImages <= 0 -> false
        else -> images.size < maxImages
    }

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
                text = "OMNI REFERENCE",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = LufashColors.InkPrimary,
            )
            StatusBadge(
                text = effectiveLimitLabel,
                tone = if (canAdd || images.isNotEmpty()) BadgeTone.Info else BadgeTone.Warning,
                showDot = canAdd,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (images.isEmpty()) 164.dp else 118.dp)
                .shadow(
                    elevation = 12.dp,
                    shape = shape,
                    ambientColor = LufashColors.CardGlow,
                    spotColor = LufashColors.AccentPink.copy(alpha = 0.45f),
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
                    enabled = canAdd,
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
            // Animated floating transparent bubbles & gentle iridescent glow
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
                                LufashColors.GlassWhite.copy(alpha = 0.42f),
                                b.tint.copy(alpha = 0.38f),
                                Color.Transparent,
                            ),
                            center = Offset(cx - r * 0.25f, cy - r * 0.25f),
                            radius = r,
                        ),
                        radius = r,
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = LufashColors.AccentPinkSoft.copy(alpha = 0.45f),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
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
                        contentDescription = "Upload reference image",
                        tint = LufashColors.GlassWhite,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Text(
                    text = when {
                        !isModelConnected && images.isNotEmpty() -> "Connect API to verify multi-image limit"
                        isModelConnected && (maxImages == null || maxImages <= 0) -> "Selected model does not support reference images"
                        canAdd -> "Tap to Upload Reference Image"
                        else -> "Maximum Reference Limit Reached"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LufashColors.InkPrimary,
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (images.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                images.forEach { img ->
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.5.dp, LufashColors.AccentBorderViolet, RoundedCornerShape(14.dp)),
                    ) {
                        LocalUriImage(
                            uriString = img.uriString,
                            contentDescription = img.displayName,
                            modifier = Modifier.fillMaxSize(),
                        )
                        IconButton(
                            onClick = { onRemoveImage(img.id) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .testTag("omni_remove_image_${img.id}"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(LufashColors.InkPrimary.copy(alpha = 0.78f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove image",
                                    tint = LufashColors.GlassWhite,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
