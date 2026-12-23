package com.lufash.ai.photostudio.engine

import com.lufash.ai.photostudio.model.PhotoSchedulerType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure-Kotlin diffusion noise schedulers matching Hugging Face Diffusers math
 * for scaled-linear beta schedules (SD 1.5 / DreamShaper / LCM).
 */
class DiffusionScheduler(
    private val numTrainTimesteps: Int = 1000,
    betaStart: Float = 0.00085f,
    betaEnd: Float = 0.012f,
    private val finalAlphaCumProd: Float = 1.0f,
    private val timestepScaling: Float = 10.0f,
) {
    val alphasCumProd: FloatArray = FloatArray(numTrainTimesteps)

    init {
        val sqrtStart = sqrt(betaStart.toDouble())
        val sqrtEnd = sqrt(betaEnd.toDouble())
        var prod = 1.0
        for (i in 0 until numTrainTimesteps) {
            val frac = if (numTrainTimesteps > 1) i.toDouble() / (numTrainTimesteps - 1) else 0.0
            val s = sqrtStart + (sqrtEnd - sqrtStart) * frac
            val beta = s * s
            val alpha = 1.0 - beta
            prod *= alpha
            alphasCumProd[i] = prod.toFloat()
        }
    }

    fun buildTimesteps(
        type: PhotoSchedulerType,
        numInferenceSteps: Int,
        strength: Float = 1.0f,
    ): IntArray {
        val steps = numInferenceSteps.coerceIn(1, numTrainTimesteps)
        val full = when (type) {
            PhotoSchedulerType.LCM -> {
                // Uniformly spaced timesteps matching Diffusers LCMScheduler (e.g., 4 steps -> ~999, 749, 499, 249)
                val c = numTrainTimesteps / steps
                IntArray(steps) { idx ->
                    val t = (steps - 1 - idx) * c + (c - 1)
                    t.coerceIn(0, numTrainTimesteps - 1)
                }
            }
            PhotoSchedulerType.EULER, PhotoSchedulerType.DDIM -> {
                val ratio = numTrainTimesteps.toDouble() / steps.toDouble()
                IntArray(steps) { idx ->
                    val t = ((steps - 1 - idx) * ratio).toInt()
                    t.coerceIn(0, numTrainTimesteps - 1)
                }
            }
        }
        val clampedStrength = strength.coerceIn(0.05f, 1.0f)
        if (clampedStrength >= 0.999f || full.size == 1) return full
        val initSteps = (steps * clampedStrength).toInt().coerceIn(1, steps)
        val startIndex = (steps - initSteps).coerceIn(0, steps - 1)
        return full.copyOfRange(startIndex, steps)
    }

    /**
     * Generates deterministic standard-normal Gaussian noise using Box-Muller transform.
     */
    fun generateGaussianNoise(size: Int, seed: Long): FloatArray {
        val rng = Random(seed)
        val out = FloatArray(size)
        var i = 0
        while (i < size) {
            var u1 = rng.nextDouble()
            if (u1 < 1e-12) u1 = 1e-12
            val u2 = rng.nextDouble()
            val mag = sqrt(-2.0 * ln(u1))
            val z0 = (mag * cos(2.0 * PI * u2)).toFloat()
            val z1 = (mag * sin(2.0 * PI * u2)).toFloat()
            out[i++] = z0
            if (i < size) out[i++] = z1
        }
        return out
    }

    /**
     * Forward diffusion q(x_t | x_0) used for real Image-to-Image generation.
     */
    fun addNoise(
        originalLatents: FloatArray,
        noise: FloatArray,
        timestep: Int,
    ): FloatArray {
        val t = timestep.coerceIn(0, numTrainTimesteps - 1)
        val alphaBar = alphasCumProd[t]
        val sqrtAlpha = sqrt(alphaBar.toDouble()).toFloat()
        val sqrtOneMinusAlpha = sqrt((1.0 - alphaBar.toDouble()).coerceAtLeast(0.0)).toFloat()
        return FloatArray(originalLatents.size) { i ->
            sqrtAlpha * originalLatents[i] + sqrtOneMinusAlpha * noise[i]
        }
    }

    /**
     * 256-dim sinusoidal guidance-scale embedding expected by LCM UNets with timestep_cond.
     */
    fun getGuidanceScaleEmbedding(guidanceScale: Float, embeddingDim: Int = 256): FloatArray {
        val w = guidanceScale * 1000f
        val halfDim = embeddingDim / 2
        val embScale = ln(10000.0) / (halfDim - 1).coerceAtLeast(1)
        val out = FloatArray(embeddingDim)
        for (i in 0 until halfDim) {
            val freq = kotlin.math.exp(-i * embScale) * w
            out[i] = sin(freq).toFloat()
            out[i + halfDim] = cos(freq).toFloat()
        }
        return out
    }

    /**
     * One denoising update matching Diffusers LCMScheduler.step for epsilon prediction.
     */
    fun stepLcm(
        modelOutput: FloatArray,
        sample: FloatArray,
        timestep: Int,
        prevTimestep: Int,
        isLastStep: Boolean,
        noiseSeed: Long,
    ): FloatArray {
        val t = timestep.coerceIn(0, numTrainTimesteps - 1)
        val alphaProdT = alphasCumProd[t]
        val betaProdT = 1.0f - alphaProdT
        val sqrtAlphaT = sqrt(alphaProdT.toDouble()).toFloat()
        val sqrtBetaT = sqrt(betaProdT.toDouble()).toFloat()

        // Boundary condition scalings (sigma_data = 0.5)
        val scaledT = t * timestepScaling
        val sigmaDataSq = 0.25f
        val cSkip = sigmaDataSq / (scaledT * scaledT + sigmaDataSq)
        val cOut = scaledT / sqrt((scaledT * scaledT + sigmaDataSq).toDouble()).toFloat()

        val out = FloatArray(sample.size)
        val noise = if (!isLastStep && prevTimestep >= 0) generateGaussianNoise(sample.size, noiseSeed) else null
        val prevAlpha = if (prevTimestep >= 0) alphasCumProd[prevTimestep.coerceIn(0, numTrainTimesteps - 1)] else finalAlphaCumProd
        val prevSqrtAlpha = sqrt(prevAlpha.toDouble()).toFloat()
        val prevSqrtBeta = sqrt((1.0 - prevAlpha.toDouble()).coerceAtLeast(0.0)).toFloat()

        for (i in sample.indices) {
            val predOriginal = (sample[i] - sqrtBetaT * modelOutput[i]) / sqrtAlphaT.coerceAtLeast(1e-6f)
            val denoised = cOut * predOriginal + cSkip * sample[i]
            out[i] = if (isLastStep || noise == null) {
                denoised
            } else {
                prevSqrtAlpha * denoised + prevSqrtBeta * noise[i]
            }
        }
        return out
    }

    /**
     * One denoising update matching DDIMScheduler (eta = 0 deterministic).
     */
    fun stepDdim(
        modelOutput: FloatArray,
        sample: FloatArray,
        timestep: Int,
        prevTimestep: Int,
    ): FloatArray {
        val t = timestep.coerceIn(0, numTrainTimesteps - 1)
        val alphaProdT = alphasCumProd[t]
        val alphaProdPrev = if (prevTimestep >= 0) {
            alphasCumProd[prevTimestep.coerceIn(0, numTrainTimesteps - 1)]
        } else {
            finalAlphaCumProd
        }
        val sqrtAlphaT = sqrt(alphaProdT.toDouble()).toFloat()
        val sqrtBetaT = sqrt((1.0 - alphaProdT.toDouble()).coerceAtLeast(0.0)).toFloat()
        val sqrtAlphaPrev = sqrt(alphaProdPrev.toDouble()).toFloat()
        val sqrtBetaPrev = sqrt((1.0 - alphaProdPrev.toDouble()).coerceAtLeast(0.0)).toFloat()

        return FloatArray(sample.size) { i ->
            val eps = modelOutput[i]
            val predX0 = (sample[i] - sqrtBetaT * eps) / sqrtAlphaT.coerceAtLeast(1e-6f)
            sqrtAlphaPrev * predX0 + sqrtBetaPrev * eps
        }
    }

    /**
     * One denoising update matching EulerDiscreteScheduler for epsilon prediction.
     */
    fun stepEuler(
        modelOutput: FloatArray,
        sample: FloatArray,
        timestep: Int,
        prevTimestep: Int,
    ): FloatArray {
        val t = timestep.coerceIn(0, numTrainTimesteps - 1)
        val alphaT = alphasCumProd[t]
        val sigmaT = sqrt(((1.0 - alphaT.toDouble()) / alphaT.toDouble()).coerceAtLeast(0.0)).toFloat()
        val sigmaPrev = if (prevTimestep >= 0) {
            val aPrev = alphasCumProd[prevTimestep.coerceIn(0, numTrainTimesteps - 1)]
            sqrt(((1.0 - aPrev.toDouble()) / aPrev.toDouble()).coerceAtLeast(0.0)).toFloat()
        } else {
            0f
        }
        val dt = sigmaPrev - sigmaT
        return FloatArray(sample.size) { i ->
            // In EulerDiscrete, derivative d = (x - pred_x0) / sigma = eps for eps-prediction
            sample[i] + modelOutput[i] * dt
        }
    }
}
