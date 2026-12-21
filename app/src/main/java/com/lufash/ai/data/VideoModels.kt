package com.lufash.ai.data

import com.lufash.ai.model.CountryDialCode
import com.lufash.ai.model.GenerationModeId
import com.lufash.ai.model.GenerationModeMeta
import com.lufash.ai.model.LocalVideoModelSpec
import com.lufash.ai.model.PerformanceProfileId
import com.lufash.ai.model.PerformanceProfileSpec
import com.lufash.ai.model.PipelineStageId
import com.lufash.ai.model.PipelineStageMeta
import com.lufash.ai.model.VerifiedVideoModelSpec
import com.lufash.ai.model.VideoAspectRatio
import com.lufash.ai.model.VideoResolution
import java.util.Locale
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow

object VideoModels {
    const val MOBILE_ONLY_PHASE = true
    const val ENGINE_SERVER_ID = "lufash_server"
    const val ENGINE_MOBILE_ID = "lufash_mobile"
    const val MAX_REFERENCE_IMAGES = 5
    val ALL_DURATION_CHOICES = listOf(5, 6, 8, 10)

    private const val GIB = 1024L * 1024L * 1024L

    val PIPELINE_STAGES = listOf(
        PipelineStageMeta(PipelineStageId.CHECKING_DEVICE, 1, "Checking device"),
        PipelineStageMeta(PipelineStageId.LOADING_MODEL, 2, "Loading local model"),
        PipelineStageMeta(PipelineStageId.PREPARING_INPUT, 3, "Preparing prompt or reference image"),
        PipelineStageMeta(PipelineStageId.RUNNING_INFERENCE, 4, "Running AI inference"),
        PipelineStageMeta(PipelineStageId.GENERATING_FRAMES, 5, "Generating video frames"),
        PipelineStageMeta(PipelineStageId.ENCODING_MP4, 6, "Encoding MP4"),
        PipelineStageMeta(PipelineStageId.VERIFYING_OUTPUT, 7, "Verifying output"),
        PipelineStageMeta(PipelineStageId.SAVING_VIDEO, 8, "Saving video"),
    )

    val PERFORMANCE_PROFILES = listOf(
        PerformanceProfileSpec(
            id = PerformanceProfileId.LOW,
            label = "LOW",
            shortNote = "Lightweight & safest memory footprint",
            recommendedMinRamBytes = 4L * GIB,
            targetResolution = VideoResolution.RES_480P,
            targetDurationSeconds = 5,
            detail = "Targets compact INT4 quantized models and smaller frame batches to protect system stability and battery.",
        ),
        PerformanceProfileSpec(
            id = PerformanceProfileId.BALANCED,
            label = "BALANCED",
            shortNote = "Balanced quality and safe thermal load",
            recommendedMinRamBytes = 6L * GIB,
            targetResolution = VideoResolution.RES_480P,
            targetDurationSeconds = 5,
            detail = "Uses multi-threaded CPU/GPU execution where the actual runtime supports it, leaving OS headroom free.",
        ),
        PerformanceProfileSpec(
            id = PerformanceProfileId.ENHANCED,
            label = "ENHANCED",
            shortNote = "Higher-quality target (6 GB+ considered)",
            recommendedMinRamBytes = 6L * GIB,
            targetResolution = VideoResolution.RES_720P,
            targetDurationSeconds = 6,
            detail = "Devices with 6 GB+ RAM may be considered for Enhanced mode, but RAM alone never guarantees compatibility or higher video quality.",
        ),
    )

