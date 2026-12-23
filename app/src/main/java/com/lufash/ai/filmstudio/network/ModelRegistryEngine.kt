package com.lufash.ai.filmstudio.network

import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.ModelAvailabilityState
import com.lufash.ai.filmstudio.model.RegisteredModelFamily
import java.util.Locale

/**
 * Dynamic Model Recognition and Routing Registry.
 * Represents all 10 Lufash AI target model families and versions, matching strictly
 * against live provider models without ever confusing families/versions or silently substituting.
 */
object ModelRegistryEngine {

    val canonicalFamilies: List<RegisteredModelFamily> = listOf(
        RegisteredModelFamily(
            key = "veo",
            displayName = "Veo",
            exactVersionLabel = "Veo (Latest Verified)",
            familyGroup = "Google Veo",
            matchTokens = listOf("veo"),
        ),
        RegisteredModelFamily(
            key = "grok_imagine_video_1_5",
            displayName = "Grok Imagine Video 1.5",
            exactVersionLabel = "1.5",
            familyGroup = "Grok Imagine",
            matchTokens = listOf("grok", "1.5"),
            excludedTokens = listOf("lite"),
        ),
        RegisteredModelFamily(
            key = "grok_imagine_video_1_5_lite",
            displayName = "Grok Imagine Video 1.5 Lite",
            exactVersionLabel = "1.5 Lite",
            familyGroup = "Grok Imagine",
            matchTokens = listOf("grok", "1.5", "lite"),
        ),
        RegisteredModelFamily(
            key = "muse_ai",
            displayName = "Muse AI",
            exactVersionLabel = "Muse AI",
            familyGroup = "Muse",
            matchTokens = listOf("muse"),
            excludedTokens = listOf("muse 2", "muse-2", "muse_2", "muse2"),
        ),
        RegisteredModelFamily(
            key = "muse_2",
            displayName = "Muse 2",
            exactVersionLabel = "Muse 2",
            familyGroup = "Muse",
            matchTokens = listOf("muse"),
            // Handled via exact regex/token check below so "Muse AI" and "Muse 2" never collide
        ),
        RegisteredModelFamily(
            key = "bytedance",
            displayName = "ByteDance",
            exactVersionLabel = "ByteDance Video",
            familyGroup = "ByteDance",
            matchTokens = listOf("bytedance", "seedance", "jimeng", "seaweed"),
        ),
        RegisteredModelFamily(
            key = "kling",
            displayName = "Kling",
            exactVersionLabel = "Kling Video",
            familyGroup = "Kling",
            matchTokens = listOf("kling"),
        ),
        RegisteredModelFamily(
            key = "black_forest_labs",
            displayName = "Black Forest Labs",
            exactVersionLabel = "FLUX / BFL",
            familyGroup = "Black Forest Labs",
            isImageOnlyByDefault = true,
            matchTokens = listOf("black forest", "black-forest", "bfl", "flux"),
        ),
        RegisteredModelFamily(
            key = "minimax",
            displayName = "MiniMax",
            exactVersionLabel = "MiniMax / Hailuo",
            familyGroup = "MiniMax",
            matchTokens = listOf("minimax", "hailuo"),
        ),
        RegisteredModelFamily(
            key = "happywan",
            displayName = "HappyWan",
            exactVersionLabel = "HappyWan Video",
            familyGroup = "HappyWan",
            matchTokens = listOf("happywan", "happy wan", "happy-wan"),
        ),
    )

