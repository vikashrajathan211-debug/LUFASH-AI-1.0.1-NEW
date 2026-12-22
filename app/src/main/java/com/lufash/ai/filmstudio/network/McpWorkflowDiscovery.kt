package com.lufash.ai.filmstudio.network

import com.lufash.ai.filmstudio.model.DiscoveredExecutionWorkflow
import com.lufash.ai.filmstudio.model.ExecutionWorkflowType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Standards-based execution workflow discovery engine.
 * Detects officially permitted remote execution protocols (MCP + OAuth 2.1 via RFC 9728 / RFC 8414)
 * without scraping private endpoints, stealing session cookies, or requiring hardcoded API keys.
 */
object McpWorkflowDiscovery {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val RESOURCE_METADATA_PATHS = listOf(
        "/.well-known/oauth-protected-resource/mcp",
        "/.well-known/oauth-protected-resource",
    )

    private val AUTH_SERVER_METADATA_PATHS = listOf(
        "/.well-known/oauth-authorization-server",
        "/.well-known/openid-configuration",
    )

    suspend fun discover(baseOrigin: String, homeHtml: String = ""): DiscoveredExecutionWorkflow {
        val normalizedOrigin = baseOrigin.trimEnd('/')
        var resourceUrl = ""
        var authServerUrl = ""
        var scopes = emptyList<String>()

        // 1. Check RFC 9728 OAuth Protected Resource Metadata
        for (path in RESOURCE_METADATA_PATHS) {
            val resp = HttpExecutor.request("GET", "$normalizedOrigin$path", accept = "application/json").getOrNull() ?: continue
            if (!resp.isSuccessful || resp.body.isBlank()) continue
            val obj = parseObject(resp.body) ?: continue
            val res = obj["resource"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("https://", ignoreCase = true) }
            val servers = (obj["authorization_servers"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                ?.firstOrNull { it.startsWith("https://", ignoreCase = true) }
            val parsedScopes = (obj["scopes_supported"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
            if (!res.isNullOrBlank()) {
                resourceUrl = res
                authServerUrl = servers.orEmpty()
                scopes = parsedScopes
                break
            }
        }

        // 2. If not found via well-known path, probe standard /mcp endpoint for 401 WWW-Authenticate challenge
        val candidateMcpUrls = buildList {
            if (resourceUrl.isNotBlank()) add(resourceUrl)
            add("$normalizedOrigin/mcp")
            extractDeclaredMcpUrl(homeHtml, normalizedOrigin)?.let { add(it) }
        }.distinct()

        if (resourceUrl.isBlank() || authServerUrl.isBlank()) {
            for (mcpUrl in candidateMcpUrls) {
                val probe = HttpExecutor.request(
                    method = "POST",
                    urlString = mcpUrl,
                    accept = "application/json, text/event-stream",
                    jsonBody = """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"LufashAI","version":"1.0"}}}""",
                ).getOrNull() ?: continue

                val wwwAuth = probe.headers["www-authenticate"].orEmpty()
                val metadataUrl = extractResourceMetadataUrl(wwwAuth)
                if (metadataUrl != null && UrlSecurityValidator.validateHttpsUrl(metadataUrl) is UrlValidationResult.Valid) {
                    val metaResp = HttpExecutor.request("GET", metadataUrl, accept = "application/json").getOrNull()
                    val metaObj = metaResp?.takeIf { it.isSuccessful }?.let { parseObject(it.body) }
                    if (metaObj != null) {
                        resourceUrl = metaObj["resource"]?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.startsWith("https://", ignoreCase = true) }
                            ?: mcpUrl
                        authServerUrl = (metaObj["authorization_servers"] as? JsonArray)
                            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                            ?.firstOrNull { it.startsWith("https://", ignoreCase = true) }
                            .orEmpty()
                        if (scopes.isEmpty()) {
                            scopes = (metaObj["scopes_supported"] as? JsonArray)
                                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                                .orEmpty()
                        }
                        break
                    }
                }
            }
        }

        // 3. Resolve RFC 8414 OAuth Authorization Server metadata
        val candidateAuthOrigins = buildList {
            if (authServerUrl.isNotBlank()) add(authServerUrl.trimEnd('/'))
            add(normalizedOrigin)
        }.distinct()

        var authEndpoint = ""
        var tokenEndpoint = ""
        var registrationEndpoint = ""
        for (origin in candidateAuthOrigins) {
            for (path in AUTH_SERVER_METADATA_PATHS) {
                val resp = HttpExecutor.request("GET", "$origin$path", accept = "application/json").getOrNull() ?: continue
                if (!resp.isSuccessful || resp.body.isBlank()) continue
                val obj = parseObject(resp.body) ?: continue
                val authEp = obj["authorization_endpoint"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val tokEp = obj["token_endpoint"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val regEp = obj["registration_endpoint"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (authEp.startsWith("https://", ignoreCase = true) && tokEp.startsWith("https://", ignoreCase = true)) {
                    authServerUrl = origin
                    authEndpoint = authEp
                    tokenEndpoint = tokEp
                    registrationEndpoint = regEp.takeIf { it.startsWith("https://", ignoreCase = true) }.orEmpty()
                    if (scopes.isEmpty()) {
                        scopes = (obj["scopes_supported"] as? JsonArray)
                            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                            .orEmpty()
                    }
                    break
                }
            }
            if (authEndpoint.isNotBlank()) break
        }

        if (resourceUrl.isNotBlank() && authEndpoint.isNotBlank() && tokenEndpoint.isNotBlank()) {
            return DiscoveredExecutionWorkflow(
                type = ExecutionWorkflowType.MCP_OAUTH_2_1,
                resourceUrl = resourceUrl,
                authorizationServerUrl = authServerUrl.ifBlank { normalizedOrigin },
                authorizationEndpoint = authEndpoint,
                tokenEndpoint = tokenEndpoint,
                registrationEndpoint = registrationEndpoint,
                scopesSupported = scopes,
                browserAutomationPermitted = false,
                requiresPaidApiKey = false,
                summary = "Official remote MCP server with OAuth 2.1 + PKCE detected at $resourceUrl. Authorize once to discover your real models, credits, and generate videos inside Lufash AI — no password, API key, or dashboard browsing needed.",
                missingRequirement = "",
            )
        }

        return DiscoveredExecutionWorkflow(
            type = ExecutionWorkflowType.NONE_AVAILABLE,
            browserAutomationPermitted = false,
            requiresPaidApiKey = false,
            summary = "No official OAuth 2.1 + MCP execution endpoint was advertised by this website.",
            missingRequirement = "Authenticated dashboard browser automation and session-cookie extraction are not permitted for security and Terms of Service reasons. To execute video generation natively, the website must expose an officially documented OAuth 2.1 + MCP server or authorized public API.",
        )
    }

    internal fun extractResourceMetadataUrl(wwwAuthenticateHeader: String): String? {
        if (wwwAuthenticateHeader.isBlank()) return null
        val match = Regex("""resource_metadata\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
            .find(wwwAuthenticateHeader)
            ?: Regex("""resource_metadata\s*=\s*([^\s,]+)""", RegexOption.IGNORE_CASE)
                .find(wwwAuthenticateHeader)
        return match?.groupValues?.getOrNull(1)?.trim()
    }

    internal fun extractDeclaredMcpUrl(html: String, baseOrigin: String): String? {
        if (html.isBlank()) return null
        val match = Regex("""https://[^\s"'<>]+/mcp(?:\b|/)""", RegexOption.IGNORE_CASE).find(html)
        val found = match?.value?.trimEnd('/')
        if (found != null && UrlSecurityValidator.isSameOrigin(baseOrigin, found)) {
            return found
        }
        return null
    }

    private fun parseObject(raw: String): JsonObject? =
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
}