    val GENERATION_MODES = listOf(
        GenerationModeMeta(
            id = GenerationModeId.TEXT_TO_VIDEO,
            title = "Text to Video",
            shortTitle = "Text to Video",
            subtitle = "Generate genuine temporal video frames locally from your scene prompt",
            badge = "T2V",
            supportsFirstFrame = false,
            requiresFirstFrame = false,
            supportsLastFrame = false,
            requiresLastFrame = false,
            supportsReferenceImages = false,
            requiresReferenceImages = false,
        ),
        GenerationModeMeta(
            id = GenerationModeId.IMAGE_TO_VIDEO,
            title = "Image to Video",
            shortTitle = "Image to Video",
            subtitle = "Animate a reference image with genuine subject motion — no still-image zoom",
            badge = "I2V",
            supportsFirstFrame = true,
            requiresFirstFrame = true,
            supportsLastFrame = false,
            requiresLastFrame = false,
            supportsReferenceImages = false,
            requiresReferenceImages = false,
        ),
        GenerationModeMeta(
            id = GenerationModeId.REFERENCE_TO_VIDEO,
            title = "Omni Reference",
            shortTitle = "Omni Reference",
            subtitle = "Combine multiple reference images when supported by the active local model",
            badge = "OMNI",
            supportsFirstFrame = false,
            requiresFirstFrame = false,
            supportsLastFrame = false,
            requiresLastFrame = false,
            supportsReferenceImages = true,
            requiresReferenceImages = true,
        ),
        GenerationModeMeta(
            id = GenerationModeId.FIRST_LAST_FRAME,
            title = "First Frame / Last Frame",
            shortTitle = "First / Last Frame",
            subtitle = "Only enabled when the selected local model natively supports keyframe conditioning",
            badge = "KEYFRAMES",
            supportsFirstFrame = true,
            requiresFirstFrame = true,
            supportsLastFrame = true,
            requiresLastFrame = true,
            supportsReferenceImages = false,
            requiresReferenceImages = false,
        ),
        GenerationModeMeta(
            id = GenerationModeId.CHARACTER_REFERENCE,
            title = "Character Reference",
            shortTitle = "Character Reference",
            subtitle = "Preserve subject identity, clothing, and proportions where supported by the model",
            badge = "IDENTITY",
            supportsFirstFrame = false,
            requiresFirstFrame = false,
            supportsLastFrame = false,
            requiresLastFrame = false,
            supportsReferenceImages = true,
            requiresReferenceImages = true,
        ),
    )

    fun getModeMeta(id: GenerationModeId): GenerationModeMeta =
        GENERATION_MODES.firstOrNull { it.id == id } ?: GENERATION_MODES.first()

    val APERTURE_LOOKS = listOf(
        "T1.4 ultra-shallow depth of field",
        "T2.0 shallow cinematic bokeh",
        "T2.8 balanced subject separation",
        "T4.0 crisp medium depth",
        "T8.0 deep focus sharpness",
    )

    val FOCUS_BEHAVIORS = listOf(
        "Locked focus on subject",
        "Smooth rack focus foreground to subject",
        "Smooth rack focus subject to background",
        "Continuous tracking autofocus feel",
        "Deep hyperfocal focus",
    )

    val FRAMING_PRESETS = listOf(
        "Extreme close-up",
        "Close-up portrait",
        "Medium shot",
        "Wide establishing shot",
        "Low-angle heroic framing",
        "Over-the-shoulder",
        "Symmetrical center framing",
        "Rule of thirds cinematic balance",
    )

    val ENGINE_SPECS = listOf(
        VerifiedVideoModelSpec(
            id = ENGINE_MOBILE_ID,
            provider = "lufash_mobile",
            displayName = "LUFASH 1.0.0 — MOBILE DEVICE",
            shortName = "MOBILE DEVICE",
            description = "Mobile-only local engine targeting real on-device Text-to-Video and Image-to-Video inference. Zero server fallback, zero cloud APIs, zero fake slideshow animations.",
            supportedModes = listOf(GenerationModeId.TEXT_TO_VIDEO, GenerationModeId.IMAGE_TO_VIDEO),
            supportedDurations = listOf(5, 6),
            defaultDuration = 5,
            supportedResolutions = listOf(VideoResolution.RES_480P),
            supportedAspectRatios = listOf(VideoAspectRatio.RATIO_16_9, VideoAspectRatio.RATIO_9_16, VideoAspectRatio.RATIO_1_1),
            fps = 24,
            isOnDevice = true,
            limitations = listOf(
                "Requires a verified local neural video model AND a compiled compatible runtime (native Android GGML/Vulkan or ONNX Runtime Mobile).",
                "No server fallback is permitted during the Mobile-Only phase.",
                "Never outputs still-image zooms, pans, or slideshows in place of real video generation.",
            ),
        ),
        VerifiedVideoModelSpec(
            id = ENGINE_SERVER_ID,
            provider = "lufash_server",
            displayName = "LUFASH 1.0.0 — SERVER",
            shortName = "SERVER (DISABLED)",
            description = "Disabled during the Mobile-Only development phase. All inference must execute locally on-device with zero cloud or server fallback.",
            supportedModes = GenerationModeId.entries,
            supportedDurations = listOf(5, 6, 8, 10),
            defaultDuration = 5,
            supportedResolutions = listOf(VideoResolution.RES_480P, VideoResolution.RES_720P, VideoResolution.RES_1080P),
            supportedAspectRatios = listOf(VideoAspectRatio.RATIO_16_9, VideoAspectRatio.RATIO_9_16, VideoAspectRatio.RATIO_1_1),
            fps = 24,
            isOnDevice = false,
            disabledInCurrentPhase = true,
            limitations = listOf("Disabled during the Mobile-Only phase."),
        ),
    )

