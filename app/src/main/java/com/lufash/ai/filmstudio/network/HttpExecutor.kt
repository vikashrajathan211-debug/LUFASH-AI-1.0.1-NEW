package com.lufash.ai.filmstudio.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class HttpResponseData(
    val code: Int,
    val body: String,
    val contentType: String,
    val finalUrl: String,
    val redirectChain: List<String> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
) {
    val isSuccessful: Boolean get() = code in 200..299
}

object HttpExecutor {
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024 // 2 MB cap
    private const val MAX_REDIRECTS = 5

    suspend fun request(
        method: String,
        urlString: String,
        headers: Map<String, String> = emptyMap(),
        jsonBody: String? = null,
        accept: String = "application/json",
    ): Result<HttpResponseData> = withContext(Dispatchers.IO) {
        runCatching {
            var currentUrl = urlString
            var currentHeaders = headers
            val redirectsVisited = mutableListOf<String>()
            var redirects = 0

            while (true) {
                val validated = UrlSecurityValidator.validateHttpsUrl(currentUrl)
                if (validated is UrlValidationResult.Invalid) {
                    throw IllegalArgumentException(validated.reason)
                }
                val valid = validated as UrlValidationResult.Valid
                val hostError = UrlSecurityValidator.verifyPublicHostResolution(valid.host)
                if (hostError != null) {
                    throw SecurityException(hostError)
                }

                val conn = (URL(valid.fullUrl).openConnection() as? HttpsURLConnection)
                    ?: throw IllegalArgumentException("Connection must use HTTPS.")
                try {
                    conn.requestMethod = method
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = CONNECT_TIMEOUT_MS
                    conn.readTimeout = READ_TIMEOUT_MS
                    conn.setRequestProperty("Accept", accept)
                    conn.setRequestProperty("User-Agent", "LufashAI/1.0 Android (Authorized Website Connector)")
                    currentHeaders.forEach { (k, v) ->
                        conn.setRequestProperty(k, v)
                    }

                    if (jsonBody != null && (method == "POST" || method == "PUT" || method == "PATCH")) {
                        conn.doOutput = true
                        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                        val bytes = jsonBody.toByteArray(Charsets.UTF_8)
                        conn.setFixedLengthStreamingMode(bytes.size)
                        conn.outputStream.use { it.write(bytes) }
                    }

                    val code = conn.responseCode
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        val location = conn.getHeaderField("Location")
                            ?: throw IllegalStateException("Website returned redirect without Location header.")
                        if (redirects >= MAX_REDIRECTS) {
                            throw IllegalStateException("Too many redirects while resolving the destination website.")
                        }
                        val nextUrl = URI(valid.fullUrl).resolve(location).toString()
                        val nextCheck = UrlSecurityValidator.validateHttpsUrl(nextUrl)
                        if (nextCheck is UrlValidationResult.Invalid) {
                            throw SecurityException("Blocked unsafe redirect target: ${nextCheck.reason}")
                        }
                        // Never leak Authorization or API key headers across origins.
                        if (!UrlSecurityValidator.isSameOrigin(valid.fullUrl, nextUrl)) {
                            currentHeaders = currentHeaders.filterKeys { key ->
                                !key.equals("Authorization", ignoreCase = true) &&
                                    !key.equals("X-API-Key", ignoreCase = true) &&
                                    !key.equals("Cookie", ignoreCase = true)
                            }
                        }
                        redirectsVisited.add(valid.fullUrl)
                        currentUrl = (nextCheck as UrlValidationResult.Valid).fullUrl
                        redirects++
                        continue
                    }

                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = if (method.equals("HEAD", ignoreCase = true)) {
                        ""
                    } else {
                        stream?.let { readCapped(it) }.orEmpty()
                    }
                    val contentType = conn.contentType.orEmpty()
                    val safeHeaders = buildMap {
                        conn.getHeaderField("X-Frame-Options")?.let { put("x-frame-options", it) }
                        conn.getHeaderField("Content-Security-Policy")?.let { put("content-security-policy", it) }
                        conn.getHeaderField("Server")?.let { put("server", it) }
                        conn.getHeaderField("CF-Ray")?.let { put("cf-ray", it) }
                        conn.getHeaderField("WWW-Authenticate")?.let { put("www-authenticate", it) }
                        conn.getHeaderField("Mcp-Session-Id")?.let { put("mcp-session-id", it) }
                    }
                    return@runCatching HttpResponseData(
                        code = code,
                        body = body,
                        contentType = contentType,
                        finalUrl = valid.fullUrl,
                        redirectChain = redirectsVisited,
                        headers = safeHeaders,
                    )
                } finally {
                    conn.disconnect()
                }
            }
            @Suppress("UNREACHABLE_CODE")
            error("Unreachable")
        }
    }

    private fun readCapped(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        input.use { stream ->
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                val allowed = (MAX_RESPONSE_BYTES - total).coerceAtLeast(0)
                if (allowed == 0) break
                val take = minOf(read, allowed)
                out.write(buf, 0, take)
                total += take
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    /**
     * Standard application/x-www-form-urlencoded POST helper for OAuth 2.1 token exchange/refresh.
     * Validates HTTPS and public host resolution strictly.
     */
    suspend fun postForm(
        urlString: String,
        formParams: Map<String, String>,
    ): Result<HttpResponseData> = withContext(Dispatchers.IO) {
        runCatching {
            val validated = UrlSecurityValidator.validateHttpsUrl(urlString)
            if (validated is UrlValidationResult.Invalid) {
                throw IllegalArgumentException(validated.reason)
            }
            val valid = validated as UrlValidationResult.Valid
            val hostError = UrlSecurityValidator.verifyPublicHostResolution(valid.host)
            if (hostError != null) {
                throw SecurityException(hostError)
            }
            val bodyBytes = formParams.entries.joinToString("&") { (k, v) ->
                "${java.net.URLEncoder.encode(k, "UTF-8")}=${java.net.URLEncoder.encode(v, "UTF-8")}"
            }.toByteArray(Charsets.UTF_8)

            val conn = (URL(valid.fullUrl).openConnection() as? HttpsURLConnection)
                ?: throw IllegalArgumentException("OAuth token endpoint must use HTTPS.")
            try {
                conn.requestMethod = "POST"
                conn.instanceFollowRedirects = false
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.doOutput = true
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
                conn.setRequestProperty("User-Agent", "LufashAI/1.0 Android (OAuth 2.1 Client)")
                conn.setFixedLengthStreamingMode(bodyBytes.size)
                conn.outputStream.use { it.write(bodyBytes) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.let { readCapped(it) }.orEmpty()
                HttpResponseData(
                    code = code,
                    body = body,
                    contentType = conn.contentType.orEmpty(),
                    finalUrl = valid.fullUrl,
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * Verifies a remote HTTPS video URL is accessible, non-empty, and not an expired/HTML error page
     * before Lufash AI marks a job as VIDEO READY. Uses HEAD with a safe Range GET fallback.
     */
    suspend fun probeMedia(urlString: String): Result<MediaProbeResult> = withContext(Dispatchers.IO) {
        runCatching {
            val validated = UrlSecurityValidator.validateHttpsUrl(urlString)
            if (validated is UrlValidationResult.Invalid) {
                return@runCatching MediaProbeResult(
                    accessible = false,
                    httpCode = 0,
                    expired = false,
                    reason = validated.reason,
                )
            }
            val valid = validated as UrlValidationResult.Valid
            val hostError = UrlSecurityValidator.verifyPublicHostResolution(valid.host)
            if (hostError != null) {
                return@runCatching MediaProbeResult(
                    accessible = false,
                    httpCode = 0,
                    expired = false,
                    reason = hostError,
                )
            }

            fun openProbe(method: String, rangeHeader: String?): MediaProbeResult {
                var currentUrl = valid.fullUrl
                var redirects = 0
                while (true) {
                    val curVal = UrlSecurityValidator.validateHttpsUrl(currentUrl)
                    if (curVal is UrlValidationResult.Invalid) {
                        return MediaProbeResult(false, 0, false, reason = curVal.reason)
                    }
                    val cv = curVal as UrlValidationResult.Valid
                    val hErr = UrlSecurityValidator.verifyPublicHostResolution(cv.host)
                    if (hErr != null) {
                        return MediaProbeResult(false, 0, false, reason = hErr)
                    }
                    val conn = (URL(cv.fullUrl).openConnection() as? HttpsURLConnection)
                        ?: return MediaProbeResult(false, 0, false, reason = "Video URL must use HTTPS.")
                    try {
                        conn.requestMethod = method
                        conn.instanceFollowRedirects = false
                        conn.connectTimeout = CONNECT_TIMEOUT_MS
                        conn.readTimeout = READ_TIMEOUT_MS
                        conn.setRequestProperty("User-Agent", "LufashAI/1.0 Android (Video Verifier)")
                        if (rangeHeader != null) conn.setRequestProperty("Range", rangeHeader)
                        val code = conn.responseCode
                        if (code in listOf(301, 302, 303, 307, 308)) {
                            val loc = conn.getHeaderField("Location")
                                ?: return MediaProbeResult(false, code, false, reason = "Redirect missing Location.")
                            if (redirects >= MAX_REDIRECTS) {
                                return MediaProbeResult(false, code, false, reason = "Too many redirects checking video URL.")
                            }
                            currentUrl = URI(cv.fullUrl).resolve(loc).toString()
                            redirects++
                            continue
                        }
                        val ct = conn.contentType.orEmpty().lowercase()
                        val clHeader = conn.getHeaderField("Content-Length")?.toLongOrNull()
                        val crHeader = conn.getHeaderField("Content-Range")
                        val totalFromRange = crHeader?.substringAfter("/")?.toLongOrNull()
                        val sizeBytes = totalFromRange ?: clHeader
                        val expired = code == 403 || code == 404 || code == 410
                        val looksLikeHtml = ct.startsWith("text/html") || ct.startsWith("application/json")
                        val ok = (code in 200..299 || code == 206) &&
                            !looksLikeHtml &&
                            (sizeBytes == null || sizeBytes > 0L)
                        val reason = when {
                            ok -> ""
                            expired -> "Video link expired or access denied (HTTP $code)."
                            looksLikeHtml -> "Returned web page/error instead of a video file ($ct)."
                            sizeBytes == 0L -> "Video file is empty (0 bytes)."
                            else -> "Video URL returned HTTP $code."
                        }
                        return MediaProbeResult(
                            accessible = ok,
                            httpCode = code,
                            expired = expired,
                            contentType = ct,
                            contentLengthBytes = sizeBytes,
                            reason = reason,
                        )
                    } finally {
                        conn.disconnect()
                    }
                }
            }

            val headResult = openProbe("HEAD", null)
            if (headResult.accessible || headResult.expired || headResult.httpCode in listOf(500, 502, 503)) {
                headResult
            } else {
                // Some CDNs disallow HEAD (405/403-on-HEAD) — retry with safe 1-byte Range GET
                openProbe("GET", "bytes=0-0")
            }
        }
    }
}

data class MediaProbeResult(
    val accessible: Boolean,
    val httpCode: Int,
    val expired: Boolean = false,
    val contentType: String = "",
    val contentLengthBytes: Long? = null,
    val reason: String = "",
)
