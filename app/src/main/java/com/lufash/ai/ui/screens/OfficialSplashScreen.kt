package com.lufash.ai.ui.screens

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lufash.ai.R
import com.lufash.ai.ui.theme.LufashColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Official cold-launch splash & loading screen for Lufash AI.
 * Displays the exact untouched logo asset (`R.drawable.lufash_official_logo`) centered
 * on its matching deep obsidian backdrop (#010105) with subtle luminous blue-violet-pink
 * ambient glows and a smooth loading indicator while the app initializes.
 */
@Composable
fun OfficialSplashScreen(
    statusText: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }

    val transition = rememberInfiniteTransition(label = "official_splash_anim")

    val orbitalAngle by if (reduceMotion) {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbital_ring",
        )
    }

    val glowPulse by if (reduceMotion) {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.85f) }
    } else {
        transition.animateFloat(
            initialValue = 0.72f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "ambient_glow_pulse",
        )
    }

    val logoScale by if (reduceMotion) {
        remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    } else {
        transition.animateFloat(
            initialValue = 0.985f,
            targetValue = 1.015f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "logo_breath",
        )
    }

    val shimmerProgress by if (reduceMotion) {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    } else {
        transition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1550, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "bar_shimmer",
        )
    }

    val driftPhase by if (reduceMotion) {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orb_drift",
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LufashColors.SplashObsidian)
            .testTag("official_splash_screen"),
    ) {
        // Subtle ambient luminous glow matching the logo's cyan-blue / violet / hot-pink ribbons
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.46f
            val minDim = size.minDimension

            val dx = sin(driftPhase.toDouble()).toFloat() * (w * 0.04f)
            val dy = cos(driftPhase.toDouble()).toFloat() * (h * 0.025f)

            // Soft electric blue aura top-left of logo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        LufashColors.AccentBlue.copy(alpha = 0.22f * glowPulse),
                        Color.Transparent,
                    ),
                    center = Offset(cx - minDim * 0.22f + dx, cy - minDim * 0.16f + dy),
                    radius = minDim * 0.62f,
                ),
                center = Offset(cx - minDim * 0.22f + dx, cy - minDim * 0.16f + dy),
                radius = minDim * 0.62f,
            )

            // Soft violet-magenta aura bottom-right of logo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        LufashColors.AccentViolet.copy(alpha = 0.24f * glowPulse),
                        LufashColors.AccentPink.copy(alpha = 0.14f * glowPulse),
                        Color.Transparent,
                    ),
                    center = Offset(cx + minDim * 0.20f - dx, cy + minDim * 0.18f - dy),
                    radius = minDim * 0.68f,
                ),
                center = Offset(cx + minDim * 0.20f - dx, cy + minDim * 0.18f - dy),
                radius = minDim * 0.68f,
            )

            // Delicate floating translucent glass bubbles in deep background
            val bubbles = listOf(
                Triple(0.18f, 0.22f, 0.026f),
                Triple(0.84f, 0.18f, 0.018f),
                Triple(0.14f, 0.72f, 0.020f),
                Triple(0.86f, 0.68f, 0.030f),
                Triple(0.50f, 0.13f, 0.013f),
                Triple(0.32f, 0.84f, 0.015f),
            )
            bubbles.forEachIndexed { idx, (bx, by, br) ->
                val offset = sin(driftPhase.toDouble() + idx * 1.15).toFloat() * (h * 0.014f)
                val center = Offset(w * bx, h * by + offset)
                val radius = minDim * br
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.10f),
                            LufashColors.AccentLavender.copy(alpha = 0.04f),
                            Color.Transparent,
                        ),
                        center = Offset(center.x - radius * 0.3f, center.y - radius * 0.3f),
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }

        // Centered logo showcase & bottom loading indicator
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 28.dp, vertical = 32.dp),
        ) {
            val logoTargetSize = minOf(maxWidth * 0.62f, maxHeight * 0.36f, 240.dp).coerceAtLeast(156.dp)

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Spacer(modifier = Modifier.weight(1f))

                // Orbital luminous halo + exact untouched official logo
                Box(
                    modifier = Modifier.size(logoTargetSize + 44.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // Subtle spinning neon gradient orbital ring around the logo
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ringInset = 6.dp.toPx()
                        val ringSize = size.minDimension - ringInset * 2
                        val topLeft = Offset((size.width - ringSize) / 2f, (size.height - ringSize) / 2f)
                        val corner = ringSize * 0.28f

                        // Faint static inner glass rim
                        drawRoundRect(
                            color = LufashColors.GlassRimHighlight.copy(alpha = 0.10f),
                            topLeft = topLeft,
                            size = Size(ringSize, ringSize),
                            cornerRadius = CornerRadius(corner, corner),
                            style = Stroke(width = 1.dp.toPx()),
                        )

                        // Sweeping gradient halo behind logo
                        rotate(degrees = orbitalAngle) {
                            drawCircle(
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        LufashColors.AccentCyan.copy(alpha = 0.55f * glowPulse),
                                        LufashColors.AccentBlue.copy(alpha = 0.45f * glowPulse),
                                        LufashColors.AccentViolet.copy(alpha = 0.55f * glowPulse),
                                        LufashColors.AccentPink.copy(alpha = 0.60f * glowPulse),
                                        Color.Transparent,
                                    ),
                                ),
                                radius = (size.minDimension / 2f) - 2.dp.toPx(),
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }
                    }

                    // Exact untouched official Lufash AI logo (proportions, colors & typography preserved)
                    Image(
                        painter = painterResource(id = R.drawable.lufash_official_logo),
                        contentDescription = stringResource(R.string.official_logo_content_description),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(logoTargetSize)
                            .aspectRatio(1f)
                            .scale(logoScale)
                            .testTag("official_splash_logo"),
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.splash_tagline),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = LufashColors.InkSecondary.copy(alpha = 0.78f),
                        letterSpacing = 0.25.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 290.dp),
                )

                Spacer(modifier = Modifier.weight(1f))

                // Sleek glossy loading indicator & status label
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 240.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Track
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(
                                width = 0.5.dp,
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp),
                            ),
                    ) {
                        Canvas(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                            val barWidth = size.width * 0.42f
                            val startX = (size.width * shimmerProgress) - (barWidth / 2f)
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        LufashColors.AccentCyan,
                                        LufashColors.AccentBlue,
                                        LufashColors.AccentViolet,
                                        LufashColors.AccentPink,
                                        Color.Transparent,
                                    ),
                                    startX = startX,
                                    endX = startX + barWidth,
                                ),
                                topLeft = Offset(startX.coerceIn(-barWidth, size.width), 0f),
                                size = Size(barWidth, size.height),
                                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SplashPulseDots(
                            phase = driftPhase,
                            reduceMotion = reduceMotion,
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = LufashColors.InkMuted.copy(alpha = 0.9f),
                                letterSpacing = 0.4.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplashPulseDots(
    phase: Float,
    reduceMotion: Boolean,
) {
    val dotColors = listOf(
        LufashColors.AccentCyan,
        LufashColors.AccentViolet,
        LufashColors.AccentPink,
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dotColors.forEachIndexed { index, color ->
            val pulse = if (reduceMotion) {
                0.85f
            } else {
                val wave = sin((phase * 2.5f - index * 0.9f).toDouble()).toFloat()
                0.35f + ((wave + 1f) * 0.5f) * 0.65f
            }
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .alpha(pulse)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}
