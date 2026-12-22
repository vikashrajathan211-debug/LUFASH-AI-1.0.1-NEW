package com.lufash.ai.filmstudio.network

import com.lufash.ai.filmstudio.model.DetectedWebsiteFeature
import com.lufash.ai.filmstudio.model.FeatureSupportStatus
import com.lufash.ai.filmstudio.model.WebsiteAuthVerificationState
import com.lufash.ai.filmstudio.model.WebsiteCompatibilityReport
import com.lufash.ai.filmstudio.model.WebsiteFeatureCategory
import com.lufash.ai.filmstudio.model.WebsiteIntegrationMethod
import com.lufash.ai.filmstudio.model.WebsiteModelCapability
import com.lufash.ai.filmstudio.model.WebsiteScanDiff
import java.net.URI
import java.util.Locale

/**
 * Pure Kotlin analyzer that inspects real HTTP responses, HTML metadata,
 * response headers, and public OpenAPI JSON without fabricating unsupported features.
 */
object WebsiteHtmlAnalyzer {

    private val titleRegex = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val metaRegex = Regex("<meta\\s+([^>]+)>", RegexOption.IGNORE_CASE)
    private val attrRegex = Regex("([a-zA-Z0-9_:-]+)\\s*=\\s*[\"']([^\"']*)[\"']")
    private val hrefRegex = Regex("href\\s*=\\s*[\"']([^\"'#]+)[\"']", RegexOption.IGNORE_CASE)

    fun extractTitle(html: String): String? =
        titleRegex.find(html)?.groupValues?.getOrNull(1)?.let { cleanText(it) }?.takeIf { it.isNotBlank() }

    fun extractMetaContent(html: String, keyNames: Set<String>): String? {
        val targets = keyNames.map { it.lowercase(Locale.US) }.toSet()
        for (match in metaRegex.findAll(html)) {
            val attrs = attrRegex.findAll(match.groupValues[1])
                .associate { it.groupValues[1].lowercase(Locale.US) to it.groupValues[2] }
            val name = attrs["property"] ?: attrs["name"] ?: continue
            if (name.lowercase(Locale.US) in targets) {
                val content = attrs["content"]?.let { cleanText(it) }
                if (!content.isNullOrBlank()) return content
            }
        }
        return null
    }

    fun detectBotProtection(statusCode: Int, headers: Map<String, String>, body: String): Boolean {
        val lower = body.lowercase(Locale.US)
        val hasCfHeader = headers.containsKey("cf-ray")
        val challengeKeywords = listOf(
            "just a moment...",
            "checking your browser",
            "attention required! | cloudflare",
            "cf-challenge",
            "cf-turnstile",
            "g-recaptcha",
            "h-captcha",
            "verify you are human",
        )
        if (challengeKeywords.any { lower.contains(it) }) return true
        return (statusCode == 403 || statusCode == 503) && hasCfHeader
    }

    fun detectLoginGate(statusCode: Int, headers: Map<String, String>, body: String): Boolean {
        if (statusCode == 401 || headers.containsKey("www-authenticate")) return true
        val lower = body.lowercase(Locale.US)
        val hasPasswordField = lower.contains("type=\"password\"") || lower.contains("type='password'")
        val hasLoginText = lower.contains("sign in") || lower.contains("log in") || lower.contains("login required")
        return hasPasswordField || (statusCode == 403 && hasLoginText)
    }

    fun canEmbedInWebView(headers: Map<String, String>): Boolean {
        val xfo = headers["x-frame-options"]?.lowercase(Locale.US).orEmpty()
        if (xfo.contains("deny")) return false
        val csp = headers["content-security-policy"]?.lowercase(Locale.US).orEmpty()
        if (csp.contains("frame-ancestors 'none'")) return false
        return true
    }

