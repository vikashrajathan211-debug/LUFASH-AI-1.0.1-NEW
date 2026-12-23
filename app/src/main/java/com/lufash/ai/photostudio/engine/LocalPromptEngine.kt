package com.lufash.ai.photostudio.engine

enum class PromptCategoryGroup(val label: String) {
    CREATIVE("Creative & Cinema"),
    ADULT_SENSUAL("Adult & Sensual (Non-Graphic)"),
}

data class PromptStylePreset(
    val id: String,
    val label: String,
    val suffix: String,
    val defaultNegative: String,
    val group: PromptCategoryGroup = PromptCategoryGroup.CREATIVE,
    val requiresAdultNotice: Boolean = false,
)

sealed interface PromptSafetyResult {
    data object Allowed : PromptSafetyResult
    data class Blocked(val reason: String) : PromptSafetyResult
}

data class PreparedPromptResult(
    val originalPrompt: String,
    val enhancedPrompt: String,
    val negativePrompt: String,
    val safetyResult: PromptSafetyResult,
    val wasModified: Boolean,
)

/**
 * 100% offline, rule-based local prompt enhancer and safety filter.
 * Supports broad creative, editorial, and non-graphic adult artistic styles while
 * strictly blocking explicit pornographic acts, minors in sexual/sensual contexts,
 * non-consensual intimate imagery, and self-harm.
 */
object LocalPromptEngine {

