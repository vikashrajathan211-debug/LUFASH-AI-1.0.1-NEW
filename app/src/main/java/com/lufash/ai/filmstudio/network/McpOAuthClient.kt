package com.lufash.ai.filmstudio.network

import com.lufash.ai.filmstudio.model.DiscoveredExecutionWorkflow
import com.lufash.ai.filmstudio.model.PendingMcpOAuthSession
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class McpOAuthStartResult(
    val authorizationUrl: String,
    val pendingSession: PendingMcpOAuthSession,
)

data class McpOAuthTokenResponse(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresInSeconds: Long = 3600L,
    val scope: String = "",
)

/**
 * Generic standards-based OAuth 2.1 + PKCE (S256) + Dynamic Client Registration (RFC 7591) client.
 * Never collects passwords, never hardcodes vendor API keys, and verifies CSRF state strictly.
 */
object McpOAuthClient {
    const val REDIRECT_URI = "com.aistudio.lufashai.kxqmzp://oauth/callback"
    const val CLIENT_NAME = "Lufash AI"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val secureRandom = SecureRandom()

    suspend fun beginAuthorization(
        workflow: DiscoveredExecutionWorkflow,
        accountIdentity: String,
    ): Result<McpOAuthStartResult> = runCatching {
        require(workflow.supportsAuthorizedExecution) {
            workflow.missingRequirement.ifBlank {
                "This website does not advertise an authorized OAuth 2.1 + MCP workflow."
            }
        }
        val host = runCatching { URI(workflow.resourceUrl).host }.getOrNull().orEmpty()
        require(host.isNotBlank()) { "Invalid MCP resource URL." }

        val clientId = if (workflow.registrationEndpoint.isNotBlank()) {
            registerDynamicClient(workflow.registrationEndpoint)
        } else {
            // Public client identifier fallback if server allows pre-known / unregistered PKCE clients
            "lufash-ai-android"
        }

        val codeVerifier = generateRandomUrlSafe(48)
        val codeChallenge = computeS256Challenge(codeVerifier)
        val state = generateRandomUrlSafe(24)
        val scope = workflow.scopesSupported.joinToString(" ").trim()

        val authUrl = buildAuthorizationUrl(
            authorizationEndpoint = workflow.authorizationEndpoint,
            clientId = clientId,
            redirectUri = REDIRECT_URI,
            state = state,
            codeChallenge = codeChallenge,
            resourceUrl = workflow.resourceUrl,
            scope = scope,
            loginHint = accountIdentity.trim(),
        )

        val pending = PendingMcpOAuthSession(
            state = state,
            codeVerifier = codeVerifier,
            clientId = clientId,
            tokenEndpoint = workflow.tokenEndpoint,
            resourceUrl = workflow.resourceUrl,
            host = host,
            redirectUri = REDIRECT_URI,
            accountIdentity = accountIdentity.trim(),
            createdAtMillis = System.currentTimeMillis(),
        )
        McpOAuthStartResult(authorizationUrl = authUrl, pendingSession = pending)
    }

    suspend fun exchangeAuthorizationCode(
        pending: PendingMcpOAuthSession,
        returnedCode: String,
        returnedState: String?,
    ): Result<McpOAuthTokenResponse> = runCatching {
        require(returnedCode.isNotBlank()) { "Authorization server did not return an authorization code." }
        require(verifyStateConstantTime(pending.state, returnedState)) {
            "OAuth CSRF state check failed. Please restart authorization."
        }
        val form = linkedMapOf(
            "grant_type" to "authorization_code",
            "code" to returnedCode,
            "redirect_uri" to pending.redirectUri,
            "client_id" to pending.clientId,
            "code_verifier" to pending.codeVerifier,
            "resource" to pending.resourceUrl,
        )
        val resp = HttpExecutor.postForm(pending.tokenEndpoint, form).getOrThrow()
        if (!resp.isSuccessful) {
            val detail = extractErrorDescription(resp.body) ?: "HTTP ${resp.code}"
            throw IllegalStateException("OAuth token exchange failed: $detail")
        }
        parseTokenResponse(resp.body)
    }

