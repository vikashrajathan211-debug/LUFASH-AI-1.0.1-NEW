package com.lufash.ai.filmstudio.network

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.lufash.ai.filmstudio.model.AuthorizedSessionStatus
import com.lufash.ai.filmstudio.model.FilmStudioJob
import com.lufash.ai.filmstudio.model.FilmStudioJobStatus
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URI
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

data class McpInspectionResult(
    val status: AuthorizedSessionStatus,
    val models: List<FilmStudioModel>,
    val errorMessage: String = "",
)

data class McpSubmitResult(
    val remoteTaskId: String,
    val status: FilmStudioJobStatus,
    val statusDetail: String,
    val videoUrl: String = "",
)

data class McpPollResult(
    val status: FilmStudioJobStatus,
    val statusDetail: String,
    val providerStatusRaw: String = "",
    val reportedProgressPercent: Int? = null,
    val estimatedRemainingSeconds: Int? = null,
    val eventSequence: Long = 0L,
    val videoUrl: String = "",
    val errorMessage: String = "",
)

data class McpToolInfo(
    val name: String,
    val inputPropertyNames: Set<String> = emptySet(),
)

/**
 * Generic Streamable HTTP Model Context Protocol (MCP) client over HTTPS.
 * Executes real authorized operations (list_models, get_credits, generate_video, get_task)
 * against any website's official OAuth 2.1 + MCP server without browser automation or cookie scraping.
 */
object McpVideoExecutionClient {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val requestId = AtomicInteger(1)