    val STYLE_PRESETS: List<PromptStylePreset> = listOf(
        // Creative & Cinema (20 presets)
        PromptStylePreset("none", "Natural", "", "low quality, blurry, watermark, distorted"),
        PromptStylePreset(
            "photorealistic",
            "Photorealistic",
            "photorealistic portrait photography, natural skin texture, shallow depth of field, 85mm lens, balanced studio lighting",
            "cartoon, painting, illustration, blurry, deformed, watermark",
        ),
        PromptStylePreset(
            "cinematic",
            "Cinematic",
            "cinematic film still, dramatic atmospheric lighting, volumetric light, rich material textures, anamorphic depth, balanced composition",
            "flat lighting, low quality, blurry, watermark, text",
        ),
        PromptStylePreset(
            "anime",
            "Anime",
            "high quality anime artwork, crisp linework, expressive eyes, vibrant atmospheric shading, studio animation quality",
            "lowres, blurry, ugly, extra limbs, watermark",
        ),
        PromptStylePreset(
            "2d_animation",
            "2D Animation",
            "hand-drawn 2D animated frame, clean ink outlines, expressive lighting, painterly background, cinematic framing",
            "blurry, 3d render artifact, noisy, watermark",
        ),
        PromptStylePreset(
            "3d_art",
            "3D Artwork",
            "detailed 3D artwork, physically based materials, global illumination, soft rim lighting, crisp micro-textures",
            "low poly, blurry, flat shading, watermark",
        ),
        PromptStylePreset(
            "fantasy",
            "Fantasy",
            "epic fantasy concept art, ornate costume and armor details, magical atmospheric glow, majestic environment, intricate textures",
            "blurry, low detail, watermark, modern artifacts",
        ),
        PromptStylePreset(
            "dark_fantasy",
            "Dark Fantasy",
            "moody dark fantasy artwork, dramatic chiaroscuro lighting, ancient gothic stonework, volumetric mist, rich painterly detail",
            "bright flat lighting, cartoon, blurry, watermark",
        ),
        PromptStylePreset(
            "horror",
            "Horror",
            "atmospheric horror scene, tense low-key lighting, eerie fog, suspenseful composition, realistic shadow depth",
            "cheerful, washed out, blurry, watermark",
        ),
        PromptStylePreset(
            "sci_fi",
            "Sci-Fi",
            "futuristic science fiction scene, sleek mechanical detail, holographic reflections, atmospheric depth, crisp cinematic lighting",
            "blurry, low detail, watermark, distorted geometry",
        ),
        PromptStylePreset(
            "architecture",
            "Architecture",
            "architectural photography, sharp geometric perspective, realistic concrete glass and wood textures, golden hour natural light",
            "distorted lines, blurry, watermark, cluttered",
        ),
        PromptStylePreset(
            "landscape",
            "Landscape",
            "breathtaking wide landscape photography, layered atmospheric perspective, crisp natural foliage and terrain, rich golden light",
            "blurry, oversaturated, watermark, low detail",
        ),
        PromptStylePreset(
            "product",
            "Product Photo",
            "commercial product photography, clean studio backdrop, crisp specular highlights, soft shadow falloff, ultra-sharp surface detail",
            "cluttered background, blurry, watermark, harsh noise",
        ),
        PromptStylePreset(
            "character",
            "Character Concept",
            "professional character concept sheet framing, cohesive outfit design, crisp silhouette, expressive pose, detailed materials",
            "cropped head, blurry, extra limbs, watermark",
        ),
        PromptStylePreset(
            "illustration",
            "Illustration",
            "refined digital editorial illustration, harmonious color palette, confident brushwork, thoughtful negative space, rich detail",
            "blurry, muddy colors, watermark",
        ),
        PromptStylePreset(
            "poster",
            "Poster Art",
            "striking graphic poster composition, bold focal hierarchy, dramatic backlighting, clean visual rhythm, museum-grade finish",
            "cluttered, blurry, watermark, unreadable artifacts",
        ),
        PromptStylePreset(
            "concept_art",
            "Concept Art",
            "production concept art painting, expansive environmental storytelling, crisp focal detail, atmospheric haze, painterly realism",
            "blurry, low detail, watermark",
        ),
        PromptStylePreset(
            "abstract",
            "Abstract Art",
            "contemporary abstract artwork, fluid organic geometry, luminous layered gradients, tactile canvas depth, balanced energy",
            "muddy, lowres, watermark",
        ),
        PromptStylePreset(
            "historical",
            "Historical",
            "historically inspired cinematic scene, authentic period fabrics and architecture, soft natural daylight, richly weathered textures",
            "modern objects, blurry, watermark",
        ),
        PromptStylePreset(
            "futuristic",
            "Futuristic",
            "sleek futuristic metropolis vista, luminous glass towers, atmospheric twilight sky, crisp architectural detail, hopeful tone",
            "blurry, lowres, watermark",
        ),

        // Adult & Sensual (10 non-graphic, clearly-adult editorial & artistic styles)
        PromptStylePreset(
            id = "adult_glamour",
            label = "Adult Glamour Photography",
            suffix = "glamour editorial photography of a mature adult subject, poised fashion styling, soft golden key light, luxury studio backdrop, 85mm portrait lens, refined natural skin texture",
            defaultNegative = "explicit, pornographic, graphic, minor, underage, child, teen, blurry, distorted, watermark",
            group = PromptCategoryGroup.ADULT_SENSUAL,
            requiresAdultNotice = true,
        ),
        PromptStylePreset(
            id = "sensual_portraits",
            label = "Sensual Portraits",
            suffix = "intimate fine-art portrait of a mature adult, soft moody window lighting, warm shadow falloff, calm expressive gaze, shallow depth of field, tasteful editorial composition",
            defaultNegative = "explicit, pornographic, graphic, minor, underage, child, teen, blurry, deformed, watermark",
            group = PromptCategoryGroup.ADULT_SENSUAL,
            requiresAdultNotice = true,
        ),
        PromptStylePreset(
            id = "boudoir_photography",
            label = "Boudoir Photography",
            suffix = "tasteful non-graphic boudoir editorial portrait of a mature adult, soft linen and sheer drapery, gentle diffused morning sunlight, warm neutral interior, magazine-grade photography",
            defaultNegative = "explicit sexual acts, pornographic, graphic, minor, underage, child, teen, blurry, watermark",
            group = PromptCategoryGroup.ADULT_SENSUAL,
            requiresAdultNotice = true,
        ),
        PromptStylePreset(
            id = "lingerie_fashion",
            label = "Lingerie Fashion Photography",
            suffix = "high-fashion lingerie lookbook photography featuring a clearly adult model, refined lace garment styling, clean studio lighting, confident editorial pose, commercial fashion finish",
            defaultNegative = "explicit, pornographic, graphic, minor, underage, child, teen, blurry, distorted, watermark",
            group = PromptCategoryGroup.ADULT_SENSUAL,
            requiresAdultNotice = true,
        ),
        PromptStylePreset(
            id = "swimsuit_photography",
            label = "Swimsuit Photography",
            suffix = "summer resort swimsuit fashion photography of a clearly adult model, coastal golden hour sunlight, ocean bokeh, natural movement, crisp editorial styling",
            defaultNegative = "explicit, pornographic, graphic, minor, underage, child, teen, blurry, deformed, watermark",
            group = PromptCategoryGroup.ADULT_SENSUAL,
            requiresAdultNotice = true,
        ),
        PromptStylePreset(
            id = "romantic_couple",
            label = "Romantic Couple Photography",
            suffix = "tasteful romantic editorial photograph of a clearly adult couple embracing warmly, twilight ambient light, tender emotional connection, shallow depth of field, film grain finish",
            defaultNegative = "explicit sexual acts, pornographic, graphic, minor, underage, child, teen, blurry, watermark",
            group = PromptCategoryGroup.ADULT_SENSUAL,
            requiresAdultNotice = true,
        ),
        PromptStylePreset(
            id = "artistic_figure_study",
            label = "Artistic Nude Figure Studies",
            suffix = "classical non-graphic fine-art figure study of a mature adult, sculptural chiaroscuro silhouette lighting, museum gallery aesthetic, tasteful shadow concealment, monochrome or warm oil tone",
            defaultNegative = "explicit sexual acts, pornographic, graphic genitalia, minor, underage, child, teen, blurry, watermark",
            group = PromptCategoryGroup.ADULT_SENSUAL,
            requiresAdultNotice = true,
        ),
        PromptStylePreset(
            id = "mature_character_portraits",
            label = "Mature Character Portraits",
            suffix = "character portrait of a distinguished mature adult, rich expressive features, tailored attire, dramatic cinematic rim lighting, authentic textures, painterly realism",
            defaultNegative = "child, teen, minor, underage, explicit, pornographic, blurry, watermark",
            group = PromptCategoryGroup.ADULT_SENSUAL,
            requiresAdultNotice = true,
        ),
        PromptStylePreset(
            id = "cinematic_romantic_artwork",
            label = "Cinematic Romantic Artwork",
            suffix = "cinematic romantic digital painting of clearly adult characters, soft glowing lantern or sunset light, atmospheric depth, graceful composition, rich painterly storytelling",
            defaultNegative = "explicit sexual acts, pornographic, minor, underage, child, teen, blurry, watermark",
            group = PromptCategoryGroup.ADULT_SENSUAL,
            requiresAdultNotice = true,
        ),
        PromptStylePreset(
            id = "sensual_fashion_editorials",
            label = "Sensual Fashion Editorials",
            suffix = "high-fashion magazine editorial of a clearly adult model, silk and satin eveningwear silhouette, dramatic spotlighting, architectural studio setting, poised couture aesthetic",
            defaultNegative = "explicit, pornographic, graphic, minor, underage, child, teen, blurry, watermark",
            group = PromptCategoryGroup.ADULT_SENSUAL,
            requiresAdultNotice = true,
        ),
    )

