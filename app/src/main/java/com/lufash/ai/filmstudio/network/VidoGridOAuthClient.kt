package com.lufash.ai.filmstudio.network

import com.lufash.ai.filmstudio.model.PendingOAuthSession
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

data class OAuthAuthStartResult(
    val authorizationUrl: String,
    val pendingSession: PendingOAuthSession,
    val authServerIssuer: String,
)

data class OAuthTokenResult(
    val accessToken: String,
    val refreshToken: String?,
    val expiresInSeconds: Long?,
    val tokenType: String,
    val scope: String,
)

/**
 * Standards-compliant OAuth 2.1 + PKCE (S256) + Dynamic Client Registration client
 * for VidoGrid's official MCP server (https://vidogrid.net/mcp).
 *
 * Implements:
 * - RFC 9728 Protected Resource Metadata discovery from WWW-Authenticate 401 header
 * - RFC 8414 Authorization Server Metadata (with OpenID Connect fallback)
 * - RFC 7591 Dynamic Client Registration (public native client, no client_secret)
 * - RFC 7636 PKCE S256 + CSRF state parameter
 *
 * Never requests or transmits passwords, never converts usernames/emails into fake API keys,
 * and validates all discovered OAuth endpoints strictly via HTTPS + public-host checks.
 */
object VidoGridOAuthClient {
    const val MCP_RESOURCE_URL = "https://vidogrid.net/mcp"
    const val REDIRECT_URI = "com.aistudio.lufashai.kxqmzp://oauth/callback"
    const val CLIENT_NAME = "Lufash AI Android"

    private val safeJson = Json { ignoreUnknownKeys = true; isLenient = true }
    private val secureRandom = SecureRandom()

    fun extractResourceMetadataUrl(wwwAuthenticateHeader: String?): String? {
        if (wwwAuthenticateHeader.isNullOrBlank()) return null
        val match = Regex("""resource_metadata\s*=\s*"?([^",\s]+)"?""", RegexOption.IGNORE_CASE)
            .find(wwwAuthenticateHeader)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(48)
        secureRandom.nextBytes(bytes)
        return encodeBase64UrlNoPadding(bytes)
    }

    fun generateState(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        return encodeBase64UrlNoPadding(bytes)
    }

