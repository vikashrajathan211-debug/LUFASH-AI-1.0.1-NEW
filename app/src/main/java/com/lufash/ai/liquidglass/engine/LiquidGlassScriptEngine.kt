package com.lufash.ai.liquidglass.engine

import com.lufash.ai.liquidglass.model.ComponentCompatibilityState
import com.lufash.ai.liquidglass.model.LiquidGlassTheme
import com.lufash.ai.liquidglass.model.ResponsiveInfo
import com.lufash.ai.liquidglass.model.ScannedComponentEntry
import com.lufash.ai.liquidglass.model.TransformationMode
import com.lufash.ai.liquidglass.model.WebsiteScanSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Generates safe, strictly reversible local JavaScript & CSS adapters for the
 * Universal Website Scanner and Native Liquid Glass Transformation Engine.
 *
 * Security & privacy invariants:
 * - Zero API calls, zero network beacons, zero backend communication.
 * - Never reads `document.cookie`, `localStorage`, `sessionStorage`, or input values/passwords.
 * - Never replaces DOM nodes or detaches event handlers/form validation/uploads.
 * - Cross-origin iframes and restricted stylesheets are never bypassed; errors are caught cleanly.
 * - One-click restore removes every injected style tag, observer, and attribute.
 */
object LiquidGlassScriptEngine {

    const val STYLE_ELEMENT_ID = "lufash-liquid-glass-style"
    const val DATA_THEME_ATTR = "data-lufash-theme"
    const val DATA_MODE_ATTR = "data-lufash-mode"

    /**
     * Builds the read-only DOM scanner script executed via `WebView.evaluateJavascript`.
     * Returns a JSON string with metadata for all 15 requested interface categories.
     */
    fun buildDomScanScript(): String = """
        (function() {
          try {
            var doc = document;
            var body = doc.body;
            var title = (doc.title || '').slice(0, 160);
            var ogSite = doc.querySelector('meta[property="og:site_name"]');
            var siteName = ogSite ? (ogSite.getAttribute('content') || '').slice(0, 120) : '';
            var iconEl = doc.querySelector('link[rel*="icon"], meta[property="og:image"]');
            var logoUrl = '';
            if (iconEl) {
              var rawLogo = iconEl.getAttribute('href') || iconEl.getAttribute('content') || '';
              if (rawLogo && /^https?:\/\//i.test(rawLogo)) logoUrl = rawLogo.slice(0, 300);
              else if (rawLogo && rawLogo.charAt(0) === '/') logoUrl = (location.origin + rawLogo).slice(0, 300);
            }
            var q = function(sel) {
              try { return doc.querySelectorAll(sel).length; } catch (_) { return 0; }
            };

            var navCount = q('nav, [role="navigation"], header nav, header a[href]');
            var buttonCount = q('button, [role="button"], input[type="submit"], input[type="button"], input[type="reset"]');
            var textInputCount = q('input[type="text"], input[type="search"], input[type="email"], input[type="url"], input[type="number"], input:not([type]), textarea, [contenteditable="true"]');
            var passwordCount = q('input[type="password"]');
            var imageUploadCount = q('input[type="file"][accept*="image" i]');
            var videoUploadCount = q('input[type="file"][accept*="video" i]');
            var genericFileCount = q('input[type="file"]:not([accept*="image" i]):not([accept*="video" i])');
            var dropdownCount = q('select, [role="combobox"], [role="listbox"]');
            var tabCount = q('[role="tablist"], [role="tab"]');
            var cardCount = q('article, [class*="card" i], [class*="panel" i], main section');
            var settingsCount = q('[class*="setting" i], [class*="config" i], input[type="checkbox"], input[type="radio"], input[type="range"]');
            var interactiveOtherCount = q('summary, [role="switch"], [role="slider"], details');
            var loaderCount = q('[aria-busy="true"], [role="progressbar"], [class*="spinner" i], [class*="loader" i], [class*="loading" i]');
            var dialogCount = q('dialog, [role="dialog"], [role="alertdialog"]');
            var canvasCount = q('canvas');
            var videoElCount = q('video');

            var iframes = doc.querySelectorAll('iframe');
            var crossOriginIframes = 0;
            for (var i = 0; i < iframes.length; i++) {
              try {
                var cw = iframes[i].contentWindow;
                void cw.location.href;
              } catch (_) {
                crossOriginIframes++;
              }
            }

            var hasViewport = !!doc.querySelector('meta[name="viewport"]');
            var vw = window.innerWidth || 0;
            var sw = doc.documentElement ? doc.documentElement.scrollWidth : 0;
            var accessibleSheets = 0;
            var restrictedSheets = 0;
            for (var s = 0; s < doc.styleSheets.length; s++) {
              try {
                void doc.styleSheets[s].cssRules;
                accessibleSheets++;
              } catch (_) {
                restrictedSheets++;
              }
            }

            var landmarks = [];
            if (q('header') > 0) landmarks.push('header');
            if (q('nav, [role="navigation"]') > 0) landmarks.push('nav');
            if (q('main, [role="main"]') > 0) landmarks.push('main');
            if (q('aside, [role="complementary"]') > 0) landmarks.push('aside');
            if (q('footer, [role="contentinfo"]') > 0) landmarks.push('footer');

            var bodyTextSample = body ? (body.innerText || '').slice(0, 1200).toLowerCase() : '';
            var hasCaptcha = /captcha|turnstile|checking your browser|are you human/.test(bodyTextSample) ||
              q('[class*="captcha" i], [id*="captcha" i], [class*="turnstile" i]') > 0;
            var hasLogin = passwordCount > 0 || (/sign in|log in/.test(bodyTextSample) && q('form') > 0);
            var activeLoader = q('[aria-busy="true"], [role="progressbar"]:not([aria-valuenow="100"])') > 0;

            return JSON.stringify({
              ok: true,
              url: String(location.href || '').slice(0, 400),
              title: title,
              siteName: siteName,
              logoUrl: logoUrl,
              readyState: String(doc.readyState || ''),
              counts: {
                nav: navCount,
                buttons: buttonCount,
                inputs: textInputCount,
                passwords: passwordCount,
                imageUploads: imageUploadCount,
                videoUploads: videoUploadCount,
                genericFiles: genericFileCount,
                dropdowns: dropdownCount,
                tabs: tabCount,
                cards: cardCount,
                settings: settingsCount,
                interactive: interactiveOtherCount,
                loaders: loaderCount,
                dialogs: dialogCount,
                canvas: canvasCount,
                video: videoElCount
              },
              responsive: {
                hasViewportMeta: hasViewport,
                viewportWidth: vw,
                scrollWidth: sw,
                hasHorizontalOverflow: (vw > 0 && sw > vw + 12),
                accessibleStylesheetCount: accessibleSheets,
                restrictedStylesheetCount: restrictedSheets,
                landmarks: landmarks
              },
              crossOriginIframeCount: crossOriginIframes,
              hasLoginFormDetected: hasLogin,
              hasCaptchaOrChallengeDetected: hasCaptcha,
              hasActiveLoadingIndicator: activeLoader
            });
          } catch (e) {
            return JSON.stringify({
              ok: false,
              error: String(e && e.message ? e.message : e).slice(0, 200)
            });
          }
        })();
    """.trimIndent()

