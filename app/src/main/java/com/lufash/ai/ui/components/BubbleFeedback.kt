package com.lufash.ai.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lufash.ai.data.LocalStudioStore
import com.lufash.ai.ui.theme.LufashColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

enum class BubbleSoundKind { TAP, SELECT, PRIMARY, TOGGLE }

internal data class SatelliteSpec(
    val angleRad: Float,
    val distanceDp: Float,
    val radiusDp: Float,
    val color: Color,
)

internal data class BubbleRipple(
    val id: Long,
    val origin: Offset,
    val startedAtMs: Long,
    val satellites: List<SatelliteSpec>,
)

/**
 * Lightweight PCM synthesizer producing a soft, glassy liquid bubble plop/pop
 * with zero external audio assets and lazy initialization after first user interaction.
 */
internal class BubbleSoundPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sampleRate = 22_050
    private var lastPlayedMs = 0L
    @Volatile private var released = false

    private val cachedBuffers = mutableMapOf<BubbleSoundKind, ShortArray>()

    private fun getOrBuildBuffer(kind: BubbleSoundKind): ShortArray {
        cachedBuffers[kind]?.let { return it }
        val durationMs = when (kind) {
            BubbleSoundKind.PRIMARY -> 92
            BubbleSoundKind.SELECT -> 72
            BubbleSoundKind.TOGGLE -> 64
            BubbleSoundKind.TAP -> 58
        }
        val startHz = when (kind) {
            BubbleSoundKind.PRIMARY -> 290.0
            BubbleSoundKind.SELECT -> 340.0
            BubbleSoundKind.TOGGLE -> 390.0
            BubbleSoundKind.TAP -> 310.0
        }
        val endHz = when (kind) {
            BubbleSoundKind.PRIMARY -> 760.0
            BubbleSoundKind.SELECT -> 840.0
            BubbleSoundKind.TOGGLE -> 720.0
            BubbleSoundKind.TAP -> 680.0
        }
        val volume = when (kind) {
            BubbleSoundKind.PRIMARY -> 0.24
            BubbleSoundKind.SELECT -> 0.19
            BubbleSoundKind.TOGGLE -> 0.17
            BubbleSoundKind.TAP -> 0.14
        }

        val count = (sampleRate * durationMs) / 1000
        val pcm = ShortArray(count)
        var phase = 0.0
        var overtonePhase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            // Smooth upward pitch curve characteristic of a tiny rising liquid bubble pop
            val curve = t * t * (3.0 - 2.0 * t)
            val freq = startHz + (endHz - startHz) * curve
            phase += 2.0 * PI * freq / sampleRate
            overtonePhase += 2.0 * PI * (freq * 2.02) / sampleRate

            // Soft attack + silky exponential decay envelope (zero harsh clicks)
            val attack = (t / 0.12).coerceAtMost(1.0)
            val decay = exp(-4.8 * (t - 0.12).coerceAtLeast(0.0))
            val env = attack * decay

            val sample = (sin(phase) * 0.84 + sin(overtonePhase) * 0.16) * env * volume
            pcm[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        cachedBuffers[kind] = pcm
        return pcm
    }

    fun play(kind: BubbleSoundKind) {
        if (released) return
        val now = SystemClock.uptimeMillis()
        if (now - lastPlayedMs < 85L) return
        lastPlayedMs = now

        scope.launch {
            if (released) return@launch
            runCatching {
                val pcm = getOrBuildBuffer(kind)
                val minBytes = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(pcm.size * 2)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(minBytes)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()
                // Release once playback completes so we never leak audio tracks
                Thread.sleep(160L)
                runCatching {
                    track.stop()
                    track.release()
                }
            }
        }
    }

    fun release() {
        released = true
        scope.cancel()
    }
}

@Stable
class BubbleFeedbackController internal constructor(
    private val store: LocalStudioStore,
    private val reducedMotion: Boolean,
    private val player: BubbleSoundPlayer,
) {
    var soundEnabled by mutableStateOf(store.isSoundEnabled())
        private set

    internal val activeRipples = mutableStateListOf<BubbleRipple>()
    private var lastTouchMs = 0L
    private var lastRippleId = 0L

    fun toggleSound() {
        val next = !soundEnabled
        soundEnabled = next
        store.setSoundEnabled(next)
        if (next) {
            player.play(BubbleSoundKind.TOGGLE)
        }
    }

    fun playSound(kind: BubbleSoundKind = BubbleSoundKind.TAP) {
        if (!soundEnabled) return
        player.play(kind)
    }

    internal fun spawnBubble(origin: Offset, playTapSound: Boolean = true) {
        val now = SystemClock.uptimeMillis()
        // Debounce accidental double pointer events from a single tap
        if (now - lastTouchMs < 105L) return
        lastTouchMs = now

        if (playTapSound && soundEnabled) {
            player.play(BubbleSoundKind.TAP)
        }
        if (reducedMotion) return

        val baseAngle = (lastRippleId * 1.17f) % (2f * PI.toFloat())
        val colors = listOf(
            LufashColors.AccentPinkSoft,
            LufashColors.AccentLavender,
            LufashColors.AccentBlueSoft,
        )
        val satellites = List(3) { idx ->
            SatelliteSpec(
                angleRad = baseAngle + idx * 2.1f + 0.35f,
                distanceDp = 28f + idx * 11f,
                radiusDp = 6f + (idx % 2) * 3.5f,
                color = colors[idx % colors.size],
            )
        }

        if (activeRipples.size >= 6) {
            activeRipples.removeAt(0)
        }
        activeRipples.add(
            BubbleRipple(
                id = ++lastRippleId,
                origin = origin,
                startedAtMs = now,
                satellites = satellites,
            )
        )
    }
}

