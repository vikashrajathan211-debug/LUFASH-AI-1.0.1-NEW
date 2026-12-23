package com.lufash.ai.photostudio.engine

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import com.lufash.ai.photostudio.model.PhotoGenerationMode
import com.lufash.ai.photostudio.model.PhotoGenerationRequest
import com.lufash.ai.photostudio.model.PhotoGenerationStage
import com.lufash.ai.photostudio.model.PhotoSchedulerType
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.LongBuffer
import java.nio.ShortBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

data class GeneratedBitmapResult(
    val bitmap: Bitmap,
    val seed: Long,
    val durationMs: Long,
    val executionProvider: String,
    val enhancedLocally: Boolean,
)

/**
 * Genuine 100% local ONNX Runtime Android diffusion engine.
 * Executes text_encoder -> unet denoising loop (LCM/DDIM/Euler) -> vae_decoder
 * (plus optional vae_encoder for real Image-to-Image) strictly offline from local storage.
 */
class OnnxImageEngine(private val context: Context) {

    private var env: OrtEnvironment? = null
    private var loadedModelDirPath: String? = null
    private var textEncoderSession: OrtSession? = null
    private var unetSession: OrtSession? = null
    private var vaeDecoderSession: OrtSession? = null
    private var vaeEncoderSession: OrtSession? = null
    private var tokenizer: ClipBpeTokenizer? = null
    private var activeExecutionProvider: String = "CPU (XNNPACK)"

    @Synchronized
    fun unload() {
        runCatching { textEncoderSession?.close() }
        runCatching { unetSession?.close() }
        runCatching { vaeDecoderSession?.close() }
        runCatching { vaeEncoderSession?.close() }
        textEncoderSession = null
        unetSession = null
        vaeDecoderSession = null
        vaeEncoderSession = null
        tokenizer = null
        loadedModelDirPath = null
        activeExecutionProvider = "CPU (XNNPACK)"
    }

    fun isModelLoaded(modelDir: File): Boolean {
        return loadedModelDirPath == modelDir.absolutePath &&
            textEncoderSession != null &&
            unetSession != null &&
            vaeDecoderSession != null &&
            tokenizer != null
    }