    fun analyzePublicWebsiteResponse(
        originalUrl: String,
        finalUrl: String,
        redirectChain: List<String>,
        statusCode: Int,
        headers: Map<String, String>,
        body: String,
        contentType: String,
        openApiSpecUrl: String = "",
        openApiModels: List<WebsiteModelCapability> = emptyList(),
        robotsBlocksScan: Boolean = false,
    ): WebsiteCompatibilityReport {
        val host = runCatching { URI(finalUrl).host?.lowercase(Locale.US) }.getOrNull().orEmpty()
            .ifBlank { runCatching { URI(originalUrl).host?.lowercase(Locale.US) }.getOrNull().orEmpty() }

        val isHtml = contentType.contains("html", ignoreCase = true) || body.contains("<html", ignoreCase = true)
        val ogSiteName = if (isHtml) extractMetaContent(body, setOf("og:site_name", "application-name")) else null
        val htmlTitle = if (isHtml) extractTitle(body) else null
        val description = if (isHtml) {
            extractMetaContent(body, setOf("og:description", "description", "twitter:description")).orEmpty()
        } else {
            ""
        }

        val siteName = ogSiteName
            ?.take(60)
            ?: htmlTitle?.split(" | ", " - ", " — ")?.firstOrNull()?.take(60)?.trim()
            ?: host.ifBlank { "Connected Website" }

        val botProtected = detectBotProtection(statusCode, headers, body)
        val loginRequired = detectLoginGate(statusCode, headers, body)
        val webViewAllowed = canEmbedInWebView(headers)
        val publicAllowed = statusCode in 200..299 && !botProtected && !robotsBlocksScan

        val publicPages = mutableSetOf<String>()
        val docUrls = mutableSetOf<String>()
        if (isHtml && !botProtected) {
            val baseUri = runCatching { URI(finalUrl) }.getOrNull()
            for (m in hrefRegex.findAll(body)) {
                val rawHref = m.groupValues[1].trim()
                if (rawHref.startsWith("javascript:", ignoreCase = true) ||
                    rawHref.startsWith("mailto:", ignoreCase = true) ||
                    rawHref.startsWith("tel:", ignoreCase = true)
                ) {
                    continue
                }
                val resolved = runCatching { baseUri?.resolve(rawHref)?.toString() }.getOrNull() ?: continue
                if (!resolved.startsWith("https://", ignoreCase = true)) continue
                val linkHost = runCatching { URI(resolved).host }.getOrNull() ?: continue
                if (!UrlSecurityValidator.isSameSiteOrSubdomain(host, linkHost)) continue
                val lower = resolved.lowercase(Locale.US)
                if (lower.contains("/docs") || lower.contains("/api") || lower.contains("/developer") ||
                    lower.contains("/help") || lower.contains("/guide")
                ) {
                    docUrls.add(resolved)
                } else if (lower.contains("/pricing") || lower.contains("/features") ||
                    lower.contains("/models") || lower.contains("/studio") ||
                    lower.contains("/generate") || lower.contains("/create") ||
                    lower.contains("/video") || lower.contains("/image")
                ) {
                    publicPages.add(resolved)
                }
                if (docUrls.size >= 8 && publicPages.size >= 10) break
            }
        }

        val corpus = "$siteName $description ${body.take(180_000)} ${publicPages.joinToString(" ")}".lowercase(Locale.US)
        val features = mutableListOf<DetectedWebsiteFeature>()
        val unsupported = mutableListOf<String>()

        fun addFeatureIfMentioned(
            id: String,
            title: String,
            category: WebsiteFeatureCategory,
            keywords: List<String>,
            verifiedDetail: String,
            missingReason: String,
        ) {
            val found = keywords.any { corpus.contains(it) }
            when {
                openApiModels.isNotEmpty() && id in setOf("text_to_video", "image_to_video") -> {
                    features.add(
                        DetectedWebsiteFeature(
                            id = id,
                            title = title,
                            category = category,
                            status = FeatureSupportStatus.VERIFIED_SUPPORTED,
                            detail = "Advertised in public OpenAPI specification.",
                            integrationMethod = WebsiteIntegrationMethod.NATIVE_OFFICIAL_API,
                        )
                    )
                }
                found && !botProtected -> {
                    features.add(
                        DetectedWebsiteFeature(
                            id = id,
                            title = title,
                            category = category,
                            status = FeatureSupportStatus.REQUIRES_LOGIN_SESSION,
                            detail = verifiedDetail,
                            integrationMethod = WebsiteIntegrationMethod.NO_AUTHORIZED_API,
                        )
                    )
                }
                else -> {
                    features.add(
                        DetectedWebsiteFeature(
                            id = id,
                            title = title,
                            category = category,
                            status = FeatureSupportStatus.NOT_DETECTED,
                            detail = missingReason,
                            integrationMethod = WebsiteIntegrationMethod.NO_AUTHORIZED_API,
                        )
                    )
                }
            }
        }

        addFeatureIfMentioned(
            id = "text_to_video",
            title = "Text-to-Video Generation",
            category = WebsiteFeatureCategory.VIDEO_GENERATION,
            keywords = listOf("text-to-video", "text to video", "t2v", "generate video", "ai video"),
            verifiedDetail = "Mentioned publicly — verify access after signing in to your account.",
            missingReason = "Not advertised in publicly accessible pages.",
        )
        addFeatureIfMentioned(
            id = "image_to_video",
            title = "Image-to-Video Generation",
            category = WebsiteFeatureCategory.VIDEO_GENERATION,
            keywords = listOf("image-to-video", "image to video", "i2v", "animate image", "photo to video"),
            verifiedDetail = "Mentioned publicly — available inside authorized account session.",
            missingReason = "Not advertised in publicly accessible pages.",
        )
        addFeatureIfMentioned(
            id = "ai_image_gen",
            title = "AI Image Generation",
            category = WebsiteFeatureCategory.IMAGE_GENERATION,
            keywords = listOf("text-to-image", "text to image", "generate image", "ai image"),
            verifiedDetail = "Mentioned publicly — confirm model options inside your account.",
            missingReason = "Not advertised in publicly accessible pages.",
        )
        addFeatureIfMentioned(
            id = "reference_images",
            title = "Reference Image Upload",
            category = WebsiteFeatureCategory.REFERENCE_UPLOAD,
            keywords = listOf("reference image", "omni reference", "image reference", "upload image", "style reference", "character reference"),
            verifiedDetail = "Reference uploads are supported inside the connected session via Android Photo Picker.",
            missingReason = "Reference image limit not publicly published — check after signing in.",
        )
        addFeatureIfMentioned(
            id = "first_last_frame",
            title = "First & Last Frame Control",
            category = WebsiteFeatureCategory.KEYFRAMES,
            keywords = listOf("first frame", "last frame", "start frame", "end frame", "keyframe", "interpolation"),
            verifiedDetail = "Keyframe controls mentioned publicly — verify per selected model after sign-in.",
            missingReason = "Not advertised publicly for this website.",
        )
        addFeatureIfMentioned(
            id = "prompt_controls",
            title = "Prompt & Negative Prompt Controls",
            category = WebsiteFeatureCategory.PROMPT_CONTROLS,
            keywords = listOf("negative prompt", "prompt", "camera motion", "aspect ratio", "resolution"),
            verifiedDetail = "Prompt parameters detected on public pages.",
            missingReason = "Detailed prompt controls require checking inside your account.",
        )
        addFeatureIfMentioned(
            id = "video_settings",
            title = "Duration, Resolution & Ratio Options",
            category = WebsiteFeatureCategory.VIDEO_GENERATION,
            keywords = listOf("1080p", "720p", "4k", "16:9", "9:16", "duration", "5s", "10s"),
            verifiedDetail = "Output format clues detected — confirm exact limits per model in account session.",
            missingReason = "Specific output dimensions/durations are not publicly exposed.",
        )
        addFeatureIfMentioned(
            id = "projects_download",
            title = "Project History & Downloads",
            category = WebsiteFeatureCategory.PROJECTS_HISTORY,
            keywords = listOf("history", "projects", "gallery", "download", "export", "library", "dashboard"),
            verifiedDetail = "History/project workflows accessible inside your authorized session.",
            missingReason = "Account dashboard requires signing in first.",
        )

        if (botProtected) {
            unsupported.add("Automated public scanning is blocked by site bot protection or CAPTCHA. Connect with an official API token or authorized backend proxy.")
        }
        if (robotsBlocksScan) {
            unsupported.add("Website robots.txt restricts automated crawling of this path. Connect through an official API token or authorized backend proxy.")
        }
        if (openApiSpecUrl.isBlank()) {
            unsupported.add("No public OpenAPI specification was exposed. Native model execution requires an official API token or authorized backend proxy — Lufash AI will not open an embedded browser.")
        }

        val integrationMethod = when {
            openApiModels.isNotEmpty() -> WebsiteIntegrationMethod.NATIVE_OFFICIAL_API
            else -> WebsiteIntegrationMethod.NO_AUTHORIZED_API
        }

        val authState = when {
            botProtected -> WebsiteAuthVerificationState.BLOCKED_BY_SITE
            loginRequired -> WebsiteAuthVerificationState.UNVERIFIED_LOGIN_REQUIRED
            publicAllowed -> WebsiteAuthVerificationState.PUBLIC_SCAN_ONLY
            else -> WebsiteAuthVerificationState.UNVERIFIED_LOGIN_REQUIRED
        }

        val summary = when {
            botProtected -> "Website responded with bot protection/CAPTCHA (HTTP $statusCode). Provide an official API token or authorized backend proxy for native integration."
            loginRequired -> "Website reached (HTTP $statusCode). Authorized API credentials are required to discover account models natively."
            openApiModels.isNotEmpty() -> "Public OpenAPI specification found with ${openApiModels.size} advertised model(s). Provide an authorized API token to run them natively in Lufash AI."
            publicAllowed -> "Public analysis complete (HTTP $statusCode). No authorized API token connected yet — add an official API token or backend proxy to import models natively."
            else -> "Website responded with HTTP $statusCode. Official API authorization is required for native integration."
        }

        return WebsiteCompatibilityReport(
            websiteUrl = originalUrl,
            resolvedUrl = finalUrl,
            host = host,
            websiteName = siteName,
            websiteDescription = description.take(260),
            redirectChain = redirectChain,
            httpStatusCode = statusCode,
            publicScanAllowed = publicAllowed,
            embedsInWebViewAllowed = webViewAllowed,
            authRequired = true,
            botProtectionDetected = botProtected,
            integrationMethod = integrationMethod,
            authVerificationState = authState,
            publicPagesFound = publicPages.toList().take(10),
            documentationUrls = docUrls.toList().take(8),
            openApiSpecUrl = openApiSpecUrl,
            features = features,
            models = openApiModels,
            unsupportedReasons = unsupported,
            referenceImageLimitSummary = if (openApiModels.any { it.maxReferenceImages != null }) {
                val maxRef = openApiModels.mapNotNull { it.maxReferenceImages }.maxOrNull() ?: 0
                "Up to $maxRef reference image(s) (per public spec)"
            } else {
                "Governed dynamically by connected website account/model"
            },
            supportedImageFormats = listOf("JPEG", "JPG", "PNG", "WebP"),
            scanTimestampMillis = System.currentTimeMillis(),
            scanSummary = summary,
        )
    }

