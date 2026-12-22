package com.lufash.ai.filmstudio

import com.lufash.ai.filmstudio.model.ProviderType
import com.lufash.ai.filmstudio.network.ProviderAdapterFactory
import com.lufash.ai.filmstudio.network.VidoGridMcpAdapter
import com.lufash.ai.filmstudio.network.VidoGridOAuthClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VidoGridOAuthAndMcpTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun pkceS256_matchesRfc7636VectorAndGeneratesUniqueValues() {
        // RFC 7636 Appendix B official test vector
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val expectedChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        assertEquals(expectedChallenge, VidoGridOAuthClient.computeS256CodeChallenge(verifier))

        val v1 = VidoGridOAuthClient.generateCodeVerifier()
        val v2 = VidoGridOAuthClient.generateCodeVerifier()
        assertTrue(v1.length in 43..128)
        assertNotEquals(v1, v2)
        assertNotEquals(VidoGridOAuthClient.generateState(), VidoGridOAuthClient.generateState())
    }

    @Test
    fun extractResourceMetadataUrl_parsesWwwAuthenticateHeader() {
        val header = """Bearer realm="vidogrid", resource_metadata="https://vidogrid.net/.well-known/oauth-protected-resource/mcp""""
        assertEquals(
            "https://vidogrid.net/.well-known/oauth-protected-resource/mcp",
            VidoGridOAuthClient.extractResourceMetadataUrl(header),
        )
        assertNull(VidoGridOAuthClient.extractResourceMetadataUrl("Bearer realm=\"other\""))
        assertNull(VidoGridOAuthClient.extractResourceMetadataUrl(null))
    }

    @Test
    fun resolveProviderType_recognizesOfficialVidoGridDomains() {
        assertEquals(ProviderType.VIDOGRID_MCP, ProviderAdapterFactory.resolveProviderType("https://vidogrid.net", ""))
        assertEquals(ProviderType.VIDOGRID_MCP, ProviderAdapterFactory.resolveProviderType("https://vidogrid.ai/studio", ""))
        assertEquals(ProviderType.VIDOGRID_MCP, ProviderAdapterFactory.resolveProviderType("https://vidogrid.org", ""))
        assertEquals(ProviderType.CUSTOM_PROXY, ProviderAdapterFactory.resolveProviderType("https://vidogrid.net", "https://proxy.example.com"))
    }

    @Test
    fun unwrapSseOrJson_handlesBothPlainJsonAndEventStream() {
        val plain = """{"jsonrpc":"2.0","id":1,"result":{"ok":true}}"""
        assertEquals(plain, VidoGridMcpAdapter.unwrapSseOrJson(plain))

        val sse = """
            event: message
            data: {"jsonrpc":"2.0","id":2,"result":{"credits":81}}
        """.trimIndent()
        assertEquals("""{"jsonrpc":"2.0","id":2,"result":{"credits":81}}""", VidoGridMcpAdapter.unwrapSseOrJson(sse))
    }

    @Test
    fun parseCreditsInfo_readsStructuredJsonAndPlainText() {
        val jsonCredits = json.parseToJsonElement(
            """{"plan":"Free Plan","remaining_credits":81,"max_resolution":"720p"}"""
        ).jsonObject
        val parsed = VidoGridMcpAdapter.parseCreditsInfo(jsonCredits, "")
        assertEquals("Free Plan", parsed.planName)
        assertEquals(81, parsed.remainingCredits)
        assertEquals("720p", parsed.resolutionLimit)

        val textParsed = VidoGridMcpAdapter.parseCreditsInfo(null, "You are on the Free plan with 25 remaining credits.")
        assertEquals("Free Plan", textParsed.planName)
        assertEquals(25, textParsed.remainingCredits)
    }

    @Test
    fun parseVidoGridModels_filtersVideoModelsAndPreservesCapabilities() {
        val payload = json.parseToJsonElement(
            """
            {
              "models": [
                {
                  "id": "veo-3-1-fast",
                  "name": "Veo 3.1 Fast",
                  "type": "video",
                  "is_free": false,
                  "credit_cost": 20,
                  "durations": [5, 8],
                  "resolutions": ["720p", "1080p"],
                  "aspect_ratios": ["16:9", "9:16"],
                  "supports_text_to_video": true,
                  "supports_image_to_video": true,
                  "supports_first_frame": true,
                  "supports_last_frame": true
                },
                {
                  "id": "free-clip-lite",
                  "name": "Free Clip Lite",
                  "type": "video",
                  "is_free": true,
                  "durations": [5],
                  "resolutions": ["720p"]
                },
                {
                  "id": "nano-banana-img",
                  "name": "Nano Banana Image",
                  "type": "image"
                }
              ]
            }
            """.trimIndent()
        )
        val models = VidoGridMcpAdapter.parseVidoGridModels(payload)
        assertEquals(2, models.size)

        val veo = models.first { it.id == "veo-3-1-fast" }
        assertEquals("20 credits", veo.availabilityStatus)
        assertEquals(listOf(5, 8), veo.supportedDurationsSeconds)
        assertEquals(listOf("720p", "1080p"), veo.supportedResolutions)
        assertEquals("Keyframes", veo.resolvedCategory)
        assertEquals(ProviderType.VIDOGRID_MCP, veo.providerType)

        val free = models.first { it.id == "free-clip-lite" }
        assertEquals("Free on Plan", free.availabilityStatus)
    }
}
