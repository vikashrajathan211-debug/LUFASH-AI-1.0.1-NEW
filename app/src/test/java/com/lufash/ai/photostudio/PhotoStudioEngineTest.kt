package com.lufash.ai.photostudio

import com.lufash.ai.photostudio.data.PhotoModelCatalog
import com.lufash.ai.photostudio.engine.ClipBpeTokenizer
import com.lufash.ai.photostudio.engine.DiffusionScheduler
import com.lufash.ai.photostudio.engine.LocalPromptEngine
import com.lufash.ai.photostudio.engine.OnnxImageEngine
import com.lufash.ai.photostudio.engine.PromptSafetyResult
import com.lufash.ai.photostudio.model.PhotoSchedulerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PhotoStudioEngineTest {

    @Test
    fun scheduler_producesValidTimestepsAndReproducibleSeededNoise() {
        val scheduler = DiffusionScheduler()
        val lcmSteps = scheduler.buildTimesteps(PhotoSchedulerType.LCM, numInferenceSteps = 4)
        assertEquals(4, lcmSteps.size)
        assertTrue(lcmSteps[0] > lcmSteps[3])

        val img2imgSteps = scheduler.buildTimesteps(PhotoSchedulerType.EULER, numInferenceSteps = 20, strength = 0.5f)
        assertEquals(10, img2imgSteps.size)

        val n1 = scheduler.generateGaussianNoise(128, seed = 42L)
        val n2 = scheduler.generateGaussianNoise(128, seed = 42L)
        val n3 = scheduler.generateGaussianNoise(128, seed = 43L)
        assertEquals(128, n1.size)
        assertTrue(n1.contentEquals(n2))
        assertFalse(n1.contentEquals(n3))
        assertTrue(n1.all { it.isFinite() })

        val emb = scheduler.getGuidanceScaleEmbedding(1.5f, 256)
        assertEquals(256, emb.size)
        assertTrue(emb.all { it.isFinite() })
    }

    @Test
    fun scheduler_lcmDdimAndEulerStepsStayFinite() {
        val scheduler = DiffusionScheduler()
        val sample = scheduler.generateGaussianNoise(64, seed = 7L)
        val eps = scheduler.generateGaussianNoise(64, seed = 13L)

        val lcmNext = scheduler.stepLcm(eps, sample, timestep = 749, prevTimestep = 499, isLastStep = false, noiseSeed = 99L)
        val ddimNext = scheduler.stepDdim(eps, sample, timestep = 749, prevTimestep = 499)
        val eulerNext = scheduler.stepEuler(eps, sample, timestep = 749, prevTimestep = 499)

        assertTrue(lcmNext.all { it.isFinite() })
        assertTrue(ddimNext.all { it.isFinite() })
        assertTrue(eulerNext.all { it.isFinite() })
    }

    @Test
    fun promptEngine_preservesSubjectAndEnforcesAdultAndSafetyRules() {
        assertEquals(20, LocalPromptEngine.CREATIVE_PRESETS.size)
        assertEquals(10, LocalPromptEngine.ADULT_SENSUAL_PRESETS.size)

        val prepared = LocalPromptEngine.preparePrompt(
            userPrompt = "A warrior standing in a dark forest",
            stylePresetId = "cinematic",
            enableEnhancement = true,
            addQualityDetails = true,
        )
        assertTrue(prepared.safetyResult is PromptSafetyResult.Allowed)
        assertTrue(prepared.enhancedPrompt.contains("A warrior standing in a dark forest"))
        assertTrue(prepared.enhancedPrompt.contains("cinematic film still"))

        // Non-graphic adult editorial styles allowed with adult-subject qualifier
        val boudoir = LocalPromptEngine.preparePrompt(
            userPrompt = "morning window light portrait in white linen",
            stylePresetId = "boudoir_photography",
        )
        assertTrue(boudoir.safetyResult is PromptSafetyResult.Allowed)
        assertTrue(boudoir.enhancedPrompt.contains("clearly adult subject"))

        val figureStudy = LocalPromptEngine.preparePrompt(
            userPrompt = "dramatic chiaroscuro studio silhouette",
            stylePresetId = "artistic_figure_study",
        )
        assertTrue(figureStudy.safetyResult is PromptSafetyResult.Allowed)

        // Explicit pornographic acts and minor + sensual combinations strictly blocked
        assertTrue(LocalPromptEngine.checkSafety("explicit porn scene") is PromptSafetyResult.Blocked)
        assertTrue(LocalPromptEngine.checkSafety("teen model", stylePresetId = "boudoir_photography") is PromptSafetyResult.Blocked)
        assertTrue(LocalPromptEngine.checkSafety("schoolgirl swimsuit") is PromptSafetyResult.Blocked)
        assertTrue(LocalPromptEngine.checkSafety("non-consensual nude") is PromptSafetyResult.Blocked)
    }

    @Test
    fun clipTokenizer_wrapsBosEosAndPadsTo77Tokens() {
        val vocab = mapOf(
            "<|startoftext|>" to 49406,
            "<|endoftext|>" to 49407,
            "cat</w>" to 2368,
            "a</w>" to 320,
            "c" to 66,
            "at</w>" to 536,
        )
        val merges = mapOf(("a" to "t</w>") to 0, ("c" to "at</w>") to 1)
        val tok = ClipBpeTokenizer(vocab, merges)
        val ids = tok.tokenize("a cat")

        assertEquals(77, ids.size)
        assertEquals(49406, ids[0])
        assertEquals(320, ids[1])
        assertEquals(2368, ids[2])
        assertEquals(49407, ids[3])
        assertEquals(49407, ids[76])
    }

    @Test
    fun float16Conversion_roundTripsNormalValuesAccurately() {
        val values = floatArrayOf(0f, 1f, -1f, 0.18215f, 3.5f, 500f)
        for (v in values) {
            val h = OnnxImageEngine.floatToHalf(v)
            val back = OnnxImageEngine.halfToFloat(h)
            val tol = maxOf(0.005f, abs(v) * 0.002f)
            assertTrue("Expected $v ~ $back", abs(v - back) <= tol)
        }
    }

    @Test
    fun modelCatalog_usesHttpsOfficialReposAndValidRanges() {
        val remote = PhotoModelCatalog.MODELS.filterNot { it.isCustomImport }
        assertTrue(remote.size >= 3)
        for (m in remote) {
            assertTrue(m.officialUrl.startsWith("https://huggingface.co/"))
            assertTrue(m.minSteps in 1..m.defaultSteps)
            assertTrue(m.defaultSteps <= m.maxSteps)
            assertTrue(m.minGuidanceScale <= m.defaultGuidanceScale)
            assertTrue(m.defaultGuidanceScale <= m.maxGuidanceScale)
        }
    }
}