    /**
     * Compares a newly scanned report with the previous saved report so rescans
     * never silently overwrite working features without surfacing changes.
     */
    fun computeScanDiff(
        previous: WebsiteCompatibilityReport?,
        current: WebsiteCompatibilityReport,
    ): WebsiteScanDiff? {
        if (previous == null) return null

        val prevFeatures = previous.features.associateBy { it.id }
        val currFeatures = current.features.associateBy { it.id }

        val addedFeatures = currFeatures.values
            .filter { it.id !in prevFeatures && it.status != FeatureSupportStatus.NOT_DETECTED }
            .map { it.title }

        val removedFeatures = prevFeatures.values
            .filter {
                val now = currFeatures[it.id]
                it.status != FeatureSupportStatus.NOT_DETECTED &&
                    (now == null || now.status == FeatureSupportStatus.NOT_DETECTED || now.status == FeatureSupportStatus.UNSUPPORTED)
            }
            .map { it.title }

        val changedFeatures = currFeatures.values.mapNotNull { now ->
            val old = prevFeatures[now.id] ?: return@mapNotNull null
            if (old.status != now.status && now.title !in addedFeatures && now.title !in removedFeatures) {
                "${now.title}: ${old.status.label} → ${now.status.label}"
            } else {
                null
            }
        }

        val prevModelNames = previous.models.map { it.name }.toSet()
        val currModelNames = current.models.map { it.name }.toSet()

        val refChange = if (previous.referenceImageLimitSummary != current.referenceImageLimitSummary) {
            "${previous.referenceImageLimitSummary} → ${current.referenceImageLimitSummary}"
        } else {
            null
        }

        return WebsiteScanDiff(
            comparedAgainstMillis = previous.scanTimestampMillis,
            addedFeatures = addedFeatures,
            removedFeatures = removedFeatures,
            changedFeatures = changedFeatures,
            addedModels = (currModelNames - prevModelNames).toList(),
            removedModels = (prevModelNames - currModelNames).toList(),
            referenceLimitChanged = refChange,
        )
    }

