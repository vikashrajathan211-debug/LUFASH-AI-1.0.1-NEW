package com.lufash.ai.filmstudio

import com.lufash.ai.filmstudio.model.FilmStudioJobStatus
import com.lufash.ai.filmstudio.model.ProviderType
import com.lufash.ai.filmstudio.network.McpOAuthClient
import com.lufash.ai.filmstudio.network.McpVideoExecutionClient
import com.lufash.ai.filmstudio.network.McpWorkflowDiscovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class McpWorkflowAndExecutionTest {

    @Test
    fun extractResourceMetadataUrl_handlesQuotedAndUnquotedHeaders() {
        val quoted = """Bearer realm="mcp", resource_metadata="https://vidogrid.net/.well-known/oauth-protected-resource/mcp""""
        assertEquals(
            "https://vidogrid.net/.well-known/oauth-protected-resource/mcp",
            McpWorkflowDiscovery.extractResourceMetadataUrl(quoted),
        )

        val unquoted = """Bearer resource_metadata=https://example.com/.well-known/oauth-protected-resource, error="invalid_token""""
        assertEquals(
            "https://example.com/.well-known/oauth-protected-resource",
            McpWorkflowDiscovery.extractResourceMetadataUrl(unquoted),
        )

        assertNull(McpWorkflowDiscovery.extractResourceMetadataUrl("""Bearer realm="api""""))
    }

    @Test
    fun extractDeclaredMcpUrl_acceptsSameOriginAndRejectsCrossOrigin() {
        val html = """<script>const endpoint = "https://vidogrid.net/mcp";</script>"""
        assertEquals(
            "https://vidogrid.net/mcp",
            McpWorkflowDiscovery.extractDeclaredMcpUrl(html, "https://vidogrid.net"),
        )

        val crossOriginHtml = """<a href="https://evil.example/mcp">MCP</a>"""
        assertNull(McpWorkflowDiscovery.extractDeclaredMcpUrl(crossOriginHtml, "https://vidogrid.net"))
    }

    @Test
    fun computeS256Challenge_matchesRfc7636Vector() {
        // RFC 7636 Appendix B test vector
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val expected = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        assertEquals(expected, McpOAuthClient.computeS256Challenge(verifier))
    }

    @Test
    fun verifyStateConstantTime_strictlyValidatesCsrfState() {
        assertTrue(McpOAuthClient.verifyStateConstantTime("abc123_XYZ", "abc123_XYZ"))
        assertFalse(McpOAuthClient.verifyStateConstantTime("abc123_XYZ", "abc123_xyz"))
        assertFalse(McpOAuthClient.verifyStateConstantTime("abc123_XYZ", null))
        assertFalse(McpOAuthClient.verifyStateConstantTime("", ""))
    }

    @Test
    fun buildAuthorizationUrl_includesPkceAndResourceParams() {
        val url = McpOAuthClient.buildAuthorizationUrl(
            authorizationEndpoint = "https://vidogrid.net/oauth/authorize",
            clientId = "dyn-client-1",
            redirectUri = McpOAuthClient.REDIRECT_URI,
            state = "state-xyz",
            codeChallenge = "challenge-123",
            resourceUrl = "https://vidogrid.net/mcp",
            scope = "mcp:tools",
            loginHint = "CreatorUser",
        )
        assertTrue(url.startsWith("https://vidogrid.net/oauth/authorize?"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("client_id=dyn-client-1"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("code_challenge=challenge-123"))
        assertTrue(url.contains("resource=https%3A%2F%2Fvidogrid.net%2Fmcp"))
        assertTrue(url.contains("login_hint=CreatorUser"))
    }

    @Test
    fun extractJsonRpcEnvelope_parsesPlainJsonAndSseEventStream() {
        val plain = """{"jsonrpc":"2.0","id":1,"result":{"tools":[]}}"""
        assertNotNull(McpVideoExecutionClient.extractJsonRpcEnvelope(plain))

        val sse = """
            event: message
            data: {"jsonrpc":"2.0","method":"notifications/progress","params":{"progress":10}}

            event: message
            data: {"jsonrpc":"2.0","id":2,"result":{"content":[{"type":"text","text":"ok"}]}}
        """.trimIndent()
        val parsed = McpVideoExecutionClient.extractJsonRpcEnvelope(sse)
        assertNotNull(parsed)
        assertEquals("2", parsed!!.get("id").toString())
    }

    @Test
    fun parseCreditsInfo_extractsStructuredPlanCreditsAndResolution() {
        val raw = """{"plan":"Free","remaining_credits":120,"max_resolution":"720p"}"""
        val (plan, credits, limit) = McpVideoExecutionClient.parseCreditsInfo(raw)
        assertEquals("Free", plan)
        assertEquals(120, credits)
        assertEquals("720p", limit)

        val textFallback = "Account balance: 45 credits remaining"
        val (_, fallbackCredits, _) = McpVideoExecutionClient.parseCreditsInfo(textFallback)
        assertEquals(45, fallbackCredits)
    }

    @Test
    fun parseModels_filtersImageModelsAndMapsVideoCapabilities() {
        val raw = """
            {
              "models": [
                {
                  "id": "img-gen-1",
                  "name": "Image Studio",
                  "type": "image"
                },
                {
                  "id": "vg-video-fast",
                  "name": "VidoGrid Fast",
                  "type": "video",
                  "durations": [5, 10],
                  "resolutions": ["720p"],
                  "aspect_ratios": ["16:9", "9:16"],
                  "supports_t2v": true,
                  "supports_i2v": true,
                  "supports_first_frame": true,
                  "max_reference_images": 3,
                  "credit_cost": 15,
                  "included": true
                },
                {
                  "id": "vg-video-pro",
                  "name": "VidoGrid Pro 4K",
                  "category": "video",
                  "included_in_plan": false
                }
              ]
            }
        """.trimIndent()

        val models = McpVideoExecutionClient.parseModels(raw, "VidoGrid")
        assertEquals(2, models.size)
        val fast = models[0]
        assertEquals("vg-video-fast", fast.id)
        assertEquals(ProviderType.MCP_OAUTH, fast.providerType)
        assertEquals(listOf(5, 10), fast.supportedDurationsSeconds)
        assertEquals(listOf("720p"), fast.supportedResolutions)
        assertEquals(listOf("16:9", "9:16"), fast.supportedAspectRatios)
        assertTrue(fast.supportsFirstFrame)
        assertEquals(3, fast.maxReferenceImages)
        assertEquals("15 credits", fast.availabilityStatus)

        assertEquals("Upgrade Required", models[1].availabilityStatus)
    }

    @Test
    fun parseTaskStatus_neverFabricatesProgressPercentWhenOmitted() {
        val runningRaw = """{"task_id":"task_987","status":"processing","status_detail":"Rendering frames"}"""
        assertEquals("task_987", McpVideoExecutionClient.extractTaskId(runningRaw))
        val running = McpVideoExecutionClient.parseTaskStatus(runningRaw)
        assertEquals(FilmStudioJobStatus.PROCESSING, running.status)
        assertNull(running.reportedProgressPercent)
        assertEquals("Rendering frames", running.statusDetail)

        val doneRaw = """{"task_id":"task_987","status":"completed","progress":100,"video_url":"https://cdn.vidogrid.net/out/task_987.mp4"}"""
        val done = McpVideoExecutionClient.parseTaskStatus(doneRaw)
        assertEquals(FilmStudioJobStatus.COMPLETED, done.status)
        assertEquals(100, done.reportedProgressPercent)
        assertEquals("https://cdn.vidogrid.net/out/task_987.mp4", done.videoUrl)

        val failedRaw = """{"task_id":"task_987","status":"failed","error":"Insufficient credits"}"""
        val failed = McpVideoExecutionClient.parseTaskStatus(failedRaw)
        assertEquals(FilmStudioJobStatus.FAILED, failed.status)
        assertEquals("Insufficient credits", failed.errorMessage)
    }
}