val LocalBubbleFeedback = compositionLocalOf<BubbleFeedbackController?> { null }

/**
 * Root overlay capturing touch coordinates passively (never intercepts clicks/scrolls)
 * and drawing smooth, glowing pink-purple liquid bubble ripples + tiny floating droplets.
 */
@Composable
fun BubbleTouchOverlay(
    store: LocalStudioStore,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val context: Context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    val player = remember { BubbleSoundPlayer() }
    val controller = remember(store, reducedMotion) {
        BubbleFeedbackController(store, reducedMotion, player)
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    var frameClockMs by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    val hasRipples = controller.activeRipples.isNotEmpty()

    LaunchedEffect(hasRipples) {
        val durationMs = 680L
        while (controller.activeRipples.isNotEmpty()) {
            withFrameNanos {
                val now = SystemClock.uptimeMillis()
                frameClockMs = now
                controller.activeRipples.removeAll { now - it.startedAtMs >= durationMs }
            }
        }
    }

    CompositionLocalProvider(LocalBubbleFeedback provides controller) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .pointerInput(controller) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val downChange = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (downChange != null) {
                                controller.spawnBubble(downChange.position, playTapSound = false)
                            }
                        }
                    }
                },
        ) {
            content()

            if (hasRipples && !reducedMotion) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val now = frameClockMs
                    val durationMs = 680f
                    for (ripple in controller.activeRipples) {
                        val rawT = ((now - ripple.startedAtMs).toFloat() / durationMs).coerceIn(0f, 1f)
                        val ease = 1f - (1f - rawT) * (1f - rawT) * (1f - rawT)
                        val alpha = (1f - rawT).coerceIn(0f, 1f)

                        // Soft circular liquid ripple ring
                        val ringRadius = (10f + ease * 48f) * density
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    LufashColors.AccentPinkSoft.copy(alpha = 0.22f * alpha),
                                    LufashColors.AccentViolet.copy(alpha = 0.14f * alpha),
                                    Color.Transparent,
                                ),
                                center = ripple.origin,
                                radius = ringRadius,
                            ),
                            radius = ringRadius,
                            center = ripple.origin,
                        )
                        drawCircle(
                            color = LufashColors.GlassWhite.copy(alpha = 0.45f * alpha),
                            radius = ringRadius,
                            center = ripple.origin,
                            style = Stroke(width = (1.6f * (1f - rawT * 0.6f)).dp.toPx()),
                        )

                        // Main expanding translucent liquid bubble with pearl specular dot
                        val bubbleRadius = (6f + ease * 20f) * density
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    LufashColors.GlassWhite.copy(alpha = 0.55f * alpha),
                                    LufashColors.AccentPinkSoft.copy(alpha = 0.34f * alpha),
                                    LufashColors.AccentBlueSoft.copy(alpha = 0.24f * alpha),
                                    Color.Transparent,
                                ),
                                center = Offset(
                                    ripple.origin.x - bubbleRadius * 0.28f,
                                    ripple.origin.y - bubbleRadius * 0.28f,
                                ),
                                radius = bubbleRadius,
                            ),
                            radius = bubbleRadius,
                            center = ripple.origin,
                        )
                        drawCircle(
                            color = LufashColors.AccentPinkSoft.copy(alpha = 0.62f * alpha),
                            radius = bubbleRadius,
                            center = ripple.origin,
                            style = Stroke(width = 1.2.dp.toPx()),
                        )

                        // Tiny satellite transparent bubbles floating gently outward & upward
                        for (sat in ripple.satellites) {
                            val dist = sat.distanceDp * ease * density
                            val floatUp = 16f * ease * density
                            val sc = Offset(
                                x = ripple.origin.x + cos(sat.angleRad) * dist,
                                y = ripple.origin.y + sin(sat.angleRad) * dist - floatUp,
                            )
                            val sr = sat.radiusDp * (0.65f + ease * 0.5f) * density
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        LufashColors.GlassWhite.copy(alpha = 0.65f * alpha),
                                        sat.color.copy(alpha = 0.38f * alpha),
                                        Color.Transparent,
                                    ),
                                    center = Offset(sc.x - sr * 0.3f, sc.y - sr * 0.3f),
                                    radius = sr,
                                ),
                                radius = sr,
                                center = sc,
                            )
                            drawCircle(
                                color = sat.color.copy(alpha = 0.55f * alpha),
                                radius = sr,
                                center = sc,
                                style = Stroke(width = 0.9.dp.toPx()),
                            )
                        }
                    }
                }
            }
        }
    }
}
