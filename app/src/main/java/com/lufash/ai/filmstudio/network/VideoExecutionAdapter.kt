package com.lufash.ai.filmstudio.network

import android.content.Context
import com.lufash.ai.filmstudio.model.FilmStudioJob
import com.lufash.ai.filmstudio.model.FilmStudioJobStatus
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.GenerationErrorCategory
import com.lufash.ai.filmstudio.model.LiveGenerationStage
import com.lufash.ai.filmstudio.model.LiveProcessingJob
import com.lufash.ai.filmstudio.model.StructuredGenerationError
import java.util.Locale

/**
 * Provider-agnostic execution adapter contract so future video generation APIs
 * can plug into Lufash AI without modifying the UI.
 */
interface VideoExecutionAdapter {
    suspend fun submitJob(
        context: Context,
        resourceUrl: String,
        accessToken: String,
        model: FilmStudioModel,
        job: FilmStudioJob,
    ): Result<McpSubmitResult>

    suspend fun pollJob(
        resourceUrl: String,
        accessToken: String,
        remoteTaskId: String,
    ): Result<McpPollResult>
}

class VidoGridMcpAdapter : VideoExecutionAdapter {
    override suspend fun submitJob(
        context: Context,
        resourceUrl: String,
        accessToken: String,
        model: FilmStudioModel,
        job: FilmStudioJob,
    ): Result<McpSubmitResult> = McpVideoExecutionClient.submitVideoGeneration(
        context = context,
        resourceUrl = resourceUrl,
        accessToken = accessToken,
        model = model,
        job = job,
    )

    override suspend fun pollJob(
        resourceUrl: String,
        accessToken: String,
        remoteTaskId: String,
    ): Result<McpPollResult> = McpVideoExecutionClient.pollVideoTask(
        resourceUrl = resourceUrl,
        accessToken = accessToken,
        remoteTaskId = remoteTaskId,
    )
}

/**
 * Exact status mapping, idempotent live mirror update protection, and structured error classification.
 */
object LiveMirrorEngine {

    /**
     * Maps raw provider status strings directly to mirrored Lufash AI lifecycle stages.
     * Never returns VIDEO_READY directly — completed provider status always transitions to
     * SUCCESS_RETRIEVING_VIDEO until VideoRetrievalManager verifies accessibility.
     */
    fun mapProviderStatusToStage(
        status: FilmStudioJobStatus,
        providerStatusRaw: String,
    ): LiveGenerationStage {
        val raw = providerStatusRaw.lowercase(Locale.US)
        return when {
            status == FilmStudioJobStatus.COMPLETED -> LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO
            status == FilmStudioJobStatus.FAILED -> LiveGenerationStage.FAILED
            status == FilmStudioJobStatus.CANCELLED -> LiveGenerationStage.CANCELLED
            raw.contains("timeout") || raw.contains("timed out") -> LiveGenerationStage.TIMEOUT
            raw.contains("finaliz") || raw.contains("encod") || raw.contains("mux") || raw.contains("upload") ->
                LiveGenerationStage.FINALIZING
            raw.contains("generat") || raw.contains("render") ->
                LiveGenerationStage.GENERATING
            raw.contains("process") || raw.contains("run") ->
                LiveGenerationStage.PROCESSING_STARTED
            status == FilmStudioJobStatus.QUEUED || raw.contains("queue") || raw.contains("pend") ->
                LiveGenerationStage.QUEUED
            else -> LiveGenerationStage.PROCESSING_STARTED
        }
    }

    /**
     * Idempotent state update guard:
     * - Never overwrites a terminal job with a non-terminal stale poll response.
     * - Never lets an older event sequence/timestamp overwrite a newer synced state.
     * - Never fabricates progress percentages; keeps previous verified percentage only if new poll omits it
     *   during the exact same active run.
     */
    fun applyIdempotentMirrorUpdate(
        current: LiveProcessingJob,
        incomingStage: LiveGenerationStage,
        providerStatusRaw: String,
        stageDetail: String,
        reportedProgressPercent: Int?,
        estimatedRemainingSeconds: Int?,
        etaSource: String,
        eventSequence: Long,
        syncedAtMillis: Long,
        videoUrl: String = "",
        errorMessage: String = "",
        errorCode: String = "",
        retryable: Boolean = false,
    ): LiveProcessingJob {
        if (current.isTerminal && incomingStage != current.stage) {
            return current
        }
        if (eventSequence > 0L && eventSequence < current.lastEventSequence) {
            return current
        }
        if (syncedAtMillis < current.lastSyncedAtMillis) {
            return current
        }
        // Only reflect provider-reported percentages; never invent or monotonically bump values.
        val resolvedPercent = reportedProgressPercent ?: current.reportedProgressPercent
        val nowProcessing = if (
            incomingStage == LiveGenerationStage.PROCESSING_STARTED ||
            incomingStage == LiveGenerationStage.GENERATING ||
            incomingStage == LiveGenerationStage.FINALIZING
        ) {
            current.processingStartedAtMillis ?: syncedAtMillis
        } else {
            current.processingStartedAtMillis
        }
        val completedAt = if (incomingStage == LiveGenerationStage.FAILED ||
            incomingStage == LiveGenerationStage.CANCELLED ||
            incomingStage == LiveGenerationStage.TIMEOUT ||
            incomingStage == LiveGenerationStage.VIDEO_READY
        ) {
            current.completedAtMillis ?: syncedAtMillis
        } else {
            current.completedAtMillis
        }

        return current.copy(
            stage = incomingStage,
            providerStatusRaw = providerStatusRaw.ifBlank { current.providerStatusRaw },
            stageDetail = stageDetail.ifBlank { incomingStage.label },
            reportedProgressPercent = resolvedPercent,
            estimatedRemainingSeconds = estimatedRemainingSeconds,
            providerEtaSource = etaSource,
            processingStartedAtMillis = nowProcessing,
            lastSyncedAtMillis = syncedAtMillis,
            lastEventSequence = maxOf(current.lastEventSequence, eventSequence),
            completedAtMillis = completedAt,
            networkInterrupted = false,
            connectionStatus = "Connected",
            videoUrl = videoUrl.ifBlank { current.videoUrl },
            errorMessage = errorMessage.ifBlank { current.errorMessage },
            errorCode = errorCode.ifBlank { current.errorCode },
            retryable = retryable,
        )
    }

