package com.lufash.ai.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lufash.ai.data.VideoModels
import com.lufash.ai.model.PipelineStageId
import com.lufash.ai.ui.theme.LufashColors
import kotlinx.coroutines.delay

@Composable
private fun LiquidOrb(size: Dp, failed: Boolean = false, completed: Boolean = false) {
    val transition = rememberInfiniteTransition(label = "liquid_orb")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orb_angle",
    )

    val sweepColors = when {
        completed -> listOf(LufashColors.StatusSuccess, LufashColors.AccentCyan, LufashColors.AccentBlue, LufashColors.StatusSuccess)
        failed -> listOf(LufashColors.StatusError, LufashColors.AccentPink, LufashColors.FailedOrange, LufashColors.StatusError)
        else -> listOf(LufashColors.AccentBlue, LufashColors.AccentViolet, LufashColors.AccentPink, LufashColors.AccentCyan, LufashColors.AccentBlue)
    }

    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .rotate(if (!completed && !failed) angle else 0f),
        ) {
            drawCircle(
                brush = Brush.sweepGradient(sweepColors),
                style = Stroke(width = if (size > 64.dp) 5.dp.toPx() else 3.5.dp.toPx()),
            )
        }
        Surface(
            modifier = Modifier.size(size * 0.78f),
            shape = CircleShape,
            color = LufashColors.GlassWhite,
            shadowElevation = 4.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                when {
                    completed -> Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = LufashColors.StatusSuccess,
                        modifier = Modifier.size(size * 0.36f),
                    )
                    failed -> Icon(
                        Icons.Filled.Error,
                        contentDescription = null,
                        tint = LufashColors.StatusError,
                        modifier = Modifier.size(size * 0.36f),
                    )
                    else -> CircularProgressIndicator(
                        modifier = Modifier.size(size * 0.34f),
                        color = LufashColors.AccentViolet,
                        strokeWidth = 3.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberElapsedSeconds(startedAtMillis: Long): Long {
    var elapsed by remember(startedAtMillis) {
        mutableLongStateOf(((System.currentTimeMillis() - startedAtMillis) / 1000L).coerceAtLeast(0L))
    }
    LaunchedEffect(startedAtMillis) {
        while (true) {
            elapsed = ((System.currentTimeMillis() - startedAtMillis) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
    }
    return elapsed
}

@Composable
fun LiquidGenerationCard(
    statusLabel: String,
    stage: String,
    jobId: String,
    startedAtMillis: Long,
    connectionWarning: String?,
    onExpand: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val elapsedSec = rememberElapsedSeconds(startedAtMillis)
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        variant = GlassCardVariant.Active,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LiquidOrb(size = 46.dp)
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusBadge(text = stage.ifBlank { "CHECKING DEVICE" }, tone = BadgeTone.Info, showDot = true)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = LufashColors.InkMuted, modifier = Modifier.size(12.dp))
                        Text("${elapsedSec}s", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LufashColors.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Local task: $jobId",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassGradientButton(
                onClick = onExpand,
                variant = GlassButtonVariant.Subtle,
                modifier = Modifier
                    .weight(1f)
                    .testTag("expand_pipeline_button"),
            ) {
                Text("View Stages")
            }
            GlassGradientButton(
                onClick = onCancel,
                variant = GlassButtonVariant.Subtle,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cancel_pipeline_card_button"),
            ) {
                Icon(Icons.Filled.Cancel, contentDescription = null, tint = LufashColors.StatusError, modifier = Modifier.size(16.dp))
                Text("Stop", color = LufashColors.StatusError)
            }
        }
        if (!connectionWarning.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = connectionWarning,
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.StatusWarning,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(LufashColors.StatusWarningBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
fun CinematicVideoLoadingDialog(
    jobId: String,
    stage: String,
    stageId: PipelineStageId,
    statusMessage: String,
    engineName: String,
    startedAtMillis: Long,
    connectionWarning: String?,
    onMinimize: () -> Unit,
    onCancel: () -> Unit,
) {
    val elapsedSec = rememberElapsedSeconds(startedAtMillis)
    val activeIdx = VideoModels.PIPELINE_STAGES.indexOfFirst { it.id == stageId }.coerceAtLeast(0)

    Dialog(
        onDismissRequest = onMinimize,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LufashColors.GlassPearl.copy(alpha = 0.92f))
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 28.dp,
                contentPadding = PaddingValues(22.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LiquidOrb(size = 96.dp)
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusBadge(
                            text = stage.ifBlank { VideoModels.PIPELINE_STAGES[activeIdx].label },
                            tone = BadgeTone.Info,
                            showDot = true,
                        )
                        Text(
                            text = "${elapsedSec}s elapsed",
                            style = MaterialTheme.typography.labelSmall,
                            color = LufashColors.InkMuted,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.titleMedium,
                        color = LufashColors.InkPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$engineName · $jobId",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.InkMuted,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Showing real pipeline stage only — no fabricated percentages.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(LufashColors.GlassCool)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    // Exact 8 Genuine Local Pipeline Stages
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        VideoModels.PIPELINE_STAGES.forEachIndexed { idx, st ->
                            val done = idx < activeIdx
                            val current = idx == activeIdx
                            val bg = when {
                                done -> LufashColors.StatusSuccessBg
                                current -> LufashColors.AccentContainer
                                else -> LufashColors.GlassWhite.copy(alpha = 0.65f)
                            }
                            val border = when {
                                done -> LufashColors.StatusSuccessBorder
                                current -> LufashColors.AccentViolet.copy(alpha = 0.5f)
                                else -> LufashColors.SlateBorder
                            }
                            val fg = when {
                                done -> LufashColors.StatusSuccess
                                current -> LufashColors.AccentViolet
                                else -> LufashColors.InkMuted
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(bg)
                                    .border(1.dp, border, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "${st.order}.",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = fg,
                                )
                                Text(
                                    text = st.label,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (!connectionWarning.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = connectionWarning,
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.StatusWarning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(LufashColors.StatusWarningBg)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassGradientButton(
                            onClick = onMinimize,
                            variant = GlassButtonVariant.Subtle,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("minimize_pipeline_button"),
                        ) {
                            Icon(Icons.Filled.Minimize, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Background", maxLines = 1)
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        GlassGradientButton(
                            onClick = onCancel,
                            variant = GlassButtonVariant.Subtle,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cancel_pipeline_dialog_button"),
                        ) {
                            Icon(Icons.Filled.Cancel, contentDescription = null, tint = LufashColors.StatusError, modifier = Modifier.size(16.dp))
                            Text("Stop & Cancel", color = LufashColors.StatusError, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
