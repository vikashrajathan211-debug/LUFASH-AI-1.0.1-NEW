package com.lufash.ai.filmstudio

import com.lufash.ai.filmstudio.model.FilmStudioJobStatus
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.GenerationErrorCategory
import com.lufash.ai.filmstudio.model.LiveGenerationStage
import com.lufash.ai.filmstudio.model.LiveProcessingJob
import com.lufash.ai.filmstudio.model.ModelAvailabilityState
import com.lufash.ai.filmstudio.model.ProviderType
import com.lufash.ai.filmstudio.model.defaultScanStages
import com.lufash.ai.filmstudio.network.LiveMirrorEngine
import com.lufash.ai.filmstudio.network.McpVideoExecutionClient
import com.lufash.ai.filmstudio.network.ModelRegistryEngine
import com.lufash.ai.filmstudio.network.ModelTimingManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ControllerAndLiveMirrorTest {

    private fun sampleModel(
        id: String,
        name: String,
        version: String = "",
        t2v: Boolean = true,
        i2v: Boolean = true,
        firstFrame: Boolean = false,
        maxRefs: Int = 1,
        availability: String = "Available",
    ) = FilmStudioModel(
        id = id,
        name = name,
        version = version,
        providerName = "VidoGrid",
        providerType = ProviderType.MCP_OAUTH,
        supportsTextToVideo = t2v,
        supportsImageToVideo = i2v,
        supportsFirstFrame = firstFrame,
        maxReferenceImages = maxRefs,
        availabilityStatus = availability,
    )

    @Test
    fun modelRegistry_containsAllTenRequestedFamilies() {
        val keys = ModelRegistryEngine.canonicalFamilies.map { it.key }.toSet()
        assertEquals(10, ModelRegistryEngine.canonicalFamilies.size)
        val expected = setOf(
            "veo",
            "grok_imagine_video_1_5",
            "grok_imagine_video_1_5_lite",
            "muse_ai",
            "muse_2",
            "bytedance",
            "kling",
            "black_forest_labs",
            "minimax",
            "happywan",
        )
        assertEquals(expected, keys)
    }

    @Test
    fun modelRegistry_distinguishesGrokAndMuseVersionsWithoutCollision() {
        val providerModels = listOf(
            sampleModel("grok-1.5-lite", "Grok Imagine Video 1.5 Lite", "1.5 Lite"),
            sampleModel("muse-2-vid", "Muse 2", "2.0"),
        )
        val resolved = ModelRegistryEngine.resolveRegistry(providerModels).associateBy { it.key }

        assertEquals(
            ModelAvailabilityState.UNAVAILABLE_ON_PROVIDER,
            resolved["grok_imagine_video_1_5"]?.availability,
        )
        assertEquals(
            ModelAvailabilityState.AVAILABLE_VERIFIED,
            resolved["grok_imagine_video_1_5_lite"]?.availability,
        )
        assertEquals("grok-1.5-lite", resolved["grok_imagine_video_1_5_lite"]?.matchedProviderModelId)

        assertEquals(
            ModelAvailabilityState.UNAVAILABLE_ON_PROVIDER,
            resolved["muse_ai"]?.availability,
        )
        assertEquals(
            ModelAvailabilityState.AVAILABLE_VERIFIED,
            resolved["muse_2"]?.availability,
        )
        assertEquals("muse-2-vid", resolved["muse_2"]?.matchedProviderModelId)
    }

    @Test
    fun modelRegistry_keepsBlackForestLabsImageOnlyUnlessVideoVerified() {
        val imageOnlyCatalog = listOf(
            sampleModel("flux-pro-1.1", "Black Forest Labs FLUX Pro", t2v = false, i2v = false, maxRefs = 0),
        )
        val resolvedImageOnly = ModelRegistryEngine.resolveRegistry(imageOnlyCatalog).associateBy { it.key }
        assertEquals(
            ModelAvailabilityState.IMAGE_ONLY_NOT_VIDEO,
            resolvedImageOnly["black_forest_labs"]?.availability,
        )

        val videoCatalog = listOf(
            sampleModel("bfl-flux-video", "FLUX Video Beta", t2v = true, i2v = true),
        )
        val resolvedVideo = ModelRegistryEngine.resolveRegistry(videoCatalog).associateBy { it.key }
        assertEquals(
            ModelAvailabilityState.AVAILABLE_VERIFIED,
            resolvedVideo["black_forest_labs"]?.availability,
        )
    }

    @Test
    fun validateModelForRouting_neverSilentlySubstitutesAndEnforcesCapabilities() {
        val grokLite = sampleModel("grok-1.5-lite", "Grok Imagine Video 1.5 Lite", "1.5 Lite", t2v = true, i2v = false, maxRefs = 0)
        val grokFull = sampleModel("grok-1.5", "Grok Imagine Video 1.5", "1.5")
        val proOnly = sampleModel("kling-pro", "Kling Pro", availability = "Upgrade Required")
        val bflImg = sampleModel("flux-schnell", "FLUX Schnell", t2v = false, i2v = false, maxRefs = 0)
        val liveCatalog = listOf(grokLite, proOnly, bflImg)

        // Requested model missing from catalog -> must fail instead of substituting grokLite
        assertTrue(ModelRegistryEngine.validateModelForRouting(grokFull, liveCatalog, false).isFailure)
        // Upgrade required -> fail
        assertTrue(ModelRegistryEngine.validateModelForRouting(proOnly, liveCatalog, false).isFailure)
        // Image-only BFL -> fail
        assertTrue(ModelRegistryEngine.validateModelForRouting(bflImg, liveCatalog, false).isFailure)
        // Text-only model requested for I2V -> fail
        assertTrue(ModelRegistryEngine.validateModelForRouting(grokLite, liveCatalog, requiresImageToVideo = true).isFailure)
        // Exact valid text-to-video match -> succeed
        val valid = ModelRegistryEngine.validateModelForRouting(grokLite, liveCatalog, requiresImageToVideo = false)
        assertTrue(valid.isSuccess)
        assertEquals("grok-1.5-lite", valid.getOrNull()?.id)
    }

    @Test
    fun modelTimingManager_prefersProviderEtaThenHistoricalThenUnavailable() {
        val emptyHistory = ModelTimingManager.resolveEstimate(
            providerEstimatedRemainingSeconds = null,
            modelId = "kling-2",
            modelVersion = "2.0",
            elapsedSeconds = 10,
            history = emptyMap(),
        )
        assertNull(emptyHistory.remainingSeconds)
        assertEquals("", emptyHistory.source)
        assertEquals("Time unavailable", emptyHistory.displayLabel)

        val earlyEstimate = ModelTimingManager.resolveEstimate(
            providerEstimatedRemainingSeconds = null,
            modelId = "kling-2",
            modelVersion = "2.0",
            elapsedSeconds = 2,
            history = emptyMap(),
        )
        assertNull(earlyEstimate.remainingSeconds)
        assertEquals("Calculating estimate", earlyEstimate.displayLabel)

        var history = ModelTimingManager.recordCompletedRun(emptyMap(), "kling-2", "2.0", 60, 1000L)
        history = ModelTimingManager.recordCompletedRun(history, "kling-2", "2.0", 120, 2000L)
        val key = ModelTimingManager.timingKey("kling-2", "2.0")
        assertEquals(2, history[key]?.sampleCount)
        assertEquals(90, history[key]?.averageDurationSeconds)
        assertEquals(60, history[key]?.minDurationSeconds)
        assertEquals(120, history[key]?.maxDurationSeconds)

        val fromHistory = ModelTimingManager.resolveEstimate(
            providerEstimatedRemainingSeconds = null,
            modelId = "kling-2",
            modelVersion = "2.0",
            elapsedSeconds = 30,
            history = history,
        )
        assertEquals(60, fromHistory.remainingSeconds)
        assertEquals("historical_estimate", fromHistory.source)
        assertTrue(fromHistory.displayLabel.contains("Approx. estimate"))

        val fromProvider = ModelTimingManager.resolveEstimate(
            providerEstimatedRemainingSeconds = 25,
            modelId = "kling-2",
            modelVersion = "2.0",
            elapsedSeconds = 30,
            history = history,
        )
        assertEquals(25, fromProvider.remainingSeconds)
        assertEquals("provider", fromProvider.source)
        assertTrue(fromProvider.displayLabel.contains("Est. remaining"))
    }

    @Test
    fun liveMirrorEngine_mapsStagesAndProtectsTerminalAndStaleUpdates() {
        assertEquals(
            LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO,
            LiveMirrorEngine.mapProviderStatusToStage(FilmStudioJobStatus.COMPLETED, "completed"),
        )
        assertEquals(
            LiveGenerationStage.FINALIZING,
            LiveMirrorEngine.mapProviderStatusToStage(FilmStudioJobStatus.PROCESSING, "encoding_finalizing"),
        )
        assertEquals(
            LiveGenerationStage.GENERATING,
            LiveMirrorEngine.mapProviderStatusToStage(FilmStudioJobStatus.PROCESSING, "rendering"),
        )
        assertEquals(
            LiveGenerationStage.TIMEOUT,
            LiveMirrorEngine.mapProviderStatusToStage(FilmStudioJobStatus.PROCESSING, "timed out"),
        )

        val baseJob = LiveProcessingJob(
            localId = "j1",
            remoteJobId = "r1",
            providerName = "VidoGrid",
            providerType = ProviderType.MCP_OAUTH,
            modelId = "kling-2",
            modelName = "Kling 2",
            prompt = "Cinematic sunrise",
            stage = LiveGenerationStage.GENERATING,
            reportedProgressPercent = 38,
            lastEventSequence = 5L,
            lastSyncedAtMillis = 5000L,
            startedAtMillis = 1000L,
        )

        // Older event sequence ignored
        val staleSeq = LiveMirrorEngine.applyIdempotentMirrorUpdate(
            current = baseJob,
            incomingStage = LiveGenerationStage.QUEUED,
            providerStatusRaw = "queued",
            stageDetail = "Stale",
            reportedProgressPercent = 12,
            estimatedRemainingSeconds = 60,
            etaSource = "provider",
            eventSequence = 4L,
            syncedAtMillis = 6000L,
        )
        assertEquals(38, staleSeq.reportedProgressPercent)
        assertEquals(LiveGenerationStage.GENERATING, staleSeq.stage)

        // Older timestamp ignored
        val staleTime = LiveMirrorEngine.applyIdempotentMirrorUpdate(
            current = baseJob,
            incomingStage = LiveGenerationStage.FINALIZING,
            providerStatusRaw = "finalizing",
            stageDetail = "Old clock",
            reportedProgressPercent = 92,
            estimatedRemainingSeconds = 5,
            etaSource = "provider",
            eventSequence = 6L,
            syncedAtMillis = 4000L,
        )
        assertEquals(38, staleTime.reportedProgressPercent)
        assertEquals(5L, staleTime.lastEventSequence)

        // Terminal VIDEO_READY never overwritten by late PROCESSING poll
        val readyJob = baseJob.copy(
            stage = LiveGenerationStage.VIDEO_READY,
            videoUrl = "https://cdn.vidogrid.net/out.mp4",
            videoRetrievalVerified = true,
            completedAtMillis = 9000L,
        )
        val ignored = LiveMirrorEngine.applyIdempotentMirrorUpdate(
            current = readyJob,
            incomingStage = LiveGenerationStage.PROCESSING_STARTED,
            providerStatusRaw = "processing",
            stageDetail = "Late poll",
            reportedProgressPercent = 67,
            estimatedRemainingSeconds = 20,
            etaSource = "provider",
            eventSequence = 10L,
            syncedAtMillis = 10000L,
        )
        assertEquals(LiveGenerationStage.VIDEO_READY, ignored.stage)
        assertTrue(readyJob.isVideoReadyForDownload)

        val unverifiedRetrieving = readyJob.copy(
            stage = LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO,
            videoRetrievalVerified = false,
        )
        assertFalse(unverifiedRetrieving.isVideoReadyForDownload)
        assertFalse(unverifiedRetrieving.isTerminal)
    }

    @Test
    fun liveMirrorEngine_classifiesErrorsAccurately() {
        assertEquals(
            GenerationErrorCategory.INVALID_CREDENTIALS,
            LiveMirrorEngine.classifyError(SecurityException("Token expired"), 401).category,
        )
        assertEquals(
            GenerationErrorCategory.MISSING_PERMISSIONS,
            LiveMirrorEngine.classifyError(IllegalStateException("Missing permission"), 403).category,
        )
        assertEquals(
            GenerationErrorCategory.RATE_LIMITED,
            LiveMirrorEngine.classifyError(IllegalStateException("Too many requests"), 429).category,
        )
        assertEquals(
            GenerationErrorCategory.VIDEO_URL_EXPIRED,
            LiveMirrorEngine.classifyError(IllegalStateException("Video link expired"), 410).category,
        )
        assertEquals(
            GenerationErrorCategory.UNSUPPORTED_IMAGE_FORMAT,
            LiveMirrorEngine.classifyError(IllegalArgumentException("Unsupported image format: image/bmp")).category,
        )
        assertEquals(
            GenerationErrorCategory.SERVER_ERROR,
            LiveMirrorEngine.classifyError(IllegalStateException("Bad gateway"), 502).category,
        )
        assertEquals(
            GenerationErrorCategory.NETWORK_INTERRUPTION,
            LiveMirrorEngine.classifyError(IOException("Unable to resolve host")).category,
        )
    }

    @Test
    fun parseTaskStatus_extractsRawStatusEtaSequenceAndPercentage() {
        val raw = """
            {
              "task_id": "vg_42",
              "status": "finalizing",
              "progress_percent": 92,
              "eta_seconds": 14,
              "sequence": 7,
              "status_detail": "Encoding MP4"
            }
        """.trimIndent()
        val parsed = McpVideoExecutionClient.parseTaskStatus(raw)
        assertEquals(FilmStudioJobStatus.PROCESSING, parsed.status)
        assertEquals("finalizing", parsed.providerStatusRaw)
        assertEquals(92, parsed.reportedProgressPercent)
        assertEquals(14, parsed.estimatedRemainingSeconds)
        assertEquals(7L, parsed.eventSequence)
        assertEquals("Encoding MP4", parsed.statusDetail)

        val successRaw = """{"task_id":"vg_42","status":"success","video_url":"https://cdn.vidogrid.net/vg_42.mp4"}"""
        val success = McpVideoExecutionClient.parseTaskStatus(successRaw)
        assertEquals(FilmStudioJobStatus.COMPLETED, success.status)
        assertEquals("success", success.providerStatusRaw)
        assertEquals("https://cdn.vidogrid.net/vg_42.mp4", success.videoUrl)
    }

    @Test
    fun defaultScanStages_hasExactNineDeepScannerStages() {
        val stages = defaultScanStages()
        assertEquals(9, stages.size)
        assertEquals(
            listOf(
                "Website Connection",
                "Account Authorization Verification",
                "Website Capability Discovery",
                "Model Discovery",
                "Model Settings Discovery",
                "Generation Integration Verification",
                "Live Status Verification",
                "Video Retrieval Verification",
                "Integration Readiness Report",
            ),
            stages.map { it.title },
        )
    }
}
