package com.lufash.ai.filmstudio.network

import com.lufash.ai.filmstudio.model.DetectedWebsiteFeature
import com.lufash.ai.filmstudio.model.FeatureSupportStatus
import com.lufash.ai.filmstudio.model.WebsiteAuthVerificationState
import com.lufash.ai.filmstudio.model.WebsiteCompatibilityReport
import com.lufash.ai.filmstudio.model.WebsiteFeatureCategory
import com.lufash.ai.filmstudio.model.WebsiteIntegrationMethod
import com.lufash.ai.filmstudio.model.WebsiteModelCapability
import com.lufash.ai.filmstudio.model.WebsiteScanDiff
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.util.Locale

/**
 * Pure Kotlin analyzer that inspects real HTTP responses, HTML metadata,
 * publicly embedded structured data (JSON-LD, __NEXT_DATA__, data-* attributes),
 * and response headers without fabricating unavailable models or settings.
 */
object WebsiteHtmlAnalyzer {
    private val safeJson = Json { ignoreUnknownKeys = true; isLenient = true }
    private val scriptJsonLdRegex = Regex("<script[^>]*type=[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val nextDataRegex = Regex("<script[^>]*id=[\"']__NEXT_DATA__[\"'][^>]*>(.*?)</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val selectModelRegex = Regex("<select[^>]*(?:id|name|aria-label)=[\"'][^\"']*model[^\"']*[\"'][^>]*>(.*?)</select>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val optionRegex = Regex("<option([^>]*)>(.*?)</option>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val dataModelRegex = Regex("<[a-z0-9]+[^>]*data-model(?:-[a-z]+)?=[\"']([^\"']+)[\"'][^>]*>", RegexOption.IGNORE_CASE)
    private val scriptTagStripRegex = Regex("<script[^>]*>.*?</script>|<style[^>]*>.*?</style>|<[^>]+>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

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

    /**
     * Detects client-side-only JS SPA shells (e.g. empty #root/#__next containers)
     * so the scanner truthfully reports that JS rendering prevents public inspection.
     */
    fun detectJavaScriptOnlyShell(body: String): Boolean {
        if (body.isBlank()) return false
        val lower = body.lowercase(Locale.US)
        val hasSpaRoot = lower.contains("id=\"root\"") || lower.contains("id='root'") ||
            lower.contains("id=\"app\"") || lower.contains("id='app'") ||
            lower.contains("id=\"__next\"") || lower.contains("id='__next'") ||
            lower.contains("id=\"__nuxt\"") || lower.contains("id='__nuxt'")
        val hasScriptBundle = lower.contains("<script") && (lower.contains(".js") || lower.contains("type=\"module\""))
        val visibleText = scriptTagStripRegex.replace(body, " ").replace(Regex("\\s+"), " ").trim()
        val noscriptWarning = lower.contains("enable javascript") || lower.contains("requires javascript") || lower.contains("need to enable javascript")
        return (hasSpaRoot && hasScriptBundle && visibleText.length < 220) || (noscriptWarning && visibleText.length < 300)
    }

    /**
     * Extracts only genuinely present model entries & per-model settings from public HTML.
     * Never invents hardcoded model names, durations, resolutions, or aspect ratios.
     * If a model has no inspectable parameter metadata, featureInfoAvailable is set to false.
     */
    fun extractPublicModelsFromHtml(html: String): List<WebsiteModelCapability> {
        if (html.isBlank()) return emptyList()
        val results = linkedMapOf<String, WebsiteModelCapability>()

        fun addOrMerge(cap: WebsiteModelCapability) {
            val cleanName = cap.name.trim()
            if (cleanName.isBlank() || cleanName.length > 80) return
            val key = cap.id.ifBlank { cleanName.lowercase(Locale.US).replace(Regex("[^a-z0-9._-]+"), "_") }
            val hasAnyDetail = cap.supportedDurationsSeconds.isNotEmpty() ||
                cap.supportedResolutions.isNotEmpty() ||
                cap.supportedAspectRatios.isNotEmpty() ||
                cap.supportsFirstFrame != null ||
                cap.supportsLastFrame != null ||
                cap.supportsImageToVideo != null ||
                cap.supportsTextToVideo != null ||
                cap.maxReferenceImages != null ||
                cap.supportsNegativePrompt != null ||
                cap.supportsSeed != null
            val existing = results[key]
            if (existing == null) {
                results[key] = cap.copy(
                    id = key,
                    name = cleanName,
                    featureInfoAvailable = hasAnyDetail,
                    inspectionLimitation = if (hasAnyDetail) "" else "Feature information unavailable",
                )
            } else {
                val mergedDurations = (existing.supportedDurationsSeconds + cap.supportedDurationsSeconds).distinct().sorted()
                val mergedRes = (existing.supportedResolutions + cap.supportedResolutions).distinct()
                val mergedRatios = (existing.supportedAspectRatios + cap.supportedAspectRatios).distinct()
                val mergedFirst = existing.supportsFirstFrame ?: cap.supportsFirstFrame
                val mergedLast = existing.supportsLastFrame ?: cap.supportsLastFrame
                val mergedI2v = existing.supportsImageToVideo ?: cap.supportsImageToVideo
                val mergedT2v = existing.supportsTextToVideo ?: cap.supportsTextToVideo
                val mergedNeg = existing.supportsNegativePrompt ?: cap.supportsNegativePrompt
                val mergedSeed = existing.supportsSeed ?: cap.supportsSeed
                val mergedMaxRef = existing.maxReferenceImages ?: cap.maxReferenceImages
                val mergedHasDetail = mergedDurations.isNotEmpty() || mergedRes.isNotEmpty() ||
                    mergedRatios.isNotEmpty() || mergedFirst != null || mergedLast != null ||
                    mergedI2v != null || mergedT2v != null || mergedMaxRef != null ||
                    mergedNeg != null || mergedSeed != null
                results[key] = existing.copy(
                    version = existing.version.ifBlank { cap.version },
                    supportedDurationsSeconds = mergedDurations,
                    supportedResolutions = mergedRes,
                    supportedAspectRatios = mergedRatios,
                    supportsFirstFrame = mergedFirst,
                    supportsLastFrame = mergedLast,
                    supportsImageToVideo = mergedI2v,
                    supportsTextToVideo = mergedT2v,
                    supportsNegativePrompt = mergedNeg,
                    supportsSeed = mergedSeed,
                    maxReferenceImages = mergedMaxRef,
                    featureInfoAvailable = mergedHasDetail,
                    inspectionLimitation = if (mergedHasDetail) "" else "Feature information unavailable",
                )
            }
        }

        // 1. Parse JSON-LD and __NEXT_DATA__ embedded JSON objects recursively for "models" arrays
        val jsonBlocks = buildList {
            scriptJsonLdRegex.findAll(html).forEach { add(it.groupValues[1]) }
            nextDataRegex.findAll(html).forEach { add(it.groupValues[1]) }
        }
        for (raw in jsonBlocks) {
            val root = runCatching { safeJson.parseToJsonElement(raw.trim()) }.getOrNull() ?: continue
            collectModelObjectsFromJson(root, ::addOrMerge, depth = 0)
        }

        // 2. Parse explicit HTML <select name/id="*model*"><option> controls
        for (sel in selectModelRegex.findAll(html)) {
            for (opt in optionRegex.findAll(sel.groupValues[1])) {
                val attrsRaw = opt.groupValues[1]
                val attrs = attrRegex.findAll(attrsRaw)
                    .associate { it.groupValues[1].lowercase(Locale.US) to it.groupValues[2] }
                val label = cleanText(opt.groupValues[2]).ifBlank { attrs["value"].orEmpty() }
                if (label.isBlank() || label.equals("select model", ignoreCase = true) || label.startsWith("--")) continue
                val id = attrs["value"]?.takeIf { it.isNotBlank() } ?: label
                val durations = parseIntList(attrs["data-durations"] ?: attrs["data-duration"])
                val resolutions = parseStringList(attrs["data-resolutions"] ?: attrs["data-resolution"] ?: attrs["data-quality"])
                val ratios = parseStringList(attrs["data-aspect-ratios"] ?: attrs["data-ratios"] ?: attrs["data-ratio"])
                val firstFrame = parseNullableBool(attrs["data-first-frame"])
                val lastFrame = parseNullableBool(attrs["data-last-frame"])
                val maxRef = attrs["data-max-refs"]?.toIntOrNull() ?: attrs["data-max-reference-images"]?.toIntOrNull()
                val negPrompt = parseNullableBool(attrs["data-negative-prompt"])
                val seed = parseNullableBool(attrs["data-seed"])
                addOrMerge(
                    WebsiteModelCapability(
                        id = id,
                        name = label,
                        version = attrs["data-version"].orEmpty(),
                        isVerifiedFromPublicSpec = true,
                        supportedDurationsSeconds = durations,
                        supportedResolutions = resolutions,
                        supportedAspectRatios = ratios,
                        supportsFirstFrame = firstFrame,
                        supportsLastFrame = lastFrame,
                        maxReferenceImages = maxRef,
                        supportsNegativePrompt = negPrompt,
                        supportsSeed = seed,
                    )
                )
            }
        }

        // 3. Parse explicit data-model="..." attributes on visible elements
        for (m in dataModelRegex.findAll(html)) {
            val tag = m.value
            val attrs = attrRegex.findAll(tag)
                .associate { it.groupValues[1].lowercase(Locale.US) to it.groupValues[2] }
            val modelName = attrs["data-model-name"] ?: attrs["data-model"] ?: continue
            if (modelName.isBlank() || modelName.length > 80) continue
            addOrMerge(
                WebsiteModelCapability(
                    id = attrs["data-model-id"] ?: modelName,
                    name = cleanText(modelName),
                    version = attrs["data-model-version"] ?: attrs["data-version"].orEmpty(),
                    isVerifiedFromPublicSpec = true,
                    supportedDurationsSeconds = parseIntList(attrs["data-durations"] ?: attrs["data-duration"]),
                    supportedResolutions = parseStringList(attrs["data-resolutions"] ?: attrs["data-resolution"] ?: attrs["data-quality"]),
                    supportedAspectRatios = parseStringList(attrs["data-aspect-ratios"] ?: attrs["data-ratios"]),
                    supportsFirstFrame = parseNullableBool(attrs["data-first-frame"]),
                    supportsLastFrame = parseNullableBool(attrs["data-last-frame"]),
                    maxReferenceImages = attrs["data-max-refs"]?.toIntOrNull(),
                    supportsNegativePrompt = parseNullableBool(attrs["data-negative-prompt"]),
                    supportsSeed = parseNullableBool(attrs["data-seed"]),
                )
            )
        }

        return results.values.toList()
    }

    private fun collectModelObjectsFromJson(
        element: JsonElement,
        emit: (WebsiteModelCapability) -> Unit,
        depth: Int,
    ) {
        if (depth > 8) return
        when (element) {
            is JsonObject -> {
                for ((key, value) in element) {
                    val k = key.lowercase(Locale.US)
                    if ((k == "models" || k == "videomodels" || k == "video_models" || k == "availablemodels") && value is JsonArray) {
                        for (item in value) {
                            val obj = item as? JsonObject ?: continue
                            val name = obj["name"]?.jsonPrimitive?.contentOrNull
                                ?: obj["displayName"]?.jsonPrimitive?.contentOrNull
                                ?: obj["title"]?.jsonPrimitive?.contentOrNull
                                ?: obj["id"]?.jsonPrimitive?.contentOrNull
                                ?: continue
                            val id = obj["id"]?.jsonPrimitive?.contentOrNull
                                ?: obj["slug"]?.jsonPrimitive?.contentOrNull
                                ?: name
                            val typeHint = (obj["type"]?.jsonPrimitive?.contentOrNull ?: obj["category"]?.jsonPrimitive?.contentOrNull).orEmpty().lowercase(Locale.US)
                            if (typeHint == "audio" || typeHint == "music" || typeHint == "tts") continue
                            emit(
                                WebsiteModelCapability(
                                    id = id,
                                    name = name,
                                    version = obj["version"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                    isVerifiedFromPublicSpec = true,
                                    supportedDurationsSeconds = extractIntArray(obj["durations"] ?: obj["supportedDurations"] ?: obj["supported_durations_seconds"]),
                                    supportedResolutions = extractStringArray(obj["resolutions"] ?: obj["qualities"] ?: obj["supportedResolutions"]),
                                    supportedAspectRatios = extractStringArray(obj["aspectRatios"] ?: obj["aspect_ratios"] ?: obj["supportedAspectRatios"]),
                                    supportsFirstFrame = obj["supportsFirstFrame"]?.jsonPrimitive?.booleanOrNull ?: obj["supports_first_frame"]?.jsonPrimitive?.booleanOrNull,
                                    supportsLastFrame = obj["supportsLastFrame"]?.jsonPrimitive?.booleanOrNull ?: obj["supports_last_frame"]?.jsonPrimitive?.booleanOrNull,
                                    supportsImageToVideo = obj["supportsImageToVideo"]?.jsonPrimitive?.booleanOrNull ?: obj["supports_i2v"]?.jsonPrimitive?.booleanOrNull,
                                    supportsTextToVideo = obj["supportsTextToVideo"]?.jsonPrimitive?.booleanOrNull ?: obj["supports_t2v"]?.jsonPrimitive?.booleanOrNull,
                                    supportsNegativePrompt = obj["supportsNegativePrompt"]?.jsonPrimitive?.booleanOrNull ?: obj["supports_negative_prompt"]?.jsonPrimitive?.booleanOrNull,
                                    supportsSeed = obj["supportsSeed"]?.jsonPrimitive?.booleanOrNull ?: obj["supports_seed"]?.jsonPrimitive?.booleanOrNull,
                                    maxReferenceImages = obj["maxReferenceImages"]?.jsonPrimitive?.intOrNull ?: obj["max_reference_images"]?.jsonPrimitive?.intOrNull,
                                    notes = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty().take(200),
                                )
                            )
                        }
                    } else {
                        collectModelObjectsFromJson(value, emit, depth + 1)
                    }
                }
            }
            is JsonArray -> {
                for (item in element.take(40)) {
                    collectModelObjectsFromJson(item, emit, depth + 1)
                }
            }
            else -> Unit
        }
    }

    private fun extractIntArray(el: JsonElement?): List<Int> =
        (el as? JsonArray)?.mapNotNull { item ->
            item.jsonPrimitive.intOrNull ?: Regex("(\\d+)").find(item.jsonPrimitive.contentOrNull.orEmpty())?.groupValues?.getOrNull(1)?.toIntOrNull()
        }?.filter { it in 1..600 }?.distinct()?.sorted().orEmpty()

    private fun extractStringArray(el: JsonElement?): List<String> =
        (el as? JsonArray)?.mapNotNull { item ->
            item.jsonPrimitive.contentOrNull?.trim()?.takeIf { it.isNotBlank() && it.length <= 24 }
        }?.distinct().orEmpty()

    private fun parseIntList(raw: String?): List<Int> =
        raw?.split(',', ';', '|', ' ')
            ?.mapNotNull { Regex("(\\d+)").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
            ?.filter { it in 1..600 }
            ?.distinct()
            ?.sorted()
            .orEmpty()

    private fun parseStringList(raw: String?): List<String> =
        raw?.split(',', ';', '|')
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() && it.length <= 24 }
            ?.distinct()
            .orEmpty()

    private fun parseNullableBool(raw: String?): Boolean? = when (raw?.trim()?.lowercase(Locale.US)) {
        "true", "1", "yes" -> true
        "false", "0", "no" -> false
        else -> null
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

        val extractedHtmlModels = if (isHtml && !botProtected && !robotsBlocksScan) {
            extractPublicModelsFromHtml(body)
        } else {
            emptyList()
        }
        val combinedModels = (openApiModels + extractedHtmlModels)
            .distinctBy { it.id.lowercase(Locale.US) }
        val jsOnlyShell = isHtml && !botProtected && detectJavaScriptOnlyShell(body)

        if (botProtected) {
            unsupported.add("Public scanning is blocked by site bot protection or CAPTCHA.")
        }
        if (robotsBlocksScan) {
            unsupported.add("Website robots.txt restricts automated inspection of this path.")
        }
        if (jsOnlyShell && combinedModels.isEmpty()) {
            unsupported.add("This website renders its interface dynamically with JavaScript. Public HTML scanning cannot inspect client-side-rendered models or signed-in controls.")
        }
        if (loginRequired && combinedModels.isEmpty()) {
            unsupported.add("Public page shows a sign-in gate; private account models cannot be inspected by public scanning.")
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
            botProtected -> "Website responded with bot protection/CAPTCHA (HTTP $statusCode). Public interface scanning could not inspect models or settings."
            jsOnlyShell && combinedModels.isEmpty() -> "Website reached (HTTP $statusCode), but it renders its models with client-side JavaScript. Public HTML scanning found no inspectable model definitions."
            loginRequired && combinedModels.isEmpty() -> "Website reached (HTTP $statusCode), but account sign-in is required to view models and settings."
            combinedModels.isNotEmpty() -> "Public scan complete (HTTP $statusCode): discovered ${combinedModels.size} publicly declared model(s). Generation execution availability is separate and not verified."
            publicAllowed -> "Website reached (HTTP $statusCode), but no publicly declared model definitions or settings were found."
            else -> "Website responded with HTTP $statusCode. Public interface scan could not verify models or settings."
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
            models = combinedModels,
            unsupportedReasons = unsupported,
            referenceImageLimitSummary = if (combinedModels.any { it.maxReferenceImages != null }) {
                val maxRef = combinedModels.mapNotNull { it.maxReferenceImages }.maxOrNull() ?: 0
                "Up to $maxRef reference image(s) (per public page)"
            } else {
                "Not specified in publicly accessible pages"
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