    /**
     * Builds the reversible Liquid Glass CSS & theme transformation script.
     * Switches themes and modes instantaneously without reloading the page.
     * Automatically disconnects observers and removes styles when mode == ORIGINAL.
     */
    fun buildTransformationScript(
        mode: TransformationMode,
        theme: LiquidGlassTheme,
        lowPower: Boolean = false,
    ): String {
        if (mode == TransformationMode.ORIGINAL) {
            return buildRestoreOriginalScript()
        }
        val blurPx = if (lowPower) (theme.cssBlurPx / 2).coerceAtLeast(4) else theme.cssBlurPx
        val css = buildGlassCss(mode = mode, theme = theme, effectiveBlurPx = blurPx, lowPower = lowPower)
            .replace("\\", "\\\\")
            .replace("`", "\\`")
            .replace("\${", "\\\${")

        val isNative = mode == TransformationMode.NATIVE_EXPERIENCE
        return """
            (function() {
              try {
                var root = document.documentElement;
                if (!root) return 'NO_ROOT';
                root.setAttribute('$DATA_THEME_ATTR', '${theme.name}');
                root.setAttribute('$DATA_MODE_ATTR', '${mode.name}');

                var styleEl = document.getElementById('$STYLE_ELEMENT_ID');
                if (!styleEl) {
                  styleEl = document.createElement('style');
                  styleEl.id = '$STYLE_ELEMENT_ID';
                  (document.head || root).appendChild(styleEl);
                }
                styleEl.textContent = `$css`;

                // Tag safe controls without replacing DOM nodes or touching event handlers/values.
                var markCompat = function(sel, state) {
                  try {
                    var nodes = document.querySelectorAll(sel);
                    var limit = Math.min(nodes.length, 180);
                    for (var i = 0; i < limit; i++) {
                      if (!nodes[i].hasAttribute('data-lufash-compat')) {
                        nodes[i].setAttribute('data-lufash-compat', state);
                      }
                    }
                  } catch (_) {}
                };
                var applyTags = function() {
                  markCompat('button:not([disabled]), [role="button"]', 'full');
                  markCompat('input[type="text"], input[type="search"], input[type="email"], input[type="url"], textarea', 'full');
                  markCompat('select, [role="tab"], dialog, [role="dialog"]', 'full');
                  markCompat('input[type="file"], input[type="checkbox"], input[type="radio"], input[type="range"]', 'partial');
                  markCompat('input[type="password"], video, canvas, iframe', 'original');
                  ${if (isNative) "markCompat('article, [class*=\"card\" i], [class*=\"panel\" i], nav', 'full');" else ""}
                };
                applyTags();

                // Lightweight throttled MutationObserver for dynamically loaded JS content
                if (!window.__lufashObserver && typeof MutationObserver !== 'undefined' && document.body) {
                  var pending = null;
                  var obs = new MutationObserver(function() {
                    if (pending) return;
                    pending = setTimeout(function() {
                      pending = null;
                      if (root.getAttribute('$DATA_MODE_ATTR')) {
                        if (typeof requestAnimationFrame === 'function') requestAnimationFrame(applyTags);
                        else applyTags();
                      }
                    }, ${if (lowPower) 900 else 450});
                  });
                  obs.observe(document.body, { childList: true, subtree: true });
                  window.__lufashObserver = obs;
                }
                return 'APPLIED';
              } catch (e) {
                return 'ERROR:' + String(e && e.message ? e.message : e);
              }
            })();
        """.trimIndent()
    }

