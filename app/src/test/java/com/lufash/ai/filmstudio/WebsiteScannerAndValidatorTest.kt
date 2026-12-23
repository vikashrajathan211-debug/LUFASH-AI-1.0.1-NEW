package com.lufash.ai.filmstudio

import com.lufash.ai.filmstudio.model.FeatureSupportStatus
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.ModelAvailabilityState
import com.lufash.ai.filmstudio.model.ProviderType
import com.lufash.ai.filmstudio.model.SixStageStatus
import com.lufash.ai.filmstudio.model.VerificationStatus
import com.lufash.ai.filmstudio.model.WebsiteAuthVerificationState
import com.lufash.ai.filmstudio.model.WebsiteIntegrationMethod
import com.lufash.ai.filmstudio.model.WebsiteModelCapability
import com.lufash.ai.filmstudio.network.ConnectionAndMediaVerifier
import com.lufash.ai.filmstudio.network.ModelRegistryEngine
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

    @Test
    fun htmlAnalyzer_detectsJavaScriptOnlyShell() {
        val spaHtml = """
            <!doctype html>
            <html>
              <head><title>App</title><script src="/assets/index.js"></script></head>
              <body><div id="root"></div><noscript>Please enable JavaScript to continue.</noscript></body>
            </html>
        """.trimIndent()
        assertTrue(WebsiteHtmlAnalyzer.detectJavaScriptOnlyShell(spaHtml))

        val richHtml = "<html><body>" + "AI video studio model selector duration 5s 10s resolution 1080p aspect ratio 16:9. ".repeat(20) + "</body></html>"
        assertFalse(WebsiteHtmlAnalyzer.detectJavaScriptOnlyShell(richHtml))
    }

    @Test
    fun htmlAnalyzer_extractsPublicModelsWithoutInventingSettings() {
        val html = """
            <html>
              <body>
                <select name="video_model">
                  <option value="seedance-2.0">Seedance 2.0</option>
                  <option value="kling-pro">Kling Pro</option>
                </select>
                <div data-model="Veo Lite"></div>
              </body>
            </html>
        """.trimIndent()
        val extracted = WebsiteHtmlAnalyzer.extractPublicModelsFromHtml(html)
        assertTrue(extracted.any { it.name == "Seedance 2.0" })
        assertTrue(extracted.any { it.name == "Kling Pro" })
        assertTrue(extracted.any { it.name == "Veo Lite" })

        val bareModel = extracted.first { it.name == "Seedance 2.0" }
        assertFalse(bareModel.featureInfoAvailable)
        assertTrue(bareModel.supportedDurationsSeconds.isEmpty())
        assertTrue(bareModel.supportedResolutions.isEmpty())
        assertTrue(bareModel.supportedAspectRatios.isEmpty())
        assertEquals("Feature information unavailable", bareModel.inspectionLimitation)
    }

    @Test
    fun modelRegistry_marksPublicScannerModelsAsNotVerified() {
        val publicModel = FilmStudioModel(
            id = "veo_public",
            name = "Veo 3.1",
            version = "3.1",
            providerName = "Example Site",
            providerType = ProviderType.PUBLIC_SCANNER,
            availabilityStatus = "Not Verified",
            featureInfoAvailable = false,
            inspectionLimitation = "Feature information unavailable",
        )
        val registry = ModelRegistryEngine.resolveRegistry(listOf(publicModel))
        val entry = registry.first { it.key == "veo" }
        assertEquals(ModelAvailabilityState.NOT_VERIFIED, entry.availability)
        assertTrue(entry.statusNote.contains("Feature information unavailable"))
    }

    @Test
    fun connectionVerifier_formatsResolutionAndAspectRatioLabels() {
        assertEquals("4K (3840x2160)", ConnectionAndMediaVerifier.formatResolutionLabel(3840, 2160))
        assertEquals("1080p", ConnectionAndMediaVerifier.formatResolutionLabel(1920, 1080))
        assertEquals("720p", ConnectionAndMediaVerifier.formatResolutionLabel(720, 1280))
        assertEquals("480p", ConnectionAndMediaVerifier.formatResolutionLabel(854, 480))
        assertEquals("16:9", ConnectionAndMediaVerifier.formatAspectRatioLabel(1920, 1080))
        assertEquals("9:16", ConnectionAndMediaVerifier.formatAspectRatioLabel(720, 1280))
        assertEquals("1:1", ConnectionAndMediaVerifier.formatAspectRatioLabel(1080, 1080))
    }

    @Test
    fun verificationStatusAndSixStages_matchExactRequiredLabels() {
        val labels = VerificationStatus.entries.map { it.label }
        assertEquals(
            listOf(
                "Verified",
                "Not Verified",
                "Connection Failed",
                "Permission Required",
                "External Browser Required",
                "Provider Unavailable",
            ),
            labels,
        )
        val stages = SixStageStatus().asList()
        assertEquals(6, stages.size)
        assertEquals((1..6).toList(), stages.map { it.stageNumber })
    }
}
