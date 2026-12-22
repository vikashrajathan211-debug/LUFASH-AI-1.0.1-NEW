package com.lufash.ai.filmstudio.network

import com.lufash.ai.filmstudio.model.FeatureClassification
import com.lufash.ai.filmstudio.model.FeatureRegistryEntry
import com.lufash.ai.filmstudio.model.FeatureUiType
import com.lufash.ai.filmstudio.model.UniversalWebsiteProfile
import com.lufash.ai.filmstudio.model.WebsiteCompatibilityReport
import com.lufash.ai.filmstudio.model.WebsiteIntegrationMethod
import java.util.Locale

/**
 * Pure Kotlin Universal Website Recognition & Feature Registry Engine.
 * Identifies platform type, deduplicates features, and maps verified capabilities
 * into structured UI configurations without fabricating private endpoints.
 */
object UniversalFeatureRegistryEngine {

    fun detectPlatformType(headers: Map<String, String>, body: String, openApiSpecUrl: String): String {
        val lower = body.lowercase(Locale.US)
        val server = headers["server"]?.lowercase(Locale.US).orEmpty()
        return when {
            openApiSpecUrl.isNotBlank() -> "OpenAPI / REST AI Platform"
            lower.contains("__next_data__") || lower.contains("/_next/") -> "Next.js Web Application"
            lower.contains("__nuxt__") || lower.contains("/_nuxt/") -> "Nuxt / Vue Web Application"
            lower.contains("gradio-app") || lower.contains("gradio_config") -> "Gradio AI Interface"
            lower.contains("streamlit") -> "Streamlit Web App"
            lower.contains("wp-content") || lower.contains("wp-includes") -> "WordPress Website"
            lower.contains("cdn.shopify.com") -> "Shopify Storefront"
            lower.contains("data-reactroot") || lower.contains("react") -> "React Web Application"
            server.contains("cloudflare") -> "Cloudflare-Protected Web Platform"
            else -> "Modern HTTPS Web Application"
        }
    }

    fun detectAppCategory(report: WebsiteCompatibilityReport): String {
        val text = "${report.websiteName} ${report.websiteDescription} ${report.publicPagesFound.joinToString(" ")}".lowercase(Locale.US)
        return when {
            text.contains("video") || text.contains("cinema") || text.contains("film") -> "AI Video Platform"
            text.contains("image") || text.contains("art") || text.contains("photo") -> "AI Image Studio"
            text.contains("audio") || text.contains("voice") || text.contains("music") -> "AI Audio / Voice Tool"
            text.contains("docs") || text.contains("api") -> "Developer / API Platform"
            else -> "General Online Platform"
        }
    }

