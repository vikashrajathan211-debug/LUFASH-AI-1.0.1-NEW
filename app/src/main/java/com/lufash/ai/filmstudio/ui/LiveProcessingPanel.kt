package com.lufash.ai.filmstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.filmstudio.model.LiveGenerationStage
import com.lufash.ai.filmstudio.model.LiveProcessingJob
import com.lufash.ai.filmstudio.network.RealTimeJobTracker
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors

/**
 * Multi-job real-time processing monitor.
 * - Timers synchronize to ViewModel liveTickMillis (never reset across navigation).
 * - Percentages, ETAs, and GPU/CPU telemetry are rendered ONLY when actually reported by backend.
 * - Instant Cancel button prevents duplicate calls and displays "Cancelled" only after confirmation.
 */
@Composable
fun LiveProcessingPanel(
    jobs: List<LiveProcessingJob>,
    liveTickMillis: Long,
    onCancelJob: (String) -> Unit,
    onResumePolling: (String) -> Unit,
    onOpenCompleted: (String) -> Unit,
    onDismissJob: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (jobs.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Live Generation Monitor",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = LufashColors.InkPrimary,
            )
            val activeCount = jobs.count { it.isActive }
            StatusBadge(
                text = if (activeCount > 0) "$activeCount ACTIVE" else "${jobs.size} RECENT",
                tone = if (activeCount > 0) BadgeTone.Info else BadgeTone.Success,
                showDot = activeCount > 0,
            )
        }

        jobs.forEach { job ->
            LiveJobCard(
                job = job,
                liveTickMillis = liveTickMillis,
                onCancel = { onCancelJob(job.localId) },
                onResume = { onResumePolling(job.localId) },
                onOpenCompleted = { onOpenCompleted(job.localId) },
                onDismiss = { onDismissJob(job.localId) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveJobCard(
    job: LiveProcessingJob,
    liveTickMillis: Long,
    onCancel: () -> Unit,
    onResume: () -> Unit,
    onOpenCompleted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val endClock = job.completedAtMillis ?: liveTickMillis
    val elapsedLabel = RealTimeJobTracker.formatElapsed(job.startedAtMillis, endClock)
    val etaLabel = RealTimeJobTracker.formatRemainingSeconds(job.estimatedRemainingSeconds)
    val queueWaitLabel = job.queueEnteredAtMillis?.let { entered ->
        val queueEnd = job.processingStartedAtMillis ?: endClock
        RealTimeJobTracker.formatElapsed(entered, queueEnd)
    }

    val tone = when (job.stage) {
        LiveGenerationStage.COMPLETED -> BadgeTone.Success
        LiveGenerationStage.FAILED,
        LiveGenerationStage.CANCEL_FAILED -> BadgeTone.Error
        LiveGenerationStage.CANCEL_REQUESTED,
        LiveGenerationStage.CANCEL_UNAVAILABLE -> BadgeTone.Warning
        LiveGenerationStage.CANCELLED -> BadgeTone.Neutral
        else -> BadgeTone.Info
    }

    GlassCard(
        variant = if (job.isActive) GlassCardVariant.Active else GlassCardVariant.Default,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                job.stage == LiveGenerationStage.COMPLETED -> Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "Completed",
                    tint = LufashColors.StatusSuccess,
                    modifier = Modifier.size(20.dp),
                )
                job.stage == LiveGenerationStage.FAILED || job.stage == LiveGenerationStage.CANCEL_FAILED -> Icon(
                    Icons.Filled.Error,
                    contentDescription = "Failed",
                    tint = LufashColors.StatusError,
                    modifier = Modifier.size(20.dp),
                )
                job.stage == LiveGenerationStage.CANCELLED -> Icon(
                    Icons.Filled.Cancel,
                    contentDescription = "Cancelled",
                    tint = LufashColors.InkMuted,
                    modifier = Modifier.size(20.dp),
                )
                else -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = LufashColors.AccentViolet,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = job.modelName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LufashColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = job.providerName,
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            }

            StatusBadge(text = job.stage.label.uppercase(), tone = tone)

            if (job.isTerminal || job.stage == LiveGenerationStage.CANCEL_UNAVAILABLE) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dismiss_job_${job.localId}"),
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Dismiss job card",
                        tint = LufashColors.InkMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Live Elapsed Timer Row
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Filled.Schedule, contentDescription = null, tint = LufashColors.AccentCyan, modifier = Modifier.size(14.dp))
                Text(
                    text = if (job.isActive) "Elapsed: $elapsedLabel" else "Duration: $elapsedLabel",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LufashColors.InkPrimary,
                )
            }
            if (queueWaitLabel != null) {
                Text(
                    text = "Queue wait: $queueWaitLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            }
            if (etaLabel != null) {
                Text(
                    text = etaLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.AccentPinkSoft,
                )
            }
        }

        if (job.remoteJobId.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Job ID: ${job.remoteJobId}",
                style = MaterialTheme.typography.labelSmall,
                color = LufashColors.InkMuted,
            )
        }

        if (job.stageDetail.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = job.stageDetail,
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.InkSecondary,
            )
        }

        // Only show exact progress bar when actually reported by backend; otherwise indeterminate!
        if (job.isActive && !job.networkInterrupted && job.stage != LiveGenerationStage.CANCEL_UNAVAILABLE) {
            Spacer(modifier = Modifier.height(8.dp))
            val pct = job.reportedProgressPercent
            if (pct != null) {
                LinearProgressIndicator(
                    progress = { (pct / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = LufashColors.AccentViolet,
                    trackColor = LufashColors.SlateBorder,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Reported Progress: $pct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.AccentCyan,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = LufashColors.AccentPink,
                    trackColor = LufashColors.SlateBorder,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Live status active (service does not report exact %)",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            }
        }

        // Only show backend-reported resource info
        if (job.resourceInfo.hasAnyInfo) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(LufashColors.GlassCool.copy(alpha = 0.6f))
                    .border(1.dp, LufashColors.SlateBorder, RoundedCornerShape(10.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                job.resourceInfo.queuePosition?.let { pos ->
                    Text("Queue Position: #$pos", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkPrimary)
                }
                if (job.resourceInfo.processingEngine.isNotBlank()) {
                    Text("Engine: ${job.resourceInfo.processingEngine}", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkSecondary)
                }
                if (job.resourceInfo.renderingStatus.isNotBlank()) {
                    Text("Status: ${job.resourceInfo.renderingStatus}", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkSecondary)
                }
            }
        }

        if (job.cancelStatusMessage.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = job.cancelStatusMessage,
                style = MaterialTheme.typography.labelSmall,
                color = when (job.stage) {
                    LiveGenerationStage.CANCELLED -> LufashColors.StatusSuccess
                    LiveGenerationStage.CANCEL_FAILED -> LufashColors.StatusError
                    else -> LufashColors.StatusWarning
                },
            )
        }

        if (job.errorMessage.isNotBlank() && job.stage != LiveGenerationStage.CANCEL_FAILED) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = job.errorMessage,
                style = MaterialTheme.typography.labelSmall,
                color = LufashColors.StatusError,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Real Action Buttons
        if (job.stage == LiveGenerationStage.COMPLETED && job.videoUrl.isNotBlank()) {
            GlassGradientButton(
                onClick = onOpenCompleted,
                fullWidth = true,
                minHeight = 48.dp,
                modifier = Modifier.testTag("open_completed_job_${job.localId}"),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("WATCH COMPLETED VIDEO")
            }
        } else if (job.networkInterrupted && job.remoteJobId.isNotBlank()) {
            GlassGradientButton(
                onClick = onResume,
                variant = GlassButtonVariant.Subtle,
                fullWidth = true,
                minHeight = 48.dp,
                modifier = Modifier.testTag("resume_job_${job.localId}"),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("RETRY STATUS CHECK")
            }
        } else if (job.isActive && job.stage != LiveGenerationStage.CANCEL_UNAVAILABLE) {
            GlassGradientButton(
                onClick = onCancel,
                enabled = !job.cancelRequested,
                variant = GlassButtonVariant.Subtle,
                fullWidth = true,
                minHeight = 48.dp,
                modifier = Modifier.testTag("cancel_job_${job.localId}"),
            ) {
                Icon(Icons.Filled.Cancel, contentDescription = null, tint = LufashColors.StatusError, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (job.cancelRequested) "CANCELLING…" else "CANCEL GENERATION",
                    color = LufashColors.StatusError,
                )
            }
        }
    }
}
