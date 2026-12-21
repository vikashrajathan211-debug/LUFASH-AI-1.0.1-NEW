package com.lufash.ai.data

import com.lufash.ai.model.GenerationModeId
import com.lufash.ai.model.ReferenceImageItem
import com.lufash.ai.model.VideoAspectRatio
import com.lufash.ai.model.VideoResolution
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PromptActionStep(
    val order: Int,
    val phase: String,
    val actorId: String,
    val actionDescription: String,
    val motionType: String,
    val isSpeaking: Boolean,
)

data class TimelineSegment(
    val index: Int,
    val startSeconds: Double,
    val endSeconds: Double,
    val startFrame: Int,
    val endFrame: Int,
    val actorId: String,
    val description: String,
    val motionType: String,
)

data class PromptIntelligenceDetails(
    val sceneEnvironment: String,
    val characterAppearance: List<String>,
    val clothingAndAccessories: List<String>,
    val heightAndProportions: List<String>,
    val positionAndDirection: List<String>,
    val facialExpressions: List<String>,
    val bodyMovements: List<String>,
    val cameraAngleAndMotion: List<String>,
    val backgroundObjects: List<String>,
    val lipSyncRequired: Boolean,
    val continuityNotes: List<String>,
)

data class DirectorPlan(
    val sceneType: String,
    val detectedCharacterCount: Int,
    val actions: List<PromptActionStep>,
    val dialogueSegments: List<String>,
    val cameraFraming: String,
    val lightingAtmosphere: String,
    val targetFps: Int,
    val totalTargetFrames: Int,
    val requestedDurationSeconds: Int,
    val aspectRatio: VideoAspectRatio,
    val resolution: VideoResolution,
    val segments: List<TimelineSegment>,
    val negativeRestrictions: List<String>,
    val details: PromptIntelligenceDetails,
    val warnings: List<String>,
)

object LufashDirector {
    private val SPEAKING_KEYWORDS = listOf("say", "says", "speak", "speaks", "talk", "talks", "whisper", "shout", "ask", "dialogue")
    private val BODY_KEYWORDS = listOf("walk", "walks", "run", "runs", "turn", "turns", "stop", "stops", "sit", "stand", "dance", "jump", "lean", "nod")
    private val HAND_KEYWORDS = listOf("wave", "point", "hold", "grab", "reach", "open", "pick", "type", "gesture", "touch")

    private val QUOTED_DIALOGUE_REGEX = Regex("[\"“]([^\"”]{2,180})[\"”]")
    private val CLAUSE_SPLIT_REGEX = Regex("(?:,\\s*then\\s+|\\s+then\\s+|;\\s*|\\.\\s+|\\s+and\\s+then\\s+)", RegexOption.IGNORE_CASE)
    private val CHARACTER_REGEX = Regex("\\b(man|woman|boy|girl|person|character|hero|detective|runner|dancer|child|elder|artist|driver)\\b", RegexOption.IGNORE_CASE)
    private val ENVIRONMENT_REGEX = Regex("\\b(street|room|forest|beach|city|office|kitchen|mountain|desert|park|alley|hallway|corridor|studio|cafe|train|station|rooftop|bridge|ocean|sky|nightclub|market)\\b", RegexOption.IGNORE_CASE)
    private val APPEARANCE_REGEX = Regex("\\b(hair|long hair|short hair|curly|beard|mustache|eyes|blue eyes|brown eyes|green eyes|skin|face|glasses|freckles|scar|young|old|middle-aged)\\b", RegexOption.IGNORE_CASE)
    private val CLOTHING_REGEX = Regex("\\b(jacket|coat|shirt|t-shirt|dress|suit|hoodie|jeans|pants|skirt|shoes|boots|hat|cap|watch|ring|necklace|scarf|bag|backpack|uniform|saree|kurta)\\b", RegexOption.IGNORE_CASE)
    private val PROPORTION_REGEX = Regex("\\b(tall|short|slim|athletic|broad|slender|muscular|petite|average height)\\b", RegexOption.IGNORE_CASE)
    private val POSITION_REGEX = Regex("\\b(left|right|center|foreground|background|facing forward|looking left|looking right|looking away|towards camera|away from camera|side profile|behind|in front)\\b", RegexOption.IGNORE_CASE)
    private val EXPRESSION_REGEX = Regex("\\b(smil\\w*|frown\\w*|laugh\\w*|cry\\w*|serious|calm|surpris\\w*|angry|sad|happy|focused|thoughtful|worried|excited|neutral)\\b", RegexOption.IGNORE_CASE)
    private val MOVEMENT_REGEX = Regex("\\b(walk\\w*|run\\w*|turn\\w*|nod\\w*|wav\\w*|point\\w*|hold\\w*|reach\\w*|sit\\w*|stand\\w*|danc\\w*|jump\\w*|breath\\w*|blink\\w*|lean\\w*)\\b", RegexOption.IGNORE_CASE)
    private val CAMERA_REGEX = Regex("\\b(close-up|wide shot|medium shot|low angle|high angle|overhead|pov|tracking|dolly|pan|tilt|handheld|static|orbit|push-in|pull-back|over-the-shoulder)\\b", RegexOption.IGNORE_CASE)
    private val OBJECT_REGEX = Regex("\\b(car|cars|tree|trees|building|buildings|window|door|table|chair|lamp|sign|crowd|clouds|rain|snow|smoke|water|river|flower|flowers|book|books|phone)\\b", RegexOption.IGNORE_CASE)