    /**
     * Builds a deduplicated, honestly classified UniversalWebsiteProfile from real scanned pages.
     */
    fun buildProfile(
        report: WebsiteCompatibilityReport,
        headers: Map<String, String>,
        homeBody: String,
        analyzedPages: List<String>,
        integrationErrors: List<String> = emptyList(),
    ): UniversalWebsiteProfile {
        val rawEntries = mutableListOf<FeatureRegistryEntry>()
        val platformType = detectPlatformType(headers, homeBody, report.openApiSpecUrl)
        val appCategory = detectAppCategory(report)
        val hasOpenApiModels = report.models.isNotEmpty()

        for (feature in report.features) {
            val id = normalizeFeatureId(feature.id)
            val uiType = when (id) {
                "text_to_video", "image_to_video" -> FeatureUiType.PROMPT_VIDEO_STUDIO
                "ai_image_gen" -> FeatureUiType.IMAGE_GENERATOR
                "reference_images" -> FeatureUiType.MEDIA_UPLOAD_PANEL
                "first_last_frame" -> FeatureUiType.KEYFRAME_PANEL
                "prompt_controls", "video_settings" -> FeatureUiType.SETTINGS_PANEL
                "projects_download" -> FeatureUiType.PROJECT_LIBRARY
                else -> FeatureUiType.BROWSER_WORKSPACE
            }
            val classification = when {
                hasOpenApiModels && id in setOf("text_to_video", "image_to_video") ->
                    FeatureClassification.FULLY_INTEGRATABLE
                report.botProtectionDetected ->
                    FeatureClassification.BROWSER_WORKSPACE_ONLY
                feature.status == com.lufash.ai.filmstudio.model.FeatureSupportStatus.VERIFIED_SUPPORTED ->
                    FeatureClassification.FULLY_INTEGRATABLE
                feature.status == com.lufash.ai.filmstudio.model.FeatureSupportStatus.REQUIRES_LOGIN_SESSION ->
                    if (uiType == FeatureUiType.MEDIA_UPLOAD_PANEL || uiType == FeatureUiType.KEYFRAME_PANEL || uiType == FeatureUiType.PROMPT_VIDEO_STUDIO) {
                        FeatureClassification.PARTIALLY_SUPPORTED
                    } else {
                        FeatureClassification.AUTHENTICATION_REQUIRED
                    }
                feature.status == com.lufash.ai.filmstudio.model.FeatureSupportStatus.UNSUPPORTED ->
                    FeatureClassification.UNSUPPORTED
                else ->
                    FeatureClassification.UNSUPPORTED
            }
            val requiredInputs = when (uiType) {
                FeatureUiType.PROMPT_VIDEO_STUDIO -> listOf("Prompt", "Model Selection")
                FeatureUiType.IMAGE_GENERATOR -> listOf("Prompt")
                FeatureUiType.MEDIA_UPLOAD_PANEL -> listOf("Gallery Image(s)")
                FeatureUiType.KEYFRAME_PANEL -> listOf("First Frame", "Last Frame")
                FeatureUiType.SETTINGS_PANEL -> listOf("Duration / Ratio / Quality")
                else -> emptyList()
            }
            val outputType = when (uiType) {
                FeatureUiType.PROMPT_VIDEO_STUDIO, FeatureUiType.KEYFRAME_PANEL -> "Video (MP4)"
                FeatureUiType.IMAGE_GENERATOR -> "Image"
                FeatureUiType.PROJECT_LIBRARY -> "Saved Projects & Downloads"
                else -> "API Reference / Metadata"
            }

            rawEntries.add(
                FeatureRegistryEntry(
                    id = id,
                    name = feature.title,
                    description = feature.detail,
                    uiType = uiType,
                    requiredInputs = requiredInputs,
                    availableOptions = when (id) {
                        "reference_images" -> report.supportedImageFormats
                        "video_settings" -> listOf("Aspect Ratio", "Duration", "Resolution")
                        else -> emptyList()
                    },
                    outputType = outputType,
                    dependencies = if (classification == FeatureClassification.AUTHENTICATION_REQUIRED) {
                        listOf("Authorized Account Sign-In")
                    } else {
                        emptyList()
                    },
                    authRequired = report.authRequired,
                    executionMethod = if (classification == FeatureClassification.FULLY_INTEGRATABLE) {
                        WebsiteIntegrationMethod.NATIVE_OFFICIAL_API
                    } else {
                        report.integrationMethod
                    },
                    classification = classification,
                    integrationStatus = when (classification) {
                        FeatureClassification.FULLY_INTEGRATABLE -> "UI Recreated · Spec Only"
                        FeatureClassification.PARTIALLY_SUPPORTED -> "UI Recreated · Backend Unavailable"
                        FeatureClassification.BROWSER_WORKSPACE_ONLY -> "Unavailable · Auth Required"
                        FeatureClassification.AUTHENTICATION_REQUIRED -> "Unavailable · Auth Required"
                        FeatureClassification.UNSUPPORTED -> "Not Exposed Publicly"
                    },
                    sourcePageUrl = report.resolvedUrl,
                    isExecutionVerified = false, // Only true after actual execution succeeds
                )
            )
        }

        // Register honest execution-backend notice when no authorized backend is connected (never fake generation)
        if (!hasOpenApiModels) {
            rawEntries.add(
                FeatureRegistryEntry(
                    id = "native_api_requirement",
                    name = "${report.websiteName} Remote Execution",
                    description = "Lufash AI recreates publicly discovered modules inside its native interface and never embeds external websites in a browser or WebView. Remote generation is unavailable because no authorized execution backend is connected.",
                    uiType = FeatureUiType.BROWSER_WORKSPACE,
                    requiredInputs = listOf("Authorized Execution Backend"),
                    outputType = "Unavailable Until Authorized",
                    authRequired = true,
                    executionMethod = WebsiteIntegrationMethod.NO_AUTHORIZED_API,
                    classification = FeatureClassification.BROWSER_WORKSPACE_ONLY,
                    integrationStatus = "Unavailable · Auth Required",
                    sourcePageUrl = report.resolvedUrl,
                )
            )
        }

        // Register public documentation link if actually discovered
        if (report.documentationUrls.isNotEmpty()) {
            rawEntries.add(
                FeatureRegistryEntry(
                    id = "public_documentation",
                    name = "Public API Documentation",
                    description = "Official docs discovered during public website inspection (${report.documentationUrls.size} link(s)).",
                    uiType = FeatureUiType.DOCS_VIEWER,
                    outputType = "Documentation Metadata",
                    authRequired = false,
                    executionMethod = WebsiteIntegrationMethod.NATIVE_OFFICIAL_API,
                    classification = FeatureClassification.PARTIALLY_SUPPORTED,
                    integrationStatus = "Reference Discovered",
                    sourcePageUrl = report.documentationUrls.first(),
                    isExecutionVerified = true,
                )
            )
        }

        val deduplicated = deduplicateFeatures(rawEntries)

        return UniversalWebsiteProfile(
            platformType = platformType,
            appCategory = appCategory,
            pagesAnalyzedCount = analyzedPages.size.coerceAtLeast(1),
            analyzedPageUrls = analyzedPages.distinct().take(12),
            featureRegistry = deduplicated,
            integrationErrors = integrationErrors,
        )
    }

    /**
     * Prevents duplicate feature registrations by normalizing IDs and keeping the highest-verified entry.
     */
    fun deduplicateFeatures(entries: List<FeatureRegistryEntry>): List<FeatureRegistryEntry> {
        val map = LinkedHashMap<String, FeatureRegistryEntry>()
        for (entry in entries) {
            val key = normalizeFeatureId(entry.id.ifBlank { entry.name })
            val existing = map[key]
            if (existing == null || priorityOf(entry.classification) > priorityOf(existing.classification)) {
                map[key] = entry.copy(id = key)
            }
        }
        return map.values.toList()
    }

    private fun normalizeFeatureId(raw: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "feature" }

    private fun priorityOf(classification: FeatureClassification): Int = when (classification) {
        FeatureClassification.FULLY_INTEGRATABLE -> 5
        FeatureClassification.PARTIALLY_SUPPORTED -> 4
        FeatureClassification.BROWSER_WORKSPACE_ONLY -> 3
        FeatureClassification.AUTHENTICATION_REQUIRED -> 2
        FeatureClassification.UNSUPPORTED -> 1
    }
}