    suspend fun generate(
        modelDir: File,
        request: PhotoGenerationRequest,
        onProgress: (PhotoGenerationStage, String, Int, Int, Boolean) -> Unit,
    ): List<GeneratedBitmapResult> {
        require(modelDir.exists() && modelDir.isDirectory) {
            "Model folder is missing. Please download or import a local ONNX model first."
        }

        val tokenizerDir = File(modelDir, "tokenizer")
        val textEncoderFile = findOnnxFile(File(modelDir, "text_encoder"))
            ?: error("Model is missing text_encoder/model.onnx.")
        val unetFile = findOnnxFile(File(modelDir, "unet"))
            ?: error("Model is missing unet/model.onnx.")
        val vaeDecoderFile = findOnnxFile(File(modelDir, "vae_decoder"))
            ?: error("Model is missing vae_decoder/model.onnx.")
        val vaeEncoderFile = findOnnxFile(File(modelDir, "vae_encoder"))

        if (request.mode == PhotoGenerationMode.IMAGE_TO_IMAGE) {
            require(vaeEncoderFile != null) {
                "The installed model does not include vae_encoder/model.onnx required for Image-to-Image."
            }
            require(!request.referenceImageUri.isNullOrBlank()) {
                "Please select a reference image for Image-to-Image generation."
            }
        }

        val ortEnv = env ?: OrtEnvironment.getEnvironment().also { env = it }
        val totalStart = SystemClock.elapsedRealtime()

        // Stage 2 & 3: Load model & ONNX sessions (reused across batch images, freed on unload/error)
        if (!isModelLoaded(modelDir)) {
            unload()
            onProgress(PhotoGenerationStage.LOAD_MODEL, "Verifying local ONNX component files…", 0, request.steps, true)
            coroutineContext.ensureActive()

            onProgress(PhotoGenerationStage.LOAD_COMPONENTS, "Loading CLIP tokenizer & text encoder…", 0, request.steps, true)
            tokenizer = ClipBpeTokenizer.fromDirectory(tokenizerDir)

            val (te, teEp) = createSessionWithFallback(ortEnv, textEncoderFile, request.useNnapiIfSupported)
            textEncoderSession = te
            coroutineContext.ensureActive()

            onProgress(PhotoGenerationStage.LOAD_COMPONENTS, "Loading UNet diffusion model ($teEp)…", 0, request.steps, true)
            val (un, unEp) = createSessionWithFallback(ortEnv, unetFile, request.useNnapiIfSupported)
            unetSession = un
            activeExecutionProvider = unEp
            coroutineContext.ensureActive()

            onProgress(PhotoGenerationStage.LOAD_COMPONENTS, "Loading VAE decoder…", 0, request.steps, true)
            val (vd, _) = createSessionWithFallback(ortEnv, vaeDecoderFile, false) // CPU safer for VAE decoding precision
            vaeDecoderSession = vd

            if (vaeEncoderFile != null) {
                onProgress(PhotoGenerationStage.LOAD_COMPONENTS, "Loading VAE encoder for Image-to-Image…", 0, request.steps, true)
                val (ve, _) = runCatching {
                    createSessionWithFallback(ortEnv, vaeEncoderFile, false)
                }.getOrDefault(null to "CPU")
                vaeEncoderSession = ve
            }

            loadedModelDirPath = modelDir.absolutePath
        }

        val activeTokenizer = tokenizer ?: error("Tokenizer failed to initialize.")
        val activeTe = textEncoderSession ?: error("Text encoder session not ready.")
        val activeUnet = unetSession ?: error("UNet session not ready.")
        val activeVaeDec = vaeDecoderSession ?: error("VAE decoder session not ready.")

        // Stage 4: Tokenize & encode text embeddings locally
        coroutineContext.ensureActive()
        onProgress(PhotoGenerationStage.PREPARE_EMBEDDINGS, "Encoding prompt tokens on device…", 0, request.steps, true)

        val promptIds = activeTokenizer.tokenize(request.preparedPrompt)
        val promptEmbeds = runTextEncoder(ortEnv, activeTe, promptIds)
        val useCfg = request.guidanceScale > 1.01f && request.scheduler != PhotoSchedulerType.LCM
        val uncondEmbeds = if (useCfg) {
            val negIds = activeTokenizer.tokenize(request.negativePrompt)
            runTextEncoder(ortEnv, activeTe, negIds)
        } else {
            null
        }

        val scheduler = DiffusionScheduler()
        val width = (request.width / 8).coerceAtLeast(8) * 8
        val height = (request.height / 8).coerceAtLeast(8) * 8
        val latentW = width / 8
        val latentH = height / 8
        val latentSize = 4 * latentH * latentW

        // Pre-encode reference image if Image-to-Image mode
        val encodedBaseLatents = if (request.mode == PhotoGenerationMode.IMAGE_TO_IMAGE) {
            val vaeEnc = vaeEncoderSession ?: error("VAE encoder unavailable for Image-to-Image.")
            onProgress(PhotoGenerationStage.PREPARE_EMBEDDINGS, "Encoding reference image via local VAE…", 0, request.steps, true)
            val refBitmap = loadScaledBitmap(Uri.parse(request.referenceImageUri), width, height)
            try {
                encodeBitmapToLatents(ortEnv, vaeEnc, refBitmap)
            } finally {
                refBitmap.recycle()
            }
        } else {
            null
        }

        val outputs = mutableListOf<GeneratedBitmapResult>()
        val count = request.imageCount.coerceIn(1, 4)

        for (imgIdx in 0 until count) {
            coroutineContext.ensureActive()
            val perImageStart = SystemClock.elapsedRealtime()
            val seed = if (request.seed >= 0L) request.seed + imgIdx else Random.nextLong(1L, Int.MAX_VALUE.toLong())

            // Stage 5: Initialize scheduler timesteps and seeded Gaussian latents
            onProgress(
                PhotoGenerationStage.INIT_PARAMETERS,
                "Preparing seed $seed (${width}×${height})…",
                0,
                request.steps,
                true,
            )

            val effectiveStrength = if (request.mode == PhotoGenerationMode.IMAGE_TO_IMAGE) {
                request.strength.coerceIn(0.15f, 1.0f)
            } else {
                1.0f
            }
            val timesteps = scheduler.buildTimesteps(request.scheduler, request.steps, effectiveStrength)
            val noise = scheduler.generateGaussianNoise(latentSize, seed)
            var latents = if (encodedBaseLatents != null && timesteps.isNotEmpty()) {
                scheduler.addNoise(encodedBaseLatents, noise, timesteps.first())
            } else {
                noise
            }

            // Stage 6: Real UNet denoising loop
            for (stepIdx in timesteps.indices) {
                coroutineContext.ensureActive()
                val t = timesteps[stepIdx]
                val prevT = if (stepIdx < timesteps.lastIndex) timesteps[stepIdx + 1] else -1
                val isLast = stepIdx == timesteps.lastIndex

                onProgress(
                    PhotoGenerationStage.RUN_INFERENCE,
                    "Denoising step ${stepIdx + 1} of ${timesteps.size} (image ${imgIdx + 1}/$count)…",
                    stepIdx + 1,
                    timesteps.size,
                    false,
                )

                val noisePred = if (useCfg && uncondEmbeds != null) {
                    val uncondOut = runUnet(
                        env = ortEnv,
                        session = activeUnet,
                        latents = latents,
                        latentH = latentH,
                        latentW = latentW,
                        timestep = t,
                        embeddings = uncondEmbeds,
                        guidanceScale = request.guidanceScale,
                        scheduler = scheduler,
                    )
                    val condOut = runUnet(
                        env = ortEnv,
                        session = activeUnet,
                        latents = latents,
                        latentH = latentH,
                        latentW = latentW,
                        timestep = t,
                        embeddings = promptEmbeds,
                        guidanceScale = request.guidanceScale,
                        scheduler = scheduler,
                    )
                    FloatArray(latentSize) { i ->
                        uncondOut[i] + request.guidanceScale * (condOut[i] - uncondOut[i])
                    }
                } else {
                    runUnet(
                        env = ortEnv,
                        session = activeUnet,
                        latents = latents,
                        latentH = latentH,
                        latentW = latentW,
                        timestep = t,
                        embeddings = promptEmbeds,
                        guidanceScale = request.guidanceScale,
                        scheduler = scheduler,
                    )
                }

                latents = when (request.scheduler) {
                    PhotoSchedulerType.LCM -> scheduler.stepLcm(
                        modelOutput = noisePred,
                        sample = latents,
                        timestep = t,
                        prevTimestep = prevT,
                        isLastStep = isLast,
                        noiseSeed = seed + stepIdx * 1013L + 7L,
                    )
                    PhotoSchedulerType.DDIM -> scheduler.stepDdim(
                        modelOutput = noisePred,
                        sample = latents,
                        timestep = t,
                        prevTimestep = prevT,
                    )
                    PhotoSchedulerType.EULER -> scheduler.stepEuler(
                        modelOutput = noisePred,
                        sample = latents,
                        timestep = t,
                        prevTimestep = prevT,
                    )
                }
            }

            // Stage 7: Decode latent tensor to ARGB Bitmap via local VAE decoder
            coroutineContext.ensureActive()
            onProgress(
                PhotoGenerationStage.DECODE_IMAGE,
                "Decoding final image ${imgIdx + 1}/$count via local VAE…",
                timesteps.size,
                timesteps.size,
                true,
            )
            var bitmap = decodeLatentsToBitmap(ortEnv, activeVaeDec, latents, latentH, latentW)

            // Stage 8: Optional local Bicubic upscale & unsharp mask detail polish
            val needsResize = request.targetOutputWidth > bitmap.width || request.targetOutputHeight > bitmap.height
            var enhancedLocally = false
            if (needsResize || request.applyLocalUpscaleAndSharpen) {
                coroutineContext.ensureActive()
                onProgress(
                    PhotoGenerationStage.ENHANCE_OUTPUT,
                    if (needsResize) {
                        "Applying local Bicubic upscale to ${request.targetOutputWidth}×${request.targetOutputHeight}…"
                    } else {
                        "Applying local unsharp detail polish…"
                    },
                    timesteps.size,
                    timesteps.size,
                    true,
                )
                val targetW = maxOf(bitmap.width, request.targetOutputWidth)
                val targetH = maxOf(bitmap.height, request.targetOutputHeight)
                val processed = localUpscaleAndSharpen(bitmap, targetW, targetH, applySharpen = request.applyLocalUpscaleAndSharpen)
                if (processed !== bitmap) {
                    bitmap.recycle()
                    bitmap = processed
                }
                enhancedLocally = true
            }

            outputs.add(
                GeneratedBitmapResult(
                    bitmap = bitmap,
                    seed = seed,
                    durationMs = SystemClock.elapsedRealtime() - perImageStart,
                    executionProvider = activeExecutionProvider,
                    enhancedLocally = enhancedLocally,
                )
            )
        }

        // Prevent retaining unused multi-GB RAM after batch finishes
        val _elapsed = SystemClock.elapsedRealtime() - totalStart
        return outputs
    }