    fun classifyError(error: Throwable, httpCode: Int = 0): StructuredGenerationError {
        val msg = error.message.orEmpty().ifBlank { error.javaClass.simpleName }
        val lower = msg.lowercase(Locale.US)
        return when {
            error is SecurityException || httpCode == 401 || lower.contains("unauthorized") || lower.contains("expired") && !lower.contains("video") ->
                StructuredGenerationError(
                    category = GenerationErrorCategory.INVALID_CREDENTIALS,
                    message = msg,
                    errorCode = if (httpCode > 0) "HTTP_$httpCode" else "AUTH_401",
                    retryable = false,
                    sessionExpired = true,
                )
            httpCode == 403 || lower.contains("permission") || lower.contains("forbidden") || lower.contains("access denied") ->
                StructuredGenerationError(
                    category = if (lower.contains("permission")) GenerationErrorCategory.MISSING_PERMISSIONS else GenerationErrorCategory.ACCESS_DENIED,
                    message = msg,
                    errorCode = "HTTP_403",
                )
            httpCode == 429 || lower.contains("rate limit") || lower.contains("too many requests") ->
                StructuredGenerationError(
                    category = GenerationErrorCategory.RATE_LIMITED,
                    message = msg,
                    errorCode = "HTTP_429",
                )
            lower.contains("video link expired") || httpCode == 410 || (lower.contains("video") && lower.contains("expired")) ->
                StructuredGenerationError(
                    category = GenerationErrorCategory.VIDEO_URL_EXPIRED,
                    message = msg,
                    errorCode = if (httpCode > 0) "HTTP_$httpCode" else "VIDEO_EXPIRED",
                )
            lower.contains("unsupported image") || lower.contains("mime") || lower.contains("image format") ->
                StructuredGenerationError(
                    category = GenerationErrorCategory.UNSUPPORTED_IMAGE_FORMAT,
                    message = msg,
                    errorCode = "IMAGE_FORMAT",
                )
            lower.contains("exceeds") || lower.contains("could not read selected") || lower.contains("upload") ->
                StructuredGenerationError(
                    category = GenerationErrorCategory.UPLOAD_FAILURE,
                    message = msg,
                    errorCode = "UPLOAD_ERR",
                )
            lower.contains("not available") || lower.contains("does not support") || lower.contains("image-only") || lower.contains("model") && lower.contains("missing") ->
                StructuredGenerationError(
                    category = GenerationErrorCategory.MODEL_UNAVAILABLE,
                    message = msg,
                    errorCode = "MODEL_UNAVAILABLE",
                )
            lower.contains("timeout") || lower.contains("timed out") ->
                StructuredGenerationError(
                    category = GenerationErrorCategory.TIMEOUT,
                    message = msg,
                    errorCode = "TIMEOUT",
                )
            httpCode in 500..599 ->
                StructuredGenerationError(
                    category = GenerationErrorCategory.SERVER_ERROR,
                    message = msg,
                    errorCode = "HTTP_$httpCode",
                )
            error is java.io.IOException || lower.contains("unable to resolve host") || lower.contains("network") || lower.contains("connection reset") ->
                StructuredGenerationError(
                    category = GenerationErrorCategory.NETWORK_INTERRUPTION,
                    message = msg,
                    errorCode = "NET_OFFLINE",
                )
            else ->
                StructuredGenerationError(
                    category = GenerationErrorCategory.UNKNOWN,
                    message = msg,
                    errorCode = if (httpCode > 0) "HTTP_$httpCode" else "ERR",
                )
        }
    }
}
