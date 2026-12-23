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
    val etaDisplay = when {
        job.isTerminal -> null
        job.estimatedRemainingSeconds != null && job.providerEtaSource == "provider" ->
            "Est. Remaining: ${RealTimeJobTracker.formatRemainingSeconds(job.estimatedRemainingSeconds) ?: "${job.estimatedRemainingSeconds}s"}"
        job.estimatedRemainingSeconds != null && job.providerEtaSource == "historical_estimate" ->
            "Approx. Estimate: ${RealTimeJobTracker.formatRemainingSeconds(job.estimatedRemainingSeconds) ?: "${job.estimatedRemainingSeconds}s"}"
        else -> "Processing — estimated time unavailable"
    }
    val queueWaitLabel = job.queueEnteredAtMillis?.let { entered ->
        val queueEnd = job.processingStartedAtMillis ?: endClock
        RealTimeJobTracker.formatElapsed(entered, queueEnd)
    }
    val lastSyncLabel = if (job.lastSyncedAtMillis > 0L) {
        val agoSec = ((liveTickMillis - job.lastSyncedAtMillis).coerceAtLeast(0L) / 1000L)
        if (agoSec < 5L) "Synced just now" else "Last sync: ${agoSec}s ago"
    } else {
        null
    }

    val tone = when (job.stage) {
        LiveGenerationStage.VIDEO_READY,
        LiveGenerationStage.COMPLETED -> BadgeTone.Success
        LiveGenerationStage.FAILED,
        LiveGenerationStage.TIMEOUT,
        LiveGenerationStage.CANCEL_FAILED -> BadgeTone.Error
        LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO,
        LiveGenerationStage.CANCEL_REQUESTED,
        LiveGenerationStage.CANCEL_UNAVAILABLE -> BadgeTone.Warning
        LiveGenerationStage.CANCELLED -> BadgeTone.Neutral
        else -> if (job.networkInterrupted) BadgeTone.Warning else BadgeTone.Info
    }

    GlassCard(
        variant = when {
            job.stage == LiveGenerationStage.FAILED || job.stage == LiveGenerationStage.TIMEOUT -> GlassCardVariant.Error
            job.networkInterrupted -> GlassCardVariant.Warning
            job.isActive -> GlassCardVariant.Active
            else -> GlassCardVariant.Default
        },
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                job.stage == LiveGenerationStage.VIDEO_READY || job.stage == LiveGenerationStage.COMPLETED -> Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "Video ready",
                    tint = LufashColors.StatusSuccess,
                    modifier = Modifier.size(20.dp),
                )
                job.stage == LiveGenerationStage.FAILED || job.stage == LiveGenerationStage.TIMEOUT || job.stage == LiveGenerationStage.CANCEL_FAILED -> Icon(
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
                    color = if (job.networkInterrupted) LufashColors.StatusWarning else LufashColors.AccentViolet,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (job.modelVersion.isNotBlank() && !job.modelName.contains(job.modelVersion, ignoreCase = true)) {
                        "${job.modelName} (${job.modelVersion})"
                    } else {
                        job.modelName
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LufashColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val connText = if (job.networkInterrupted) "CONNECTION INTERRUPTED" else job.connectionStatus.ifBlank { "Authorized" }
                Text(
                    text = "${job.providerName} · $connText",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (job.networkInterrupted) LufashColors.StatusWarning else LufashColors.InkMuted,
                )
            }

            StatusBadge(
                text = if (job.networkInterrupted && job.isActive) "INTERRUPTED" else job.stage.label.uppercase(),
                tone = tone,
            )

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

        // Live Elapsed Timer & Honest ETA Row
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
            if (etaDisplay != null) {
                Text(
                    text = etaDisplay,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (job.providerEtaSource == "provider") LufashColors.AccentCyan else LufashColors.InkMuted,
                )
            }
        }

        // Metadata Row: Job ID, Provider Raw Status, Last Sync
        val metaParts = buildList {
            if (job.remoteJobId.isNotBlank()) add("Job ID: ${job.remoteJobId}")
            if (job.providerStatusRaw.isNotBlank()) add("Provider: ${job.providerStatusRaw}")
            if (lastSyncLabel != null) add(lastSyncLabel)
        }
        if (metaParts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = metaParts.joinToString(" · "),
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

        // Exact mirrored progress bar ONLY when provider actually reports a percentage; otherwise indeterminate!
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
                    text = "Verified Provider Progress: $pct%",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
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
                    text = "Live status active (provider does not report exact %)",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            }
        }

        // Video retrieval verification status
        if (job.stage == LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Retrieval Status: Verifying video accessibility before enabling Download…",
                style = MaterialTheme.typography.labelSmall,
                color = LufashColors.StatusWarning,
            )
        } else if (job.isVideoReadyForDownload) {
            val sizeKb = job.videoContentLengthBytes?.let { bytes ->
                if (bytes >= 1_048_576L) String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)
                else "${bytes / 1024L} KB"
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (sizeKb != null) "Video Retrieval: Verified ($sizeKb)" else "Video Retrieval: Verified & Ready",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = LufashColors.StatusSuccess,
            )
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
            val codePrefix = if (job.errorCode.isNotBlank()) "[${job.errorCode}] " else ""
            Text(
                text = "Error: $codePrefix${job.errorMessage}",
                style = MaterialTheme.typography.labelSmall,
                color = LufashColors.StatusError,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Real Action Buttons (Watch/Download active ONLY when video is verified accessible!)
        when {
            job.isVideoReadyForDownload -> {
                GlassGradientButton(
                    onClick = onOpenCompleted,
                    fullWidth = true,
                    minHeight = 48.dp,
                    modifier = Modifier.testTag("open_completed_job_${job.localId}"),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("PREVIEW & DOWNLOAD VIDEO")
                }
            }
            (job.networkInterrupted && job.remoteJobId.isNotBlank()) ||
                (job.retryable && (job.stage == LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO || job.stage == LiveGenerationStage.TIMEOUT)) -> {
                GlassGradientButton(
                    onClick = onResume,
                    variant = GlassButtonVariant.Subtle,
                    fullWidth = true,
                    minHeight = 48.dp,
                    modifier = Modifier.testTag("resume_job_${job.localId}"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (job.stage == LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO) "RETRY VIDEO RETRIEVAL"
                        else "RETRY STATUS CHECK"
                    )
                }
            }
            job.isActive && job.stage != LiveGenerationStage.CANCEL_UNAVAILABLE && job.stage != LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO -> {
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
}