    /**
     * One-click complete restore to original website appearance.
     */
    fun buildRestoreOriginalScript(): String = """
        (function() {
          try {
            if (window.__lufashObserver) {
              window.__lufashObserver.disconnect();
              window.__lufashObserver = null;
            }
            var styleEl = document.getElementById('$STYLE_ELEMENT_ID');
            if (styleEl && styleEl.parentNode) {
              styleEl.parentNode.removeChild(styleEl);
            }
            var root = document.documentElement;
            if (root) {
              root.removeAttribute('$DATA_THEME_ATTR');
              root.removeAttribute('$DATA_MODE_ATTR');
            }
            var tagged = document.querySelectorAll('[data-lufash-compat]');
            for (var i = 0; i < tagged.length; i++) {
              tagged[i].removeAttribute('data-lufash-compat');
            }
            return 'RESTORED';
          } catch (e) {
            return 'ERROR:' + String(e && e.message ? e.message : e);
          }
        })();
    """.trimIndent()

    /**
     * Builds the CSS rules injected into the reversible `<style>` element.
     * Deliberately skips `<video>`, `<canvas>`, `<iframe>`, and `input[type="password"]`
     * so protected or media-critical controls retain their original rendering and behavior.
     */
    fun buildGlassCss(
        mode: TransformationMode,
        theme: LiquidGlassTheme,
        effectiveBlurPx: Int,
        lowPower: Boolean,
    ): String {
        val isNative = mode == TransformationMode.NATIVE_EXPERIENCE
        val transitionRule = if (lowPower) "none" else "transform 160ms cubic-bezier(.22,.61,.36,1), box-shadow 200ms ease, border-color 180ms ease, background-color 180ms ease"
        val pulseKeyframe = if (lowPower) "" else """
            @keyframes lufashGlassPulse {
              0%, 100% { opacity: 0.72; box-shadow: 0 0 0 0 ${theme.cssGlow}; }
              50% { opacity: 1; box-shadow: 0 0 18px 2px ${theme.cssGlow}; }
            }
        """.trimIndent()

        val cardSurfaceRule = if (isNative) """
            article, [class*="card" i], [class*="panel" i], section[class*="box" i], [class*="setting" i] {
              background-color: ${theme.cssSurfaceBg} !important;
              backdrop-filter: blur(${effectiveBlurPx}px) saturate(145%) !important;
              -webkit-backdrop-filter: blur(${effectiveBlurPx}px) saturate(145%) !important;
              border: 1px solid ${theme.cssBorder} !important;
              border-radius: ${theme.cssRadiusPx}px !important;
              box-shadow: 0 8px 24px rgba(0,0,0,0.16), inset 0 1px 0 rgba(255,255,255,0.28) !important;
              transition: $transitionRule !important;
            }
        """.trimIndent() else """
            article, [class*="card" i], [class*="panel" i] {
              backdrop-filter: blur(${(effectiveBlurPx - 4).coerceAtLeast(4)}px) !important;
              -webkit-backdrop-filter: blur(${(effectiveBlurPx - 4).coerceAtLeast(4)}px) !important;
              border-color: ${theme.cssBorder} !important;
              border-radius: ${theme.cssRadiusPx}px !important;
              box-shadow: 0 6px 18px rgba(0,0,0,0.12), inset 0 1px 0 rgba(255,255,255,0.22) !important;
            }
        """.trimIndent()

        return """
            $pulseKeyframe
            :root {
              --lufash-surface: ${theme.cssSurfaceBg};
              --lufash-surface-strong: ${theme.cssSurfaceStrong};
              --lufash-border: ${theme.cssBorder};
              --lufash-glow: ${theme.cssGlow};
              --lufash-accent: ${theme.cssAccent};
              --lufash-accent-2: ${theme.cssAccentSecondary};
              --lufash-radius: ${theme.cssRadiusPx}px;
            }
            button:not([disabled]):not([data-lufash-compat="original"]),
            [role="button"]:not([aria-disabled="true"]),
            input[type="submit"],
            input[type="button"] {
              background-image: linear-gradient(135deg, ${theme.cssSurfaceStrong}, ${theme.cssSurfaceBg}) !important;
              backdrop-filter: blur(${effectiveBlurPx}px) saturate(140%) !important;
              -webkit-backdrop-filter: blur(${effectiveBlurPx}px) saturate(140%) !important;
              border: 1px solid ${theme.cssBorder} !important;
              border-radius: ${theme.cssRadiusPx}px !important;
              box-shadow: 0 6px 16px ${theme.cssGlow}, inset 0 1px 0 rgba(255,255,255,0.34) !important;
              transition: $transitionRule !important;
            }
            button:not([disabled]):active,
            [role="button"]:active,
            input[type="submit"]:active {
              transform: scale(0.97) !important;
            }
            input[type="text"],
            input[type="search"],
            input[type="email"],
            input[type="url"],
            input[type="number"],
            input:not([type]),
            textarea,
            select {
              background-color: ${theme.cssSurfaceBg} !important;
              backdrop-filter: blur(${effectiveBlurPx}px) !important;
              -webkit-backdrop-filter: blur(${effectiveBlurPx}px) !important;
              border: 1px solid ${theme.cssBorder} !important;
              border-radius: ${(theme.cssRadiusPx - 2).coerceAtLeast(8)}px !important;
              box-shadow: inset 0 1px 0 rgba(255,255,255,0.22) !important;
              transition: $transitionRule !important;
            }
            input[type="text"]:focus,
            input[type="search"]:focus,
            input[type="email"]:focus,
            textarea:focus,
            select:focus {
              border-color: ${theme.cssAccent} !important;
              box-shadow: 0 0 0 2px ${theme.cssGlow}, inset 0 1px 0 rgba(255,255,255,0.30) !important;
            }
            nav, [role="navigation"], header {
              backdrop-filter: blur(${effectiveBlurPx}px) saturate(135%) !important;
              -webkit-backdrop-filter: blur(${effectiveBlurPx}px) saturate(135%) !important;
              border-color: ${theme.cssBorder} !important;
            }
            [role="tab"][aria-selected="true"] {
              background-color: ${theme.cssSurfaceStrong} !important;
              border-bottom: 2px solid ${theme.cssAccent} !important;
              border-radius: ${(theme.cssRadiusPx - 4).coerceAtLeast(8)}px ${(theme.cssRadiusPx - 4).coerceAtLeast(8)}px 0 0 !important;
              box-shadow: 0 4px 12px ${theme.cssGlow} !important;
            }
            dialog, [role="dialog"], [role="alertdialog"] {
              background-color: ${theme.cssSurfaceStrong} !important;
              backdrop-filter: blur(${(effectiveBlurPx + 4).coerceAtMost(26)}px) saturate(150%) !important;
              -webkit-backdrop-filter: blur(${(effectiveBlurPx + 4).coerceAtMost(26)}px) saturate(150%) !important;
              border: 1px solid ${theme.cssBorder} !important;
              border-radius: ${(theme.cssRadiusPx + 4).coerceAtMost(24)}px !important;
              box-shadow: 0 16px 40px rgba(0,0,0,0.30), inset 0 1px 0 rgba(255,255,255,0.35) !important;
            }
            $cardSurfaceRule
            [aria-busy="true"], [role="progressbar"] {
              ${if (lowPower) "" else "animation: lufashGlassPulse 1.8s ease-in-out infinite !important;"}
            }
            /* Safety preservation: never visually obscure video, canvas, iframe, or password fields */
            video, canvas, iframe, input[type="password"] {
              filter: none !important;
              backdrop-filter: none !important;
              -webkit-backdrop-filter: none !important;
            }
        """.trimIndent()
    }