    fun findVideoModel(id: String): VerifiedVideoModelSpec {
        if (MOBILE_ONLY_PHASE && id == ENGINE_SERVER_ID) return ENGINE_SPECS.first()
        return ENGINE_SPECS.firstOrNull { it.id == id } ?: ENGINE_SPECS.first()
    }

    val LOCAL_MODEL_CATALOG = listOf(
        LocalVideoModelSpec(
            id = "sd15_animatediff_q4_vulkan",
            displayName = "SD 1.5 Q4_K_M + AnimateDiff",
            family = "UNet + Temporal Motion",
            architecture = "Latent UNet 1.5 + AnimateDiff Motion Module",
            format = "GGUF (INT4 Q4_K_M)",
            description = "Most compact neural video candidate for 64-bit devices with Vulkan acceleration and sufficient free RAM. Uses tiled VAE decoding to lower peak memory spikes.",
            license = "CreativeML Open RAIL-M / Apache-2.0",
            sizeBytes = (1.6 * GIB).toLong(),
            minRamBytes = 6L * GIB,
            minFreeStorageBytes = 3L * GIB,
            requires64Bit = true,
            requiresVulkan = true,
            supportedModes = listOf(GenerationModeId.TEXT_TO_VIDEO, GenerationModeId.IMAGE_TO_VIDEO),
            supportedDurations = listOf(5, 6),
            supportedResolutions = listOf(VideoResolution.RES_480P),
            supportsFirstLastFrame = false,
            supportsCharacterReference = false,
            recommendedRuntime = "Native GGML Vulkan (not bundled)",
            cpuCompatibilityNote = "Multi-threaded CPU execution is feasible in native hosts but very slow (tens of minutes per clip).",
            gpuCompatibilityNote = "Requires verified Vulkan 1.1+ driver support; GPU model name alone does not guarantee compatibility.",
            targetOutputHint = "Low-res latent (384×256–512×320); NOT native 720p/1080p",
            isBuiltIn = false,
            supportedExtensions = listOf("gguf", "ckpt", "safetensors", "bin"),
            runtimeNote = "Not installed — requires both downloaded weights and a compiled neural diffusion runtime.",
        ),
        LocalVideoModelSpec(
            id = "svd_xt_mobile_q4",
            displayName = "Stable Video Diffusion XT (Q4 Target)",
            family = "SVD-XT Latent Diffusion",
            architecture = "3D Temporal UNet (Image-Conditioned)",
            format = "GGUF / ONNX (INT4)",
            description = "Image-to-Video latent diffusion model with heavy 3D temporal attention buffers. Best suited for 12 GB+ unified RAM devices.",
            license = "Stability Community License",
            sizeBytes = (4.2 * GIB).toLong(),
            minRamBytes = 12L * GIB,
            minFreeStorageBytes = 7L * GIB,
            requires64Bit = true,
            requiresVulkan = true,
            supportedModes = listOf(GenerationModeId.IMAGE_TO_VIDEO),
            supportedDurations = listOf(5),
            supportedResolutions = listOf(VideoResolution.RES_480P),
            supportsFirstLastFrame = false,
            supportsCharacterReference = false,
            recommendedRuntime = "Native Vulkan / ONNX Runtime Mobile (not bundled)",
            cpuCompatibilityNote = "High OOM risk on 6–8 GB devices during 3D attention passes.",
            gpuCompatibilityNote = "Requires FP16/INT4 Vulkan shader support and large contiguous GPU allocations.",
            targetOutputHint = "Image-to-Video only; high memory footprint on phones",
            isBuiltIn = false,
            supportedExtensions = listOf("gguf", "onnx", "safetensors", "bin"),
            runtimeNote = "Not installed — requires 12 GB+ RAM and a compiled native diffusion runtime.",
        ),
        LocalVideoModelSpec(
            id = "wan_2_1_t2v_1_3b_q4",
            displayName = "Wan 2.1 1.3B (Q4 Target)",
            family = "Wan / Diffusion Transformer",
            architecture = "DiT 1.3B + T5 Text Encoder",
            format = "GGUF / ONNX (INT4)",
            description = "Open-weight compact Text-to-Video & Image-to-Video DiT. Even quantized, the T5 text encoder and temporal activations exceed typical free RAM on 8 GB mobile devices.",
            license = "Apache-2.0",
            sizeBytes = (9.5 * GIB).toLong(),
            minRamBytes = 12L * GIB,
            minFreeStorageBytes = 12L * GIB,
            requires64Bit = true,
            requiresVulkan = true,
            supportedModes = listOf(GenerationModeId.TEXT_TO_VIDEO, GenerationModeId.IMAGE_TO_VIDEO),
            supportedDurations = listOf(5, 6),
            supportedResolutions = listOf(VideoResolution.RES_480P),
            supportsFirstLastFrame = false,
            supportsCharacterReference = false,
            recommendedRuntime = "Native GGML Vulkan (not bundled)",
            cpuCompatibilityNote = "Typically exceeds OS per-process memory cap on 6–8 GB Android phones.",
            gpuCompatibilityNote = "Requires 64-bit Vulkan compute with high VRAM/shared-memory headroom.",
            targetOutputHint = "12 GB+ RAM target; long generation times (60–90+ min on mobile)",
            isBuiltIn = false,
            supportedExtensions = listOf("gguf", "onnx", "safetensors", "bin"),
            runtimeNote = "Not installed — requires 12 GB+ RAM and a compiled native diffusion runtime.",
        ),
        LocalVideoModelSpec(
            id = "ltx_video_2b_int4",
            displayName = "LTX-Video 2B (DiT)",
            family = "Lightricks LTX",
            architecture = "Diffusion Transformer 2B (Keyframe-Capable)",
            format = "GGUF / SafeTensors (INT4)",
            description = "High-parameter Diffusion Transformer capable of First/Last Frame conditioning on desktop GPUs. Typically requires ~24–32 GB system/VRAM.",
            license = "Apache-2.0",
            sizeBytes = 6L * GIB,
            minRamBytes = 24L * GIB,
            minFreeStorageBytes = 10L * GIB,
            requires64Bit = true,
            requiresVulkan = true,
            supportedModes = listOf(
                GenerationModeId.TEXT_TO_VIDEO,
                GenerationModeId.IMAGE_TO_VIDEO,
                GenerationModeId.FIRST_LAST_FRAME,
            ),
            supportedDurations = listOf(5, 6),
            supportedResolutions = listOf(VideoResolution.RES_480P, VideoResolution.RES_720P),
            supportsFirstLastFrame = true,
            supportsCharacterReference = false,
            recommendedRuntime = "Desktop Vulkan / CUDA (exceeds mobile devices)",
            cpuCompatibilityNote = "Incompatible with mobile RAM budgets.",
            gpuCompatibilityNote = "Requires desktop-class GPU VRAM.",
            targetOutputHint = "Desktop-only (24 GB+ RAM); First/Last Frame shown only when supported",
            isBuiltIn = false,
            supportedExtensions = listOf("gguf", "onnx", "safetensors", "bin"),
            runtimeNote = "Not installed — exceeds typical mobile hardware limits.",
        ),
    )

