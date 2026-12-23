package com.lufash.ai.filmstudio.network

/**
 * Verifies generated video URLs before Lufash AI ever marks a job as VIDEO READY.
 * Detects empty/incomplete files, non-video HTML error pages, and expired links (403/404/410).
 */
object VideoRetrievalManager {

    data class RetrievalVerification(
        val ready: Boolean,
        val expired: Boolean = false,
        val contentLengthBytes: Long? = null,
        val contentType: String = "",
        val errorMessage: String = "",
    )

    suspend fun verifyVideoAccessible(videoUrl: String): RetrievalVerification {
        val urlValidation = UrlSecurityValidator.validateHttpsUrl(videoUrl)
        if (urlValidation is UrlValidationResult.Invalid) {
            return RetrievalVerification(
                ready = false,
                errorMessage = "Invalid video URL returned by provider: ${urlValidation.reason}",
            )
        }
        val probe = HttpExecutor.probeMedia(videoUrl).getOrElse { err ->
            return RetrievalVerification(
                ready = false,
                errorMessage = "Could not verify generated video: ${err.message ?: "network error"}",
            )
        }
        return if (probe.accessible) {
            RetrievalVerification(
                ready = true,
                expired = false,
                contentLengthBytes = probe.contentLengthBytes,
                contentType = probe.contentType,
            )
        } else {
            RetrievalVerification(
                ready = false,
                expired = probe.expired,
                contentLengthBytes = probe.contentLengthBytes,
                contentType = probe.contentType,
                errorMessage = probe.reason.ifBlank { "Generated video is not yet accessible (HTTP ${probe.httpCode})." },
            )
        }
    }
}