    private val scanJson = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun JsonObject.optInt(key: String): Int =
        (this[key] as? JsonPrimitive)?.intOrNull ?: 0

    private fun JsonObject.optBool(key: String): Boolean =
        (this[key] as? JsonPrimitive)?.booleanOrNull ?: false

    private fun JsonObject.optString(key: String, fallback: String = ""): String =
        (this[key] as? JsonPrimitive)?.contentOrNull ?: fallback

    /**
     * Parses the JSON string returned by `WebView.evaluateJavascript(buildDomScanScript())`.
     * Never fabricates missing scan metrics; returns an honest failed snapshot on parse errors.
     */
    fun parseScanResult(rawJsResult: String?): WebsiteScanSnapshot {
        val now = System.currentTimeMillis()
        if (rawJsResult.isNullOrBlank() || rawJsResult == "null") {
            return WebsiteScanSnapshot(
                scannedAtMillis = now,
                scannerStatus = "Scan Failed",
                scanFailed = true,
                failureReason = "The page did not expose an accessible DOM for scanning.",
            )
        }
        return runCatching {
            val unwrapped = unwrapEvaluateJavascriptString(rawJsResult)
            val json = scanJson.parseToJsonElement(unwrapped).jsonObject
            if (!json.optBool("ok")) {
                return WebsiteScanSnapshot(
                    scannedAtMillis = now,
                    scannerStatus = "Scan Failed",
                    scanFailed = true,
                    failureReason = json.optString("error", "Browser security blocked DOM inspection."),
                )
            }
            val counts = (json["counts"] as? JsonObject) ?: JsonObject(emptyMap())
            val respObj = (json["responsive"] as? JsonObject) ?: JsonObject(emptyMap())
            val landmarksJson = (respObj["landmarks"] as? JsonArray) ?: JsonArray(emptyList())
            val landmarks = landmarksJson.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotBlank() } }
            val crossOrigin = json.optInt("crossOriginIframeCount")
            val hasCaptcha = json.optBool("hasCaptchaOrChallengeDetected")
            val hasLogin = json.optBool("hasLoginFormDetected")

