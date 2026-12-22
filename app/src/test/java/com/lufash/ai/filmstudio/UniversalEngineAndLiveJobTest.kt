package com.lufash.ai.filmstudio

import com.lufash.ai.filmstudio.model.DetectedWebsiteFeature
import com.lufash.ai.filmstudio.model.FeatureClassification
import com.lufash.ai.filmstudio.model.FeatureRegistryEntry
import com.lufash.ai.filmstudio.model.FeatureSupportStatus
import com.lufash.ai.filmstudio.model.FeatureUiType
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.LiveGenerationStage
import com.lufash.ai.filmstudio.model.LiveProcessingJob
import com.lufash.ai.filmstudio.model.LiveScanState
import com.lufash.ai.filmstudio.model.ProviderType
import com.lufash.ai.filmstudio.model.WebsiteCompatibilityReport
import com.lufash.ai.filmstudio.model.WebsiteFeatureCategory
import com.lufash.ai.filmstudio.model.WebsiteIntegrationMethod
import com.lufash.ai.filmstudio.network.RealTimeJobTracker
import com.lufash.ai.filmstudio.network.UniversalFeatureRegistryEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalEngineAndLiveJobTest {

    @Test
    fun detectPlatformType_identifiesCommonPlatforms() {
        assertEquals(
            "OpenAPI / REST AI Platform",
            UniversalFeatureRegistryEngine.detectPlatformType(emptyMap(), "<html></html>", "https://api.example.com/openapi.json"),
        )
        assertEquals(
            "Next.js Web Application",
            UniversalFeatureRegistryEngine.detectPlatformType(emptyMap(), "<script id=\"__NEXT_DATA__\"></script>", ""),
        )
        assertEquals(
            "Gradio AI Interface",
            UniversalFeatureRegistryEngine.detectPlatformType(emptyMap(), "<gradio-app></gradio-app>", ""),
        )
        assertEquals(
            "WordPress Website",
            UniversalFeatureRegistryEngine.detectPlatformType(emptyMap(), "<link href=\"/wp-content/style.css\" />", ""),
        )
    }

    @Test
    fun deduplicateFeatures_keepsHighestPriorityAndNormalizesIds() {
        val dup1 = FeatureRegistryEntry(
            id = "Text To Video",
            name = "Text to Video",
            description = "Unverified",
            uiType = FeatureUiType.PROMPT_VIDEO_STUDIO,
            classification = FeatureClassification.AUTHENTICATION_REQUIRED,
        )
        val dup2 = FeatureRegistryEntry(
            id = "text_to_video",
            name = "Text to Video",
            description = "Verified OpenAPI",
            uiType = FeatureUiType.PROMPT_VIDEO_STUDIO,
            classification = FeatureClassification.FULLY_INTEGRATABLE,
        )
        val result = UniversalFeatureRegistryEngine.deduplicateFeatures(listOf(dup1, dup2))
        assertEquals(1, result.size)
        assertEquals("text_to_video", result.first().id)
        assertEquals(FeatureClassification.FULLY_INTEGRATABLE, result.first().classification)
    }

    @Test
    fun buildProfile_honestlyClassifiesWithoutPublicSpec() {
        val report = WebsiteCompatibilityReport(
            websiteUrl = "https://example.com",
            resolvedUrl = "https://example.com",
            host = "example.com",
            websiteName = "Example Video Studio",
            authRequired = true,
            embedsInWebViewAllowed = true,
            features = listOf(
                DetectedWebsiteFeature(
                    id = "text_to_video",
                    title = "Text to Video",
                    category = WebsiteFeatureCategory.VIDEO_GENERATION,
                    status = FeatureSupportStatus.REQUIRES_LOGIN_SESSION,
                    detail = "Sign in to access.",
                ),
                DetectedWebsiteFeature(
                    id = "projects_download",
                    title = "Projects",
                    category = WebsiteFeatureCategory.PROJECTS_HISTORY,
                    status = FeatureSupportStatus.NOT_DETECTED,
                    detail = "Not exposed publicly.",
                ),
            ),
        )
        val profile = UniversalFeatureRegistryEngine.buildProfile(
            report = report,
            headers = emptyMap(),
            homeBody = "<html></html>",
            analyzedPages = listOf("https://example.com"),
        )
        // Must NEVER invent FULLY_INTEGRATABLE features without verified public spec/docs
        assertEquals(0, profile.fullyIntegratedCount)
        assertEquals(1, profile.partiallySupportedCount)
        assertEquals(1, profile.browserOnlyCount)
        assertEquals(1, profile.unsupportedCount)
        assertEquals(1, profile.pagesAnalyzedCount)
        val apiNotice = profile.featureRegistry.firstOrNull { it.id == "native_api_requirement" }
        assertTrue(apiNotice != null)
        assertEquals(WebsiteIntegrationMethod.NO_AUTHORIZED_API, apiNotice!!.executionMethod)
    }

    @Test
    fun filmStudioModel_resolvedCategoryMapsCapabilitiesAccurately() {
        val base = FilmStudioModel(
            id = "m",
            name = "Model",
            version = "1",
            providerName = "API",
            providerType = ProviderType.OPENAI_COMPAT,
        )
        assertEquals("Keyframes", base.copy(supportsFirstFrame = true, supportsLastFrame = true).resolvedCategory)
        assertEquals("Text & Image to Video", base.copy(supportsTextToVideo = true, supportsImageToVideo = true).resolvedCategory)
        assertEquals("Image-to-Video", base.copy(supportsTextToVideo = false, supportsImageToVideo = true).resolvedCategory)
        assertEquals("Text-to-Video", base.copy(supportsTextToVideo = true, supportsImageToVideo = false).resolvedCategory)
        assertEquals("Other", base.copy(supportsTextToVideo = false, supportsImageToVideo = false).resolvedCategory)
        assertEquals("Custom Cat", base.copy(category = "Custom Cat").resolvedCategory)
    }

    @Test
    fun realTimeJobTracker_formatsElapsedAndOptionalEtaAccurately() {
        assertEquals("00:00", RealTimeJobTracker.formatElapsed(10_000L, 10_000L))
        assertEquals("01:05", RealTimeJobTracker.formatElapsed(1_000L, 66_000L))
        assertEquals("1:02:03", RealTimeJobTracker.formatElapsed(1_000L, 3_724_000L))
        assertNull(RealTimeJobTracker.formatRemainingSeconds(null))
        assertNull(RealTimeJobTracker.formatRemainingSeconds(-5))
        assertEquals("45s remaining", RealTimeJobTracker.formatRemainingSeconds(45))
        assertEquals("2m 5s remaining", RealTimeJobTracker.formatRemainingSeconds(125))
    }

    @Test
    fun cancelStateMachine_preventsPrematureCancelAndSupportsRetry() {
        val initial = LiveProcessingJob(
            localId = "job_1",
            remoteJobId = "rem_123",
            providerName = "Runway",
            providerType = ProviderType.RUNWAY,
            modelId = "gen4_turbo",
            modelName = "Gen-4 Turbo",
            prompt = "Neon rainy alley",
            stage = LiveGenerationStage.RENDERING,
            startedAtMillis = 1_000L,
        )

        // Begin cancel -> MUST NOT set CANCELLED before confirmation
        val requested = RealTimeJobTracker.beginCancelRequest(initial)
        assertEquals(LiveGenerationStage.CANCEL_REQUESTED, requested.stage)
        assertTrue(requested.cancelRequested)
        assertFalse(requested.isTerminal)

        // Duplicate click must be ignored
        val duplicate = RealTimeJobTracker.beginCancelRequest(requested)
        assertEquals(requested, duplicate)

        // Cancel failure allows retry cleanly
        val failed = RealTimeJobTracker.applyCancelFailure(requested, "HTTP 500")
        assertEquals(LiveGenerationStage.CANCEL_FAILED, failed.stage)
        assertFalse(failed.cancelRequested)
        assertFalse(failed.isTerminal)

        // Cancel unavailable marks unsupported honestly
        val unavailable = RealTimeJobTracker.applyCancelUnavailable(requested)
        assertEquals(LiveGenerationStage.CANCEL_UNAVAILABLE, unavailable.stage)
        assertFalse(unavailable.cancelSupported)

        // Confirmed cancellation marks terminal CANCELLED with timestamp
        val confirmed = RealTimeJobTracker.applyConfirmedCancellation(requested, nowMillis = 15_000L)
        assertEquals(LiveGenerationStage.CANCELLED, confirmed.stage)
        assertTrue(confirmed.isTerminal)
        assertEquals(15_000L, confirmed.completedAtMillis)
    }

    @Test
    fun liveScanState_usesRealZeroDefaultCounters() {
        val state = LiveScanState()
        assertFalse(state.isScanning)
        assertEquals(0, state.pagesAnalyzedCount)
        assertEquals(0, state.modulesDiscoveredCount)
        assertEquals(0, state.modelsDiscoveredCount)
        assertEquals(0, state.featuresRecreatedCount)
        assertEquals(0, state.unsupportedFeaturesCount)
        assertEquals(0, state.scanErrorCount)
    }
}