    suspend fun inspectSessionAndModels(
        resourceUrl: String,
        host: String,
        providerName: String,
        accountIdentity: String,
        accessToken: String,
    ): McpInspectionResult {
        val sessionInit = initializeSession(resourceUrl, accessToken)
            .getOrElse { err ->
                return McpInspectionResult(
                    status = AuthorizedSessionStatus(
                        host = host,
                        resourceUrl = resourceUrl,
                        accountIdentity = accountIdentity,
                        limitationMessage = err.message ?: "Failed to initialize MCP session.",
                        checkedAtMillis = System.currentTimeMillis(),
                    ),
                    models = emptyList(),
                    errorMessage = err.message ?: "MCP session initialization failed.",
                )
            }

        val tools = listTools(resourceUrl, accessToken, sessionInit).getOrDefault(emptyList())
        val toolNames = tools.map { it.name }

        // Check real credits/plan if the server provides a credits or account tool
        var planName = "Unknown"
        var remainingCredits: Int? = null
        var resolutionLimit = ""
        var limitationMsg = ""
        val creditsTool = tools.firstOrNull {
            it.name.contains("credit", ignoreCase = true) ||
                it.name.contains("account", ignoreCase = true) ||
                it.name.contains("balance", ignoreCase = true)
        }
        if (creditsTool != null) {
            val creditsPayload = callTool(resourceUrl, accessToken, sessionInit, creditsTool.name, buildJsonObject {})
                .getOrNull()
            if (creditsPayload != null) {
                val parsed = parseCreditsInfo(creditsPayload)
                planName = parsed.first
                remainingCredits = parsed.second
                resolutionLimit = parsed.third
                if (remainingCredits != null && remainingCredits <= 0) {
                    limitationMsg = "Account has 0 remaining credits on $providerName. Add credits or use a free daily allocation if supported by your plan."
                }
            }
        }

        // Discover real models from list_models / models tool
        val modelsTool = tools.firstOrNull {
            it.name.equals("list_models", ignoreCase = true) ||
                it.name.contains("model", ignoreCase = true)
        }
        val models = if (modelsTool != null) {
            val rawModels = callTool(resourceUrl, accessToken, sessionInit, modelsTool.name, buildJsonObject {})
                .getOrNull()
            if (rawModels != null) {
                parseModels(rawModels, providerName)
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }

        val generateTool = tools.firstOrNull { it.name.contains("generate_video", ignoreCase = true) }
        if (generateTool == null && limitationMsg.isBlank()) {
            limitationMsg = "Connected server did not expose a generate_video MCP tool for this account."
        }
        val supportsFreeExecution = when {
            generateTool == null -> false
            remainingCredits != null && remainingCredits > 0 -> true
            models.any { it.availabilityStatus.equals("Included", ignoreCase = true) || it.availabilityStatus.equals("Available", ignoreCase = true) } -> true
            remainingCredits == 0 -> false
            else -> null
        }

        return McpInspectionResult(
            status = AuthorizedSessionStatus(
                host = host,
                resourceUrl = resourceUrl,
                accountIdentity = accountIdentity,
                authMethod = "OAuth 2.1 + PKCE (MCP)",
                planName = planName,
                remainingCredits = remainingCredits,
                resolutionLimit = resolutionLimit,
                supportsFreeExecution = supportsFreeExecution,
                limitationMessage = limitationMsg,
                toolsDiscovered = toolNames,
                checkedAtMillis = System.currentTimeMillis(),
            ),
            models = models,
        )
    }

    suspend fun submitVideoGeneration(
        context: Context,
        resourceUrl: String,
        accessToken: String,
        model: FilmStudioModel,
        job: FilmStudioJob,
    ): Result<McpSubmitResult> = runCatching {
        val sessionId = initializeSession(resourceUrl, accessToken).getOrThrow()
        val tools = listTools(resourceUrl, accessToken, sessionId).getOrThrow()
        val genTool = tools.firstOrNull { it.name.equals("generate_video", ignoreCase = true) }
            ?: tools.firstOrNull { it.name.contains("generate", ignoreCase = true) && it.name.contains("video", ignoreCase = true) }
            ?: throw IllegalStateException("Connected server does not advertise a generate_video tool.")

        val props = genTool.inputPropertyNames
        val args = buildJsonObject {
            put("prompt", job.prompt)
            when {
                "model" in props -> put("model", model.id)
                "model_id" in props -> put("model_id", model.id)
                "modelId" in props -> put("modelId", model.id)
                else -> put("model", model.id)
            }
            if (job.negativePrompt.isNotBlank() && ("negative_prompt" in props || "negativePrompt" in props)) {
                put(if ("negative_prompt" in props) "negative_prompt" else "negativePrompt", job.negativePrompt)
            }
            job.durationSeconds?.let { sec ->
                when {
                    "duration" in props -> put("duration", sec)
                    "duration_seconds" in props -> put("duration_seconds", sec)
                    "durationSeconds" in props -> put("durationSeconds", sec)
                }
            }
            if (job.resolution.isNotBlank() && "resolution" in props) {
                put("resolution", job.resolution)
            }
            if (job.aspectRatio.isNotBlank() && ("aspect_ratio" in props || "aspectRatio" in props)) {
                put(if ("aspect_ratio" in props) "aspect_ratio" else "aspectRatio", job.aspectRatio)
            }
            job.seed?.let { seed ->
                if ("seed" in props) put("seed", seed)
            }
            when {
                "idempotency_key" in props -> put("idempotency_key", job.localId)
                "idempotencyKey" in props -> put("idempotencyKey", job.localId)
            }

            // Encode picked reference / keyframe images as compact Base64 data URIs when supported
            if (!job.firstFrameUri.isNullOrBlank()) {
                val dataUri = encodeLocalImageAsDataUri(context, job.firstFrameUri)
                when {
                    "first_frame" in props -> put("first_frame", dataUri)
                    "first_frame_url" in props -> put("first_frame_url", dataUri)
                    "start_image" in props -> put("start_image", dataUri)
                    "image" in props -> put("image", dataUri)
                    "image_url" in props -> put("image_url", dataUri)
                }
            }
            if (!job.lastFrameUri.isNullOrBlank()) {
                val dataUri = encodeLocalImageAsDataUri(context, job.lastFrameUri)
                when {
                    "last_frame" in props -> put("last_frame", dataUri)
                    "last_frame_url" in props -> put("last_frame_url", dataUri)
                    "end_image" in props -> put("end_image", dataUri)
                }
            }
            if (job.referenceImageUris.isNotEmpty()) {
                val encodedList = job.referenceImageUris.take(model.maxReferenceImages.coerceAtLeast(1))
                    .map { encodeLocalImageAsDataUri(context, it) }
                when {
                    "reference_images" in props -> put("reference_images", buildJsonArray { encodedList.forEach { add(JsonPrimitive(it)) } })
                    "referenceImages" in props -> put("referenceImages", buildJsonArray { encodedList.forEach { add(JsonPrimitive(it)) } })
                    "images" in props -> put("images", buildJsonArray { encodedList.forEach { add(JsonPrimitive(it)) } })
                    "image" in props && job.firstFrameUri.isNullOrBlank() -> put("image", encodedList.first())
                }
            }
        }

        val payload = callTool(resourceUrl, accessToken, sessionId, genTool.name, args).getOrThrow()
        val parsed = parseTaskStatus(payload)
        val taskId = extractTaskId(payload).orEmpty()
        if (taskId.isBlank() && parsed.videoUrl.isBlank()) {
            throw IllegalStateException("Server did not return a task ID or video URL: ${payload.take(240)}")
        }
        McpSubmitResult(
            remoteTaskId = taskId,
            status = parsed.status,
            statusDetail = parsed.statusDetail,
            videoUrl = parsed.videoUrl,
        )
    }

    suspend fun pollVideoTask(
        resourceUrl: String,
        accessToken: String,
        remoteTaskId: String,
    ): Result<McpPollResult> = runCatching {
        val sessionId = initializeSession(resourceUrl, accessToken).getOrThrow()
        val tools = listTools(resourceUrl, accessToken, sessionId).getOrThrow()
        val taskTool = tools.firstOrNull { it.name.equals("get_task", ignoreCase = true) }
            ?: tools.firstOrNull { it.name.contains("task", ignoreCase = true) || it.name.contains("status", ignoreCase = true) }
            ?: throw IllegalStateException("Connected server does not advertise a get_task tool.")

        val key = when {
            "task_id" in taskTool.inputPropertyNames -> "task_id"
            "taskId" in taskTool.inputPropertyNames -> "taskId"
            "id" in taskTool.inputPropertyNames -> "id"
            else -> "task_id"
        }
        val payload = callTool(
            resourceUrl = resourceUrl,
            accessToken = accessToken,
            sessionId = sessionId,
            toolName = taskTool.name,
            arguments = buildJsonObject { put(key, remoteTaskId) },
        ).getOrThrow()
        parseTaskStatus(payload)
    }

    private suspend fun initializeSession(resourceUrl: String, accessToken: String): Result<String?> = runCatching {
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", requestId.getAndIncrement())
            put("method", "initialize")
            put("params", buildJsonObject {
                put("protocolVersion", "2025-03-26")
                put("capabilities", buildJsonObject {})
                put("clientInfo", buildJsonObject {
                    put("name", "LufashAI")
                    put("version", "1.0")
                })
            })
        }.toString()

        val resp = HttpExecutor.request(
            method = "POST",
            urlString = resourceUrl,
            headers = mapOf("Authorization" to "Bearer $accessToken"),
            jsonBody = body,
            accept = "application/json, text/event-stream",
        ).getOrThrow()

        if (resp.code == 401 || resp.code == 403) {
            throw SecurityException("HTTP ${resp.code}: Session expired or unauthorized. Please authorize again.")
        }
        if (!resp.isSuccessful) {
            throw IllegalStateException("HTTP ${resp.code}: ${resp.body.take(180)}")
        }
        val sessionId = resp.headers["mcp-session-id"]

        // Fire notifications/initialized politely
        val notify = """{"jsonrpc":"2.0","method":"notifications/initialized"}"""
        val notifyHeaders = buildMap {
            put("Authorization", "Bearer $accessToken")
            if (!sessionId.isNullOrBlank()) put("Mcp-Session-Id", sessionId)
        }
        HttpExecutor.request(
            method = "POST",
            urlString = resourceUrl,
            headers = notifyHeaders,
            jsonBody = notify,
            accept = "application/json, text/event-stream",
        )
        sessionId
    }

