package com.lufash.ai.photostudio.viewmodel

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lufash.ai.photostudio.data.PhotoDeviceAnalyzer
import com.lufash.ai.photostudio.data.PhotoModelCatalog
import com.lufash.ai.photostudio.data.PhotoModelRepository
import com.lufash.ai.photostudio.data.PhotoStudioStore
import com.lufash.ai.photostudio.engine.LocalPromptEngine
import com.lufash.ai.photostudio.engine.OnnxImageEngine
import com.lufash.ai.photostudio.engine.PromptCategoryGroup
import com.lufash.ai.photostudio.engine.PromptSafetyResult
import com.lufash.ai.photostudio.model.CharacterReference
import com.lufash.ai.photostudio.model.DevicePhotoCapabilityReport
import com.lufash.ai.photostudio.model.ModelInstallStatus
import com.lufash.ai.photostudio.model.PhotoAspectRatio
import com.lufash.ai.photostudio.model.PhotoGalleryItem
import com.lufash.ai.photostudio.model.PhotoGenerationMode
import com.lufash.ai.photostudio.model.PhotoGenerationRequest
import com.lufash.ai.photostudio.model.PhotoGenerationStage
import com.lufash.ai.photostudio.model.PhotoGenerationStatus
import com.lufash.ai.photostudio.model.PhotoModelRuntimeState
import com.lufash.ai.photostudio.model.PhotoQualityPreset
import com.lufash.ai.photostudio.model.PhotoResolutionOption
import com.lufash.ai.photostudio.model.PhotoSchedulerType
import com.lufash.ai.photostudio.model.PhotoStudioTab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong

data class PhotoStudioUiState(
    val activeTab: PhotoStudioTab = PhotoStudioTab.CREATE,
    val isDarkGlass: Boolean = true,
    val bubblesEnabled: Boolean = true,
    val deviceReport: DevicePhotoCapabilityReport = DevicePhotoCapabilityReport(),
    val isScanningDevice: Boolean = false,
    val models: List<PhotoModelRuntimeState> = emptyList(),
    val totalModelStorageBytes: Long = 0L,
    val selectedModelId: String = PhotoModelCatalog.MODELS.first().id,
    val isModelLoadedInMemory: Boolean = false,
    val mode: PhotoGenerationMode = PhotoGenerationMode.TEXT_TO_IMAGE,
    val categoryGroup: PromptCategoryGroup = PromptCategoryGroup.CREATIVE,
    val selectedStylePresetId: String = "cinematic",
    val promptText: String = "",
    val negativePromptText: String = "",
    val customPreparedPromptOverride: String = "",
    val enhancePromptEnabled: Boolean = true,
    val addQualityDetails: Boolean = true,
    val aspectRatio: PhotoAspectRatio = PhotoAspectRatio.SQUARE,
    val resolution: PhotoResolutionOption = PhotoResolutionOption.R512,
    val qualityPreset: PhotoQualityPreset = PhotoQualityPreset.HIGH,
    val scheduler: PhotoSchedulerType = PhotoSchedulerType.LCM,
    val steps: Int = 4,
    val guidanceScale: Float = 1.5f,
    val seedInput: String = "",
    val imageCount: Int = 1,
    val strength: Float = 0.65f,
    val useNnapi: Boolean = true,
    val referenceImageUri: String? = null,
    val selectedCharacterId: String? = null,
    val generationStatus: PhotoGenerationStatus = PhotoGenerationStatus.Idle,
    val gallery: List<PhotoGalleryItem> = emptyList(),
    val characters: List<CharacterReference> = emptyList(),
    val adultNoticeConfirmedForSession: Boolean = false,
    val isProcessingLocalEdit: Boolean = false,
    val statusNotice: String? = null,
) {
    val selectedModel: PhotoModelRuntimeState?
        get() = models.firstOrNull { it.entry.id == selectedModelId } ?: models.firstOrNull()

    val isSelectedModelInstalled: Boolean
        get() = selectedModel?.manifest?.isRunnableForTextToImage == true

    val isSelectedModelImg2ImgReady: Boolean
        get() = selectedModel?.manifest?.isRunnableForImageToImage == true
}