    /**
     * Resolves every canonical family against the exact live model list returned by the provider.
     * Never silently substitutes another model family or version.
     */
    fun resolveRegistry(providerModels: List<FilmStudioModel>): List<RegisteredModelFamily> {
        return canonicalFamilies.map { family ->
            val matched = findExactFamilyMatch(family, providerModels)
            when {
                family.isImageOnlyByDefault && matched == null -> family.copy(
                    availability = ModelAvailabilityState.IMAGE_ONLY_NOT_VIDEO,
                    statusNote = "Image-only model family — not exposed as a verified video generator by the connected provider.",
                )
                family.isImageOnlyByDefault && matched != null && !matched.supportsTextToVideo && !matched.supportsImageToVideo -> family.copy(
                    availability = ModelAvailabilityState.IMAGE_ONLY_NOT_VIDEO,
                    matchedProviderModelId = matched.id,
                    matchedProviderModelName = matched.name,
                    statusNote = "${matched.name} is image-only and does not report verified video generation capability.",
                )
                matched == null -> family.copy(
                    availability = ModelAvailabilityState.UNAVAILABLE_ON_PROVIDER,
                    statusNote = "No matching verified model ID returned by connected provider. Never silently substituted.",
                )
                matched.availabilityStatus.equals("Upgrade Required", ignoreCase = true) -> family.copy(
                    availability = ModelAvailabilityState.UPGRADE_REQUIRED,
                    matchedProviderModelId = matched.id,
                    matchedProviderModelName = matched.name,
                    statusNote = "${matched.name} requires a plan upgrade on the provider.",
                )
                matched.availabilityStatus.equals("Not Verified", ignoreCase = true) ||
                    matched.availabilityStatus.contains("Unavailable", ignoreCase = true) ||
                    matched.providerType == com.lufash.ai.filmstudio.model.ProviderType.PUBLIC_SCANNER -> family.copy(
                    availability = ModelAvailabilityState.NOT_VERIFIED,
                    matchedProviderModelId = matched.id,
                    matchedProviderModelName = matched.name,
                    statusNote = if (!matched.featureInfoAvailable) {
                        "Feature information unavailable"
                    } else {
                        "Detected in public page only — execution access is not verified."
                    },
                )
                else -> family.copy(
                    availability = ModelAvailabilityState.AVAILABLE_VERIFIED,
                    matchedProviderModelId = matched.id,
                    matchedProviderModelName = matched.name,
                    statusNote = "Matched exact provider model ID: ${matched.id}",
                )
            }
        }
    }

    /**
     * Strict routing lookup: verifies the user-selected model ID actually exists in the live catalog
     * and supports the requested video capability. Never falls back to a different model.
     */
    fun validateModelForRouting(
        selectedModel: FilmStudioModel?,
        liveCatalog: List<FilmStudioModel>,
        requiresImageToVideo: Boolean,
    ): Result<FilmStudioModel> {
        if (selectedModel == null) {
            return Result.failure(IllegalArgumentException("Select a verified video model before generating."))
        }
        val exact = liveCatalog.firstOrNull { it.id == selectedModel.id }
            ?: return Result.failure(
                IllegalStateException(
                    "Model '${selectedModel.name}' (${selectedModel.id}) is not available on the connected provider. " +
                        "Sync live models first — Lufash AI never silently substitutes another model."
                )
            )
        if (exact.availabilityStatus.equals("Upgrade Required", ignoreCase = true)) {
            return Result.failure(
                IllegalStateException("Model '${exact.name}' requires a plan upgrade on ${exact.providerName}.")
            )
        }
        val isBfl = isBlackForestLabsName("${exact.id} ${exact.name}")
        if (isBfl && !exact.supportsTextToVideo && !exact.supportsImageToVideo) {
            return Result.failure(
                IllegalStateException("Black Forest Labs model '${exact.name}' is image-only and cannot be routed for video generation.")
            )
        }
        if (requiresImageToVideo && !exact.supportsImageToVideo && exact.maxReferenceImages <= 0 && !exact.supportsFirstFrame) {
            return Result.failure(
                IllegalStateException("Model '${exact.name}' (${exact.version}) does not support image-to-video / reference image inputs.")
            )
        }
        return Result.success(exact)
    }

    internal fun findExactFamilyMatch(
        family: RegisteredModelFamily,
        models: List<FilmStudioModel>,
    ): FilmStudioModel? {
        return models.firstOrNull { model ->
            val hay = "${model.id} ${model.name} ${model.version}".lowercase(Locale.US)
            when (family.key) {
                "grok_imagine_video_1_5" ->
                    hay.contains("grok") && (hay.contains("1.5") || hay.contains("1_5") || hay.contains("1-5")) && !hay.contains("lite")
                "grok_imagine_video_1_5_lite" ->
                    hay.contains("grok") && (hay.contains("1.5") || hay.contains("1_5") || hay.contains("1-5")) && hay.contains("lite")
                "muse_2" ->
                    Regex("""\bmuse[\s_-]*2\b""").containsMatchIn(hay)
                "muse_ai" ->
                    hay.contains("muse") && !Regex("""\bmuse[\s_-]*2\b""").containsMatchIn(hay)
                "bytedance", "minimax", "happywan" ->
                    family.matchTokens.any { hay.contains(it) }
                "black_forest_labs" ->
                    isBlackForestLabsName(hay)
                else ->
                    family.matchTokens.all { hay.contains(it) } &&
                        family.excludedTokens.none { hay.contains(it) }
            }
        }
    }

    internal fun isBlackForestLabsName(text: String): Boolean {
        val hay = text.lowercase(Locale.US)
        return hay.contains("black forest") || hay.contains("black-forest") ||
            Regex("""\bbfl\b""").containsMatchIn(hay) || hay.contains("flux")
    }
}
