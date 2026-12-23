package com.lufash.ai.liquidglass

import com.lufash.ai.liquidglass.engine.LiquidGlassScriptEngine
import com.lufash.ai.liquidglass.model.ComponentCompatibilityState
import com.lufash.ai.liquidglass.model.LiquidGlassTheme
import com.lufash.ai.liquidglass.model.TransformationMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassEngineTest {

    @Test
    fun allSixThemes_existWithDistinctNamesAndValidCss() {
        assertEquals(6, LiquidGlassTheme.entries.size)
        val expected = listOf(
            "Crystal Glass",
            "Dark Liquid Glass",
            "Frosted Glass",
            "Aurora Glass",
            "Midnight Glass",
            "Transparent Minimal Glass",
        )
        assertEquals(expected, LiquidGlassTheme.entries.map { it.displayName })

        LiquidGlassTheme.entries.forEach { theme ->
            val css = LiquidGlassScriptEngine.buildGlassCss(
                mode = TransformationMode.NATIVE_EXPERIENCE,
                theme = theme,
                effectiveBlurPx = theme.cssBlurPx,
                lowPower = false,
            )
            assertTrue(css.contains(theme.cssSurfaceBg))
            assertTrue(css.contains(theme.cssBorder))
            assertTrue(css.contains("backdrop-filter: blur("))
        }
    }

    @Test
    fun transformationModes_andRestoreOriginalAreSafeAndReversible() {
        assertEquals(3, TransformationMode.entries.size)
        val restoreScript = LiquidGlassScriptEngine.buildTransformationScript(
            mode = TransformationMode.ORIGINAL,
            theme = LiquidGlassTheme.CRYSTAL_GLASS,
        )
        assertTrue(restoreScript.contains("removeChild(styleEl)"))
        assertTrue(restoreScript.contains("removeAttribute"))
        assertTrue(restoreScript.contains("__lufashObserver.disconnect()"))

        val enhancedScript = LiquidGlassScriptEngine.buildTransformationScript(
            mode = TransformationMode.LIQUID_GLASS_ENHANCED,
            theme = LiquidGlassTheme.AURORA_GLASS,
        )
        assertTrue(enhancedScript.contains(LiquidGlassScriptEngine.STYLE_ELEMENT_ID))
        assertTrue(enhancedScript.contains("AURORA_GLASS"))
        assertTrue(enhancedScript.contains("LIQUID_GLASS_ENHANCED"))

        val lowPowerCss = LiquidGlassScriptEngine.buildGlassCss(
            mode = TransformationMode.NATIVE_EXPERIENCE,
            theme = LiquidGlassTheme.MIDNIGHT_GLASS,
            effectiveBlurPx = 8,
            lowPower = true,
        )
        assertTrue(lowPowerCss.contains("transition: none"))
        assertFalse(lowPowerCss.contains("animation: lufashGlassPulse"))
    }

    @Test
    fun scripts_respectPrivacyAndNeverAccessCookiesOrPasswords() {
        val scanScript = LiquidGlassScriptEngine.buildDomScanScript()
        val transformScript = LiquidGlassScriptEngine.buildTransformationScript(
            mode = TransformationMode.NATIVE_EXPERIENCE,
            theme = LiquidGlassTheme.DARK_LIQUID_GLASS,
        )
        val forbidden = listOf("document.cookie", "localStorage", "sessionStorage", ".value", "innerHTML", "eval(")
        for (token in forbidden) {
            assertFalse("Scan script must not contain $token", scanScript.contains(token))
            assertFalse("Transform script must not contain $token", transformScript.contains(token))
        }
        // Media, canvas, iframes, and password inputs must stay visually untouched
        assertTrue(transformScript.contains("video, canvas, iframe, input[type=\"password\"]"))
    }

    @Test
    fun parseScanResult_extractsAllCategoriesCompatibilityAndWarnings() {
        val sampleJson = """
            {
              "ok": true,
              "url": "https://studio.example/create",
              "title": "Example AI Video Studio",
              "siteName": "Example AI",
              "logoUrl": "https://studio.example/favicon.png",
              "readyState": "complete",
              "counts": {
                "nav": 4,
                "buttons": 7,
                "inputs": 3,
                "passwords": 1,
                "imageUploads": 2,
                "videoUploads": 1,
                "genericFiles": 0,
                "dropdowns": 2,
                "tabs": 3,
                "cards": 5,
                "settings": 4,
                "interactive": 2,
                "loaders": 1,
                "dialogs": 1,
                "canvas": 1,
                "video": 2
              },
              "responsive": {
                "hasViewportMeta": true,
                "viewportWidth": 390,
                "scrollWidth": 450,
                "hasHorizontalOverflow": true,
                "accessibleStylesheetCount": 2,
                "restrictedStylesheetCount": 1,
                "landmarks": ["header", "nav", "main", "footer"]
              },
              "crossOriginIframeCount": 2,
              "hasLoginFormDetected": true,
              "hasCaptchaOrChallengeDetected": true,
              "hasActiveLoadingIndicator": true
            }
        """.trimIndent()
        val quoted = Json.encodeToString(JsonPrimitive.serializer(), JsonPrimitive(sampleJson))
        val parsed = LiquidGlassScriptEngine.parseScanResult(quoted)

        assertFalse(parsed.scanFailed)
        assertEquals("Example AI Video Studio", parsed.title)
        assertEquals("Challenge Detected", parsed.scannerStatus)
        assertTrue(parsed.hasLoginFormDetected)
        assertTrue(parsed.hasCaptchaOrChallengeDetected)
        assertTrue(parsed.responsive.hasHorizontalOverflow)
        assertEquals(2, parsed.crossOriginIframeCount)
        assertEquals(4, parsed.responsive.landmarks.size)

        // Exact sum across all categories present
        assertEquals(41, parsed.totalDetectedElements)
        assertTrue(parsed.fullyCompatibleCount > 0)
        assertTrue(parsed.partiallyCompatibleCount > 0)
        assertTrue(parsed.originalRequiredCount == 3) // 1 password + 2 video
        assertTrue(parsed.unsupportedCount == 3) // 1 canvas + 2 cross-origin iframes

        assertTrue(parsed.compatibilityNote.contains("cross-origin"))
        assertTrue(parsed.compatibilityNote.contains("CAPTCHA"))
        assertTrue(parsed.compatibilityNote.contains("never read"))
    }

    @Test
    fun parseScanResult_handlesFailureNullAndMalformedOutputHonestly() {
        val nullResult = LiquidGlassScriptEngine.parseScanResult("null")
        assertTrue(nullResult.scanFailed)
        assertEquals(0, nullResult.totalDetectedElements)

        val errJson = Json.encodeToString(JsonPrimitive.serializer(), JsonPrimitive("""{"ok":false,"error":"SecurityError: blocked"}"""))
        val errResult = LiquidGlassScriptEngine.parseScanResult(errJson)
        assertTrue(errResult.scanFailed)
        assertTrue(errResult.failureReason.contains("SecurityError"))

        val garbage = LiquidGlassScriptEngine.parseScanResult("\"not-json\"")
        assertTrue(garbage.scanFailed)
        assertEquals("Scan Failed", garbage.scannerStatus)
    }

    @Test
    fun compatibilityStates_matchExactFourRequiredLabels() {
        assertEquals(
            listOf(
                "Fully Compatible",
                "Partially Compatible",
                "Original Interface Required",
                "Unsupported",
            ),
            ComponentCompatibilityState.entries.map { it.label },
        )
    }
}