class PhotoStudioViewModel(application: Application) : AndroidViewModel(application) {
    private val store = PhotoStudioStore(application)
    private val modelRepo = PhotoModelRepository(application)
    private val engine = OnnxImageEngine(application)

    private val _uiState = MutableStateFlow(
        PhotoStudioUiState(
            isDarkGlass = store.isDarkGlassTheme(),
            bubblesEnabled = store.getBubblesEnabled(),
            selectedModelId = store.getSelectedModelId(),
            gallery = store.loadGallery(),
            characters = store.loadCharacters(),
        )
    )
    val uiState: StateFlow<PhotoStudioUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null
    private val downloadJobs = mutableMapOf<String, Job>()

    init {
        refreshDeviceAndModels()
    }

    override fun onCleared() {
        generationJob?.cancel()
        downloadJobs.values.forEach { it.cancel() }
        engine.unload()
        super.onCleared()
    }

    fun selectTab(tab: PhotoStudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleDarkGlassTheme() {
        val next = !_uiState.value.isDarkGlass
        store.setDarkGlassTheme(next)
        _uiState.update { it.copy(isDarkGlass = next) }
    }

    fun toggleBubbles() {
        val next = !_uiState.value.bubblesEnabled
        store.setBubblesEnabled(next)
        _uiState.update { it.copy(bubblesEnabled = next) }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    fun showNotice(message: String) {
        _uiState.update { it.copy(statusNotice = message) }
    }

    fun confirmAdultNotice() {
        _uiState.update {
            it.copy(
                adultNoticeConfirmedForSession = true,
                categoryGroup = PromptCategoryGroup.ADULT_SENSUAL,
                selectedStylePresetId = LocalPromptEngine.ADULT_SENSUAL_PRESETS.first().id,
            )
        }
    }

    fun selectCategoryGroup(group: PromptCategoryGroup) {
        if (group == PromptCategoryGroup.ADULT_SENSUAL && !_uiState.value.adultNoticeConfirmedForSession) {
            return
        }
        val firstPreset = if (group == PromptCategoryGroup.ADULT_SENSUAL) {
            LocalPromptEngine.ADULT_SENSUAL_PRESETS.first().id
        } else {
            "cinematic"
        }
        _uiState.update {
            it.copy(
                categoryGroup = group,
                selectedStylePresetId = firstPreset,
                customPreparedPromptOverride = "",
            )
        }
    }

    fun selectStylePreset(presetId: String) {
        _uiState.update { it.copy(selectedStylePresetId = presetId, customPreparedPromptOverride = "") }
    }

    fun updatePrompt(value: String) {
        _uiState.update { it.copy(promptText = value, customPreparedPromptOverride = "") }
    }

    fun updateNegativePrompt(value: String) {
        _uiState.update { it.copy(negativePromptText = value) }
    }

    fun updatePreparedPromptOverride(value: String) {
        _uiState.update { it.copy(customPreparedPromptOverride = value) }
    }

    fun setEnhancePromptEnabled(enabled: Boolean) {
        _uiState.update { it.copy(enhancePromptEnabled = enabled, customPreparedPromptOverride = "") }
    }

    fun setAddQualityDetails(enabled: Boolean) {
        _uiState.update { it.copy(addQualityDetails = enabled, customPreparedPromptOverride = "") }
    }

    fun selectMode(mode: PhotoGenerationMode) {
        _uiState.update { it.copy(mode = mode) }
    }

    fun selectAspectRatio(ratio: PhotoAspectRatio) {
        _uiState.update { it.copy(aspectRatio = ratio) }
    }

    fun selectResolution(res: PhotoResolutionOption) {
        _uiState.update { it.copy(resolution = res) }
    }

    fun selectQualityPreset(preset: PhotoQualityPreset) {
        val model = _uiState.value.selectedModel?.entry
        val adjustedSteps = if (model != null) {
            (model.defaultSteps * preset.stepMultiplier).toInt().coerceIn(model.minSteps, model.maxSteps)
        } else {
            _uiState.value.steps
        }
        _uiState.update { it.copy(qualityPreset = preset, steps = adjustedSteps) }
    }

    fun selectScheduler(scheduler: PhotoSchedulerType) {
        _uiState.update { it.copy(scheduler = scheduler) }
    }

    fun updateSteps(steps: Int) {
        val entry = _uiState.value.selectedModel?.entry
        val clamped = if (entry != null) steps.coerceIn(entry.minSteps, entry.maxSteps) else steps.coerceIn(1, 40)
        _uiState.update { it.copy(steps = clamped) }
    }

    fun updateGuidanceScale(cfg: Float) {
        val entry = _uiState.value.selectedModel?.entry
        val clamped = if (entry != null) cfg.coerceIn(entry.minGuidanceScale, entry.maxGuidanceScale) else cfg.coerceIn(1f, 12f)
        _uiState.update { it.copy(guidanceScale = clamped) }
    }

    fun updateSeed(seedText: String) {
        _uiState.update { it.copy(seedInput = seedText.filter { ch -> ch.isDigit() || ch == '-' }.take(12)) }
    }

    fun updateImageCount(count: Int) {
        _uiState.update { it.copy(imageCount = count.coerceIn(1, 4)) }
    }

    fun updateStrength(strength: Float) {
        _uiState.update { it.copy(strength = strength.coerceIn(0.15f, 0.95f)) }
    }

    fun setUseNnapi(enabled: Boolean) {
        _uiState.update { it.copy(useNnapi = enabled) }
    }

    fun setReferenceImage(uri: Uri?) {
        _uiState.update { it.copy(referenceImageUri = uri?.toString()) }
    }

    fun selectCharacter(character: CharacterReference?) {
        _uiState.update {
            it.copy(
                selectedCharacterId = character?.id,
                strength = character?.defaultStrength ?: it.strength,
                referenceImageUri = character?.imagePaths?.firstOrNull()?.let { path -> Uri.fromFile(File(path)).toString() }
                    ?: it.referenceImageUri,
                mode = if (character != null && it.isSelectedModelImg2ImgReady && character.imagePaths.isNotEmpty()) {
                    PhotoGenerationMode.IMAGE_TO_IMAGE
                } else {
                    it.mode
                },
                customPreparedPromptOverride = "",
            )
        }
    }

    fun selectModel(modelId: String) {
        val state = _uiState.value
        val target = state.models.firstOrNull { it.entry.id == modelId } ?: return
        store.setSelectedModelId(modelId)
        val entry = target.entry
        val modelDir = modelRepo.getModelDir(modelId)
        _uiState.update {
            it.copy(
                selectedModelId = modelId,
                scheduler = entry.defaultScheduler,
                steps = entry.defaultSteps,
                guidanceScale = entry.defaultGuidanceScale,
                isModelLoadedInMemory = engine.isModelLoaded(modelDir),
                mode = if (it.mode == PhotoGenerationMode.IMAGE_TO_IMAGE && target.manifest?.isRunnableForImageToImage != true) {
                    PhotoGenerationMode.TEXT_TO_IMAGE
                } else {
                    it.mode
                },
            )
        }
    }

    fun refreshDeviceAndModels() {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningDevice = true) }
            val report = PhotoDeviceAnalyzer.analyze(getApplication())
            val states = PhotoModelCatalog.MODELS.map { entry ->
                val manifest = modelRepo.loadInstalledManifest(entry.id)
                val (compatible, reason) = PhotoDeviceAnalyzer.evaluateModelCompatibility(entry, report)
                val status = when {
                    manifest != null && manifest.isRunnableForTextToImage -> ModelInstallStatus.INSTALLED
                    manifest != null -> ModelInstallStatus.PAUSED
                    else -> ModelInstallStatus.NOT_INSTALLED
                }
                PhotoModelRuntimeState(
                    entry = entry,
                    status = status,
                    manifest = manifest,
                    downloadedBytes = manifest?.files?.sumOf { it.downloadedBytes } ?: 0L,
                    totalBytes = manifest?.totalSizeBytes ?: entry.approximateSizeBytes,
                    statusMessage = when {
                        status == ModelInstallStatus.INSTALLED && manifest?.hasVaeEncoder == true ->
                            "Ready offline (Text-to-Image & Image-to-Image)"
                        status == ModelInstallStatus.INSTALLED ->
                            "Ready offline (Text-to-Image; VAE encoder absent)"
                        status == ModelInstallStatus.PAUSED ->
                            "Partial download saved — tap Resume"
                        else -> reason
                    },
                    isCompatibleWithDevice = compatible,
                    compatibilityReason = reason,
                )
            }
            val selectedId = store.getSelectedModelId().takeIf { id -> states.any { it.entry.id == id } }
                ?: states.firstOrNull { it.isCompatibleWithDevice }?.entry?.id
                ?: states.first().entry.id
            val selectedEntry = states.firstOrNull { it.entry.id == selectedId }?.entry

            _uiState.update {
                it.copy(
                    isScanningDevice = false,
                    deviceReport = report,
                    models = states,
                    totalModelStorageBytes = modelRepo.getTotalInstalledStorageBytes(),
                    selectedModelId = selectedId,
                    steps = selectedEntry?.defaultSteps ?: it.steps,
                    guidanceScale = selectedEntry?.defaultGuidanceScale ?: it.guidanceScale,
                    scheduler = selectedEntry?.defaultScheduler ?: it.scheduler,
                    isModelLoadedInMemory = engine.isModelLoaded(modelRepo.getModelDir(selectedId)),
                )
            }
        }
    }

    fun startOrResumeModelDownload(modelId: String) {
        val entry = PhotoModelCatalog.findById(modelId) ?: return
        if (entry.isCustomImport) return
        if (downloadJobs[modelId]?.isActive == true) return

        updateModelState(modelId) {
            it.copy(status = ModelInstallStatus.INSPECTING, statusMessage = "Fetching file manifest & SHA-256 checksums…")
        }

        val job = viewModelScope.launch {
            try {
                val manifest = modelRepo.downloadAndVerifyModel(entry) { progress ->
                    updateModelState(modelId) {
                        it.copy(
                            status = if (progress.verifying) ModelInstallStatus.VERIFYING else ModelInstallStatus.DOWNLOADING,
                            downloadedBytes = progress.downloadedBytes,
                            totalBytes = progress.totalBytes,
                            currentFileName = progress.currentFileName,
                            speedBytesPerSec = progress.speedBytesPerSec,
                            statusMessage = if (progress.verifying) progress.currentFileName else "Downloading ${progress.currentFileName}",
                        )
                    }
                }
                updateModelState(modelId) {
                    it.copy(
                        status = ModelInstallStatus.INSTALLED,
                        manifest = manifest,
                        downloadedBytes = manifest.totalSizeBytes,
                        totalBytes = manifest.totalSizeBytes,
                        speedBytesPerSec = 0L,
                        currentFileName = "",
                        statusMessage = if (manifest.hasVaeEncoder) {
                            "Verified offline (T2I & Img2Img)"
                        } else {
                            "Verified offline (T2I)"
                        },
                    )
                }
                _uiState.update { it.copy(totalModelStorageBytes = modelRepo.getTotalInstalledStorageBytes()) }
                showNotice("${entry.name} installed and verified for offline use.")
            } catch (ce: CancellationException) {
                val isPaused = ce.message == "PAUSED_BY_USER"
                updateModelState(modelId) {
                    it.copy(
                        status = if (isPaused) ModelInstallStatus.PAUSED else ModelInstallStatus.NOT_INSTALLED,
                        speedBytesPerSec = 0L,
                        statusMessage = if (isPaused) "Download paused — resume anytime" else "Download cancelled",
                    )
                }
            } catch (t: Throwable) {
                updateModelState(modelId) {
                    it.copy(
                        status = ModelInstallStatus.ERROR,
                        speedBytesPerSec = 0L,
                        statusMessage = t.message ?: "Download failed.",
                    )
                }
            } finally {
                downloadJobs.remove(modelId)
            }
        }
        downloadJobs[modelId] = job
    }

    fun pauseModelDownload(modelId: String) {
        modelRepo.requestPause(modelId)
    }

    fun cancelModelDownload(modelId: String) {
        downloadJobs[modelId]?.cancel()
        downloadJobs.remove(modelId)
        modelRepo.deleteModel(modelId)
        updateModelState(modelId) {
            it.copy(
                status = ModelInstallStatus.NOT_INSTALLED,
                manifest = null,
                downloadedBytes = 0L,
                speedBytesPerSec = 0L,
                currentFileName = "",
                statusMessage = "Download cancelled and temporary files removed.",
            )
        }
        _uiState.update { it.copy(totalModelStorageBytes = modelRepo.getTotalInstalledStorageBytes()) }
    }

    fun verifyModelIntegrity(modelId: String) {
        viewModelScope.launch {
            updateModelState(modelId) {
                it.copy(status = ModelInstallStatus.VERIFYING, statusMessage = "Verifying SHA-256 checksums…")
            }
            val (ok, message) = modelRepo.verifyInstalledModel(modelId)
            updateModelState(modelId) {
                it.copy(
                    status = if (ok) ModelInstallStatus.INSTALLED else ModelInstallStatus.CORRUPTED,
                    statusMessage = message,
                )
            }
            showNotice(message)
        }
    }

    fun checkModelUpdate(modelId: String) {
        val entry = PhotoModelCatalog.findById(modelId) ?: return
        viewModelScope.launch {
            val remoteSha = modelRepo.checkForUpdate(entry)
            if (remoteSha != null) {
                updateModelState(modelId) {
                    it.copy(
                        status = ModelInstallStatus.UPDATE_AVAILABLE,
                        latestRemoteCommitSha = remoteSha,
                        statusMessage = "Newer revision available on Hugging Face.",
                    )
                }
                showNotice("Update available for ${entry.name}.")
            } else {
                showNotice("${entry.name} is up to date.")
            }
        }
    }

    fun deleteModel(modelId: String) {
        if (engine.isModelLoaded(modelRepo.getModelDir(modelId))) {
            engine.unload()
        }
        modelRepo.deleteModel(modelId)
        updateModelState(modelId) {
            it.copy(
                status = ModelInstallStatus.NOT_INSTALLED,
                manifest = null,
                downloadedBytes = 0L,
                speedBytesPerSec = 0L,
                currentFileName = "",
                statusMessage = "Removed from device storage.",
            )
        }
        _uiState.update {
            it.copy(
                totalModelStorageBytes = modelRepo.getTotalInstalledStorageBytes(),
                isModelLoadedInMemory = false,
            )
        }
        showNotice("Model removed from local storage.")
    }

    fun importLocalModelFolder(treeUri: Uri) {
        viewModelScope.launch {
            updateModelState("custom_local_onnx") {
                it.copy(status = ModelInstallStatus.VERIFYING, statusMessage = "Importing local ONNX files…")
            }
            runCatching {
                modelRepo.importLocalFolder(treeUri)
            }.onSuccess { manifest ->
                updateModelState("custom_local_onnx") {
                    it.copy(
                        status = ModelInstallStatus.INSTALLED,
                        manifest = manifest,
                        downloadedBytes = manifest.totalSizeBytes,
                        totalBytes = manifest.totalSizeBytes,
                        statusMessage = if (manifest.hasVaeEncoder) "Custom folder ready (T2I & Img2Img)" else "Custom folder ready (T2I)",
                    )
                }
                _uiState.update {
                    it.copy(
                        selectedModelId = "custom_local_onnx",
                        totalModelStorageBytes = modelRepo.getTotalInstalledStorageBytes(),
                    )
                }
                showNotice("Custom local ONNX model imported successfully.")
            }.onFailure { err ->
                updateModelState("custom_local_onnx") {
                    it.copy(
                        status = ModelInstallStatus.ERROR,
                        statusMessage = err.message ?: "Failed to import folder.",
                    )
                }
                showNotice(err.message ?: "Failed to import folder.")
            }
        }
    }

    fun unloadLoadedModel() {
        engine.unload()
        _uiState.update { it.copy(isModelLoadedInMemory = false) }
        showNotice("Local model unloaded from memory.")
    }

    fun getPreviewPreparedPrompt(): String {
        val state = _uiState.value
        if (state.customPreparedPromptOverride.isNotBlank()) return state.customPreparedPromptOverride
        val charDesc = state.characters.firstOrNull { it.id == state.selectedCharacterId }?.description
        return LocalPromptEngine.preparePrompt(
            userPrompt = state.promptText,
            userNegativePrompt = state.negativePromptText,
            stylePresetId = state.selectedStylePresetId,
            enableEnhancement = state.enhancePromptEnabled,
            addQualityDetails = state.addQualityDetails,
            characterDescription = charDesc,
        ).enhancedPrompt
    }

    fun generateImages(
        forceSeed: Long? = null,
        forceMode: PhotoGenerationMode? = null,
        overrideRefUri: String? = null,
        overridePrompt: String? = null,
    ) {
        if (generationJob?.isActive == true) return
        val state = _uiState.value
        val activePrompt = (overridePrompt ?: state.promptText).trim()
        val charRef = state.characters.firstOrNull { it.id == state.selectedCharacterId }
        val effectiveMode = forceMode ?: state.mode

        // Stage 1: Validate prompt & safety checks locally
        val prepared = LocalPromptEngine.preparePrompt(
            userPrompt = activePrompt,
            userNegativePrompt = state.negativePromptText,
            stylePresetId = state.selectedStylePresetId,
            enableEnhancement = state.enhancePromptEnabled,
            addQualityDetails = state.addQualityDetails,
            characterDescription = charRef?.description,
        )
        if (prepared.safetyResult is PromptSafetyResult.Blocked) {
            _uiState.update {
                it.copy(generationStatus = PhotoGenerationStatus.Error(prepared.safetyResult.reason))
            }
            return
        }

        val finalPromptText = state.customPreparedPromptOverride.takeIf { it.isNotBlank() && overridePrompt == null }
            ?: prepared.enhancedPrompt

        val selectedModel = state.selectedModel
        if (selectedModel == null || selectedModel.manifest?.isRunnableForTextToImage != true) {
            _uiState.update {
                it.copy(
                    generationStatus = PhotoGenerationStatus.Error(
                        message = "No local ONNX image model is installed yet. Open the Models tab to download or import a verified model for offline generation.",
                        isModelMissing = true,
                    )
                )
            }
            return
        }

        val refUri = overrideRefUri ?: state.referenceImageUri
        if (effectiveMode == PhotoGenerationMode.IMAGE_TO_IMAGE) {
            if (!selectedModel.manifest.isRunnableForImageToImage) {
                _uiState.update {
                    it.copy(
                        generationStatus = PhotoGenerationStatus.Error(
                            "The installed model does not include vae_encoder/model.onnx required for Image-to-Image."
                        )
                    )
                }
                return
            }
            if (refUri.isNullOrBlank()) {
                _uiState.update {
                    it.copy(generationStatus = PhotoGenerationStatus.Error("Select a reference image before running Image-to-Image."))
                }
                return
            }
        }

        // Compute native generation size & target upscale size honestly
        val aspect = state.aspectRatio
        val nativeW = aspect.baseWidth
        val nativeH = aspect.baseHeight
        val scaleToTarget = state.resolution.maxSide.toFloat() / maxOf(nativeW, nativeH).toFloat()
        val targetW = ((nativeW * scaleToTarget).toInt() / 8).coerceAtLeast(8) * 8
        val targetH = ((nativeH * scaleToTarget).toInt() / 8).coerceAtLeast(8) * 8
        val seed = forceSeed ?: state.seedInput.toLongOrNull() ?: -1L

        val memWarning = checkCurrentMemoryWarning()

        val request = PhotoGenerationRequest(
            prompt = activePrompt,
            preparedPrompt = finalPromptText,
            negativePrompt = prepared.negativePrompt,
            mode = effectiveMode,
            modelId = selectedModel.entry.id,
            scheduler = state.scheduler,
            width = nativeW,
            height = nativeH,
            targetOutputWidth = targetW,
            targetOutputHeight = targetH,
            steps = state.steps,
            guidanceScale = state.guidanceScale,
            seed = seed,
            imageCount = state.imageCount,
            strength = state.strength,
            applyLocalUpscaleAndSharpen = state.qualityPreset.applyLocalSharpen || scaleToTarget > 1.05f,
            useNnapiIfSupported = state.useNnapi,
            referenceImageUri = refUri,
            characterReferenceId = charRef?.id,
        )

        val startedAt = SystemClock.elapsedRealtime()
        val lastElapsed = AtomicLong(0L)

        _uiState.update {
            it.copy(
                generationStatus = PhotoGenerationStatus.Running(
                    stage = PhotoGenerationStage.VALIDATE_PROMPT,
                    detail = "Prompt validated locally — preparing on-device inference…",
                    totalSteps = request.steps,
                    totalImages = request.imageCount,
                    isApproximate = true,
                    memoryWarning = memWarning,
                )
            )
        }

        generationJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val modelDir = modelRepo.getModelDir(selectedModel.entry.id)
                val results = engine.generate(modelDir, request) { stage, detail, curStep, totSteps, approx ->
                    val elapsed = SystemClock.elapsedRealtime() - startedAt
                    lastElapsed.set(elapsed)
                    _uiState.update {
                        it.copy(
                            isModelLoadedInMemory = stage.index >= PhotoGenerationStage.PREPARE_EMBEDDINGS.index,
                            generationStatus = PhotoGenerationStatus.Running(
                                stage = stage,
                                detail = detail,
                                currentStep = curStep,
                                totalSteps = totSteps,
                                totalImages = request.imageCount,
                                isApproximate = approx,
                                elapsedMs = elapsed,
                                memoryWarning = memWarning,
                            )
                        )
                    }
                }

                // Stage 9: Save generated PNGs locally
                _uiState.update {
                    it.copy(
                        generationStatus = PhotoGenerationStatus.Running(
                            stage = PhotoGenerationStage.SAVE_OUTPUT,
                            detail = "Saving ${results.size} image(s) to local Photo Studio library…",
                            elapsedMs = SystemClock.elapsedRealtime() - startedAt,
                            isApproximate = true,
                        )
                    )
                }

                val savedItems = results.map { res ->
                    try {
                        store.saveGeneratedBitmap(
                            bitmap = res.bitmap,
                            title = activePrompt.take(40),
                            prompt = activePrompt,
                            preparedPrompt = finalPromptText,
                            negativePrompt = request.negativePrompt,
                            modelId = selectedModel.entry.id,
                            modelName = selectedModel.entry.name,
                            mode = request.mode.name,
                            steps = request.steps,
                            guidanceScale = request.guidanceScale,
                            strength = request.strength,
                            seed = res.seed,
                            durationMs = res.durationMs,
                            executionProvider = res.executionProvider,
                            enhancedLocally = res.enhancedLocally,
                            characterReferenceId = request.characterReferenceId,
                        )
                    } finally {
                        res.bitmap.recycle()
                    }
                }

                // Release multi-GB UNet memory immediately after generation on mobile devices
                engine.unload()
                val totalMs = SystemClock.elapsedRealtime() - startedAt
                _uiState.update {
                    it.copy(
                        gallery = store.loadGallery(),
                        isModelLoadedInMemory = false,
                        generationStatus = PhotoGenerationStatus.Completed(
                            items = savedItems,
                            totalDurationMs = totalMs,
                            executionProvider = savedItems.firstOrNull()?.executionProvider ?: "CPU",
                        ),
                    )
                }
            } catch (_: CancellationException) {
                engine.unload()
                _uiState.update {
                    it.copy(
                        isModelLoadedInMemory = false,
                        generationStatus = PhotoGenerationStatus.Cancelled,
                    )
                }
            } catch (oom: OutOfMemoryError) {
                engine.unload()
                _uiState.update {
                    it.copy(
                        isModelLoadedInMemory = false,
                        generationStatus = PhotoGenerationStatus.Error(
                            message = "Device ran out of memory while executing the model. Switch to the INT8 mobile model, lower resolution to 512×512, and close background apps.",
                            isMemoryIssue = true,
                        ),
                    )
                }
            } catch (t: Throwable) {
                engine.unload()
                _uiState.update {
                    it.copy(
                        isModelLoadedInMemory = false,
                        generationStatus = PhotoGenerationStatus.Error(
                            message = t.message ?: "Local inference failed.",
                        ),
                    )
                }
            } finally {
                generationJob = null
            }
        }
    }

    fun cancelGeneration() {
        generationJob?.cancel()
    }

    /**
     * Real local Bicubic + Unsharp Mask 2x upscale (explicitly labeled as local image processing).
     */
    fun runLocalUpscaleOnImage(sourceUri: Uri, targetScale: Int = 2) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingLocalEdit = true) }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val decoded = getApplication<Application>().contentResolver.openInputStream(sourceUri)?.use {
                        BitmapFactory.decodeStream(it)
                    } ?: error("Could not decode selected image.")
                    val targetW = (decoded.width * targetScale).coerceAtMost(2048)
                    val targetH = (decoded.height * targetScale).coerceAtMost(2048)
                    val start = SystemClock.elapsedRealtime()
                    val upscaled = OnnxImageEngine.localUpscaleAndSharpen(
                        src = decoded,
                        targetWidth = targetW,
                        targetHeight = targetH,
                        applySharpen = true,
                        sharpenAmount = 0.35f,
                    )
                    decoded.recycle()
                    val item = store.saveGeneratedBitmap(
                        bitmap = upscaled,
                        title = "Local ${targetScale}× Upscale",
                        prompt = "Local Bicubic + Unsharp Mask ${targetW}×${targetH}",
                        preparedPrompt = "",
                        negativePrompt = "",
                        modelId = "local_image_processor",
                        modelName = "Local Bicubic + Unsharp",
                        mode = "LOCAL_UPSCALE",
                        steps = 0,
                        guidanceScale = 0f,
                        strength = 0f,
                        seed = 0L,
                        durationMs = SystemClock.elapsedRealtime() - start,
                        executionProvider = "Local Bitmap CPU",
                        enhancedLocally = true,
                        characterReferenceId = null,
                    )
                    upscaled.recycle()
                    item
                }
            }
            result.onSuccess {
                _uiState.update { st ->
                    st.copy(
                        isProcessingLocalEdit = false,
                        gallery = store.loadGallery(),
                        statusNotice = "Saved local ${it.width}×${it.height} upscaled image to Gallery.",
                    )
                }
            }.onFailure { err ->
                _uiState.update { st ->
                    st.copy(
                        isProcessingLocalEdit = false,
                        statusNotice = err.message ?: "Upscale failed.",
                    )
                }
            }
        }
    }

    fun toggleFavorite(id: String) {
        _uiState.update { it.copy(gallery = store.toggleFavorite(id)) }
    }

    fun renameGalleryItem(id: String, newTitle: String) {
        _uiState.update { it.copy(gallery = store.renameItem(id, newTitle)) }
        showNotice("Image renamed.")
    }

    fun deleteGalleryItem(id: String) {
        _uiState.update { it.copy(gallery = store.deleteItem(id)) }
        showNotice("Image deleted from local library.")
    }

    fun exportToDeviceGallery(item: PhotoGalleryItem) {
        viewModelScope.launch {
            val uri = store.exportToDeviceGallery(item)
            if (uri != null) {
                showNotice("Saved to Pictures/LufashAI.")
            } else {
                showNotice("Failed to save image to device gallery.")
            }
        }
    }

    fun buildShareIntent(item: PhotoGalleryItem) = store.buildShareIntent(item)

    fun addCharacter(name: String, description: String, uris: List<Uri>, defaultStrength: Float) {
        viewModelScope.launch {
            val created = store.addCharacter(name, description, uris, defaultStrength)
            _uiState.update {
                it.copy(
                    characters = store.loadCharacters(),
                    statusNotice = "Saved character reference \"${created.name}\" locally.",
                )
            }
        }
    }

    fun deleteCharacter(id: String) {
        _uiState.update {
            it.copy(
                characters = store.deleteCharacter(id),
                selectedCharacterId = if (it.selectedCharacterId == id) null else it.selectedCharacterId,
                statusNotice = "Character reference removed.",
            )
        }
    }

    private fun updateModelState(modelId: String, transform: (PhotoModelRuntimeState) -> PhotoModelRuntimeState) {
        _uiState.update { st ->
            st.copy(models = st.models.map { if (it.entry.id == modelId) transform(it) else it })
        }
    }

    private fun checkCurrentMemoryWarning(): String? {
        val am = getApplication<Application>().getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val availGb = info.availMem / (1024.0 * 1024.0 * 1024.0)
        return when {
            info.lowMemory -> "Android reports low memory (${String.format("%.1f", availGb)} GB free). Generation may be interrupted."
            availGb < 1.8 -> "Only ${String.format("%.1f", availGb)} GB RAM currently free. Close other apps if loading slows down."
            else -> null
        }
    }
}
