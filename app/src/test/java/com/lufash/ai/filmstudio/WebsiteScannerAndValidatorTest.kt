package com.lufash.ai.filmstudio

import com.lufash.ai.filmstudio.model.FeatureSupportStatus
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.ProviderType
import com.lufash.ai.filmstudio.model.WebsiteAuthVerificationState
import com.lufash.ai.filmstudio.model.WebsiteIntegrationMethod
import com.lufash.ai.filmstudio.model.WebsiteModelCapability
import com.lufash.ai.filmstudio.network.UrlSecurityValidator
import com.lufash.ai.filmstudio.network.UrlValidationResult
import com.lufash.ai.filmstudio.network.WebsiteHtmlAnalyzer
import com.lufash.ai.network.ConnectivitySnapshot
import com.lufash.ai.network.NetworkTransportType
import com.lufash.ai.network.OnlineConnectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebsiteScannerAndValidatorTest {

    @Test
    fun validateHttpsUrl_normalizesBareDomainAndPreservesShareQuery() {
        val bare = UrlSecurityValidator.validateHttpsUrl("example.com/studio")
        assertTrue(bare is UrlValidationResult.Valid)
        assertEquals("https://example.com/studio", (bare as UrlValidationResult.Valid).fullUrl)

        val share = UrlSecurityValidator.validateHttpsUrl("https://video.example.org/share?id=AbC123&mode=ref")
        assertTrue(share is UrlValidationResult.Valid)
        val validShare = share as UrlValidationResult.Valid
        assertEquals("video.example.org", validShare.host)
        assertEquals("https://video.example.org/share?id=AbC123&mode=ref", validShare.fullUrl)
    }

    @Test
    fun validateHttpsUrl_blocksUnsafeSchemesLocalhostAndCredentials() {
        assertTrue(UrlSecurityValidator.validateHttpsUrl("http://example.com") is UrlValidationResult.Invalid)
        assertTrue(UrlSecurityValidator.validateHttpsUrl("javascript:alert(1)") is UrlValidationResult.Invalid)
        assertTrue(UrlSecurityValidator.validateHttpsUrl("https://localhost/app") is UrlValidationResult.Invalid)
        assertTrue(UrlSecurityValidator.validateHttpsUrl("https://127.0.0.1/test") is UrlValidationResult.Invalid)
        assertTrue(UrlSecurityValidator.validateHttpsUrl("https://169.254.169.254/latest") is UrlValidationResult.Invalid)
        assertTrue(UrlSecurityValidator.validateHttpsUrl("https://user:pass@example.com") is UrlValidationResult.Invalid)
    }

    @Test
    fun htmlAnalyzer_detectsMetadataAndDoesNotInventAbsentFeatures() {
        val html = """
            <html>
              <head>
                <meta property="og:site_name" content="CinemaGen Studio" />
                <meta name="description" content="Create AI text-to-video scenes with reference images." />
                <title>CinemaGen Studio | Home</title>
              </head>
              <body>
                <a href="https://cinemagen.example/docs">API Docs</a>
                <a href="/pricing">Pricing</a>
              </body>
            </html>
        """.trimIndent()

        val report = WebsiteHtmlAnalyzer.analyzePublicWebsiteResponse(
            originalUrl = "https://cinemagen.example",
            finalUrl = "https://cinemagen.example",
            redirectChain = emptyList(),
            statusCode = 200,
            headers = emptyMap(),
            body = html,
            contentType = "text/html; charset=utf-8",
        )

        assertEquals("CinemaGen Studio", report.websiteName)
        assertEquals(WebsiteIntegrationMethod.NO_AUTHORIZED_API, report.integrationMethod)
        assertTrue(report.publicScanAllowed)
        assertTrue(report.documentationUrls.any { it.contains("/docs") })

        val t2v = report.features.first { it.id == "text_to_video" }
        assertEquals(FeatureSupportStatus.REQUIRES_LOGIN_SESSION, t2v.status)

        val keyframes = report.features.first { it.id == "first_last_frame" }
        assertEquals(FeatureSupportStatus.NOT_DETECTED, keyframes.status)
    }

    @Test
    fun htmlAnalyzer_detectsBotProtectionAndEmbeddingBlockHonesty() {
        val challengeHtml = "<html><title>Just a moment...</title><body>Checking your browser cf-turnstile</body></html>"
        val report = WebsiteHtmlAnalyzer.analyzePublicWebsiteResponse(
            originalUrl = "https://protected.example",
            finalUrl = "https://protected.example",
            redirectChain = emptyList(),
            statusCode = 403,
            headers = mapOf(
                "cf-ray" to "12345abc",
                "x-frame-options" to "DENY",
            ),
            body = challengeHtml,
            contentType = "text/html",
        )

        assertTrue(report.botProtectionDetected)
        assertFalse(report.publicScanAllowed)
        assertFalse(report.embedsInWebViewAllowed)
        assertEquals(WebsiteAuthVerificationState.BLOCKED_BY_SITE, report.authVerificationState)
        assertEquals(WebsiteIntegrationMethod.NO_AUTHORIZED_API, report.integrationMethod)
    }

    @Test
    fun htmlAnalyzer_computesRescanDiffAccurately() {
        val previous = WebsiteHtmlAnalyzer.analyzePublicWebsiteResponse(
            originalUrl = "https://studio.example",
            finalUrl = "https://studio.example",
            redirectChain = emptyList(),
            statusCode = 200,
            headers = emptyMap(),
            body = "<html><title>Studio</title><body>text-to-video</body></html>",
            contentType = "text/html",
            openApiModels = emptyList(),
        )
        val current = WebsiteHtmlAnalyzer.analyzePublicWebsiteResponse(
            originalUrl = "https://studio.example",
            finalUrl = "https://studio.example",
            redirectChain = emptyList(),
            statusCode = 200,
            headers = emptyMap(),
            body = "<html><title>Studio</title><body>text-to-video image-to-video first frame last frame</body></html>",
            contentType = "text/html",
            openApiSpecUrl = "https://studio.example/openapi.json",
            openApiModels = listOf(
                WebsiteModelCapability(
                    id = "model_v2",
                    name = "Cinema v2",
                    isVerifiedFromPublicSpec = true,
                    maxReferenceImages = 5,
                )
            ),
        )

        val diff = WebsiteHtmlAnalyzer.computeScanDiff(previous, current)
        assertNotNull(diff)
        assertTrue(diff!!.hasChanges)
        assertTrue(diff.addedModels.contains("Cinema v2"))
        assertNotNull(diff.referenceLimitChanged)
        assertTrue(diff.changedFeatures.isNotEmpty())
    }

    @Test
    fun connectivitySnapshot_resolvesAllRequiredOnlineStates() {
        val offline = ConnectivitySnapshot(hasInternet = false, transport = NetworkTransportType.NONE)
        assertEquals(OnlineConnectionState.INTERNET_UNAVAILABLE, offline.resolveAppState(isWebsiteConnected = true))

        val onlineWifi = ConnectivitySnapshot(hasInternet = true, isValidated = true, transport = NetworkTransportType.WIFI)
        assertEquals(OnlineConnectionState.CONNECTING, onlineWifi.resolveAppState(isWebsiteConnected = true, isConnecting = true))
        assertEquals(OnlineConnectionState.WEBSITE_CONNECTION_REQUIRED, onlineWifi.resolveAppState(isWebsiteConnected = false))
        assertEquals(OnlineConnectionState.SERVER_UNAVAILABLE, onlineWifi.resolveAppState(isWebsiteConnected = true, isWebsiteReachable = false))
        assertEquals(OnlineConnectionState.ONLINE, onlineWifi.resolveAppState(isWebsiteConnected = true, isWebsiteReachable = true))
    }

    @Test
    fun htmlAnalyzer_computesModelCatalogDiffAccurately() {
        val oldModelKeep = FilmStudioModel(
            id = "m_keep",
            name = "Keep v1",
            version = "1",
            providerName = "Test API",
            providerType = ProviderType.OPENAI_COMPAT,
            maxReferenceImages = 2,
            supportedDurationsSeconds = listOf(5),
        )
        val oldModelRemoved = FilmStudioModel(
            id = "m_old",
            name = "Deprecated Model",
            version = "1",
            providerName = "Test API",
            providerType = ProviderType.OPENAI_COMPAT,
        )
        val newModelUpdated = oldModelKeep.copy(maxReferenceImages = 4, supportedDurationsSeconds = listOf(5, 10))
        val newModelAdded = FilmStudioModel(
            id = "m_new",
            name = "Cinema Ultra",
            version = "2",
            providerName = "Test API",
            providerType = ProviderType.OPENAI_COMPAT,
        )

        val diff = WebsiteHtmlAnalyzer.computeModelCatalogDiff(
            previousModels = listOf(oldModelKeep, oldModelRemoved),
            currentModels = listOf(newModelUpdated, newModelAdded),
            comparedAgainstMillis = 12345L,
        )

        assertNotNull(diff)
        assertTrue(diff!!.hasChanges)
        assertEquals(listOf("Cinema Ultra"), diff.addedModels)
        assertEquals(listOf("Deprecated Model"), diff.removedModels)
        assertEquals(listOf("Keep v1"), diff.changedModels)
    }
}