    private fun collectMatches(raw: String, regex: Regex): List<String> {
        val seen = LinkedHashSet<String>()
        regex.findAll(raw).forEach { match ->
            val cleaned = match.value.trim().lowercase(Locale.ROOT)
            if (cleaned.isNotEmpty()) seen.add(cleaned)
        }
        return seen.toList()
    }

    fun buildPlan(
        prompt: String,
        mode: GenerationModeId,
        durationSeconds: Int,
        aspectRatio: VideoAspectRatio,
        resolution: VideoResolution,
        cinemaMode: Boolean,
        lensMm: String,
        cameraLabel: String?,
        referenceImages: List<ReferenceImageItem>,
        negativePrompt: String = "",
    ): DirectorPlan {
        val raw = prompt.trim()
        val lower = raw.lowercase(Locale.ROOT)
        val targetFps = 24
        val totalTargetFrames = durationSeconds * targetFps

        val dialogueSegments = QUOTED_DIALOGUE_REGEX.findAll(raw)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .toList()
        val lipSyncRequired = SPEAKING_KEYWORDS.any { lower.contains(it) } || dialogueSegments.isNotEmpty()

        val characterMentions = collectMatches(raw, CHARACTER_REGEX)
        val detectedCharacterCount = max(referenceImages.size, characterMentions.size)

        val clauses = raw.split(CLAUSE_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.length >= 3 }
            .take(6)

        val actions = clauses.mapIndexed { idx, clause ->
            val cl = clause.lowercase(Locale.ROOT)
            val isSpeaking = lipSyncRequired && SPEAKING_KEYWORDS.any { cl.contains(it) }
            val motionType = when {
                BODY_KEYWORDS.any { cl.contains(it) } -> "locomotion"
                HAND_KEYWORDS.any { cl.contains(it) } -> "hand_gesture"
                isSpeaking -> "dialogue"
                else -> "scene_motion"
            }
            val actorId = if (detectedCharacterCount > 0) {
                "CHARACTER 0${(idx % min(detectedCharacterCount, 3)) + 1}"
            } else {
                "SCENE_PRIMARY"
            }
            val phase = when (idx) {
                0 -> "opening"
                clauses.lastIndex -> "closing"
                else -> "progression"
            }
            PromptActionStep(
                order = idx + 1,
                phase = phase,
                actorId = actorId,
                actionDescription = clause,
                motionType = motionType,
                isSpeaking = isSpeaking,
            )
        }

        val segmentSource = actions.ifEmpty {
            listOf(
                PromptActionStep(
                    order = 1,
                    phase = "full",
                    actorId = "SCENE_PRIMARY",
                    actionDescription = "Maintain prompt-specified scene state",
                    motionType = "ambient",
                    isSpeaking = false,
                )
            )
        }
        val segDur = durationSeconds.toDouble() / segmentSource.size.toDouble()
        val segments = segmentSource.mapIndexed { idx, act ->
            val start = ((idx * segDur) * 100.0).roundToInt() / 100.0
            val end = (((idx + 1) * segDur) * 100.0).roundToInt() / 100.0
            TimelineSegment(
                index = idx + 1,
                startSeconds = start,
                endSeconds = end,
                startFrame = (start * targetFps).roundToInt(),
                endFrame = (end * targetFps).roundToInt(),
                actorId = act.actorId,
                description = act.actionDescription,
                motionType = act.motionType,
            )
        }

        val environmentHits = collectMatches(raw, ENVIRONMENT_REGEX)
        val sceneEnvironment = if (environmentHits.isNotEmpty()) {
            environmentHits.joinToString(", ")
        } else {
            "As specified in prompt (none inferred)"
        }

        val cameraAngleAndMotion = collectMatches(raw, CAMERA_REGEX)

        val continuityNotes = buildList {
            if (referenceImages.isNotEmpty() || mode == GenerationModeId.IMAGE_TO_VIDEO) {
                add("Preserve supplied reference subject identity, clothing, hairstyle, and proportions as closely as the local model supports.")
            }
            if (mode == GenerationModeId.FIRST_LAST_FRAME) {
                add("Condition transitions strictly between supplied first and last keyframes.")
            }
            if (detectedCharacterCount > 0) {
                add("Track exactly $detectedCharacterCount subject(s) — do not invent extra characters.")
            }
        }

        val lightingAtmosphere = when {
            lower.contains("night") -> "Low-key night lighting & shadows"
            lower.contains("sunset") || lower.contains("golden") -> "Golden hour directional light"
            lower.contains("neon") -> "Practical neon night glow"
            lower.contains("rain") || lower.contains("overcast") -> "Overcast diffused wet reflections"
            lower.contains("shadow") -> "Prompt-specified shadow contrast"
            else -> "As specified in prompt (neutral)"
        }

        val cameraFraming = when {
            cinemaMode -> buildString {
                if (!cameraLabel.isNullOrBlank()) append("$cameraLabel · ")
                append("${lensMm}mm cinema perspective")
            }
            cameraAngleAndMotion.isNotEmpty() -> cameraAngleAndMotion.joinToString(", ")
            else -> "Prompt-default framing"
        }

        val sceneType = when {
            lipSyncRequired -> "Dialogue / Speech Scene"
            detectedCharacterCount > 1 -> "Multi-Character Sequence"
            mode == GenerationModeId.FIRST_LAST_FRAME -> "Keyframe-Conditioned Shot"
            mode == GenerationModeId.IMAGE_TO_VIDEO -> "Image-to-Video Motion Shot"
            else -> "Text-to-Video Scene"
        }

        val warnings = buildList {
            if (mode == GenerationModeId.IMAGE_TO_VIDEO && raw.isEmpty()) {
                add("Add motion instructions describing how the subject and scene should move.")
            }
            if (mode == GenerationModeId.CHARACTER_REFERENCE && referenceImages.isEmpty()) {
                add("Add at least one character reference image to anchor identity.")
            }
            if (lipSyncRequired) {
                add("Dialogue detected — lip-sync requires a local model with native audio/lip-sync support.")
            }
            if (raw.length in 1..17) {
                add("Short prompt — specify subject action, environment, lighting, and camera direction.")
            }
        }

        val negativeRestrictions = negativePrompt.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return DirectorPlan(
            sceneType = sceneType,
            detectedCharacterCount = detectedCharacterCount,
            actions = actions,
            dialogueSegments = dialogueSegments,
            cameraFraming = cameraFraming,
            lightingAtmosphere = lightingAtmosphere,
            targetFps = targetFps,
            totalTargetFrames = totalTargetFrames,
            requestedDurationSeconds = durationSeconds,
            aspectRatio = aspectRatio,
            resolution = resolution,
            segments = segments,
            negativeRestrictions = negativeRestrictions,
            details = PromptIntelligenceDetails(
                sceneEnvironment = sceneEnvironment,
                characterAppearance = collectMatches(raw, APPEARANCE_REGEX),
                clothingAndAccessories = collectMatches(raw, CLOTHING_REGEX),
                heightAndProportions = collectMatches(raw, PROPORTION_REGEX),
                positionAndDirection = collectMatches(raw, POSITION_REGEX),
                facialExpressions = collectMatches(raw, EXPRESSION_REGEX),
                bodyMovements = collectMatches(raw, MOVEMENT_REGEX),
                cameraAngleAndMotion = cameraAngleAndMotion,
                backgroundObjects = collectMatches(raw, OBJECT_REGEX),
                lipSyncRequired = lipSyncRequired,
                continuityNotes = continuityNotes,
            ),
            warnings = warnings,
        )
    }
}