    private suspend fun listTools(
        resourceUrl: String,
        accessToken: String,
        sessionId: String?,
    ): Result<List<McpToolInfo>> = runCatching {
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", requestId.getAndIncrement())
            put("method", "tools/list")
            put("params", buildJsonObject {})
        }.toString()
        val respObj = postRpc(resourceUrl, accessToken, sessionId, body).getOrThrow()
        val resultObj = respObj["result"] as? JsonObject ?: return@runCatching emptyList()
        val toolsArr = resultObj["tools"] as? JsonArray ?: return@runCatching emptyList()
        toolsArr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val props = ((obj["inputSchema"] as? JsonObject)?.get("properties") as? JsonObject)?.keys.orEmpty()
            McpToolInfo(name = name, inputPropertyNames = props)
        }
    }

    private suspend fun callTool(
        resourceUrl: String,
        accessToken: String,
        sessionId: String?,
        toolName: String,
        arguments: JsonObject,
    ): Result<String> = runCatching {
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", requestId.getAndIncrement())
            put("method", "tools/call")
            put("params", buildJsonObject {
                put("name", toolName)
                put("arguments", arguments)
            })
        }.toString()
        val respObj = postRpc(resourceUrl, accessToken, sessionId, body).getOrThrow()
        val errorObj = respObj["error"] as? JsonObject
        if (errorObj != null) {
            val msg = errorObj["message"]?.jsonPrimitive?.contentOrNull ?: "Tool error"
            throw IllegalStateException(msg)
        }
        val resultObj = respObj["result"] as? JsonObject ?: return@runCatching respObj.toString()
        val isError = resultObj["isError"]?.jsonPrimitive?.booleanOrNull == true
        val contentArr = resultObj["content"] as? JsonArray
        val textParts = contentArr?.mapNotNull { item ->
            (item as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
        }.orEmpty()
        val combined = when {
            resultObj["structuredContent"] != null -> resultObj["structuredContent"].toString()
            textParts.isNotEmpty() -> textParts.joinToString("\n")
            else -> resultObj.toString()
        }
        if (isError) {
            throw IllegalStateException(combined.take(300))
        }
        combined
    }

    private suspend fun postRpc(
        resourceUrl: String,
        accessToken: String,
        sessionId: String?,
        jsonBody: String,
    ): Result<JsonObject> = runCatching {
        val headers = buildMap {
            put("Authorization", "Bearer $accessToken")
            if (!sessionId.isNullOrBlank()) put("Mcp-Session-Id", sessionId)
        }
        val resp = HttpExecutor.request(
            method = "POST",
            urlString = resourceUrl,
            headers = headers,
            jsonBody = jsonBody,
            accept = "application/json, text/event-stream",
        ).getOrThrow()
        if (resp.code == 401 || resp.code == 403) {
            throw SecurityException("HTTP ${resp.code}: Authorization expired. Please reconnect.")
        }
        if (!resp.isSuccessful) {
            throw IllegalStateException("HTTP ${resp.code}: ${resp.body.take(240)}")
        }
        extractJsonRpcEnvelope(resp.body)
            ?: throw IllegalStateException("Unexpected MCP server response format.")
    }

    internal fun extractJsonRpcEnvelope(rawBody: String): JsonObject? {
        val trimmed = rawBody.trim()
        if (trimmed.startsWith("{")) {
            return runCatching { json.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
        }
        // Parse Streamable HTTP text/event-stream SSE `data:` frames
        val dataLines = trimmed.lineSequence()
            .filter { it.startsWith("data:") }
            .map { it.removePrefix("data:").trim() }
            .filter { it.startsWith("{") }
            .toList()
        for (candidate in dataLines.asReversed()) {
            val parsed = runCatching { json.parseToJsonElement(candidate) as? JsonObject }.getOrNull()
            if (parsed != null && (parsed.containsKey("result") || parsed.containsKey("error"))) {
                return parsed
            }
        }
        return null
    }

    internal fun parseCreditsInfo(raw: String): Triple<String, Int?, String> {
        val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        if (obj != null) {
            val plan = obj["plan"]?.jsonPrimitive?.contentOrNull
                ?: obj["tier"]?.jsonPrimitive?.contentOrNull
                ?: obj["plan_name"]?.jsonPrimitive?.contentOrNull
                ?: "Connected"
            val credits = obj["credits"]?.jsonPrimitive?.intOrNull
                ?: obj["remaining_credits"]?.jsonPrimitive?.intOrNull
                ?: obj["balance"]?.jsonPrimitive?.intOrNull
            val resLimit = obj["max_resolution"]?.jsonPrimitive?.contentOrNull
                ?: obj["resolution_limit"]?.jsonPrimitive?.contentOrNull
                .orEmpty()
            return Triple(plan, credits, resLimit)
        }
        val creditMatch = Regex("""(\d{1,7})\s*credits?""", RegexOption.IGNORE_CASE).find(raw)
        return Triple("Connected", creditMatch?.groupValues?.getOrNull(1)?.toIntOrNull(), "")
    }

    internal fun parseModels(raw: String, providerName: String): List<FilmStudioModel> {
        val element = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val array = when (element) {
            is JsonArray -> element
            is JsonObject -> (element["models"] as? JsonArray)
                ?: (element["video_models"] as? JsonArray)
                ?: (element["data"] as? JsonArray)
            else -> null
        } ?: return emptyList()

        return array.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val typeStr = obj["type"]?.jsonPrimitive?.contentOrNull?.lowercase(Locale.US).orEmpty()
            val categoryStr = obj["category"]?.jsonPrimitive?.contentOrNull?.lowercase(Locale.US).orEmpty()
            if (typeStr == "image" || categoryStr == "image") return@mapNotNull null

            val id = obj["id"]?.jsonPrimitive?.contentOrNull
                ?: obj["model_id"]?.jsonPrimitive?.contentOrNull
                ?: obj["name"]?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull
                ?: obj["display_name"]?.jsonPrimitive?.contentOrNull
                ?: id
            val durations = (obj["durations"] as? JsonArray ?: obj["supported_durations"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.intOrNull }
                .orEmpty()
            val resolutions = (obj["resolutions"] as? JsonArray ?: obj["supported_resolutions"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
            val ratios = (obj["aspect_ratios"] as? JsonArray ?: obj["supported_aspect_ratios"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
            val creditCost = obj["credit_cost"]?.jsonPrimitive?.intOrNull
                ?: obj["credits"]?.jsonPrimitive?.intOrNull
            val included = obj["included"]?.jsonPrimitive?.booleanOrNull
                ?: obj["included_in_plan"]?.jsonPrimitive?.booleanOrNull
            val availability = when {
                included == false -> "Upgrade Required"
                creditCost != null -> "$creditCost credits"
                included == true -> "Included"
                else -> "Available"
            }
            FilmStudioModel(
                id = id,
                name = name,
                version = obj["version"]?.jsonPrimitive?.contentOrNull ?: "MCP Live",
                providerName = providerName,
                providerType = ProviderType.MCP_OAUTH,
                supportsTextToVideo = obj["supports_t2v"]?.jsonPrimitive?.booleanOrNull
                    ?: obj["supportsTextToVideo"]?.jsonPrimitive?.booleanOrNull
                    ?: true,
                supportsImageToVideo = obj["supports_i2v"]?.jsonPrimitive?.booleanOrNull
                    ?: obj["supportsImageToVideo"]?.jsonPrimitive?.booleanOrNull
                    ?: ((obj["max_reference_images"]?.jsonPrimitive?.intOrNull ?: 0) > 0),
                supportsFirstFrame = obj["supports_first_frame"]?.jsonPrimitive?.booleanOrNull
                    ?: obj["supportsFirstFrame"]?.jsonPrimitive?.booleanOrNull
                    ?: false,
                supportsLastFrame = obj["supports_last_frame"]?.jsonPrimitive?.booleanOrNull
                    ?: obj["supportsLastFrame"]?.jsonPrimitive?.booleanOrNull
                    ?: false,
                maxReferenceImages = obj["max_reference_images"]?.jsonPrimitive?.intOrNull
                    ?: obj["maxReferenceImages"]?.jsonPrimitive?.intOrNull
                    ?: 0,
                supportedDurationsSeconds = durations,
                supportedResolutions = resolutions,
                supportedAspectRatios = ratios,
                description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                accountAccessStatus = "Authorized OAuth 2.1 (MCP)",
                availabilityStatus = availability,
                authRequired = true,
            )
        }
    }

    internal fun extractTaskId(raw: String): String? {
        val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        if (obj != null) {
            return obj["task_id"]?.jsonPrimitive?.contentOrNull
                ?: obj["taskId"]?.jsonPrimitive?.contentOrNull
                ?: obj["id"]?.jsonPrimitive?.contentOrNull
                ?: obj["job_id"]?.jsonPrimitive?.contentOrNull
        }
        return Regex("""(?:task_id|taskId|job_id)\s*[:=]\s*["']?([A-Za-z0-9_-]{4,})""", RegexOption.IGNORE_CASE)
            .find(raw)?.groupValues?.getOrNull(1)
    }

    internal fun parseTaskStatus(raw: String): McpPollResult {
        val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        if (obj != null) {
            val rawStatusStr = (obj["status"]?.jsonPrimitive?.contentOrNull
                ?: obj["state"]?.jsonPrimitive?.contentOrNull
                .orEmpty())
            val statusStr = rawStatusStr.lowercase(Locale.US)
            val videoUrl = obj["video_url"]?.jsonPrimitive?.contentOrNull
                ?: obj["output_url"]?.jsonPrimitive?.contentOrNull
                ?: obj["download_url"]?.jsonPrimitive?.contentOrNull
                ?: obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.contains(".mp4", ignoreCase = true) || it.contains("video", ignoreCase = true) }
                .orEmpty()
            val errorMsg = obj["error"]?.jsonPrimitive?.contentOrNull
                ?: obj["error_message"]?.jsonPrimitive?.contentOrNull
                ?: obj["message"]?.jsonPrimitive?.contentOrNull.takeIf { statusStr.contains("fail") || statusStr.contains("error") }
                .orEmpty()
            val progress = (obj["progress"]?.jsonPrimitive?.intOrNull
                ?: obj["percent"]?.jsonPrimitive?.intOrNull
                ?: obj["progress_percent"]?.jsonPrimitive?.intOrNull)
                ?.takeIf { it in 0..100 }
            val etaSeconds = (obj["estimated_remaining_seconds"]?.jsonPrimitive?.intOrNull
                ?: obj["eta_seconds"]?.jsonPrimitive?.intOrNull
                ?: obj["estimated_seconds"]?.jsonPrimitive?.intOrNull
                ?: obj["eta"]?.jsonPrimitive?.intOrNull)
                ?.takeIf { it >= 0 }
            val seq = (obj["sequence"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                ?: obj["event_id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                ?: obj["updated_at_ms"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                ?: 0L)
            val mapped = when {
                videoUrl.isNotBlank() && (statusStr.isBlank() || statusStr.contains("complete") || statusStr.contains("succeed") || statusStr.contains("success") || statusStr.contains("done")) ->
                    FilmStudioJobStatus.COMPLETED
                statusStr.contains("fail") || statusStr.contains("error") -> FilmStudioJobStatus.FAILED
                statusStr.contains("cancel") -> FilmStudioJobStatus.CANCELLED
                statusStr.contains("queue") || statusStr.contains("pend") -> FilmStudioJobStatus.QUEUED
                statusStr.contains("process") || statusStr.contains("render") || statusStr.contains("generat") || statusStr.contains("finaliz") || statusStr.contains("run") ->
                    FilmStudioJobStatus.PROCESSING
                else -> FilmStudioJobStatus.PROCESSING
            }
            return McpPollResult(
                status = mapped,
                statusDetail = obj["status_detail"]?.jsonPrimitive?.contentOrNull
                    ?: rawStatusStr.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }.ifBlank { "Processing on server" },
                providerStatusRaw = rawStatusStr,
                reportedProgressPercent = progress,
                estimatedRemainingSeconds = etaSeconds,
                eventSequence = seq,
                videoUrl = videoUrl,
                errorMessage = errorMsg,
            )
        }
        val urlMatch = Regex("""https://[^\s"'<>]+(?:\.mp4|video[^\s"'<>]*)""", RegexOption.IGNORE_CASE).find(raw)?.value.orEmpty()
        return McpPollResult(
            status = if (urlMatch.isNotBlank()) FilmStudioJobStatus.COMPLETED else FilmStudioJobStatus.PROCESSING,
            statusDetail = if (urlMatch.isNotBlank()) "Completed" else "Processing on server",
            providerStatusRaw = if (urlMatch.isNotBlank()) "completed" else "processing",
            videoUrl = urlMatch,
        )
    }

    /**
     * Reads original reference image bytes unmodified (no compression/resizing/conversion)
     * and validates supported MIME types before secure transfer.
     */
    private suspend fun encodeLocalImageAsDataUri(context: Context, uriString: String): String = withContext(Dispatchers.IO) {
        if (uriString.startsWith("https://", ignoreCase = true) || uriString.startsWith("data:", ignoreCase = true)) {
            return@withContext uriString
        }
        val uri = Uri.parse(uriString)
        val mime = (context.contentResolver.getType(uri) ?: "image/jpeg").lowercase(Locale.US)
        val allowed = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")
        require(mime in allowed) {
            "Unsupported image format ($mime). Please use JPEG, PNG, or WebP."
        }
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read selected reference image.")
        require(bytes.isNotEmpty()) {
            "Selected reference image is empty (0 bytes)."
        }
        require(bytes.size <= 10 * 1024 * 1024) {
            "Selected reference image exceeds the 10 MB inline transfer limit."
        }
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        "data:$mime;base64,$encoded"
    }
}
