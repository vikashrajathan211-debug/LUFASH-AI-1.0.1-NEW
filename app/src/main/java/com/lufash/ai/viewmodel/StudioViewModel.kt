package com.lufash.ai.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lufash.ai.data.DeviceScanner
import com.lufash.ai.data.LocalStudioStore
import com.lufash.ai.data.VideoModels
import com.lufash.ai.model.CinemaModeConfig
import com.lufash.ai.model.DeviceCompatibilityReport
import com.lufash.ai.model.GenerationCheckpoint
import com.lufash.ai.model.GenerationModeId
import com.lufash.ai.model.GenerationUiState
import com.lufash.ai.model.InstalledLocalModelRecord
import com.lufash.ai.model.JobStatus
import com.lufash.ai.model.LocalVideoVerificationResult
import com.lufash.ai.model.ModeDraftState
import com.lufash.ai.model.PerformanceProfileId
import com.lufash.ai.model.PipelineStageId
import com.lufash.ai.model.ReferenceImageItem
import com.lufash.ai.model.ReferenceRole
import com.lufash.ai.model.VideoAspectRatio
import com.lufash.ai.model.VideoCreation
import com.lufash.ai.model.VideoGenerationJob
import com.lufash.ai.model.VideoQuality
import com.lufash.ai.model.VideoResolution
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class StudioUiState(
    val guestId: String = "",
    val selectedEngineId: String = VideoModels.ENGINE_MOBILE_ID,
    val activeLocalModelId: String = "sd15_animatediff_q4_vulkan",
    val activeMode: GenerationModeId = GenerationModeId.TEXT_TO_VIDEO,
    val drafts: Map<GenerationModeId, ModeDraftState> = GenerationModeId.entries.associateWith { ModeDraftState() },
    val durationSeconds: Int = 5,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.RATIO_16_9,
    val resolution: VideoResolution = VideoResolution.RES_480P,
    val performanceProfile: PerformanceProfileId = PerformanceProfileId.BALANCED,
    val longGenerationMode: Boolean = false,
    val lastCheckpoint: GenerationCheckpoint? = null,
    val cinemaConfig: CinemaModeConfig = CinemaModeConfig(),
    val compatibilityReport: DeviceCompatibilityReport? = null,
    val scanningDevice: Boolean = false,
    val creations: List<VideoCreation> = emptyList(),
    val jobs: List<VideoGenerationJob> = emptyList(),
    val installedModels: Map<String, InstalledLocalModelRecord> = emptyMap(),
    val hashingModelId: String? = null,
    val verifyingMp4: Boolean = false,
    val mp4VerificationResult: LocalVideoVerificationResult? = null,
    val previewCreationId: String? = null,
    val generationState: GenerationUiState = GenerationUiState.Idle,
    val isBackgrounded: Boolean = false,
    val toastMessage: String? = null,
) {
    val activeDraft: ModeDraftState
        get() = drafts[activeMode] ?: ModeDraftState()

    val previewCreation: VideoCreation?
        get() = creations.firstOrNull { it.id == previewCreationId }
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val store = LocalStudioStore(application)
    private var pipelineJob: Job? = null
    private var toastJob: Job? = null

    private val _uiState = MutableStateFlow(
        StudioUiState(
            guestId = store.getOrCreateGuestId(),
            activeLocalModelId = store.getActiveLocalModelId(),
            performanceProfile = store.getPerformanceProfile(),
            longGenerationMode = store.getLongGenerationMode(),
            lastCheckpoint = store.loadLastCheckpoint(),
            creations = store.loadCreations(),
            jobs = store.loadJobs(),
            installedModels = store.loadInstalledLocalModels(),
        )
    )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        runDeviceScan()
    }

    fun formatShortGuestId(id: String): String = store.formatShortGuestId(id)

    fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            delay(3600L)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    fun dismissToast() {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun runDeviceScan() {
        if (_uiState.value.scanningDevice) return
        viewModelScope.launch {
            _uiState.update { it.copy(scanningDevice = true) }
            try {
                val report = DeviceScanner.scanDevice(getApplication())
                _uiState.update { it.copy(compatibilityReport = report, scanningDevice = false) }
            } catch (_: Throwable) {
                _uiState.update { it.copy(scanningDevice = false) }
                showToast("Could not complete local hardware scan.")
            }
        }
    }

    fun selectActiveLocalModel(modelId: String) {
        store.setActiveLocalModelId(modelId)
        val spec = VideoModels.findLocalModel(modelId)
        _uiState.update { state ->
            val nextMode = if (state.activeMode in spec.supportedModes) state.activeMode else spec.supportedModes.first()
            val nextDur = if (state.durationSeconds in spec.supportedDurations) state.durationSeconds else spec.supportedDurations.firstOrNull() ?: 5
            val nextRes = if (state.resolution in spec.supportedResolutions) state.resolution else spec.supportedResolutions.firstOrNull() ?: VideoResolution.RES_480P
            state.copy(
                activeLocalModelId = modelId,
                activeMode = nextMode,
                durationSeconds = nextDur,
                resolution = nextRes,
            )
        }
        showToast("Target model set to ${spec.displayName}.")
    }

    fun selectMode(mode: GenerationModeId) {
        _uiState.update { it.copy(activeMode = mode) }
    }

    fun updateDraft(updater: (ModeDraftState) -> ModeDraftState) {
        _uiState.update { state ->
            val current = state.drafts[state.activeMode] ?: ModeDraftState()
            state.copy(drafts = state.drafts + (state.activeMode to updater(current)))
        }
    }

    fun setFirstFrame(uri: Uri) {
        val name = DeviceScanner.queryDisplayName(getApplication(), uri)
        updateDraft { it.copy(firstFrameUri = uri.toString(), firstFrameName = name) }
    }

    fun clearFirstFrame() {
        updateDraft { it.copy(firstFrameUri = null, firstFrameName = null) }
    }

    fun setLastFrame(uri: Uri) {
        val name = DeviceScanner.queryDisplayName(getApplication(), uri)
        updateDraft { it.copy(lastFrameUri = uri.toString(), lastFrameName = name) }
    }

    fun clearLastFrame() {
        updateDraft { it.copy(lastFrameUri = null, lastFrameName = null) }
    }

    fun addReferenceImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val state = _uiState.value
        val available = VideoModels.MAX_REFERENCE_IMAGES - state.activeDraft.referenceImages.size
        if (available <= 0) {
            showToast("Maximum ${VideoModels.MAX_REFERENCE_IMAGES} reference images reached.")
            return
        }
        val role = if (state.activeMode == GenerationModeId.CHARACTER_REFERENCE) {
            ReferenceRole.CHARACTER
        } else {
            ReferenceRole.ASSET
        }
        val added = uris.take(available).map { uri ->
            ReferenceImageItem(
                id = "ref_${UUID.randomUUID().toString().take(8)}",
                uriString = uri.toString(),
                name = DeviceScanner.queryDisplayName(getApplication(), uri),
                role = role,
            )
        }
        updateDraft {
            it.copy(referenceImages = (it.referenceImages + added).take(VideoModels.MAX_REFERENCE_IMAGES))
        }
    }

    fun removeReferenceImage(id: String) {
        updateDraft { it.copy(referenceImages = it.referenceImages.filterNot { item -> item.id == id }) }
    }

    fun changeDuration(seconds: Int) {
        _uiState.update { it.copy(durationSeconds = seconds) }
    }

    fun changeAspectRatio(ratio: VideoAspectRatio) {
        _uiState.update { it.copy(aspectRatio = ratio) }
    }

    fun changeResolution(res: VideoResolution) {
        _uiState.update { it.copy(resolution = res) }
    }

    fun changeProfile(profile: PerformanceProfileId) {
        store.savePerformanceProfile(profile)
        _uiState.update { it.copy(performanceProfile = profile) }
    }

    fun toggleLongGenerationMode(enabled: Boolean) {
        store.saveLongGenerationMode(enabled)
        _uiState.update { it.copy(longGenerationMode = enabled) }
    }

    fun updateCinemaConfig(config: CinemaModeConfig) {
        _uiState.update { it.copy(cinemaConfig = config) }
    }

    fun verifyLocalVideo(uri: Uri) {
        if (_uiState.value.verifyingMp4) return
        val expectedDuration = _uiState.value.durationSeconds
        viewModelScope.launch {
            _uiState.update { it.copy(verifyingMp4 = true) }
            val result = DeviceScanner.verifyLocalVideoUri(getApplication(), uri, expectedDuration)
            _uiState.update { it.copy(verifyingMp4 = false, mp4VerificationResult = result) }
        }
    }

    fun verifyModelWeights(modelId: String, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(hashingModelId = modelId) }
            try {
                val context = getApplication<Application>()
                val name = DeviceScanner.queryDisplayName(context, uri)
                val (sha256, bytes) = DeviceScanner.computeSha256(context, uri)
                val record = InstalledLocalModelRecord(
                    modelId = modelId,
                    fileName = name,
                    fileSizeBytes = bytes,
                    sha256 = sha256,
                    sourceLabel = "Imported local file (SHA-256 verified)",
                    runtimeVerified = false,
                    installedAtMillis = System.currentTimeMillis(),
                )
                val next = _uiState.value.installedModels + (modelId to record)
                store.saveInstalledLocalModels(next)
                _uiState.update { it.copy(installedModels = next, hashingModelId = null) }
                showToast("SHA-256 verified for $name. Inference runtime still required.")
            } catch (_: Throwable) {
                _uiState.update { it.copy(hashingModelId = null) }
                showToast("Failed to compute SHA-256 hash for selected file.")
            }
        }
    }

    fun registerModelSourceUrl(modelId: String, rawUrl: String, consentChecked: Boolean): Boolean {
        if (!consentChecked) {
            showToast("Confirm consent before registering a model source URL.")
            return false
        }
        return runCatching {
            val uri = URI(rawUrl.trim())
            if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
                showToast("Model source URL must use https://.")
                return false
            }
            val fileName = uri.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "model-weights.gguf"
            val record = InstalledLocalModelRecord(
                modelId = modelId,
                fileName = fileName,
                fileSizeBytes = 0L,
                sha256 = "Not downloaded — reference only",
                sourceLabel = "https://${uri.host}",
                runtimeVerified = false,
                installedAtMillis = System.currentTimeMillis(),
            )
            val next = _uiState.value.installedModels + (modelId to record)
            store.saveInstalledLocalModels(next)
            _uiState.update { it.copy(installedModels = next) }
            showToast("Saved HTTPS model source reference.")
            true
        }.getOrElse {
            showToast("Enter a valid HTTPS URL.")
            false
        }
    }

    fun removeLocalModelRecord(modelId: String) {
        val next = _uiState.value.installedModels - modelId
        store.saveInstalledLocalModels(next)
        _uiState.update { it.copy(installedModels = next) }
        showToast("Removed local model metadata record.")
    }

    fun startLocalPreflightPipeline() {
        pipelineJob?.cancel()
        val snap = _uiState.value
        val startedAt = System.currentTimeMillis()
        val taskId = "local_$startedAt"
        val localModel = VideoModels.findLocalModel(snap.activeLocalModelId)
        val draft = snap.activeDraft
        val engineName = VideoModels.findVideoModel(snap.selectedEngineId).displayName

        _uiState.update { it.copy(isBackgrounded = false) }

        pipelineJob = viewModelScope.launch {
            // Stage 1: Checking device
            _uiState.update {
                it.copy(
                    generationState = GenerationUiState.Generating(
                        jobId = taskId,
                        statusMessage = "1/8 Checking device CPU, RAM, GPU, codecs, and battery…",
                        operationName = snap.activeMode.name,
                        stage = "Checking device",
                        stageId = PipelineStageId.CHECKING_DEVICE,
                        progressPercent = null,
                        estimatedRemainingSeconds = null,
                        startedAtMillis = startedAt,
                        connectionWarning = null,
                    )
                )
            }
            val report = DeviceScanner.scanDevice(getApplication())
            _uiState.update { it.copy(compatibilityReport = report) }
            delay(300L)
            val batteryWarning = report.thermalBattery.warning

            // Stage 2: Loading local model
            _uiState.update {
                it.copy(
                    generationState = GenerationUiState.Generating(
                        jobId = taskId,
                        statusMessage = "2/8 Checking local weights & runtime for ${localModel.displayName}…",
                        operationName = snap.activeMode.name,
                        stage = "Loading local model",
                        stageId = PipelineStageId.LOADING_MODEL,
                        progressPercent = null,
                        estimatedRemainingSeconds = null,
                        startedAtMillis = startedAt,
                        connectionWarning = batteryWarning,
                    )
                )
            }
            val installedRecord = _uiState.value.installedModels[localModel.id]
            delay(350L)

            // Stage 3: Preparing input
            _uiState.update {
                it.copy(
                    generationState = GenerationUiState.Generating(
                        jobId = taskId,
                        statusMessage = "3/8 Preparing structured local prompt and reference inputs…",
                        operationName = snap.activeMode.name,
                        stage = "Preparing prompt or reference image",
                        stageId = PipelineStageId.PREPARING_INPUT,
                        progressPercent = null,
                        estimatedRemainingSeconds = null,
                        startedAtMillis = startedAt,
                        connectionWarning = batteryWarning,
                    )
                )
            }
            delay(300L)

            // Stage 4: Running AI inference — Honest gate
            _uiState.update {
                it.copy(
                    generationState = GenerationUiState.Generating(
                        jobId = taskId,
                        statusMessage = "4/8 Checking compiled local AI video inference runtime…",
                        operationName = snap.activeMode.name,
                        stage = "Running AI inference",
                        stageId = PipelineStageId.RUNNING_INFERENCE,
                        progressPercent = null,
                        estimatedRemainingSeconds = null,
                        startedAtMillis = startedAt,
                        connectionWarning = batteryWarning,
                    )
                )
            }
            delay(300L)

            val reason = if (installedRecord != null) {
                "Weight file \"${installedRecord.fileName}\" is recorded, but no compiled local neural video inference runtime (native Android GGML/Vulkan or ONNX Runtime Mobile) is verified in this APK."
            } else {
                "Neither verified \"${localModel.displayName}\" model weights (${localModel.format}) nor a compiled local neural T2V/I2V inference runtime are installed. Native C++/Vulkan runtime integration is required for genuine on-device video diffusion."
            }

            val checkpoint = GenerationCheckpoint(
                id = taskId,
                mode = snap.activeMode,
                prompt = draft.prompt.trim(),
                negativePrompt = draft.negativePrompt.trim(),
                durationSeconds = snap.durationSeconds,
                aspectRatio = snap.aspectRatio,
                resolution = snap.resolution,
                profile = snap.performanceProfile,
                modelId = localModel.id,
                longGenerationMode = snap.longGenerationMode,
                lastStage = PipelineStageId.RUNNING_INFERENCE,
                status = "BLOCKED_NO_RUNTIME",
                reason = reason,
                savedAtMillis = System.currentTimeMillis(),
            )
            store.saveLastCheckpoint(checkpoint)

            val nowIso = isoNow()
            val jobRecord = VideoGenerationJob(
                id = taskId,
                userId = snap.guestId,
                mode = snap.activeMode,
                prompt = draft.prompt.trim().ifEmpty { "${snap.activeMode.name} local preflight" },
                durationSeconds = snap.durationSeconds,
                aspectRatio = snap.aspectRatio,
                resolution = snap.resolution,
                quality = VideoQuality.STANDARD,
                engineName = engineName,
                status = JobStatus.FAILED,
                stage = "Running AI inference",
                progress = 0,
                progressPercent = null,
                operationName = snap.activeMode.name,
                videoUrl = "",
                errorMessage = reason,
                createdAt = nowIso,
                updatedAt = nowIso,
            )
            val updatedJobs = (listOf(jobRecord) + _uiState.value.jobs).take(30)
            store.saveJobs(updatedJobs)

            _uiState.update {
                it.copy(
                    lastCheckpoint = checkpoint,
                    jobs = updatedJobs,
                    isBackgrounded = false,
                    generationState = GenerationUiState.ConfigRequired(
                        engineName = engineName,
                        title = "Stopped at Stage 4 — Local AI Runtime Missing",
                        guidance = "$reason Your task settings have been saved locally. Lufash AI never generates fake slideshows, zooms, or hidden server fallbacks.",
                        blockedStageId = PipelineStageId.RUNNING_INFERENCE,
                        checkpointSaved = true,
                    ),
                )
            }
        }
    }

    fun cancelGeneration() {
        pipelineJob?.cancel()
        pipelineJob = null
        _uiState.update { it.copy(generationState = GenerationUiState.Idle, isBackgrounded = false) }
        showToast("Local task stopped safely.")
    }

    fun minimizeGeneration() {
        _uiState.update { it.copy(isBackgrounded = true) }
    }

    fun expandGeneration() {
        _uiState.update { it.copy(isBackgrounded = false) }
    }

    fun dismissGenerationState() {
        _uiState.update { it.copy(generationState = GenerationUiState.Idle) }
    }

    fun restoreCheckpoint(cp: GenerationCheckpoint) {
        selectActiveLocalModel(cp.modelId)
        changeProfile(cp.profile)
        toggleLongGenerationMode(cp.longGenerationMode)
        _uiState.update { state ->
            val current = state.drafts[cp.mode] ?: ModeDraftState()
            val updated = current.copy(prompt = cp.prompt, negativePrompt = cp.negativePrompt)
            state.copy(
                activeMode = cp.mode,
                durationSeconds = cp.durationSeconds,
                aspectRatio = cp.aspectRatio,
                resolution = cp.resolution,
                drafts = state.drafts + (cp.mode to updated),
            )
        }
        showToast("Saved task settings restored.")
    }

    fun dismissCheckpoint() {
        store.saveLastCheckpoint(null)
        _uiState.update { it.copy(lastCheckpoint = null) }
    }

    fun setPreviewCreation(creationId: String) {
        _uiState.update { it.copy(previewCreationId = creationId) }
    }

    fun saveCreation(creation: VideoCreation) {
        val current = _uiState.value.creations
        if (current.any { it.id == creation.id }) {
            showToast("Already saved in My Creations.")
            return
        }
        val next = (listOf(creation) + current).take(50)
        store.saveCreations(next)
        _uiState.update { it.copy(creations = next) }
        showToast("Saved to My Creations.")
    }

    fun deleteCreation(id: String) {
        val next = _uiState.value.creations.filterNot { it.id == id }
        store.saveCreations(next)
        _uiState.update { it.copy(creations = next) }
        showToast("Removed from My Creations.")
    }

    fun prepareGenerateAgain(creation: VideoCreation) {
        _uiState.update { state ->
            val current = state.drafts[creation.mode] ?: ModeDraftState()
            state.copy(
                activeMode = creation.mode,
                drafts = state.drafts + (creation.mode to current.copy(prompt = creation.prompt)),
            )
        }
    }

    private fun isoNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }
}
