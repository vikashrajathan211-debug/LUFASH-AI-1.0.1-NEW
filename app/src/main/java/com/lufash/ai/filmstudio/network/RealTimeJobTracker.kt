package com.lufash.ai.filmstudio.network

import com.lufash.ai.filmstudio.model.LiveGenerationStage
import com.lufash.ai.filmstudio.model.LiveProcessingJob
import java.util.Locale

/**
 * Real-time job timing & honest cancellation transition helper.
 * Never invents fake progress percentages, fake ETAs, or premature "Cancelled" states.
 */
object RealTimeJobTracker {

    fun formatElapsed(startedAtMillis: Long, endAtMillis: Long = System.currentTimeMillis()): String {
        if (startedAtMillis <= 0L) return "00:00"
        val totalSeconds = ((endAtMillis - startedAtMillis).coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatRemainingSeconds(seconds: Int?): String? {
        if (seconds == null || seconds < 0) return null
        val m = seconds / 60
        val s = seconds % 60
        return if (m > 0) "${m}m ${s}s remaining" else "${s}s remaining"
    }

    fun beginCancelRequest(job: LiveProcessingJob): LiveProcessingJob {
        // Prevent duplicate cancel requests and never mark CANCELLED before backend confirmation.
        if (job.isTerminal || job.cancelRequested) return job
        return job.copy(
            cancelRequested = true,
            stage = LiveGenerationStage.CANCEL_REQUESTED,
            stageDetail = "Sending cancellation request to ${job.providerName}…",
            cancelStatusMessage = "Cancellation requested — awaiting backend confirmation.",
        )
    }

    fun applyConfirmedCancellation(
        job: LiveProcessingJob,
        nowMillis: Long = System.currentTimeMillis(),
        detail: String = "Backend confirmed job cancellation.",
    ): LiveProcessingJob = job.copy(
        stage = LiveGenerationStage.CANCELLED,
        stageDetail = detail,
        cancelStatusMessage = detail,
        completedAtMillis = nowMillis,
    )

    fun applyCancelUnavailable(
        job: LiveProcessingJob,
        reason: String = "This service does not expose a remote cancellation API. Polling stopped locally.",
    ): LiveProcessingJob = job.copy(
        stage = LiveGenerationStage.CANCEL_UNAVAILABLE,
        cancelSupported = false,
        stageDetail = reason,
        cancelStatusMessage = reason,
    )

    fun applyCancelFailure(
        job: LiveProcessingJob,
        error: String,
    ): LiveProcessingJob = job.copy(
        stage = LiveGenerationStage.CANCEL_FAILED,
        cancelRequested = false, // Allow user to retry cancel cleanly
        stageDetail = "Cancellation request failed: $error",
        cancelStatusMessage = "Cancellation failed: $error",
    )
}
