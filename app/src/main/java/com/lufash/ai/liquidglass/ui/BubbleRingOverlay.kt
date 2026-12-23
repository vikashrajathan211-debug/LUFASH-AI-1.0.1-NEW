package com.lufash.ai.liquidglass.ui

import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lufash.ai.liquidglass.model.LiquidGlassTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class AmbientRingBubble(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val speed: Float,
    val phase: Float,
    val hasRotatingArc: Boolean,
    val arcSpeed: Float,
)

private data class InteractiveTouchRipple(
    val id: Long,
    val origin: Offset,
    val startedAtMs: Long,
)

/**
 * Non-blocking Liquid Glass Bubble Ring Engine rendered around the viewport edges.
 * Uses `PointerEventPass.Initial` to observe taps for subtle expanding bubble rings
 * without ever consuming or blocking touches destined for the underlying website.
 */
@Composable
fun BubbleRingOverlay(
    theme: LiquidGlassTheme,
    enabled: Boolean,
    lowPower: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    val ripples = remember { mutableStateListOf<InteractiveTouchRipple>() }
    var nextId by remember { mutableLongStateOf(0L) }
    var frameNowMs by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }

    val activeAnimation = enabled && !reducedMotion && !lowPower
    val bubbles = remember(lowPower) {
        val all = listOf(
            // Kept near perimeter so center content & controls stay unobstructed
            AmbientRingBubble(0.06f, 0.22f, 22f, 0.012f, 0.2f, true, 18f),
            AmbientRingBubble(0.94f, 0.28f, 18f, 0.010f, 1.4f, true, -24f),
            AmbientRingBubble(0.05f, 0.62f, 15f, 0.014f, 2.7f, false, 0f),
            AmbientRingBubble(0.95f, 0.72f, 24f, 0.009f, 3.9f, true, 14f),
            AmbientRingBubble(0.11f, 0.88f, 13f, 0.011f, 5.1f, false, 0f),
            AmbientRingBubble(0.89f, 0.14f, 14f, 0.013f, 0.8f, false, 0f),
            AmbientRingBubble(0.04f, 0.44f, 10f, 0.016f, 4.3f, false, 0f),
            AmbientRingBubble(0.96f, 0.52f, 11f, 0.015f, 2.0f, false, 0f),
        )
        if (lowPower) all.take(4) else all
    }

    // Drive subtle ripple fade-out only while ripples exist (zero idle CPU drain)
    LaunchedEffect(ripples.size, enabled) {
        if (!enabled || ripples.isEmpty()) return@LaunchedEffect
        while (ripples.isNotEmpty()) {
            withFrameNanos {
                val now = SystemClock.uptimeMillis()
                frameNowMs = now
                ripples.removeAll { now - it.startedAtMs > 620L }
            }
        }
    }

    val phaseTime = if (activeAnimation) {
        val transition = rememberInfiniteTransition(label = "liquid_bubble_rings")
        val t by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI * 6).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 42_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "bubble_ring_phase",
        )
        t
    } else {
        0.9f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                        if (down != null) {
                            val now = SystemClock.uptimeMillis()
                            if (ripples.size >= 5) ripples.removeAt(0)
                            ripples.add(
                                InteractiveTouchRipple(
                                    id = ++nextId,
                                    origin = down.position,
                                    startedAtMs = now,
                                )
                            )
                            frameNowMs = now
                        }
                    }
                }
            },
    ) {
        content()

        if (enabled) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val rim = theme.bubbleRimColor
                val primary = theme.primaryColor
                val secondary = theme.secondaryColor

                // Soft perimeter ambient glow vignette
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            primary.copy(alpha = 0.04f),
                            secondary.copy(alpha = 0.08f),
                        ),
                        center = Offset(w * 0.5f, h * 0.5f),
                        radius = maxOf(w, h) * 0.72f,
                    ),
                )

                // Floating glass bubbles with rotating translucent rings
                for (b in bubbles) {
                    val driftX = sin((phaseTime * 0.35f + b.phase).toDouble()).toFloat() * 10.dp.toPx()
                    val driftY = cos((phaseTime * 0.28f + b.phase).toDouble()).toFloat() * 14.dp.toPx()
                    val cx = (b.xFrac * w + driftX).coerceIn(8f, w - 8f)
                    val cy = (b.yFrac * h + driftY).coerceIn(8f, h - 8f)
                    val r = b.radiusDp.dp.toPx()
                    val center = Offset(cx, cy)

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.24f),
                                rim.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                            center = Offset(cx - r * 0.32f, cy - r * 0.32f),
                            radius = r,
                        ),
                        radius = r,
                        center = center,
                    )
                    drawCircle(
                        color = rim.copy(alpha = 0.42f),
                        radius = r,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    // Specular dot
                    drawCircle(
                        color = Color.White.copy(alpha = 0.58f),
                        radius = r * 0.14f,
                        center = Offset(cx - r * 0.34f, cy - r * 0.34f),
                    )
                    if (b.hasRotatingArc && !lowPower) {
                        val arcR = r * 1.32f
                        val startAngle = ((phaseTime * b.arcSpeed) % 360f)
                        drawArc(
                            color = primary.copy(alpha = 0.46f),
                            startAngle = startAngle,
                            sweepAngle = 72f,
                            useCenter = false,
                            topLeft = Offset(cx - arcR, cy - arcR),
                            size = Size(arcR * 2f, arcR * 2f),
                            style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = secondary.copy(alpha = 0.34f),
                            startAngle = startAngle + 180f,
                            sweepAngle = 48f,
                            useCenter = false,
                            topLeft = Offset(cx - arcR, cy - arcR),
                            size = Size(arcR * 2f, arcR * 2f),
                            style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }

                // Touch-responsive expanding glass ring ripples
                for (ripple in ripples) {
                    val age = (frameNowMs - ripple.startedAtMs).coerceIn(0L, 620L)
                    val progress = age / 620f
                    val ease = 1f - (1f - progress) * (1f - progress)
                    val radius = (10f + ease * 42f).dp.toPx()
                    val alpha = (1f - progress) * 0.55f
                    drawCircle(
                        color = rim.copy(alpha = alpha),
                        radius = radius,
                        center = ripple.origin,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    drawCircle(
                        color = secondary.copy(alpha = alpha * 0.55f),
                        radius = radius * 0.62f,
                        center = ripple.origin,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            }
        }
    }
}