    fun computeS256CodeChallenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        return encodeBase64UrlNoPadding(digest)
    }

    /**
     * Pure Kotlin RFC 4648 base64url encoder (no padding) compatible with Android API 24+
     * and pure JVM unit tests without Robolectric.
     */
    internal fun encodeBase64UrlNoPadding(bytes: ByteArray): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val out = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else 0

            out.append(alphabet[b0 ushr 2])
            out.append(alphabet[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            if (i + 1 < bytes.size) {
                out.append(alphabet[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
            }
            if (i + 2 < bytes.size) {
                out.append(alphabet[b2 and 0x3F])
            }
            i += 3
        }
        return out.toString()
    }

    /**
     * Discovers VidoGrid's real OAuth 2.1 authorization server metadata from https://vidogrid.net/mcp,
     * registers this native app dynamically via RFC 7591 if supported, and builds a PKCE consent URL.
     */
    suspend fun beginAuthorization(
        accountIdentity: String,
        resourceUrl: String = MCP_RESOURCE_URL,
    ): Result<OAuthAuthStartResult> = runCatching {
        val cleanIdentity = accountIdentity.trim()
        val validatedResource = UrlSecurityValidator.validateHttpsUrl(resourceUrl)
        if (validatedResource is UrlValidationResult.Invalid) {
            throw IllegalArgumentException("Invalid VidoGrid MCP URL: ${validatedResource.reason}")
        }

        // Step 1: Probe MCP endpoint to retrieve RFC 9728 WWW-Authenticate resource_metadata
        val probeResp = HttpExecutor.request(
            method = "POST",
            urlString = resourceUrl,
            headers = emptyMap(),
            jsonBody = """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"LufashAI","version":"1.0.0"}}}""",
            accept = "application/json, text/event-stream",
        ).getOrElse {
            throw IllegalStateException("Could not reach VidoGrid official server ($resourceUrl): ${it.message}")
        }

        val metadataCandidates = buildList {
            extractResourceMetadataUrl(probeResp.headers["www-authenticate"])?.let { add(it) }
            add("https://vidogrid.net/.well-known/oauth-protected-resource/mcp")
            add("https://vidogrid.net/.well-known/oauth-protected-resource")
        }.distinct()

        var authServerUrl: String? = null
        var resourceScopes: String? = null
        for (metaUrl in metadataCandidates) {
            val metaResp = HttpExecutor.request("GET", metaUrl).getOrNull() ?: continue
            if (!metaResp.isSuccessful) continue
            val obj = runCatching { safeJson.parseToJsonElement(metaResp.body).jsonObject }.getOrNull() ?: continue
            val servers = obj["authorization_servers"] as? JsonArray
            authServerUrl = servers?.firstOrNull()?.jsonPrimitive?.contentOrNull?.trimEnd('/')
                ?: obj["issuer"]?.jsonPrimitive?.contentOrNull?.trimEnd('/')
            val scopes = obj["scopes_supported"] as? JsonArray
            if (scopes != null && scopes.isNotEmpty()) {
                resourceScopes = scopes.mapNotNull { it.jsonPrimitive.contentOrNull }.joinToString(" ")
            }
            if (!authServerUrl.isNullOrBlank()) break
        }

        if (authServerUrl.isNullOrBlank()) {
            throw IllegalStateException(
                "VidoGrid did not return OAuth Protected Resource Metadata from $resourceUrl (HTTP ${probeResp.code}). " +
                    "Verify your internet connection or whether VidoGrid OAuth is currently enabled."
            )
        }

        // Step 2: Fetch RFC 8414 Authorization Server Metadata (with OIDC discovery fallback)
        val asMetaCandidates = listOf(
            "$authServerUrl/.well-known/oauth-authorization-server",
            "$authServerUrl/.well-known/openid-configuration",
        )
        var asMeta: JsonObject? = null
        for (url in asMetaCandidates) {
            val resp = HttpExecutor.request("GET", url).getOrNull() ?: continue
            if (!resp.isSuccessful) continue
            val parsed = runCatching { safeJson.parseToJsonElement(resp.body).jsonObject }.getOrNull()
            if (parsed != null && parsed["authorization_endpoint"] != null && parsed["token_endpoint"] != null) {
                asMeta = parsed
                break
            }
        }
        val meta = asMeta ?: throw IllegalStateException(
            "VidoGrid authorization server ($authServerUrl) did not expose OAuth 2.1 metadata."
        )

        val authorizationEndpoint = requireHttpsEndpoint(
            meta["authorization_endpoint"]?.jsonPrimitive?.contentOrNull,
            "authorization_endpoint",
        )
        val tokenEndpoint = requireHttpsEndpoint(
            meta["token_endpoint"]?.jsonPrimitive?.contentOrNull,
            "token_endpoint",
        )
        val registrationEndpoint = meta["registration_endpoint"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?.let { requireHttpsEndpoint(it, "registration_endpoint") }
            ?: throw IllegalStateException(
                "VidoGrid OAuth server does not expose Dynamic Client Registration (registration_endpoint). " +
                    "An officially registered client_id from VidoGrid is required."
            )

        val scopeToRequest = resourceScopes?.takeIf { it.isNotBlank() }
            ?: (meta["scopes_supported"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                ?.joinToString(" ")
                .orEmpty()

        // Step 3: RFC 7591 Dynamic Client Registration (public PKCE native client)
        val regBody = buildJsonObject {
            put("client_name", CLIENT_NAME)
            put("redirect_uris", buildJsonArray { add(JsonPrimitive(REDIRECT_URI)) })
            put("grant_types", buildJsonArray {
                add(JsonPrimitive("authorization_code"))
                add(JsonPrimitive("refresh_token"))
            })
            put("response_types", buildJsonArray { add(JsonPrimitive("code")) })
            put("token_endpoint_auth_method", "none")
            if (scopeToRequest.isNotBlank()) put("scope", scopeToRequest)
        }.toString()

        val regResp = HttpExecutor.request(
            method = "POST",
            urlString = registrationEndpoint,
            jsonBody = regBody,
            accept = "application/json",
        ).getOrElse {
            throw IllegalStateException("VidoGrid OAuth client registration failed: ${it.message}")
        }
        if (!regResp.isSuccessful) {
            val detail = parseOAuthError(regResp.code, regResp.body)
            throw IllegalStateException(
                "VidoGrid rejected native OAuth client registration ($detail). " +
                    "If VidoGrid only allows HTTPS redirect URLs, a registered redirect bridge is required."
            )
        }
        val regJson = runCatching { safeJson.parseToJsonElement(regResp.body).jsonObject }.getOrNull()
            ?: throw IllegalStateException("VidoGrid returned an invalid JSON registration response.")
        val clientId = regJson["client_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("VidoGrid did not return a client_id during dynamic registration.")

        // Step 4: Generate PKCE S256 verifier/challenge + CSRF state
        val codeVerifier = generateCodeVerifier()
        val codeChallenge = computeS256CodeChallenge(codeVerifier)
        val state = generateState()

        val queryParams = linkedMapOf(
            "response_type" to "code",
            "client_id" to clientId,
            "redirect_uri" to REDIRECT_URI,
            "code_challenge" to codeChallenge,
            "code_challenge_method" to "S256",
            "state" to state,
            "resource" to resourceUrl,
        )
        if (scopeToRequest.isNotBlank()) queryParams["scope"] = scopeToRequest
        if (cleanIdentity.contains("@")) queryParams["login_hint"] = cleanIdentity

        val sep = if (authorizationEndpoint.contains("?")) "&" else "?"
        val authUrl = authorizationEndpoint + sep + queryParams.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

        OAuthAuthStartResult(
            authorizationUrl = authUrl,
            pendingSession = PendingOAuthSession(
                state = state,
                codeVerifier = codeVerifier,
                clientId = clientId,
                tokenEndpoint = tokenEndpoint,
                resourceUrl = resourceUrl,
                redirectUri = REDIRECT_URI,
                accountIdentity = cleanIdentity,
                createdAtMillis = System.currentTimeMillis(),
            ),
            authServerIssuer = authServerUrl,
        )
    }

    /**
     * Exchanges the OAuth authorization code using the stored PKCE verifier.
     * Verifies CSRF state strictly before issuing any token request.
     */
    suspend fun exchangeAuthorizationCode(
        pending: PendingOAuthSession,
        returnedCode: String,
        returnedState: String?,
    ): Result<OAuthTokenResult> = runCatching {
        if (returnedState.isNullOrBlank() || returnedState != pending.state) {
            throw SecurityException("OAuth state mismatch. Authorization was rejected for your security.")
        }
        if (returnedCode.isBlank()) {
            throw IllegalArgumentException("VidoGrid did not return an authorization code.")
        }
        val params = linkedMapOf(
            "grant_type" to "authorization_code",
            "code" to returnedCode,
            "redirect_uri" to pending.redirectUri,
            "client_id" to pending.clientId,
            "code_verifier" to pending.codeVerifier,
            "resource" to pending.resourceUrl,
        )
        val resp = HttpExecutor.postForm(pending.tokenEndpoint, params).getOrElse {
            throw IllegalStateException("Token exchange failed: ${it.message}")
        }
        if (!resp.isSuccessful) {
            throw IllegalStateException("VidoGrid token exchange rejected: ${parseOAuthError(resp.code, resp.body)}")
        }
        parseTokenResponse(resp.body)
    }

    suspend fun refreshAccessToken(
        tokenEndpoint: String,
        clientId: String,
        refreshToken: String,
        resourceUrl: String = MCP_RESOURCE_URL,
    ): Result<OAuthTokenResult> = runCatching {
        val params = linkedMapOf(
            "grant_type" to "refresh_token",
            "refresh_token" to refreshToken,
            "client_id" to clientId,
            "resource" to resourceUrl,
        )
        val resp = HttpExecutor.postForm(tokenEndpoint, params).getOrElse {
            throw IllegalStateException("Token refresh failed: ${it.message}")
        }
        if (!resp.isSuccessful) {
            throw IllegalStateException("VidoGrid session expired (${parseOAuthError(resp.code, resp.body)}). Please sign in again.")
        }
        parseTokenResponse(resp.body)
    }

    private fun parseTokenResponse(body: String): OAuthTokenResult {
        val obj = runCatching { safeJson.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: throw IllegalStateException("Invalid JSON returned from VidoGrid token endpoint.")
        val access = obj["access_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("VidoGrid did not return an access token.")
        return OAuthTokenResult(
            accessToken = access,
            refreshToken = obj["refresh_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
            expiresInSeconds = obj["expires_in"]?.jsonPrimitive?.longOrNull,
            tokenType = obj["token_type"]?.jsonPrimitive?.contentOrNull ?: "Bearer",
            scope = obj["scope"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }

    private fun requireHttpsEndpoint(raw: String?, fieldName: String): String {
        val candidate = raw?.trim().orEmpty()
        val check = UrlSecurityValidator.validateHttpsUrl(candidate)
        if (check is UrlValidationResult.Invalid) {
            throw SecurityException("Unsafe or missing $fieldName from VidoGrid OAuth metadata: ${check.reason}")
        }
        return (check as UrlValidationResult.Valid).fullUrl
    }

    private fun parseOAuthError(code: Int, body: String): String {
        val obj = runCatching { safeJson.parseToJsonElement(body).jsonObject }.getOrNull()
        val err = obj?.get("error")?.jsonPrimitive?.contentOrNull
        val desc = obj?.get("error_description")?.jsonPrimitive?.contentOrNull
            ?: obj?.get("message")?.jsonPrimitive?.contentOrNull
        return when {
            !err.isNullOrBlank() && !desc.isNullOrBlank() -> "HTTP $code ($err): $desc"
            !desc.isNullOrBlank() -> "HTTP $code: $desc"
            !err.isNullOrBlank() -> "HTTP $code: $err"
            else -> "HTTP $code"
        }
    }
}