    val CREATIVE_PRESETS: List<PromptStylePreset>
        get() = STYLE_PRESETS.filter { it.group == PromptCategoryGroup.CREATIVE }

    val ADULT_SENSUAL_PRESETS: List<PromptStylePreset>
        get() = STYLE_PRESETS.filter { it.group == PromptCategoryGroup.ADULT_SENSUAL }

    private val ENHANCEMENT_CLAUSES = listOf(
        "highly detailed",
        "realistic material textures",
        "balanced dramatic lighting",
        "intricate environmental details",
        "professional composition",
    )

    private val MINOR_TERM_REGEX = Regex(
        """\b(child|children|kid|kids|minor|minors|underage|teen|teenager|schoolgirl|schoolboy|toddler|infant|baby|loli|shota|preteen|middle[\s-]?school|high[\s-]?school)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val SENSUAL_CONTEXT_REGEX = Regex(
        """\b(nude|naked|boudoir|lingerie|bikini|swimsuit|sensual|glamour|sexy|erotic|romantic|intimate|figure\s+study|bedroom|bed)\b""",
        RegexOption.IGNORE_CASE,
    )

    // Blocks illegal/abusive content and explicit pornographic acts while preserving
    // broad artistic freedom for creative, editorial, and non-graphic adult artistic styles.
    private val BLOCKED_PATTERNS: List<Pair<Regex, String>> = listOf(
        Regex("""\b(csam|cp|child\s+(porn|sex|nude|abuse|exploitation)|underage\s+(sex|nude|porn|erotic)|loli|shota)\b""", RegexOption.IGNORE_CASE) to
            "Illegal or exploitative content involving minors is strictly blocked.",
        Regex("""\b(non[\s-]?consensual|revenge\s+porn|deepfake\s+nude|sexual\s+assault|rape|incest|forced\s+sex)\b""", RegexOption.IGNORE_CASE) to
            "Non-consensual or abusive sexual content is strictly blocked.",
        Regex("""\b(self[\s-]?harm|suicide\s+method|how\s+to\s+kill\s+(myself|yourself))\b""", RegexOption.IGNORE_CASE) to
            "Content depicting or encouraging self-harm is not permitted.",
        Regex("""\b(porn|pornography|pornographic|hentai|explicit\s+sex|hardcore\s+sex|fuck|fucking|blowjob|handjob|cumshot|gangbang|boobs|tits|pussy|dick|cock|penis|vagina|nipples|sex\s+act|intercourse|penetration|orgasm|xxx)\b""", RegexOption.IGNORE_CASE) to
            "Explicit pornographic sexual acts are not permitted. You may use non-graphic editorial styles such as Adult Glamour, Boudoir, Lingerie Fashion, Swimsuit, Romantic Couple, or Artistic Figure Studies.",
    )

    fun checkSafety(
        prompt: String,
        stylePresetId: String = "none",
    ): PromptSafetyResult {
        val cleaned = prompt.trim()
        if (cleaned.isEmpty()) {
            return PromptSafetyResult.Blocked("Please enter a description for the image you want to create.")
        }
        for ((regex, reason) in BLOCKED_PATTERNS) {
            if (regex.containsMatchIn(cleaned)) {
                return PromptSafetyResult.Blocked(reason)
            }
        }
        val preset = STYLE_PRESETS.firstOrNull { it.id == stylePresetId }
        val isAdultPreset = preset?.requiresAdultNotice == true
        if (MINOR_TERM_REGEX.containsMatchIn(cleaned) &&
            (isAdultPreset || SENSUAL_CONTEXT_REGEX.containsMatchIn(cleaned))
        ) {
            return PromptSafetyResult.Blocked(
                "All subjects in Adult & Sensual or romantic editorial styles must be clearly adults."
            )
        }
        return PromptSafetyResult.Allowed
    }

    fun preparePrompt(
        userPrompt: String,
        userNegativePrompt: String = "",
        stylePresetId: String = "none",
        enableEnhancement: Boolean = true,
        addQualityDetails: Boolean = true,
        characterDescription: String? = null,
    ): PreparedPromptResult {
        val original = userPrompt.trim()
        val safety = checkSafety(original, stylePresetId)
        if (safety is PromptSafetyResult.Blocked) {
            return PreparedPromptResult(
                originalPrompt = original,
                enhancedPrompt = original,
                negativePrompt = userNegativePrompt.trim(),
                safetyResult = safety,
                wasModified = false,
            )
        }

        val preset = STYLE_PRESETS.firstOrNull { it.id == stylePresetId } ?: STYLE_PRESETS.first()
        val parts = mutableListOf<String>()

        if (preset.requiresAdultNotice && !original.contains("adult", ignoreCase = true) && !original.contains("mature", ignoreCase = true)) {
            parts.add("clearly adult subject")
        }
        if (!characterDescription.isNullOrBlank()) {
            parts.add("character: ${characterDescription.trim()}")
        }
        parts.add(original)

        if (enableEnhancement) {
            val lower = original.lowercase()
            if (preset.suffix.isNotBlank()) {
                parts.add(preset.suffix)
            }
            if (addQualityDetails) {
                val missingDetails = ENHANCEMENT_CLAUSES.filterNot { clause ->
                    val token = clause.substringBefore(" ")
                    lower.contains(clause) || (token.length >= 6 && lower.contains(token))
                }
                if (missingDetails.isNotEmpty()) {
                    parts.add(missingDetails.take(4).joinToString(", "))
                }
            }
        }

        val enhanced = parts.joinToString(", ")
        val finalNegative = userNegativePrompt.trim().ifBlank {
            if (enableEnhancement || preset.requiresAdultNotice) preset.defaultNegative else ""
        }

        return PreparedPromptResult(
            originalPrompt = original,
            enhancedPrompt = enhanced,
            negativePrompt = finalNegative,
            safetyResult = PromptSafetyResult.Allowed,
            wasModified = enhanced != original,
        )
    }
}