            val components = buildList {
                fun addIfPresent(
                    key: String,
                    original: String,
                    target: String,
                    count: Int,
                    compat: ComponentCompatibilityState,
                    note: String = "",
                ) {
                    if (count > 0) {
                        add(
                            ScannedComponentEntry(
                                categoryKey = key,
                                originalName = original,
                                lufashTargetName = target,
                                count = count,
                                compatibility = compat,
                                note = note,
                            )
                        )
                    }
                }
                addIfPresent("navigation", "Main Navigation Menus", "Native Glass Navigation", counts.optInt("nav"), ComponentCompatibilityState.FULLY_COMPATIBLE)
                addIfPresent("buttons", "Buttons & Clickable Controls", "Glass Action Button", counts.optInt("buttons"), ComponentCompatibilityState.FULLY_COMPATIBLE, "Original click handlers preserved.")
                addIfPresent("inputs", "Input Fields & Text Areas", "Glass Input Field", counts.optInt("inputs"), ComponentCompatibilityState.FULLY_COMPATIBLE, "Input validation & keyboard preserved.")
                addIfPresent("passwords", "Password Fields", "Protected Native Field", counts.optInt("passwords"), ComponentCompatibilityState.ORIGINAL_INTERFACE_REQUIRED, "Kept unstyled and never read for security.")
                addIfPresent("image_uploads", "Image Upload Controls", "Photo Picker Upload Adapter", counts.optInt("imageUploads"), ComponentCompatibilityState.PARTIALLY_COMPATIBLE, "Uses native Android Photo Picker.")
                addIfPresent("video_uploads", "Video Upload Controls", "Media Picker Upload Adapter", counts.optInt("videoUploads"), ComponentCompatibilityState.PARTIALLY_COMPATIBLE, "Uses native Android media selector.")
                addIfPresent("generic_files", "General File Uploads", "Document Picker Adapter", counts.optInt("genericFiles"), ComponentCompatibilityState.PARTIALLY_COMPATIBLE, "Uses Android Storage Access Framework.")
                addIfPresent("dropdowns", "Dropdown Menus", "Glass Dropdown", counts.optInt("dropdowns"), ComponentCompatibilityState.FULLY_COMPATIBLE)
                addIfPresent("tabs", "Tabs & Navigation Sections", "Animated Glass Tabs", counts.optInt("tabs"), ComponentCompatibilityState.FULLY_COMPATIBLE)
                addIfPresent("cards", "Cards & Content Panels", "Floating Glass Card", counts.optInt("cards"), ComponentCompatibilityState.FULLY_COMPATIBLE)
                addIfPresent("settings", "Settings & Toggles", "Glass Settings Panel", counts.optInt("settings"), ComponentCompatibilityState.PARTIALLY_COMPATIBLE, "Native switch styling applied where safe.")
                addIfPresent("interactive", "Other Interactive Controls", "Glass Control Wrapper", counts.optInt("interactive"), ComponentCompatibilityState.PARTIALLY_COMPATIBLE)
                addIfPresent("loaders", "Loading Indicators", "Lufash Loading Animation", counts.optInt("loaders"), ComponentCompatibilityState.FULLY_COMPATIBLE)
                addIfPresent("dialogs", "Dialogs & Modals", "Glass Dialog", counts.optInt("dialogs"), ComponentCompatibilityState.FULLY_COMPATIBLE)
                addIfPresent("media_video", "Video Playback Surfaces", "Original Video Player", counts.optInt("video"), ComponentCompatibilityState.ORIGINAL_INTERFACE_REQUIRED, "Preserved for smooth hardware decoding.")
                addIfPresent("canvas", "Interactive Canvas / WebGL", "Original Canvas Surface", counts.optInt("canvas"), ComponentCompatibilityState.UNSUPPORTED, "Left untouched to preserve rendering.")
                addIfPresent("cross_origin", "Protected Cross-Origin Frames", "Isolated External Frame", crossOrigin, ComponentCompatibilityState.UNSUPPORTED, "Browser same-origin policy prevents inspection.")
            }

