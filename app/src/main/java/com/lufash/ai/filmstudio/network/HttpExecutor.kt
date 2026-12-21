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
) {
    val isSuccessful: Boolean get() = code in 200..299
}

object HttpExecutor {
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024 // 2 MB cap
    private const val MAX_REDIRECTS = 3

    suspend fun request(
        method: String,
        urlString: String,
        headers: Map<String, String> = emptyMap(),
        jsonBody: String? = null,
    ): Result<HttpResponseData> = withContext(Dispatchers.IO) {
        runCatching {
            var currentUrl = urlString
            var currentHeaders = headers
            var redirects = 0

            while (true) {
                val validated = UrlSecurityValidator.validateHttpsUrl(currentUrl)
                if (validated is UrlValidationResult.Invalid) {
                    throw IllegalArgumentException(validated.reason)
                }
                val hostError = UrlSecurityValidator.verifyPublicHostResolution(
                    (validated as UrlValidationResult.Valid).host
                )
                if (hostError != null) {
                    throw SecurityException(hostError)
                }

                val conn = (URL(currentUrl).openConnection() as? HttpsURLConnection)
                    ?: throw IllegalArgumentException("Connection must use HTTPS.")
                try {
                    conn.requestMethod = method
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = CONNECT_TIMEOUT_MS
                    conn.readTimeout = READ_TIMEOUT_MS
                    conn.setRequestProperty("Accept", "application/json")
                    conn.setRequestProperty("User-Agent", "LufashAI-FilmStudio/1.0 Android")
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
                            ?: throw IllegalStateException("Provider returned redirect without Location header.")
                        if (redirects >= MAX_REDIRECTS) {
                            throw IllegalStateException("Too many redirects from provider.")
                        }
                        val nextUrl = URI(currentUrl).resolve(location).toString()
                        val nextCheck = UrlSecurityValidator.validateHttpsUrl(nextUrl)
                        if (nextCheck is UrlValidationResult.Invalid) {
                            throw SecurityException("Blocked unsafe redirect target: ${nextCheck.reason}")
                        }
                        // Never leak Authorization or API key headers across origins.
                        if (!UrlSecurityValidator.isSameOrigin(currentUrl, nextUrl)) {
                            currentHeaders = currentHeaders.filterKeys { key ->
                                !key.equals("Authorization", ignoreCase = true) &&
                                    !key.equals("X-API-Key", ignoreCase = true)
                            }
                        }
                        currentUrl = nextUrl
                        redirects++
                        continue
                    }

                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.let { readCapped(it) }.orEmpty()
                    val contentType = conn.contentType.orEmpty()
                    return@runCatching HttpResponseData(
                        code = code,
                        body = body,
                        contentType = contentType,
                        finalUrl = currentUrl,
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
}