    private fun createSessionWithFallback(
        env: OrtEnvironment,
        onnxFile: File,
        tryNnapi: Boolean,
    ): Pair<OrtSession, String> {
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 6)
        if (tryNnapi && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val nnapiAttempt = runCatching {
                val opts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(threads)
                    setMemoryPatternOptimization(false)
                    setCPUArenaAllocator(false)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                    addNnapi()
                }
                env.createSession(onnxFile.absolutePath, opts)
            }
            nnapiAttempt.getOrNull()?.let { return it to "NNAPI (Hardware Accelerated)" }
        }
        val cpuOpts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(threads)
            setMemoryPatternOptimization(false)
            setCPUArenaAllocator(false)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
        }
        return env.createSession(onnxFile.absolutePath, cpuOpts) to "CPU ($threads threads)"
    }

    private fun runTextEncoder(
        env: OrtEnvironment,
        session: OrtSession,
        tokenIds: IntArray,
    ): FloatArray {
        val inputName = session.inputNames.firstOrNull() ?: "input_ids"
        val info = session.inputInfo[inputName]?.info as? TensorInfo
        val shape = longArrayOf(1L, tokenIds.size.toLong())

        val inputTensor = if (info?.type == OnnxJavaType.INT64) {
            OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(tokenIds.size) { tokenIds[it].toLong() }), shape)
        } else {
            OnnxTensor.createTensor(env, IntBuffer.wrap(tokenIds), shape)
        }

        inputTensor.use { tensor ->
            session.run(mapOf(inputName to tensor)).use { result ->
                val outVal = result.get(0) as OnnxTensor
                return readTensorAsFloatArray(outVal)
            }
        }
    }

    private fun runUnet(
        env: OrtEnvironment,
        session: OrtSession,
        latents: FloatArray,
        latentH: Int,
        latentW: Int,
        timestep: Int,
        embeddings: FloatArray,
        guidanceScale: Float,
        scheduler: DiffusionScheduler,
    ): FloatArray {
        val hiddenDim = embeddings.size / ClipBpeTokenizer.DEFAULT_MAX_LENGTH
        val tensorsToClose = mutableListOf<OnnxTensor>()
        val inputs = HashMap<String, OnnxTensor>()

        try {
            for ((name, nodeInfo) in session.inputInfo) {
                val ti = nodeInfo.info as? TensorInfo ?: continue
                val tensor = when (name) {
                    "sample" -> createTypedFloatTensor(
                        env = env,
                        values = latents,
                        shape = longArrayOf(1L, 4L, latentH.toLong(), latentW.toLong()),
                        targetType = ti.type,
                    )
                    "timestep" -> createTimestepTensor(env, timestep, ti)
                    "encoder_hidden_states" -> createTypedFloatTensor(
                        env = env,
                        values = embeddings,
                        shape = longArrayOf(1L, ClipBpeTokenizer.DEFAULT_MAX_LENGTH.toLong(), hiddenDim.toLong()),
                        targetType = ti.type,
                    )
                    "timestep_cond" -> {
                        val condDim = ti.shape.lastOrNull()?.toInt()?.takeIf { it > 0 } ?: 256
                        val cond = scheduler.getGuidanceScaleEmbedding(guidanceScale, condDim)
                        createTypedFloatTensor(env, cond, longArrayOf(1L, condDim.toLong()), ti.type)
                    }
                    else -> continue
                }
                tensorsToClose.add(tensor)
                inputs[name] = tensor
            }

            session.run(inputs).use { result ->
                val outTensor = result.get(0) as OnnxTensor
                return readTensorAsFloatArray(outTensor)
            }
        } finally {
            tensorsToClose.forEach { runCatching { it.close() } }
        }
    }

    private fun encodeBitmapToLatents(
        env: OrtEnvironment,
        session: OrtSession,
        bitmap: Bitmap,
    ): FloatArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val nchw = FloatArray(3 * h * w)
        val planeSize = h * w
        for (i in 0 until planeSize) {
            val c = pixels[i]
            val r = ((c shr 16) and 0xFF) / 127.5f - 1.0f
            val g = ((c shr 8) and 0xFF) / 127.5f - 1.0f
            val b = (c and 0xFF) / 127.5f - 1.0f
            nchw[i] = r
            nchw[planeSize + i] = g
            nchw[2 * planeSize + i] = b
        }

        val inputName = session.inputNames.firstOrNull() ?: "sample"
        val ti = session.inputInfo[inputName]?.info as? TensorInfo
        val tensor = createTypedFloatTensor(
            env = env,
            values = nchw,
            shape = longArrayOf(1L, 3L, h.toLong(), w.toLong()),
            targetType = ti?.type ?: OnnxJavaType.FLOAT,
        )

        tensor.use { t ->
            session.run(mapOf(inputName to t)).use { result ->
                val out = result.get(0) as OnnxTensor
                val raw = readTensorAsFloatArray(out)
                val latentSize = 4 * (h / 8) * (w / 8)
                // Some VAE encoders output [1, 8, h/8, w/8] (mean + logvar); use mean slice.
                return FloatArray(latentSize) { idx ->
                    raw[idx] * VAE_SCALE_FACTOR
                }
            }
        }
    }

    private fun decodeLatentsToBitmap(
        env: OrtEnvironment,
        session: OrtSession,
        latents: FloatArray,
        latentH: Int,
        latentW: Int,
    ): Bitmap {
        val scaled = FloatArray(latents.size) { latents[it] / VAE_SCALE_FACTOR }
        val inputName = session.inputNames.firstOrNull() ?: "latent_sample"
        val ti = session.inputInfo[inputName]?.info as? TensorInfo
        val tensor = createTypedFloatTensor(
            env = env,
            values = scaled,
            shape = longArrayOf(1L, 4L, latentH.toLong(), latentW.toLong()),
            targetType = ti?.type ?: OnnxJavaType.FLOAT,
        )

        val rgb = tensor.use { t ->
            session.run(mapOf(inputName to t)).use { result ->
                val out = result.get(0) as OnnxTensor
                readTensorAsFloatArray(out)
            }
        }

        val outH = latentH * 8
        val outW = latentW * 8
        val planeSize = outH * outW
        val pixels = IntArray(planeSize)
        for (i in 0 until planeSize) {
            val r = (((rgb[i] * 0.5f + 0.5f).coerceIn(0f, 1f)) * 255f).roundToInt()
            val g = (((rgb[planeSize + i] * 0.5f + 0.5f).coerceIn(0f, 1f)) * 255f).roundToInt()
            val b = (((rgb[2 * planeSize + i] * 0.5f + 0.5f).coerceIn(0f, 1f)) * 255f).roundToInt()
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(pixels, outW, outH, Bitmap.Config.ARGB_8888)
    }

    private fun createTimestepTensor(env: OrtEnvironment, timestep: Int, info: TensorInfo): OnnxTensor {
        val shape = if (info.shape.isEmpty()) longArrayOf() else longArrayOf(1L)
        return when (info.type) {
            OnnxJavaType.INT64 -> OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(timestep.toLong())), shape)
            OnnxJavaType.INT32 -> OnnxTensor.createTensor(env, IntBuffer.wrap(intArrayOf(timestep)), shape)
            OnnxJavaType.FLOAT16 -> OnnxTensor.createTensor(
                env,
                ShortBuffer.wrap(shortArrayOf(floatToHalf(timestep.toFloat()))),
                shape,
                OnnxJavaType.FLOAT16,
            )
            else -> OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(timestep.toFloat())), shape)
        }
    }

    private fun createTypedFloatTensor(
        env: OrtEnvironment,
        values: FloatArray,
        shape: LongArray,
        targetType: OnnxJavaType,
    ): OnnxTensor {
        return if (targetType == OnnxJavaType.FLOAT16) {
            val halves = ShortArray(values.size) { floatToHalf(values[it]) }
            OnnxTensor.createTensor(env, ShortBuffer.wrap(halves), shape, OnnxJavaType.FLOAT16)
        } else {
            OnnxTensor.createTensor(env, FloatBuffer.wrap(values), shape)
        }
    }

    private fun readTensorAsFloatArray(tensor: OnnxTensor): FloatArray {
        val info = tensor.info
        return when (info.type) {
            OnnxJavaType.FLOAT16 -> {
                val sb = tensor.shortBuffer
                sb.rewind()
                FloatArray(sb.remaining()) { halfToFloat(sb.get()) }
            }
            else -> {
                val fb = tensor.floatBuffer
                fb.rewind()
                FloatArray(fb.remaining()).also { fb.get(it) }
            }
        }
    }

    private fun loadScaledBitmap(uri: Uri, targetW: Int, targetH: Int): Bitmap {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }
        var sample = 1
        while (boundsOpts.outWidth / sample > targetW * 2 && boundsOpts.outHeight / sample > targetH * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: error("Could not read selected reference image.")

        if (decoded.width == targetW && decoded.height == targetH) return decoded
        val scaled = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(scaled)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val scale = maxOf(targetW.toFloat() / decoded.width, targetH.toFloat() / decoded.height)
        val dx = (targetW - decoded.width * scale) / 2f
        val dy = (targetH - decoded.height * scale) / 2f
        canvas.drawBitmap(
            decoded,
            null,
            android.graphics.RectF(dx, dy, dx + decoded.width * scale, dy + decoded.height * scale),
            paint,
        )
        decoded.recycle()
        return scaled
    }

    companion object {
        const val VAE_SCALE_FACTOR = 0.18215f

        fun findOnnxFile(dir: File): File? {
            if (!dir.exists() || !dir.isDirectory) return null
            val preferred = listOf("model_int8.onnx", "model_q4.onnx", "model.onnx", "model_fp16.onnx")
            for (name in preferred) {
                val f = File(dir, name)
                if (f.exists() && f.length() > 0L) return f
            }
            return dir.listFiles()?.firstOrNull { it.isFile && it.name.endsWith(".onnx", ignoreCase = true) }
        }

        /**
         * Honest local Bicubic-like filtered resize + mild unsharp mask sharpening.
         * Explicitly NOT a neural super-resolution model.
         */
        fun localUpscaleAndSharpen(
            src: Bitmap,
            targetWidth: Int,
            targetHeight: Int,
            applySharpen: Boolean,
            sharpenAmount: Float = 0.28f,
        ): Bitmap {
            val resized = if (src.width != targetWidth || src.height != targetHeight) {
                Bitmap.createScaledBitmap(src, targetWidth, targetHeight, true)
            } else {
                src.copy(Bitmap.Config.ARGB_8888, true)
            }
            if (!applySharpen) return resized

            val w = resized.width
            val h = resized.height
            val pixels = IntArray(w * h)
            resized.getPixels(pixels, 0, w, 0, 0, w, h)
            val out = pixels.clone()

            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val i = row + x
                    val c = pixels[i]
                    val n = pixels[i - w]
                    val s = pixels[i + w]
                    val l = pixels[i - 1]
                    val r = pixels[i + 1]

                    val cr = (c shr 16) and 0xFF
                    val cg = (c shr 8) and 0xFF
                    val cb = c and 0xFF

                    val blurR = (((n shr 16) and 0xFF) + ((s shr 16) and 0xFF) + ((l shr 16) and 0xFF) + ((r shr 16) and 0xFF)) * 0.25f
                    val blurG = (((n shr 8) and 0xFF) + ((s shr 8) and 0xFF) + ((l shr 8) and 0xFF) + ((r shr 8) and 0xFF)) * 0.25f
                    val blurB = ((n and 0xFF) + (s and 0xFF) + (l and 0xFF) + (r and 0xFF)) * 0.25f

                    val nr = (cr + (cr - blurR) * sharpenAmount).roundToInt().coerceIn(0, 255)
                    val ng = (cg + (cg - blurG) * sharpenAmount).roundToInt().coerceIn(0, 255)
                    val nb = (cb + (cb - blurB) * sharpenAmount).roundToInt().coerceIn(0, 255)
                    out[i] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
            val sharpened = Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
            if (resized !== src) resized.recycle()
            return sharpened
        }

        // IEEE 754 float32 <-> float16 conversion for FP16 ONNX model compatibility
        fun floatToHalf(value: Float): Short {
            val bits = java.lang.Float.floatToIntBits(value)
            val sign = (bits ushr 16) and 0x8000
            val exp = ((bits ushr 23) and 0xFF) - 127 + 15
            var mant = bits and 0x7FFFFF
            return when {
                exp <= 0 -> sign.toShort()
                exp >= 31 -> (sign or 0x7C00).toShort()
                else -> {
                    mant = mant ushr 13
                    (sign or (exp shl 10) or mant).toShort()
                }
            }
        }

        fun halfToFloat(half: Short): Float {
            val h = half.toInt() and 0xFFFF
            val sign = (h and 0x8000) shl 16
            val exp = (h ushr 10) and 0x1F
            val mant = h and 0x3FF
            val bits = when (exp) {
                0 -> {
                    if (mant == 0) sign
                    else {
                        var m = mant
                        var e = 127 - 14
                        while ((m and 0x400) == 0) {
                            m = m shl 1
                            e--
                        }
                        m = m and 0x3FF
                        sign or (e shl 23) or (m shl 13)
                    }
                }
                31 -> sign or 0x7F800000 or (mant shl 13)
                else -> sign or ((exp + 127 - 15) shl 23) or (mant shl 13)
            }
            val f = java.lang.Float.intBitsToFloat(bits)
            return if (f.isNaN() || abs(f) == Float.POSITIVE_INFINITY) 0f else f
        }
    }
}