            val noteParts = buildList {
                if (crossOrigin > 0) add("$crossOrigin cross-origin frame(s) were skipped due to browser security policy.")
                if (hasCaptcha) add("CAPTCHA or browser verification challenge detected — complete it directly on the page or open in external browser.")
                if (hasLogin) add("Login form detected — password inputs stay original and are never read by Lufash AI.")
            }

            WebsiteScanSnapshot(
                scannedAtMillis = now,
                url = json.optString("url"),
                title = json.optString("title"),
                siteName = json.optString("siteName"),
                logoUrl = json.optString("logoUrl"),
                readyState = json.optString("readyState"),
                scannerStatus = if (hasCaptcha) "Challenge Detected" else "Scan Complete",
                components = components,
                responsive = ResponsiveInfo(
                    hasViewportMeta = respObj.optBool("hasViewportMeta"),
                    viewportWidth = respObj.optInt("viewportWidth"),
                    scrollWidth = respObj.optInt("scrollWidth"),
                    hasHorizontalOverflow = respObj.optBool("hasHorizontalOverflow"),
                    accessibleStylesheetCount = respObj.optInt("accessibleStylesheetCount"),
                    restrictedStylesheetCount = respObj.optInt("restrictedStylesheetCount"),
                    landmarks = landmarks,
                ),
                crossOriginIframeCount = crossOrigin,
                hasLoginFormDetected = hasLogin,
                hasCaptchaOrChallengeDetected = hasCaptcha,
                hasActiveLoadingIndicator = json.optBool("hasActiveLoadingIndicator"),
                compatibilityNote = noteParts.joinToString(" "),
            )
        }.getOrElse { err ->
            WebsiteScanSnapshot(
                scannedAtMillis = now,
                scannerStatus = "Scan Failed",
                scanFailed = true,
                failureReason = "Could not parse scan output: ${err.message ?: "unexpected format"}.",
            )
        }
    }

    /**
     * WebView.evaluateJavascript wraps returned strings in JSON quotes with escaped characters.
     */
    internal fun unwrapEvaluateJavascriptString(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            scanJson.parseToJsonElement(trimmed).jsonPrimitive.content
        } else {
            trimmed
        }
    }
}