    suspend fun refreshAccessToken(
        tokenEndpoint: String,
        clientId: String,
        refreshToken: String,
        resourceUrl: String = "",
    ): Result<McpOAuthTokenResponse> = runCatching {
        val form = linkedMapOf(
            "grant_type" to "refresh_token",
            "refresh_token" to refreshToken,
            "client_id" to clientId,
        )
        if (resourceUrl.isNotBlank()) form["resource"] = resourceUrl
        val resp = HttpExecutor.postForm(tokenEndpoint, form).getOrThrow()
        if (!resp.isSuccessful) {
            val detail = extractErrorDescription(resp.body) ?: "HTTP ${resp.code}"
            throw IllegalStateException("OAuth session refresh failed: $detail")
        }
        parseTokenResponse(resp.body)
    }

    private suspend fun registerDynamicClient(registrationEndpoint: String): String {
        val payload = buildJsonObject {
            put("client_name", CLIENT_NAME)
            put("redirect_uris", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(REDIRECT_URI)) })
            put("grant_types", buildJsonArray {
                add(kotlinx.serialization.json.JsonPrimitive("authorization_code"))
                add(kotlinx.serialization.json.JsonPrimitive("refresh_token"))
            })
            put("response_types", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("code")) })
            put("token_endpoint_auth_method", "none")
        }.toString()

        val resp = HttpExecutor.request(
            method = "POST",
            urlString = registrationEndpoint,
            jsonBody = payload,
            accept = "application/json",
        ).getOrThrow()

        if (!resp.isSuccessful) {
            val detail = extractErrorDescription(resp.body) ?: "HTTP ${resp.code}"
            throw IllegalStateException("Dynamic OAuth client registration failed: $detail")
        }
        val obj = json.parseToJsonElement(resp.body) as? JsonObject
            ?: throw IllegalStateException("Invalid dynamic client registration response.")
        return obj["client_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Authorization server did not issue a client_id.")
    }

    internal fun buildAuthorizationUrl(
        authorizationEndpoint: String,
        clientId: String,
        redirectUri: String,
        state: String,
        codeChallenge: String,
        resourceUrl: String,
        scope: String,
        loginHint: String,
    ): String {
        val sep = if (authorizationEndpoint.contains("?")) "&" else "?"
        val params = linkedMapOf(
            "response_type" to "code",
            "client_id" to clientId,
            "redirect_uri" to redirectUri,
            "state" to state,
            "code_challenge" to codeChallenge,
            "code_challenge_method" to "S256",
            "resource" to resourceUrl,
        )
        if (scope.isNotBlank()) params["scope"] = scope
        if (loginHint.isNotBlank()) params["login_hint"] = loginHint
        val query = params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        return "$authorizationEndpoint$sep$query"
    }

    internal fun computeS256Challenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    internal fun verifyStateConstantTime(expected: String, actual: String?): Boolean {
        if (expected.isBlank() || actual.isNullOrBlank()) return false
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            actual.toByteArray(Charsets.UTF_8),
        )
    }

    private fun generateRandomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun parseTokenResponse(raw: String): McpOAuthTokenResponse {
        val obj = json.parseToJsonElement(raw) as? JsonObject
            ?: throw IllegalStateException("Invalid OAuth token response JSON.")
        val accessToken = obj["access_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("OAuth token response missing access_token.")
        val refreshToken = obj["refresh_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val expiresIn = obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
        val scope = obj["scope"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return McpOAuthTokenResponse(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresInSeconds = expiresIn.coerceAtLeast(60L),
            scope = scope,
        )
    }

    private fun extractErrorDescription(raw: String): String? {
        val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        return obj["error_description"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: obj["error"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }
}