    fun findLocalModel(id: String): LocalVideoModelSpec =
        LOCAL_MODEL_CATALOG.firstOrNull { it.id == id } ?: LOCAL_MODEL_CATALOG.first()

    val SUPPORTED_COUNTRY_CODES = listOf(
        CountryDialCode("IN", "India", "+91", 10, 10),
        CountryDialCode("US", "United States", "+1", 10, 10),
        CountryDialCode("GB", "United Kingdom", "+44", 10, 11),
        CountryDialCode("AE", "UAE", "+971", 9, 9),
        CountryDialCode("SG", "Singapore", "+65", 8, 8),
        CountryDialCode("AU", "Australia", "+61", 9, 9),
        CountryDialCode("DE", "Germany", "+49", 10, 11),
        CountryDialCode("JP", "Japan", "+81", 10, 10),
    )

    fun formatBytes(bytes: Long?): String {
        if (bytes == null || bytes < 0L) return "Unavailable"
        if (bytes == 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val idx = min(units.lastIndex, floor(ln(bytes.toDouble()) / ln(1024.0)).toInt())
        val value = bytes / 1024.0.pow(idx.toDouble())
        return if (value >= 100.0 || idx == 0) {
            String.format(Locale.US, "%.0f %s", value, units[idx])
        } else {
            String.format(Locale.US, "%.1f %s", value, units[idx])
        }
    }
}
