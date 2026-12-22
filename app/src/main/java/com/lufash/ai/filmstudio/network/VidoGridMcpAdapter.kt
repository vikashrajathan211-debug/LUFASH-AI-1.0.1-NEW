package com.lufash.ai.filmstudio.network

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.lufash.ai.filmstudio.model.FilmStudioJob
import com.lufash.ai.filmstudio.model.FilmStudioJobStatus
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.ProviderType
import com.lufash.ai.filmstudio.model.VidoGridAccountStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

data class VidoGridInspectionResult(
    val status: VidoGridAccountStatus,
    val models: List<FilmStudioModel>,
    val errorMessage: String = "",
)

/**
 * Official VidoGrid Model Context Protocol (MCP) Streamable HTTP adapter.
 * Connects strictly to https://vidogrid.net/mcp using OAuth 2.1 bearer tokens.
 *
 * Uses documented MCP tools dynamically:
 * - initialize + tools/list
 * - get_credits (checks real remaining credits, plan tier, and free-plan API limits)
 * - list_models (imports real available models, credit rates, durations, and resolutions)
 * - generate_video (submits real text-to-video, image-to-video, or keyframe tasks)
 * - get_task (polls real job status and extracts downloadable video URLs)
 *
 * Never fabricates models, never bypasses plan/credit restrictions, and always surfaces
 * VidoGrid's exact limitation messages honestly.
 */
class VidoGridMcpAdapter : FilmStudioProviderAdapter {
    override val providerType: ProviderType = ProviderType.VIDOGRID_MCP

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val rpcCounter = AtomicInteger(1)

    @Volatile
    private var cachedSessionId: String? = null

    @Volatile
    private var cachedToolSchemas: Map<String, Set<String>> = emptyMap()

    override fun buildAuthHeaders(apiKey: String): Map<String, String> = buildMap {
        put("Authorization", "Bearer $apiKey")
        cachedSessionId?.takeIf { it.isNotBlank() }?.let { put("Mcp-Session-Id", it) }
    }

    override suspend fun verifyAuth(apiBaseUrl: String, apiKey: String): AuthCheckResult {
        val target = resolveMcpUrl(apiBaseUrl)
        val initResp = callRpc(
            endpoint = target,
            bearerToken = apiKey,
            method = "initialize",
            params = buildJsonObject {
                put("protocolVersion", "2025-03-26")
                put("capabilities", buildJsonObject {})
                put("clientInfo", buildJsonObject {
                    put("name", "LufashAI")
                    put("version", "1.0.0")
                })
            },
        ).getOrElse {
            return AuthCheckResult(false, "Connection Error", it.message ?: "Could not reach VidoGrid MCP server.")
        }

        if (initResp.errorMessage.isNotBlank()) {
            return AuthCheckResult(false, "Unauthorized / Rejected", initResp.errorMessage)
        }
        // Best-effort MCP initialized notification
        notifyInitialized(target, apiKey)
        return AuthCheckResult(true, "Authorized via VidoGrid OAuth 2.1 (MCP)")
    }