    /**
     * Compares previously discovered native models against the newly discovered catalogue
     * so Lufash AI can add new models, remove unavailable ones from active selection,
     * and report capability updates while preserving project history.
     */
    fun computeModelCatalogDiff(
        previousModels: List<com.lufash.ai.filmstudio.model.FilmStudioModel>,
        currentModels: List<com.lufash.ai.filmstudio.model.FilmStudioModel>,
        comparedAgainstMillis: Long,
    ): com.lufash.ai.filmstudio.model.ModelCatalogDiff? {
        if (previousModels.isEmpty() && currentModels.isEmpty()) return null
        val prevById = previousModels.associateBy { it.id }
        val currById = currentModels.associateBy { it.id }

        val added = currById.values.filter { it.id !in prevById }.map { it.name }
        val removed = prevById.values.filter { it.id !in currById }.map { it.name }
        val changed = currById.values.mapNotNull { now ->
            val old = prevById[now.id] ?: return@mapNotNull null
            val differs = old.maxReferenceImages != now.maxReferenceImages ||
                old.supportsFirstFrame != now.supportsFirstFrame ||
                old.supportsLastFrame != now.supportsLastFrame ||
                old.supportedDurationsSeconds != now.supportedDurationsSeconds ||
                old.supportedResolutions != now.supportedResolutions ||
                old.supportedAspectRatios != now.supportedAspectRatios ||
                old.supportsImageToVideo != now.supportsImageToVideo ||
                old.supportsTextToVideo != now.supportsTextToVideo
            if (differs) now.name else null
        }

        return com.lufash.ai.filmstudio.model.ModelCatalogDiff(
            comparedAgainstMillis = comparedAgainstMillis,
            addedModels = added,
            removedModels = removed,
            changedModels = changed,
        )
    }

    private fun cleanText(raw: String): String =
        raw.replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()
}
