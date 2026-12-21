package com.lufash.ai.ui.components

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lufash.ai.ui.theme.LufashColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private data class OrbSpec(
    val baseX: Float,
    val baseY: Float,
    val ampX: Float,
    val ampY: Float,
    val speedX: Float,
    val speedY: Float,
    val radiusRatio: Float,
    val color: Color,
    val phase: Float,
)

private data class DropletSpec(
    val x: Float,
    val y: Float,
    val radius: Float,
    val speed: Float,
    val alpha: Float,
    val driftPhase: Float,
    val rimColor: Color,
)

/**
 * Deep royal purple-to-pink liquid glass atmosphere with glowing ambient orbs,
 * translucent floating glass bubbles, icy blue reflections, and flowing ribbons.
 * Respects system reduced-motion settings automatically.
 */
@Composable
fun CinematicStudioBackground(modifier: Modifier = Modifier) {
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

    val orbs = remember {
        listOf(
            OrbSpec(0.14f, 0.12f, 0.08f, 0.06f, 0.16f, 0.12f, 0.62f, LufashColors.OrbVioletPool, 0.4f),
            OrbSpec(0.88f, 0.18f, 0.07f, 0.08f, 0.13f, 0.15f, 0.56f, LufashColors.OrbPinkPool, 2.1f),
            OrbSpec(0.76f, 0.84f, 0.09f, 0.05f, 0.11f, 0.14f, 0.60f, LufashColors.OrbPinkPool, 4.0f),
            OrbSpec(0.20f, 0.72f, 0.06f, 0.07f, 0.14f, 0.10f, 0.48f, LufashColors.OrbBluePool, 5.2f),
            OrbSpec(0.52f, 0.45f, 0.05f, 0.05f, 0.10f, 0.12f, 0.42f, LufashColors.OrbCyanPool, 1.3f),
        )
    }

    val droplets = remember {
        val rims = listOf(
            LufashColors.AccentPinkSoft,
            LufashColors.AccentLavender,
            LufashColors.AccentBlueSoft,
        )
        List(16) { idx ->
            DropletSpec(
                x = ((idx * 0.173f) % 1f + 0.04f) % 1f,
                y = (idx * 0.271f) % 1f,
                radius = (11 + (idx % 5) * 10).toFloat(),
                speed = 0.006f + (idx % 4) * 0.003f,
                alpha = 0.16f + (idx % 3) * 0.08f,
                driftPhase = idx * 1.13f,
                rimColor = rims[idx % rims.size],
            )
        }
    }

    val timeSec = if (reducedMotion) {
        1.2f
    } else {
        val transition = rememberInfiniteTransition(label = "studio_bg")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI * 10).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 60_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "bg_time",
        )
        animated
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val maxDim = max(w, h)

        // Deep royal purple -> plum -> velvet magenta -> soft rose base gradient
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    LufashColors.AccentRoyalDeep,
                    Color(0xFF280A4B),
                    Color(0xFF421268),
                    Color(0xFF5D155F),
                    Color(0xFF2B0B46),
                ),
                start = Offset.Zero,
                end = Offset(w, h),
            )
        )

        // Soft glowing ambient light sources
        for (orb in orbs) {
            val cx = (orb.baseX + sin(timeSec * orb.speedX + orb.phase) * orb.ampX) * w
            val cy = (orb.baseY + cos(timeSec * orb.speedY + orb.phase) * orb.ampY) * h
            val r = maxDim * orb.radiusRatio
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        orb.color,
                        orb.color.copy(alpha = 0.12f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = r,
                ),
                radius = r,
                center = Offset(cx, cy),
            )
        }

        // Three flowing iridescent refraction ribbons
        val ribbons = listOf(
            Triple(0.24f, 36f, Pair(1.4f, 0.0f)) to Pair(LufashColors.RibbonPink, 2.4f),
            Triple(0.54f, 44f, Pair(1.2f, 2.1f)) to Pair(LufashColors.RibbonLavender, 2.1f),
            Triple(0.80f, 30f, Pair(1.7f, 4.0f)) to Pair(LufashColors.RibbonBlue, 1.8f),
        )
        for ((geom, style) in ribbons) {
            val (yFrac, amp, freqPhase) = geom
            val (freq, phase) = freqPhase
            val (color, strokeW) = style
            val path = Path()
            val baseY = h * yFrac
            val steps = 26
            for (i in 0..steps) {
                val nx = i.toFloat() / steps
                val x = nx * w
                val y = baseY +
                    sin((nx * PI * 2 * freq + timeSec * 0.32f + phase).toDouble()).toFloat() * amp +
                    cos((nx * PI * 1.4 - timeSec * 0.20f + phase).toDouble()).toFloat() * (amp * 0.42f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path = path, color = color, style = Stroke(width = strokeW))
        }

        // Slowly floating translucent liquid glass bubbles with pearl specular highlight
        for (d in droplets) {
            val rawY = (d.y - timeSec * d.speed) % 1f
            val yNorm = if (rawY < 0f) rawY + 1f else rawY
            val xNorm = d.x + sin((timeSec * 0.35f + d.driftPhase).toDouble()).toFloat() * 0.016f
            val center = Offset(xNorm * w, yNorm * h)
            val rPx = d.radius * density

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        LufashColors.GlassWhite.copy(alpha = (d.alpha * 1.15f).coerceAtMost(0.6f)),
                        d.rimColor.copy(alpha = (d.alpha * 0.72f).coerceAtMost(0.45f)),
                        LufashColors.AccentViolet.copy(alpha = d.alpha * 0.22f),
                        Color.Transparent,
                    ),
                    center = Offset(center.x - rPx * 0.30f, center.y - rPx * 0.30f),
                    radius = rPx,
                ),
                radius = rPx,
                center = center,
            )
            drawCircle(
                color = d.rimColor.copy(alpha = (d.alpha * 1.1f).coerceAtMost(0.55f)),
                radius = rPx,
                center = center,
                style = Stroke(width = 1.2.dp.toPx()),
            )
            // Specular highlight dot
            drawCircle(
                color = LufashColors.GlassWhite.copy(alpha = (d.alpha * 1.6f).coerceAtMost(0.75f)),
                radius = rPx * 0.14f,
                center = Offset(center.x - rPx * 0.33f, center.y - rPx * 0.33f),
            )
        }
    }
}
