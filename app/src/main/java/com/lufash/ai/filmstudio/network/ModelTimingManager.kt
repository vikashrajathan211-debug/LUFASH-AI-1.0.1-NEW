package com.lufash.ai.filmstudio.network

import com.lufash.ai.filmstudio.model.ModelTimingRecord

/**
 * Model-Specific Timing Manager.
 * Computes estimated remaining time strictly from:
 * 1. Provider-supplied ETA (preferred authoritative source), or
 * 2. Historical verified completion averages for that exact model ID & version (clearly labelled "estimate").
 * Never invents fake countdowns when neither source exists.
 */
object ModelTimingManager {

    data class TimingEstimate(
        val remainingSeconds: Int?,
        val source: String, // "provider", "historical_estimate", or ""
        val displayLabel: String,
    )

    fun resolveEstimate(
        providerEstimatedRemainingSeconds: Int?,
        modelId: String,
        modelVersion: String,
        elapsedSeconds: Int,
        history: Map<String, ModelTimingRecord>,
    ): TimingEstimate {
        if (providerEstimatedRemainingSeconds != null && providerEstimatedRemainingSeconds >= 0) {
            return TimingEstimate(
                remainingSeconds = providerEstimatedRemainingSeconds,
                source = "provider",
                displayLabel = "Est. remaining: ${RealTimeJobTracker.formatRemainingSeconds(providerEstimatedRemainingSeconds) ?: "${providerEstimatedRemainingSeconds}s"}",
            )
        }
        val key = timingKey(modelId, modelVersion)
        val record = history[key] ?: history[modelId]
        if (record != null && record.sampleCount > 0 && record.averageDurationSeconds > 0) {
            val approxLeft = (record.averageDurationSeconds - elapsedSeconds).coerceAtLeast(0)
            return TimingEstimate(
                remainingSeconds = approxLeft,
                source = "historical_estimate",
                displayLabel = "Approx. estimate: ${RealTimeJobTracker.formatRemainingSeconds(approxLeft) ?: "${approxLeft}s"} (avg of ${record.sampleCount} run(s))",
            )
        }
        return TimingEstimate(
            remainingSeconds = null,
            source = "",
            displayLabel = if (elapsedSeconds in 0..5) "Calculating estimate" else "Time unavailable",
        )
    }

    fun recordCompletedRun(
        existing: Map<String, ModelTimingRecord>,
        modelId: String,
        modelVersion: String,
        durationSeconds: Int,
        completedAtMillis: Long = System.currentTimeMillis(),
    ): Map<String, ModelTimingRecord> {
        if (modelId.isBlank() || durationSeconds <= 0) return existing
        val key = timingKey(modelId, modelVersion)
        val prev = existing[key]
        val next = if (prev == null || prev.sampleCount <= 0) {
            ModelTimingRecord(
                modelId = modelId,
                modelVersion = modelVersion,
                sampleCount = 1,
                averageDurationSeconds = durationSeconds,
                minDurationSeconds = durationSeconds,
                maxDurationSeconds = durationSeconds,
                lastCompletedAtMillis = completedAtMillis,
            )
        } else {
            val count = prev.sampleCount + 1
            val avg = ((prev.averageDurationSeconds.toLong() * prev.sampleCount) + durationSeconds) / count
            ModelTimingRecord(
                modelId = modelId,
                modelVersion = modelVersion,
                sampleCount = count,
                averageDurationSeconds = avg.toInt(),
                minDurationSeconds = minOf(prev.minDurationSeconds, durationSeconds),
                maxDurationSeconds = maxOf(prev.maxDurationSeconds, durationSeconds),
                lastCompletedAtMillis = completedAtMillis,
            )
        }
        return existing + (key to next)
    }

    fun timingKey(modelId: String, modelVersion: String): String =
        if (modelVersion.isBlank()) modelId else "$modelId@$modelVersion"
}