    /**
     * Performs full authorized inspection of the user's VidoGrid account:
     * 1. initialize MCP session & discover available tool schemas via tools/list
     * 2. call get_credits to check real plan tier, remaining credits, and resolution limits
     * 3. call list_models to import real permitted models and capabilities
     */
    suspend fun inspectAccountAndDiscoverModels(
        accountIdentity: String,
        apiBaseUrl: String = VidoGridOAuthClient.MCP_RESOURCE_URL,
        accessToken: String,
    ): VidoGridInspectionResult {
        val endpoint = resolveMcpUrl(apiBaseUrl)
        val auth = verifyAuth(endpoint, accessToken)
        if (!auth.success) {
            return VidoGridInspectionResult(
                status = VidoGridAccountStatus(
                    accountIdentity = accountIdentity,
                    planName = "Unavailable",
                    freeApiAccessSupported = false,
                    limitationMessage = auth.errorMessage,
                    checkedAtMillis = System.currentTimeMillis(),
                ),
                models = emptyList(),
                errorMessage = auth.errorMessage,
            )
        }

        // Discover real MCP tools & input schemas dynamically
        val toolsResp = callRpc(endpoint, accessToken, "tools/list", buildJsonObject {}).getOrNull()
        val toolNames = mutableListOf<String>()
        val schemaMap = mutableMapOf<String, Set<String>>()
        val toolsArr = toolsResp?.result?.get("tools") as? JsonArray
        if (toolsArr != null) {
            for (item in toolsArr) {
                val obj = item as? JsonObject ?: continue
                val tName = obj["name"]?.jsonPrimitive?.contentOrNull ?: continue
                toolNames.add(tName)
                val props = ((obj["inputSchema"] as? JsonObject)?.get("properties") as? JsonObject)?.keys
                if (props != null) schemaMap[tName] = props
            }
        }
        cachedToolSchemas = schemaMap

        // Call get_credits if advertised by server
        var creditsResultText = ""
        var creditsJson: JsonObject? = null
        var creditsError = ""
        if (toolNames.isEmpty() || "get_credits" in toolNames) {
            val cr = callTool(endpoint, accessToken, "get_credits", buildJsonObject {})
            if (cr.isSuccess) {
                val payload = cr.getOrThrow()
                if (payload.isError) {
                    creditsError = payload.rawText.ifBlank { "VidoGrid denied get_credits access." }
                } else {
                    creditsResultText = payload.rawText
                    creditsJson = payload.structuredJson
                }
            } else {
                creditsError = cr.exceptionOrNull()?.message.orEmpty()
            }
        }

        // Call list_models if advertised by server
        var modelsJson: JsonElement? = null
        var modelsError = ""
        if (toolNames.isEmpty() || "list_models" in toolNames) {
            val mr = callTool(endpoint, accessToken, "list_models", buildJsonObject {})
            if (mr.isSuccess) {
                val payload = mr.getOrThrow()
                if (payload.isError) {
                    modelsError = payload.rawText.ifBlank { "VidoGrid denied list_models access." }
                } else {
                    modelsJson = payload.structuredJson ?: parseJsonAny(payload.rawText)
                }
            } else {
                modelsError = mr.exceptionOrNull()?.message.orEmpty()
            }
        }

        val parsedModels = parseVidoGridModels(modelsJson)
        val parsedCredits = parseCreditsInfo(creditsJson, creditsResultText)

        val limitation = buildString {
            if (creditsError.isNotBlank()) append(creditsError)
            if (modelsError.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(modelsError)
            }
            if (parsedCredits.remainingCredits != null && parsedCredits.remainingCredits <= 0 &&
                parsedModels.none { it.availabilityStatus.contains("Free", ignoreCase = true) }
            ) {
                if (isNotEmpty()) append(" · ")
                append("Account has 0 remaining credits. VidoGrid requires credits or an eligible plan for generation.")
            }
            if (parsedModels.isEmpty() && isEmpty()) {
                append("VidoGrid authorized successfully, but no video models were returned for this account.")
            }
        }

        val hasGenerateTool = toolNames.isEmpty() || "generate_video" in toolNames
        val freeAccessSupported = when {
            !hasGenerateTool -> false
            modelsError.contains("upgrade", ignoreCase = true) ||
                modelsError.contains("paid", ignoreCase = true) ||
                modelsError.contains("plan", ignoreCase = true) ||
                modelsError.contains("forbidden", ignoreCase = true) -> false
            parsedModels.isNotEmpty() && (parsedCredits.remainingCredits == null || parsedCredits.remainingCredits > 0 ||
                parsedModels.any { it.availabilityStatus.contains("Free", ignoreCase = true) }) -> true
            parsedCredits.remainingCredits != null && parsedCredits.remainingCredits <= 0 -> false
            else -> parsedModels.isNotEmpty()
        }

        val finalLimitation = when {
            !hasGenerateTool -> "Connected VidoGrid MCP server did not expose the generate_video tool for this account."
            else -> limitation
        }

        return VidoGridInspectionResult(
            status = VidoGridAccountStatus(
                accountIdentity = accountIdentity,
                authMethod = "OAuth 2.1 + PKCE (MCP)",
                planName = parsedCredits.planName,
                remainingCredits = parsedCredits.remainingCredits,
                resolutionLimit = parsedCredits.resolutionLimit,
                freeApiAccessSupported = freeAccessSupported,
                limitationMessage = finalLimitation,
                toolsDiscovered = toolNames,
                rawSummary = parsedCredits.summary.ifBlank { creditsResultText.take(220) },
                checkedAtMillis = System.currentTimeMillis(),
            ),
            models = parsedModels,
            errorMessage = if (parsedModels.isEmpty()) finalLimitation else "",
        )
    }

    override suspend fun discover(websiteUrl: String, apiBaseUrl: String, apiKey: String): DiscoveryResult {
        val inspection = inspectAccountAndDiscoverModels("", apiBaseUrl, apiKey)
        return DiscoveryResult(
            providerName = "VidoGrid",
            apiBaseUrl = resolveMcpUrl(apiBaseUrl),
            rawCapabilitiesSummary = if (inspection.status.remainingCredits != null) {
                "Plan: ${inspection.status.planName} · Credits: ${inspection.status.remainingCredits} · ${inspection.models.size} model(s)"
            } else {
                "Discovered ${inspection.models.size} model(s) from VidoGrid MCP."
            },
            models = inspection.models,
            errorMessage = inspection.errorMessage,
        )
    }

    override fun normalizeCapabilities(models: List<FilmStudioModel>): List<FilmStudioModel> = models

    override suspend fun encodeImageToDataUrl(context: Context, uriString: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    val maxBytes = 6 * 1024 * 1024
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        total += r
                        if (total > maxBytes) throw IllegalArgumentException("Reference image exceeds 6 MB limit.")
                        out.write(buf, 0, r)
                    }
                    out.toByteArray()
                } ?: throw IllegalArgumentException("Could not read selected image file.")
                "data:$mime;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
            }
        }

    override suspend fun submitJob(
        context: Context,
        apiBaseUrl: String,
        apiKey: String,
        model: FilmStudioModel,
        job: FilmStudioJob,
    ): Result<JobSubmissionResult> = runCatching {
        val endpoint = resolveMcpUrl(apiBaseUrl)
        val schemaKeys = cachedToolSchemas["generate_video"].orEmpty()

        fun chooseKey(vararg candidates: String): String {
            if (schemaKeys.isEmpty()) return candidates.first()
            return candidates.firstOrNull { it in schemaKeys } ?: candidates.first()
        }

        val args = buildJsonObject {
            put(chooseKey("prompt"), job.prompt)
            put(chooseKey("model", "model_id", "modelId"), model.id)
            if (job.aspectRatio.isNotBlank()) put(chooseKey("aspect_ratio", "aspectRatio", "ratio"), job.aspectRatio)
            job.durationSeconds?.let { put(chooseKey("duration", "duration_seconds", "durationSeconds"), it) }
            if (job.resolution.isNotBlank()) put(chooseKey("resolution", "quality"), job.resolution)
            if (job.negativePrompt.isNotBlank() && model.supportsNegativePrompt) {
                put(chooseKey("negative_prompt", "negativePrompt"), job.negativePrompt)
            }
            if (job.seed != null && model.supportsSeed) {
                put(chooseKey("seed"), job.seed)
            }
            if (!job.firstFrameUri.isNullOrBlank()) {
                val imgData = encodeImageToDataUrl(context, job.firstFrameUri).getOrThrow()
                put(chooseKey("first_frame", "image_url", "image", "start_frame"), imgData)
            }
            if (!job.lastFrameUri.isNullOrBlank()) {
                val lastData = encodeImageToDataUrl(context, job.lastFrameUri).getOrThrow()
                put(chooseKey("last_frame", "end_frame", "lastFrame"), lastData)
            }
        }

        val result = callTool(endpoint, apiKey, "generate_video", args).getOrThrow()
        if (result.isError) {
            throw IllegalStateException(
                result.rawText.ifBlank { "VidoGrid declined the generation request." }
            )
        }
        val obj = result.structuredJson ?: (parseJsonAny(result.rawText) as? JsonObject)
        val taskId = obj?.let {
            it["task_id"]?.jsonPrimitive?.contentOrNull
                ?: it["taskId"]?.jsonPrimitive?.contentOrNull
                ?: it["job_id"]?.jsonPrimitive?.contentOrNull
                ?: it["id"]?.jsonPrimitive?.contentOrNull
        } ?: extractTaskIdFromText(result.rawText)
            ?: throw IllegalStateException("VidoGrid accepted the call but did not return a task ID.")

        val rawStatus = obj?.get("status")?.jsonPrimitive?.contentOrNull
        val videoUrl = obj?.let { extractVideoUrl(it) }.orEmpty()
        JobSubmissionResult(
            remoteJobId = taskId,
            status = mapVidoGridStatus(rawStatus),
            statusDetail = "Submitted to VidoGrid official server (task $taskId)",
            videoUrl = videoUrl,
        )
    }

    override suspend fun pollStatus(apiBaseUrl: String, apiKey: String, remoteJobId: String): Result<JobPollResult> =
        runCatching {
            val endpoint = resolveMcpUrl(apiBaseUrl)
            val schemaKeys = cachedToolSchemas["get_task"].orEmpty()
            val idKey = if (schemaKeys.isEmpty()) "task_id" else {
                listOf("task_id", "taskId", "id", "job_id").firstOrNull { it in schemaKeys } ?: "task_id"
            }
            val args = buildJsonObject { put(idKey, remoteJobId) }
            val result = callTool(endpoint, apiKey, "get_task", args).getOrThrow()
            if (result.isError) {
                throw IllegalStateException(result.rawText.ifBlank { "Failed to check VidoGrid task status." })
            }
            val obj = result.structuredJson ?: (parseJsonAny(result.rawText) as? JsonObject)
            val statusStr = obj?.get("status")?.jsonPrimitive?.contentOrNull
                ?: obj?.get("state")?.jsonPrimitive?.contentOrNull
                ?: ""
            val url = obj?.let { extractVideoUrl(it) }.orEmpty()
                .ifBlank { extractFirstHttpsVideoUrl(result.rawText) }
            val progress = obj?.get("progress")?.jsonPrimitive?.intOrNull
                ?: obj?.get("progress_percent")?.jsonPrimitive?.intOrNull
            val errMsg = obj?.get("error")?.jsonPrimitive?.contentOrNull
                ?: obj?.get("failure_reason")?.jsonPrimitive?.contentOrNull
                ?: ""
            JobPollResult(
                status = if (url.isNotBlank() && statusStr.isBlank()) FilmStudioJobStatus.COMPLETED else mapVidoGridStatus(statusStr),
                statusDetail = statusStr.ifBlank { if (url.isNotBlank()) "Completed" else "Checking VidoGrid task" },
                providerProgressPercent = progress,
                videoUrl = url,
                errorMessage = errMsg,
                queuePosition = obj?.get("queue_position")?.jsonPrimitive?.intOrNull,
                estimatedRemainingSeconds = obj?.get("eta_seconds")?.jsonPrimitive?.intOrNull,
                renderingStatus = statusStr,
            )
        }

    override fun extractVideoUrl(responseJson: JsonObject): String {
        val direct = responseJson["video_url"]?.jsonPrimitive?.contentOrNull
            ?: responseJson["videoUrl"]?.jsonPrimitive?.contentOrNull
            ?: responseJson["download_url"]?.jsonPrimitive?.contentOrNull
            ?: responseJson["downloadUrl"]?.jsonPrimitive?.contentOrNull
            ?: responseJson["output_url"]?.jsonPrimitive?.contentOrNull
            ?: responseJson["url"]?.jsonPrimitive?.contentOrNull
        if (!direct.isNullOrBlank()) return direct
        val output = responseJson["output"] ?: responseJson["outputs"] ?: responseJson["result"]
        if (output is JsonArray && output.isNotEmpty()) {
            val first = output.first()
            if (first is JsonPrimitive) return first.contentOrNull.orEmpty()
            if (first is JsonObject) return extractVideoUrl(first)
        }
        if (output is JsonObject) return extractVideoUrl(output)
        return ""
    }

    private suspend fun notifyInitialized(endpoint: String, bearerToken: String) {
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("method", "notifications/initialized")
        }.toString()
        HttpExecutor.request(
            method = "POST",
            urlString = endpoint,
            headers = buildAuthHeaders(bearerToken),
            jsonBody = body,
            accept = "application/json, text/event-stream",
        )
    }

    private data class RpcResponse(
        val result: JsonObject? = null,
        val errorMessage: String = "",
    )

    private data class ToolCallPayload(
        val structuredJson: JsonObject?,
        val rawText: String,
        val isError: Boolean,
    )

    private suspend fun callTool(
        endpoint: String,
        bearerToken: String,
        toolName: String,
        arguments: JsonObject,
    ): Result<ToolCallPayload> = runCatching {
        val rpc = callRpc(
            endpoint = endpoint,
            bearerToken = bearerToken,
            method = "tools/call",
            params = buildJsonObject {
                put("name", toolName)
                put("arguments", arguments)
            },
        ).getOrThrow()
        if (rpc.errorMessage.isNotBlank()) {
            return@runCatching ToolCallPayload(null, rpc.errorMessage, isError = true)
        }
        val res = rpc.result ?: return@runCatching ToolCallPayload(null, "Empty MCP tool response.", isError = true)
        val isErr = res["isError"]?.jsonPrimitive?.booleanOrNull == true
        val structured = res["structuredContent"] as? JsonObject
        val textParts = (res["content"] as? JsonArray)?.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            if (obj["type"]?.jsonPrimitive?.contentOrNull == "text") {
                obj["text"]?.jsonPrimitive?.contentOrNull
            } else {
                null
            }
        }?.joinToString("\n").orEmpty()
        ToolCallPayload(structuredJson = structured, rawText = textParts, isError = isErr)
    }

    private suspend fun callRpc(
        endpoint: String,
        bearerToken: String,
        method: String,
        params: JsonObject,
    ): Result<RpcResponse> = runCatching {
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", rpcCounter.getAndIncrement())
            put("method", method)
            put("params", params)
        }.toString()

        val resp = HttpExecutor.request(
            method = "POST",
            urlString = endpoint,
            headers = buildAuthHeaders(bearerToken),
            jsonBody = body,
            accept = "application/json, text/event-stream",
        ).getOrThrow()

        resp.headers["mcp-session-id"]?.takeIf { it.isNotBlank() }?.let { cachedSessionId = it }

        if (resp.code == 401) {
            throw SecurityException("VidoGrid session expired or unauthorized (HTTP 401). Please reconnect your VidoGrid account.")
        }
        if (resp.code == 402 || resp.code == 403) {
            val detail = extractMcpErrorText(resp.body)
            return@runCatching RpcResponse(
                errorMessage = detail.ifBlank { "Access restricted by VidoGrid (HTTP ${resp.code}). Check your account plan or credits." }
            )
        }
        if (!resp.isSuccessful) {
            val detail = extractMcpErrorText(resp.body)
            return@runCatching RpcResponse(
                errorMessage = detail.ifBlank { "VidoGrid MCP error (HTTP ${resp.code})." }
            )
        }

        val jsonText = unwrapSseOrJson(resp.body)
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull()
            ?: return@runCatching RpcResponse(errorMessage = "VidoGrid returned non-JSON MCP response.")
        val errorObj = root["error"] as? JsonObject
        if (errorObj != null) {
            val msg = errorObj["message"]?.jsonPrimitive?.contentOrNull ?: "MCP RPC error"
            return@runCatching RpcResponse(errorMessage = msg)
        }
        RpcResponse(result = root["result"] as? JsonObject)
    }

    private fun extractMcpErrorText(body: String): String {
        val unwrapped = unwrapSseOrJson(body)
        val obj = runCatching { json.parseToJsonElement(unwrapped).jsonObject }.getOrNull() ?: return body.take(240).trim()
        return (obj["error"] as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
            ?: obj["error_description"]?.jsonPrimitive?.contentOrNull
            ?: obj["message"]?.jsonPrimitive?.contentOrNull
            ?: body.take(240).trim()
    }

    private fun parseJsonAny(raw: String): JsonElement? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching { json.parseToJsonElement(trimmed) }.getOrNull()
    }

    companion object {
        private val companionJson = Json { ignoreUnknownKeys = true; isLenient = true }

        fun resolveMcpUrl(raw: String): String {
            val trimmed = raw.trim()
            return if (trimmed.contains("vidogrid", ignoreCase = true) && trimmed.contains("/mcp")) {
                trimmed
            } else {
                VidoGridOAuthClient.MCP_RESOURCE_URL
            }
        }

        /**
         * Unwraps MCP Streamable HTTP Server-Sent Events (`data: {...}`) or returns plain JSON.
         */
        fun unwrapSseOrJson(body: String): String {
            val trimmed = body.trim()
            if (trimmed.startsWith("{") || trimmed.startsWith("[")) return trimmed
            val dataLines = trimmed.lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("data:") }
                .map { it.removePrefix("data:").trim() }
                .filter { it.startsWith("{") || it.startsWith("[") }
                .toList()
            return dataLines.lastOrNull() ?: trimmed
        }

        data class ParsedCredits(
            val planName: String,
            val remainingCredits: Int?,
            val resolutionLimit: String,
            val summary: String,
        )

        fun parseCreditsInfo(jsonObj: JsonObject?, rawText: String): ParsedCredits {
            val parsedObj = jsonObj ?: runCatching { companionJson.parseToJsonElement(rawText.trim()).jsonObject }.getOrNull()
            if (parsedObj != null) {
                val plan = (parsedObj["plan"] ?: parsedObj["tier"] ?: parsedObj["plan_name"] ?: parsedObj["subscription"])
                    ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "Connected Account"
                val credits = (parsedObj["credits"] ?: parsedObj["remaining_credits"] ?: parsedObj["balance"] ?: parsedObj["available_credits"])
                    ?.let { el -> el.jsonPrimitive.intOrNull ?: el.jsonPrimitive.doubleOrNull?.toInt() }
                val maxRes = (parsedObj["max_resolution"] ?: parsedObj["resolution_limit"] ?: parsedObj["maxResolution"])
                    ?.jsonPrimitive?.contentOrNull.orEmpty()
                val summary = buildString {
                    append("Plan: $plan")
                    if (credits != null) append(" · $credits credits remaining")
                    if (maxRes.isNotBlank()) append(" · Max $maxRes")
                }
                return ParsedCredits(plan, credits, maxRes, summary)
            }
            val creditsRegex = Regex("""(\d+)\s*(?:remaining\s*)?credits?""", RegexOption.IGNORE_CASE)
            val parsedNum = creditsRegex.find(rawText)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val planGuess = when {
                rawText.contains("matrix", ignoreCase = true) -> "Matrix"
                rawText.contains("mosaic", ignoreCase = true) -> "Mosaic"
                rawText.contains("tile", ignoreCase = true) -> "Tile"
                rawText.contains("free", ignoreCase = true) -> "Free Plan"
                else -> "Connected Account"
            }
            return ParsedCredits(planGuess, parsedNum, "", rawText.take(200))
        }

        fun parseVidoGridModels(root: JsonElement?): List<FilmStudioModel> {
            val arr = when (root) {
                is JsonArray -> root
                is JsonObject -> (root["video_models"] ?: root["models"] ?: root["data"] ?: root["items"]) as? JsonArray
                else -> null
            } ?: return emptyList()

            return arr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val id = (obj["id"] ?: obj["model_id"] ?: obj["slug"])?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val name = (obj["name"] ?: obj["display_name"] ?: obj["title"])?.jsonPrimitive?.contentOrNull ?: id
                val typeStr = (obj["type"] ?: obj["modality"] ?: obj["category"])?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.US)
                // Keep video models for Lufash AI Video Studio
                if (typeStr == "image" && !id.contains("video", ignoreCase = true)) return@mapNotNull null

                val durations = ((obj["durations"] ?: obj["supported_durations"] ?: obj["supportedDurationsSeconds"]) as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.intOrNull }.orEmpty()
                val resolutions = ((obj["resolutions"] ?: obj["supported_resolutions"] ?: obj["supportedResolutions"]) as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val ratios = ((obj["aspect_ratios"] ?: obj["supported_aspect_ratios"] ?: obj["supportedAspectRatios"]) as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()

                val includedInPlan = (obj["included_in_plan"] ?: obj["included"] ?: obj["available"])
                    ?.jsonPrimitive?.booleanOrNull
                val isFree = (obj["is_free"] ?: obj["free"])?.jsonPrimitive?.booleanOrNull == true
                val creditCost = (obj["credit_cost"] ?: obj["credits"] ?: obj["credits_per_video"] ?: obj["cost"])
                    ?.let { it.jsonPrimitive.intOrNull ?: it.jsonPrimitive.doubleOrNull?.toInt() }
                val availability = when {
                    isFree -> "Free on Plan"
                    includedInPlan == false -> "Upgrade Required"
                    creditCost != null -> "$creditCost credits"
                    includedInPlan == true -> "Included in Plan"
                    else -> "Available"
                }

                val supportsI2v = (obj["supports_image_to_video"] ?: obj["image_to_video"] ?: obj["i2v"])?.jsonPrimitive?.booleanOrNull ?: true
                val supportsT2v = (obj["supports_text_to_video"] ?: obj["text_to_video"] ?: obj["t2v"])?.jsonPrimitive?.booleanOrNull ?: true
                val supportsFirst = (obj["supports_first_frame"] ?: obj["first_frame"])?.jsonPrimitive?.booleanOrNull ?: supportsI2v
                val supportsLast = (obj["supports_last_frame"] ?: obj["last_frame"])?.jsonPrimitive?.booleanOrNull ?: false
                val maxRefs = (obj["max_reference_images"] ?: obj["max_references"] ?: obj["maxReferenceImages"])?.jsonPrimitive?.intOrNull
                    ?: if (supportsI2v) 1 else 0

                val descParts = buildList {
                    obj["description"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { add(it) }
                    if (creditCost != null && !isFree) add("Cost: $creditCost credits/run")
                    if (isFree) add("Free tier eligible")
                }

                FilmStudioModel(
                    id = id,
                    name = name,
                    version = obj["version"]?.jsonPrimitive?.contentOrNull ?: "VidoGrid MCP",
                    providerName = "VidoGrid",
                    providerType = ProviderType.VIDOGRID_MCP,
                    supportsTextToVideo = supportsT2v,
                    supportsImageToVideo = supportsI2v,
                    supportsFirstFrame = supportsFirst,
                    supportsLastFrame = supportsLast,
                    maxReferenceImages = maxRefs,
                    supportedDurationsSeconds = durations,
                    supportedResolutions = resolutions,
                    supportedAspectRatios = ratios,
                    supportedOutputFormats = listOf("mp4"),
                    supportsNegativePrompt = (obj["supports_negative_prompt"] ?: obj["negative_prompt"])?.jsonPrimitive?.booleanOrNull ?: false,
                    supportsSeed = (obj["supports_seed"] ?: obj["seed"])?.jsonPrimitive?.booleanOrNull ?: false,
                    accountAccessStatus = availability,
                    endpointPath = "generate_video",
                    description = descParts.joinToString(" · "),
                    supportedImageFormats = listOf("JPEG", "PNG", "WebP"),
                    availabilityStatus = availability,
                    authRequired = true,
                )
            }
        }

        private fun mapVidoGridStatus(raw: String?): FilmStudioJobStatus = when (raw?.uppercase(Locale.US)) {
            "PENDING", "QUEUED", "WAITING", "SUBMITTED" -> FilmStudioJobStatus.QUEUED
            "RUNNING", "PROCESSING", "RENDERING", "IN_PROGRESS", "GENERATING" -> FilmStudioJobStatus.PROCESSING
            "SUCCEEDED", "COMPLETED", "DONE", "READY", "SUCCESS" -> FilmStudioJobStatus.COMPLETED
            "CANCELLED", "CANCELED" -> FilmStudioJobStatus.CANCELLED
            "FAILED", "ERROR" -> FilmStudioJobStatus.FAILED
            else -> FilmStudioJobStatus.PROCESSING
        }

        private fun extractTaskIdFromText(raw: String): String? {
            val regex = Regex("""(?:task[_\s-]?id|job[_\s-]?id|id)["']?\s*[:=]\s*["']?([A-Za-z0-9_-]{6,})["']?""", RegexOption.IGNORE_CASE)
            return regex.find(raw)?.groupValues?.getOrNull(1)
        }

        private fun extractFirstHttpsVideoUrl(raw: String): String {
            val regex = Regex("""https://[^\s"'<>]+(?:\.mp4|\.webm|\.mov)(?:\?[^\s"'<>]*)?""", RegexOption.IGNORE_CASE)
            return regex.find(raw)?.value.orEmpty()
        }
    }
}
