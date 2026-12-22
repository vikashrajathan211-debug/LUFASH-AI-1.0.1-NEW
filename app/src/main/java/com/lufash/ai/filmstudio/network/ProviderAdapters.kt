package com.lufash.ai.filmstudio.network

import android.content.Context
import android.net.Uri
import android.util.Base64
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
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.util.Locale

data class AuthCheckResult(
    val success: Boolean,
    val authStatus: String,
    val errorMessage: String = "",
)

data class DiscoveryResult(
    val providerName: String,
    val apiBaseUrl: String,
    val rawCapabilitiesSummary: String,
    val models: List<FilmStudioModel>,
    val errorMessage: String = "",
)

data class JobSubmissionResult(
    val remoteJobId: String,
    val status: FilmStudioJobStatus,
    val statusDetail: String,
    val videoUrl: String = "",
)

data class JobPollResult(
    val status: FilmStudioJobStatus,
    val statusDetail: String,
    val providerProgressPercent: Int? = null,
    val videoUrl: String = "",
    val errorMessage: String = "",
    val queuePosition: Int? = null,
    val estimatedRemainingSeconds: Int? = null,
    val renderingStatus: String = "",
    val computeInfo: String = "",
)

sealed interface CancelJobOutcome {
    data class Confirmed(val detail: String = "Backend confirmed cancellation.") : CancelJobOutcome
    data class Unavailable(val reason: String) : CancelJobOutcome
    data class Failed(val error: String) : CancelJobOutcome
}

interface ProviderAuthAdapter {
    fun buildAuthHeaders(apiKey: String): Map<String, String>
    suspend fun verifyAuth(apiBaseUrl: String, apiKey: String): AuthCheckResult
}

interface ProviderDiscoveryAdapter {
    suspend fun discover(websiteUrl: String, apiBaseUrl: String, apiKey: String): DiscoveryResult
}

interface ModelCapabilityAdapter {
    fun normalizeCapabilities(models: List<FilmStudioModel>): List<FilmStudioModel>
}

interface ImageUploadAdapter {
    suspend fun encodeImageToDataUrl(context: Context, uriString: String): Result<String>
}

interface VideoGenerationAdapter {
    suspend fun submitJob(
        context: Context,
        apiBaseUrl: String,
        apiKey: String,
        model: FilmStudioModel,
        job: FilmStudioJob,
    ): Result<JobSubmissionResult>
}

interface JobStatusAdapter {
    suspend fun pollStatus(
        apiBaseUrl: String,
        apiKey: String,
        remoteJobId: String,
    ): Result<JobPollResult>
}

interface ResultRetrievalAdapter {
    fun extractVideoUrl(responseJson: JsonObject): String
}

interface FilmStudioProviderAdapter :
    ProviderAuthAdapter,
    ProviderDiscoveryAdapter,
    ModelCapabilityAdapter,
    ImageUploadAdapter,
    VideoGenerationAdapter,
    JobStatusAdapter,
    ResultRetrievalAdapter {
    val providerType: ProviderType
    suspend fun cancelJob(
        apiBaseUrl: String,
        apiKey: String,
        remoteJobId: String,
    ): CancelJobOutcome = CancelJobOutcome.Unavailable("This provider does not expose a documented cancellation endpoint.")
}

private val safeJson = Json { ignoreUnknownKeys = true; isLenient = true }

private fun parseJsonObject(body: String): JsonObject? =
    runCatching { safeJson.parseToJsonElement(body).jsonObject }.getOrNull()

private fun extractErrorDetail(code: Int, body: String): String {
    val obj = parseJsonObject(body)
    val msg = obj?.get("error")?.let { err ->
        if (err is JsonObject) err["message"]?.jsonPrimitive?.contentOrNull
        else err.jsonPrimitive.contentOrNull
    } ?: obj?.get("message")?.jsonPrimitive?.contentOrNull
        ?: obj?.get("detail")?.jsonPrimitive?.contentOrNull
    return if (!msg.isNullOrBlank()) "HTTP $code: $msg" else "HTTP $code from provider API."
}

private suspend fun encodeUriAsDataUrl(context: Context, uriString: String): Result<String> =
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
                    if (total > maxBytes) {
                        throw IllegalArgumentException("Reference image exceeds 6 MB upload limit.")
                    }
                    out.write(buf, 0, r)
                }
                out.toByteArray()
            } ?: throw IllegalArgumentException("Could not read selected image file.")
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            "data:$mime;base64,$b64"
        }
    }

object ProviderAdapterFactory {
    val vidoGridAdapter: VidoGridMcpAdapter by lazy { VidoGridMcpAdapter() }

    fun resolveProviderType(websiteUrl: String, proxyUrl: String): ProviderType {
        if (proxyUrl.isNotBlank()) return ProviderType.CUSTOM_PROXY
        val lower = websiteUrl.lowercase(Locale.US)
        return when {
            lower.contains("vidogrid.net") || lower.contains("vidogrid.ai") || lower.contains("vidogrid.org") ->
                ProviderType.VIDOGRID_MCP
            lower.contains("runwayml.com") || lower.contains("runway") -> ProviderType.RUNWAY
            lower.contains("lumalabs.ai") || lower.contains("luma") -> ProviderType.LUMA
            else -> ProviderType.OPENAI_COMPAT
        }
    }

    fun getAdapter(type: ProviderType): FilmStudioProviderAdapter = when (type) {
        ProviderType.CUSTOM_PROXY -> CustomProxyAdapter()
        ProviderType.RUNWAY -> RunwayApiAdapter()
        ProviderType.LUMA -> LumaApiAdapter()
        ProviderType.VIDOGRID_MCP -> vidoGridAdapter
        ProviderType.OPENAI_COMPAT, ProviderType.UNSUPPORTED -> OpenApiGenericVideoAdapter()
    }
}

/**
 * Adapter for user-hosted Lufash Backend Proxy exposing /api/film-studio endpoints.
 */
class CustomProxyAdapter : FilmStudioProviderAdapter {
    override val providerType: ProviderType = ProviderType.CUSTOM_PROXY

    override fun buildAuthHeaders(apiKey: String): Map<String, String> = mapOf(
        "Authorization" to "Bearer $apiKey",
    )

    override suspend fun verifyAuth(apiBaseUrl: String, apiKey: String): AuthCheckResult {
        val resp = HttpExecutor.request("GET", "$apiBaseUrl/api/film-studio/status", buildAuthHeaders(apiKey))
            .getOrElse { return AuthCheckResult(false, "Connection failed", it.message ?: "Network error") }
        return when {
            resp.isSuccessful -> AuthCheckResult(true, "Proxy Authenticated")
            resp.code == 401 || resp.code == 403 -> AuthCheckResult(false, "Unauthorized", extractErrorDetail(resp.code, resp.body))
            else -> AuthCheckResult(false, "Unavailable", extractErrorDetail(resp.code, resp.body))
        }
    }

    override suspend fun discover(websiteUrl: String, apiBaseUrl: String, apiKey: String): DiscoveryResult {
        val payload = buildJsonObject { put("websiteUrl", websiteUrl) }.toString()
        val resp = HttpExecutor.request("POST", "$apiBaseUrl/api/film-studio/discover", buildAuthHeaders(apiKey), payload)
            .getOrElse { return DiscoveryResult("", apiBaseUrl, "", emptyList(), it.message ?: "Discovery failed") }
        if (!resp.isSuccessful) {
            return DiscoveryResult("", apiBaseUrl, "", emptyList(), extractErrorDetail(resp.code, resp.body))
        }
        val json = parseJsonObject(resp.body)
            ?: return DiscoveryResult("", apiBaseUrl, "", emptyList(), "Proxy returned non-JSON discovery response.")
        val providerName = json["providerName"]?.jsonPrimitive?.contentOrNull ?: "Lufash Proxy Provider"
        val models = parseModelsFromJson(json["models"] as? JsonArray, providerName, ProviderType.CUSTOM_PROXY)
        return DiscoveryResult(
            providerName = providerName,
            apiBaseUrl = apiBaseUrl,
            rawCapabilitiesSummary = "Proxy reported ${models.size} authorized model(s).",
            models = normalizeCapabilities(models),
        )
    }

    override fun normalizeCapabilities(models: List<FilmStudioModel>): List<FilmStudioModel> = models

    override suspend fun encodeImageToDataUrl(context: Context, uriString: String): Result<String> =
        encodeUriAsDataUrl(context, uriString)

    override suspend fun submitJob(
        context: Context,
        apiBaseUrl: String,
        apiKey: String,
        model: FilmStudioModel,
        job: FilmStudioJob,
    ): Result<JobSubmissionResult> = runCatching {
        val refs = buildJsonArray {
            for (u in job.referenceImageUris) {
                add(JsonPrimitive(encodeImageToDataUrl(context, u).getOrThrow()))
            }
        }
        val first = job.firstFrameUri?.let { encodeImageToDataUrl(context, it).getOrThrow() }
        val last = job.lastFrameUri?.let { encodeImageToDataUrl(context, it).getOrThrow() }
        val body = buildJsonObject {
            put("modelId", model.id)
            put("mode", job.modeLabel)
            put("prompt", job.prompt)
            if (job.negativePrompt.isNotBlank()) put("negativePrompt", job.negativePrompt)
            job.seed?.let { put("seed", it) }
            job.durationSeconds?.let { put("durationSeconds", it) }
            if (job.resolution.isNotBlank()) put("resolution", job.resolution)
            if (job.aspectRatio.isNotBlank()) put("aspectRatio", job.aspectRatio)
            job.fps?.let { put("fps", it) }
            if (job.outputFormat.isNotBlank()) put("outputFormat", job.outputFormat)
            put("referenceImages", refs)
            if (first != null) put("firstFrame", first)
            if (last != null) put("lastFrame", last)
        }.toString()
        val resp = HttpExecutor.request("POST", "$apiBaseUrl/api/film-studio/jobs", buildAuthHeaders(apiKey), body).getOrThrow()
        if (!resp.isSuccessful) throw IllegalStateException(extractErrorDetail(resp.code, resp.body))
        val obj = parseJsonObject(resp.body) ?: throw IllegalStateException("Invalid JSON from proxy.")
        val jobId = obj["jobId"]?.jsonPrimitive?.contentOrNull
            ?: obj["id"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("Proxy did not return a job ID.")
        JobSubmissionResult(
            remoteJobId = jobId,
            status = mapStatus(obj["status"]?.jsonPrimitive?.contentOrNull),
            statusDetail = "Submitted via Lufash Backend Proxy",
            videoUrl = extractVideoUrl(obj),
        )
    }

    override suspend fun pollStatus(apiBaseUrl: String, apiKey: String, remoteJobId: String): Result<JobPollResult> =
        runCatching {
            val resp = HttpExecutor.request("GET", "$apiBaseUrl/api/film-studio/jobs/$remoteJobId", buildAuthHeaders(apiKey)).getOrThrow()
            if (!resp.isSuccessful) throw IllegalStateException(extractErrorDetail(resp.code, resp.body))
            val obj = parseJsonObject(resp.body) ?: throw IllegalStateException("Invalid status JSON.")
            JobPollResult(
                status = mapStatus(obj["status"]?.jsonPrimitive?.contentOrNull),
                statusDetail = obj["stage"]?.jsonPrimitive?.contentOrNull ?: obj["status"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                providerProgressPercent = obj["progressPercent"]?.jsonPrimitive?.intOrNull,
                videoUrl = extractVideoUrl(obj),
                errorMessage = obj["error"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                queuePosition = (obj["queuePosition"] ?: obj["queue_position"])?.jsonPrimitive?.intOrNull,
                estimatedRemainingSeconds = (obj["estimatedRemainingSeconds"] ?: obj["eta_seconds"] ?: obj["etaSeconds"])?.jsonPrimitive?.intOrNull,
                renderingStatus = (obj["renderingStatus"] ?: obj["rendering_status"])?.jsonPrimitive?.contentOrNull.orEmpty(),
                computeInfo = (obj["computeInfo"] ?: obj["gpu"] ?: obj["engine"])?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }

    override fun extractVideoUrl(responseJson: JsonObject): String =
        responseJson["videoUrl"]?.jsonPrimitive?.contentOrNull
            ?: responseJson["outputUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()

    override suspend fun cancelJob(apiBaseUrl: String, apiKey: String, remoteJobId: String): CancelJobOutcome {
        val resp = HttpExecutor.request("POST", "$apiBaseUrl/api/film-studio/jobs/$remoteJobId/cancel", buildAuthHeaders(apiKey))
            .getOrElse { return CancelJobOutcome.Failed(it.message ?: "Network error while cancelling job.") }
        return when {
            resp.isSuccessful -> CancelJobOutcome.Confirmed("Cancellation confirmed by backend proxy.")
            resp.code == 404 || resp.code == 405 || resp.code == 501 ->
                CancelJobOutcome.Unavailable("Backend proxy does not support job cancellation (HTTP ${resp.code}).")
            else -> CancelJobOutcome.Failed(extractErrorDetail(resp.code, resp.body))
        }
    }
}

/**
 * Official Runway Developer API Adapter (https://api.dev.runwayml.com/v1).
 */
class RunwayApiAdapter : FilmStudioProviderAdapter {
    override val providerType: ProviderType = ProviderType.RUNWAY
    private val defaultBase = "https://api.dev.runwayml.com"

    override fun buildAuthHeaders(apiKey: String): Map<String, String> = mapOf(
        "Authorization" to "Bearer $apiKey",
        "X-Runway-Version" to "2024-11-06",
    )

    override suspend fun verifyAuth(apiBaseUrl: String, apiKey: String): AuthCheckResult {
        val base = if (apiBaseUrl.contains("dev.runwayml.com")) apiBaseUrl else defaultBase
        val resp = HttpExecutor.request("GET", "$base/v1/organization", buildAuthHeaders(apiKey))
            .getOrElse { return AuthCheckResult(false, "Network Error", it.message ?: "Unable to reach Runway API") }
        return when {
            resp.isSuccessful -> AuthCheckResult(true, "Authorized (Runway Organization Verified)")
            resp.code == 401 || resp.code == 403 -> AuthCheckResult(false, "Invalid Key / Access Denied", extractErrorDetail(resp.code, resp.body))
            else -> AuthCheckResult(false, "HTTP ${resp.code}", extractErrorDetail(resp.code, resp.body))
        }
    }

    override suspend fun discover(websiteUrl: String, apiBaseUrl: String, apiKey: String): DiscoveryResult {
        val base = if (apiBaseUrl.contains("dev.runwayml.com")) apiBaseUrl else defaultBase
        val auth = verifyAuth(base, apiKey)
        if (!auth.success) {
            return DiscoveryResult("Runway", base, "", emptyList(), auth.errorMessage)
        }
        // Only expose officially documented Runway Developer API models reachable with this authenticated org key.
        val models = listOf(
            FilmStudioModel(
                id = "gen4_turbo",
                name = "Gen-4 Turbo",
                version = "v1 (2024-11-06)",
                providerName = "Runway",
                providerType = ProviderType.RUNWAY,
                supportsTextToVideo = false,
                supportsImageToVideo = true,
                supportsFirstFrame = true,
                supportsLastFrame = false,
                maxReferenceImages = 1,
                supportedDurationsSeconds = listOf(5, 10),
                supportedResolutions = listOf("720p"),
                supportedAspectRatios = listOf("1280:720", "720:1280", "960:960"),
                supportedFps = listOf(24),
                supportedOutputFormats = listOf("mp4"),
                supportsNegativePrompt = false,
                supportsSeed = true,
                accountAccessStatus = "Verified via /v1/organization",
                endpointPath = "/v1/image_to_video",
            ),
            FilmStudioModel(
                id = "gen3a_turbo",
                name = "Gen-3 Alpha Turbo",
                version = "v1 (2024-11-06)",
                providerName = "Runway",
                providerType = ProviderType.RUNWAY,
                supportsTextToVideo = false,
                supportsImageToVideo = true,
                supportsFirstFrame = true,
                supportsLastFrame = true,
                maxReferenceImages = 2,
                supportedDurationsSeconds = listOf(5, 10),
                supportedResolutions = listOf("768p"),
                supportedAspectRatios = listOf("1280:768", "768:1280"),
                supportedFps = listOf(24),
                supportedOutputFormats = listOf("mp4"),
                supportsNegativePrompt = false,
                supportsSeed = true,
                accountAccessStatus = "Verified via /v1/organization",
                endpointPath = "/v1/image_to_video",
            ),
        )
        return DiscoveryResult(
            providerName = "Runway",
            apiBaseUrl = base,
            rawCapabilitiesSummary = "Authenticated with Runway official REST API (/v1/organization).",
            models = models,
        )
    }

    override fun normalizeCapabilities(models: List<FilmStudioModel>): List<FilmStudioModel> = models

    override suspend fun encodeImageToDataUrl(context: Context, uriString: String): Result<String> =
        encodeUriAsDataUrl(context, uriString)

    override suspend fun submitJob(
        context: Context,
        apiBaseUrl: String,
        apiKey: String,
        model: FilmStudioModel,
        job: FilmStudioJob,
    ): Result<JobSubmissionResult> = runCatching {
        val firstUri = job.firstFrameUri ?: job.referenceImageUris.firstOrNull()
            ?: throw IllegalArgumentException("${model.name} requires a first frame image.")
        val firstData = encodeImageToDataUrl(context, firstUri).getOrThrow()
        val body = buildJsonObject {
            put("model", model.id)
            put("promptImage", firstData)
            put("promptText", job.prompt)
            job.durationSeconds?.let { put("duration", it) }
            if (job.aspectRatio.isNotBlank()) put("ratio", job.aspectRatio)
            job.seed?.let { put("seed", it) }
        }.toString()
        val resp = HttpExecutor.request("POST", "$apiBaseUrl${model.endpointPath.ifBlank { "/v1/image_to_video" }}", buildAuthHeaders(apiKey), body).getOrThrow()
        if (!resp.isSuccessful) throw IllegalStateException(extractErrorDetail(resp.code, resp.body))
        val obj = parseJsonObject(resp.body) ?: throw IllegalStateException("Invalid Runway response.")
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: throw IllegalStateException("Runway did not return a task ID.")
        JobSubmissionResult(id, FilmStudioJobStatus.QUEUED, "Task queued on Runway")
    }

    override suspend fun pollStatus(apiBaseUrl: String, apiKey: String, remoteJobId: String): Result<JobPollResult> =
        runCatching {
            val resp = HttpExecutor.request("GET", "$apiBaseUrl/v1/tasks/$remoteJobId", buildAuthHeaders(apiKey)).getOrThrow()
            if (!resp.isSuccessful) throw IllegalStateException(extractErrorDetail(resp.code, resp.body))
            val obj = parseJsonObject(resp.body) ?: throw IllegalStateException("Invalid task JSON.")
            val rawStatus = obj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val progress = obj["progress"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.let { (it * 100).toInt().coerceIn(0, 100) }
            JobPollResult(
                status = mapStatus(rawStatus),
                statusDetail = rawStatus.ifBlank { "Checking task" },
                providerProgressPercent = progress,
                videoUrl = extractVideoUrl(obj),
                errorMessage = obj["failure"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                queuePosition = (obj["queuePosition"] ?: obj["queue_position"])?.jsonPrimitive?.intOrNull,
                estimatedRemainingSeconds = (obj["estimatedRemainingSeconds"] ?: obj["eta_seconds"])?.jsonPrimitive?.intOrNull,
                renderingStatus = obj["failureCode"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                computeInfo = "",
            )
        }

    override fun extractVideoUrl(responseJson: JsonObject): String {
        val output = responseJson["output"]
        if (output is JsonArray && output.isNotEmpty()) {
            return output.first().jsonPrimitive.contentOrNull.orEmpty()
        }
        return responseJson["videoUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
    }

    override suspend fun cancelJob(apiBaseUrl: String, apiKey: String, remoteJobId: String): CancelJobOutcome {
        val resp = HttpExecutor.request("DELETE", "$apiBaseUrl/v1/tasks/$remoteJobId", buildAuthHeaders(apiKey))
            .getOrElse { return CancelJobOutcome.Failed(it.message ?: "Network error cancelling Runway task.") }
        return when {
            resp.isSuccessful || resp.code == 204 -> CancelJobOutcome.Confirmed("Runway task cancellation confirmed.")
            resp.code == 404 || resp.code == 405 -> CancelJobOutcome.Unavailable("Runway task could not be cancelled (HTTP ${resp.code}).")
            else -> CancelJobOutcome.Failed(extractErrorDetail(resp.code, resp.body))
        }
    }
}

/**
 * Official Luma Dream Machine API Adapter (https://api.lumalabs.ai).
 */
class LumaApiAdapter : FilmStudioProviderAdapter {
    override val providerType: ProviderType = ProviderType.LUMA
    private val defaultBase = "https://api.lumalabs.ai"

    override fun buildAuthHeaders(apiKey: String): Map<String, String> = mapOf(
        "Authorization" to "Bearer $apiKey",
    )

    override suspend fun verifyAuth(apiBaseUrl: String, apiKey: String): AuthCheckResult {
        val base = if (apiBaseUrl.contains("api.lumalabs.ai")) apiBaseUrl else defaultBase
        val resp = HttpExecutor.request("GET", "$base/dream-machine/v1/generations?limit=1", buildAuthHeaders(apiKey))
            .getOrElse { return AuthCheckResult(false, "Network Error", it.message ?: "Unable to reach Luma API") }
        return when {
            resp.isSuccessful -> AuthCheckResult(true, "Authorized (Luma Dream Machine)")
            resp.code == 401 || resp.code == 403 -> AuthCheckResult(false, "Invalid Key / Access Denied", extractErrorDetail(resp.code, resp.body))
            else -> AuthCheckResult(false, "HTTP ${resp.code}", extractErrorDetail(resp.code, resp.body))
        }
    }

    override suspend fun discover(websiteUrl: String, apiBaseUrl: String, apiKey: String): DiscoveryResult {
        val base = if (apiBaseUrl.contains("api.lumalabs.ai")) apiBaseUrl else defaultBase
        val auth = verifyAuth(base, apiKey)
        if (!auth.success) {
            return DiscoveryResult("Luma Labs", base, "", emptyList(), auth.errorMessage)
        }
        val models = listOf(
            FilmStudioModel(
                id = "ray-2",
                name = "Ray 2",
                version = "v1",
                providerName = "Luma Labs",
                providerType = ProviderType.LUMA,
                supportsTextToVideo = true,
                supportsImageToVideo = false,
                supportsFirstFrame = false,
                supportsLastFrame = false,
                maxReferenceImages = 0,
                supportedDurationsSeconds = listOf(5, 9),
                supportedResolutions = listOf("540p", "720p", "1080p"),
                supportedAspectRatios = listOf("16:9", "9:16", "1:1", "4:3", "3:4", "21:9"),
                supportedFps = listOf(24),
                supportedOutputFormats = listOf("mp4"),
                accountAccessStatus = "Verified via /dream-machine/v1/generations",
                endpointPath = "/dream-machine/v1/generations",
            ),
            FilmStudioModel(
                id = "ray-flash-2",
                name = "Ray Flash 2",
                version = "v1",
                providerName = "Luma Labs",
                providerType = ProviderType.LUMA,
                supportsTextToVideo = true,
                supportsImageToVideo = false,
                supportsFirstFrame = false,
                supportsLastFrame = false,
                maxReferenceImages = 0,
                supportedDurationsSeconds = listOf(5, 9),
                supportedResolutions = listOf("540p", "720p"),
                supportedAspectRatios = listOf("16:9", "9:16", "1:1"),
                supportedFps = listOf(24),
                supportedOutputFormats = listOf("mp4"),
                accountAccessStatus = "Verified via /dream-machine/v1/generations",
                endpointPath = "/dream-machine/v1/generations",
            ),
        )
        return DiscoveryResult(
            providerName = "Luma Labs",
            apiBaseUrl = base,
            rawCapabilitiesSummary = "Authenticated with Luma Dream Machine REST API.",
            models = models,
        )
    }

    override fun normalizeCapabilities(models: List<FilmStudioModel>): List<FilmStudioModel> = models

    override suspend fun encodeImageToDataUrl(context: Context, uriString: String): Result<String> =
        encodeUriAsDataUrl(context, uriString)

    override suspend fun submitJob(
        context: Context,
        apiBaseUrl: String,
        apiKey: String,
        model: FilmStudioModel,
        job: FilmStudioJob,
    ): Result<JobSubmissionResult> = runCatching {
        val body = buildJsonObject {
            put("prompt", job.prompt)
            put("model", model.id)
            if (job.resolution.isNotBlank()) put("resolution", job.resolution)
            if (job.aspectRatio.isNotBlank()) put("aspect_ratio", job.aspectRatio)
            job.durationSeconds?.let { put("duration", "${it}s") }
        }.toString()
        val resp = HttpExecutor.request("POST", "$apiBaseUrl/dream-machine/v1/generations", buildAuthHeaders(apiKey), body).getOrThrow()
        if (!resp.isSuccessful) throw IllegalStateException(extractErrorDetail(resp.code, resp.body))
        val obj = parseJsonObject(resp.body) ?: throw IllegalStateException("Invalid Luma response.")
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: throw IllegalStateException("Luma did not return a generation ID.")
        JobSubmissionResult(id, mapStatus(obj["state"]?.jsonPrimitive?.contentOrNull), "Queued on Luma Dream Machine")
    }

    override suspend fun pollStatus(apiBaseUrl: String, apiKey: String, remoteJobId: String): Result<JobPollResult> =
        runCatching {
            val resp = HttpExecutor.request("GET", "$apiBaseUrl/dream-machine/v1/generations/$remoteJobId", buildAuthHeaders(apiKey)).getOrThrow()
            if (!resp.isSuccessful) throw IllegalStateException(extractErrorDetail(resp.code, resp.body))
            val obj = parseJsonObject(resp.body) ?: throw IllegalStateException("Invalid Luma status JSON.")
            val state = obj["state"]?.jsonPrimitive?.contentOrNull.orEmpty()
            JobPollResult(
                status = mapStatus(state),
                statusDetail = state.ifBlank { "Polling" },
                videoUrl = extractVideoUrl(obj),
                errorMessage = obj["failure_reason"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                queuePosition = (obj["queue_position"] ?: obj["queuePosition"])?.jsonPrimitive?.intOrNull,
                estimatedRemainingSeconds = (obj["eta_seconds"] ?: obj["estimatedRemainingSeconds"])?.jsonPrimitive?.intOrNull,
                renderingStatus = obj["state"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                computeInfo = "",
            )
        }

    override fun extractVideoUrl(responseJson: JsonObject): String =
        (responseJson["assets"] as? JsonObject)?.get("video")?.jsonPrimitive?.contentOrNull.orEmpty()

    override suspend fun cancelJob(apiBaseUrl: String, apiKey: String, remoteJobId: String): CancelJobOutcome {
        val resp = HttpExecutor.request("DELETE", "$apiBaseUrl/dream-machine/v1/generations/$remoteJobId", buildAuthHeaders(apiKey))
            .getOrElse { return CancelJobOutcome.Failed(it.message ?: "Network error cancelling Luma generation.") }
        return when {
            resp.isSuccessful || resp.code == 204 -> CancelJobOutcome.Confirmed("Luma generation cancellation confirmed.")
            resp.code == 404 || resp.code == 405 -> CancelJobOutcome.Unavailable("Luma cancellation unavailable for this generation (HTTP ${resp.code}).")
            else -> CancelJobOutcome.Failed(extractErrorDetail(resp.code, resp.body))
        }
    }
}

/**
 * Generic official REST / OpenAPI-compatible video provider discovery adapter.
 * Never scrapes private HTML endpoints or fabricates models when none are returned.
 */
class OpenApiGenericVideoAdapter : FilmStudioProviderAdapter {
    override val providerType: ProviderType = ProviderType.OPENAI_COMPAT

    override fun buildAuthHeaders(apiKey: String): Map<String, String> = mapOf(
        "Authorization" to "Bearer $apiKey",
    )

    override suspend fun verifyAuth(apiBaseUrl: String, apiKey: String): AuthCheckResult {
        val resp = HttpExecutor.request("GET", "$apiBaseUrl/v1/models", buildAuthHeaders(apiKey))
            .getOrElse { return AuthCheckResult(false, "Unreachable", it.message ?: "Network error") }
        return when {
            resp.isSuccessful -> AuthCheckResult(true, "Authorized via /v1/models")
            resp.code == 401 || resp.code == 403 -> AuthCheckResult(false, "Unauthorized", extractErrorDetail(resp.code, resp.body))
            resp.code == 404 -> AuthCheckResult(false, "No Official /v1/models Endpoint", "This URL did not expose an official /v1/models REST endpoint (HTTP 404).")
            else -> AuthCheckResult(false, "HTTP ${resp.code}", extractErrorDetail(resp.code, resp.body))
        }
    }

    override suspend fun discover(websiteUrl: String, apiBaseUrl: String, apiKey: String): DiscoveryResult {
        val modelsResp = HttpExecutor.request("GET", "$apiBaseUrl/v1/models", buildAuthHeaders(apiKey))
            .getOrElse { return DiscoveryResult("", apiBaseUrl, "", emptyList(), it.message ?: "Connection failed") }
        if (!modelsResp.isSuccessful) {
            return DiscoveryResult("", apiBaseUrl, "", emptyList(), extractErrorDetail(modelsResp.code, modelsResp.body))
        }
        val json = parseJsonObject(modelsResp.body)
            ?: return DiscoveryResult("", apiBaseUrl, "", emptyList(), "Provider returned non-JSON response at /v1/models. Only official REST/OpenAPI endpoints are supported.")
        val dataArray = (json["data"] ?: json["models"]) as? JsonArray
            ?: return DiscoveryResult("", apiBaseUrl, "", emptyList(), "No models list found in /v1/models response.")

        val hostLabel = runCatching { java.net.URI(apiBaseUrl).host }.getOrNull() ?: "Official REST Provider"
        val parsed = parseModelsFromJson(dataArray, hostLabel, ProviderType.OPENAI_COMPAT)
        val videoModels = parsed.filter { m ->
            val idLower = "${m.id} ${m.name}".lowercase(Locale.US)
            idLower.contains("video") || idLower.contains("veo") || idLower.contains("sora") ||
                idLower.contains("kling") || idLower.contains("wan") || idLower.contains("ltx") ||
                idLower.contains("runway") || idLower.contains("ray") || idLower.contains("gen-") ||
                m.supportsImageToVideo || m.supportedDurationsSeconds.isNotEmpty()
        }
        if (videoModels.isEmpty()) {
            return DiscoveryResult(
                providerName = hostLabel,
                apiBaseUrl = apiBaseUrl,
                rawCapabilitiesSummary = "Connected to /v1/models (${parsed.size} total), but zero authorized video generation models were advertised.",
                models = emptyList(),
                errorMessage = "No authorized video generation models were reported by $apiBaseUrl/v1/models.",
            )
        }
        return DiscoveryResult(
            providerName = hostLabel,
            apiBaseUrl = apiBaseUrl,
            rawCapabilitiesSummary = "Discovered ${videoModels.size} video model(s) from /v1/models.",
            models = videoModels,
        )
    }

    override fun normalizeCapabilities(models: List<FilmStudioModel>): List<FilmStudioModel> = models

    override suspend fun encodeImageToDataUrl(context: Context, uriString: String): Result<String> =
        encodeUriAsDataUrl(context, uriString)

    override suspend fun submitJob(
        context: Context,
        apiBaseUrl: String,
        apiKey: String,
        model: FilmStudioModel,
        job: FilmStudioJob,
    ): Result<JobSubmissionResult> = runCatching {
        val body = buildJsonObject {
            put("model", model.id)
            put("prompt", job.prompt)
            if (job.negativePrompt.isNotBlank()) put("negative_prompt", job.negativePrompt)
            job.seed?.let { put("seed", it) }
            job.durationSeconds?.let { put("duration", it) }
            if (job.resolution.isNotBlank()) put("resolution", job.resolution)
            if (job.aspectRatio.isNotBlank()) put("aspect_ratio", job.aspectRatio)
            job.fps?.let { put("fps", it) }
            if (job.firstFrameUri != null) {
                put("image", encodeImageToDataUrl(context, job.firstFrameUri).getOrThrow())
            }
            if (job.lastFrameUri != null) {
                put("last_frame", encodeImageToDataUrl(context, job.lastFrameUri).getOrThrow())
            }
        }.toString()
        val resp = HttpExecutor.request("POST", "$apiBaseUrl${model.endpointPath.ifBlank { "/v1/videos" }}", buildAuthHeaders(apiKey), body).getOrThrow()
        if (!resp.isSuccessful) throw IllegalStateException(extractErrorDetail(resp.code, resp.body))
        val obj = parseJsonObject(resp.body) ?: throw IllegalStateException("Invalid JSON response from video endpoint.")
        val id = obj["id"]?.jsonPrimitive?.contentOrNull
            ?: obj["job_id"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("Provider did not return a job ID.")
        JobSubmissionResult(id, mapStatus(obj["status"]?.jsonPrimitive?.contentOrNull), "Job accepted", extractVideoUrl(obj))
    }

    override suspend fun pollStatus(apiBaseUrl: String, apiKey: String, remoteJobId: String): Result<JobPollResult> =
        runCatching {
            val resp = HttpExecutor.request("GET", "$apiBaseUrl/v1/videos/$remoteJobId", buildAuthHeaders(apiKey)).getOrThrow()
            if (!resp.isSuccessful) throw IllegalStateException(extractErrorDetail(resp.code, resp.body))
            val obj = parseJsonObject(resp.body) ?: throw IllegalStateException("Invalid job status JSON.")
            JobPollResult(
                status = mapStatus(obj["status"]?.jsonPrimitive?.contentOrNull),
                statusDetail = obj["status"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                providerProgressPercent = obj["progress"]?.jsonPrimitive?.intOrNull,
                videoUrl = extractVideoUrl(obj),
                errorMessage = obj["error"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                queuePosition = (obj["queue_position"] ?: obj["queuePosition"])?.jsonPrimitive?.intOrNull,
                estimatedRemainingSeconds = (obj["eta_seconds"] ?: obj["estimatedRemainingSeconds"])?.jsonPrimitive?.intOrNull,
                renderingStatus = (obj["rendering_status"] ?: obj["stage"])?.jsonPrimitive?.contentOrNull.orEmpty(),
                computeInfo = (obj["compute_info"] ?: obj["gpu"] ?: obj["engine"])?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }

    override fun extractVideoUrl(responseJson: JsonObject): String =
        responseJson["video_url"]?.jsonPrimitive?.contentOrNull
            ?: responseJson["url"]?.jsonPrimitive?.contentOrNull
            ?: responseJson["output_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
}

private fun parseModelsFromJson(array: JsonArray?, providerName: String, type: ProviderType): List<FilmStudioModel> {
    if (array == null) return emptyList()
    return array.mapNotNull { elem: JsonElement ->
        val obj = elem as? JsonObject ?: return@mapNotNull null
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: id
        val version = obj["version"]?.jsonPrimitive?.contentOrNull ?: "API"
        val caps = obj["capabilities"] as? JsonObject
        val durations = parseIntList(obj["supportedDurationsSeconds"] ?: caps?.get("durations"))
        val resolutions = parseStringList(obj["supportedResolutions"] ?: caps?.get("resolutions"))
        val ratios = parseStringList(obj["supportedAspectRatios"] ?: caps?.get("aspectRatios"))
        val fpsList = parseIntList(obj["supportedFps"] ?: caps?.get("fps"))
        val formats = parseStringList(obj["supportedOutputFormats"] ?: caps?.get("formats"))
        FilmStudioModel(
            id = id,
            name = name,
            version = version,
            providerName = providerName,
            providerType = type,
            supportsTextToVideo = (obj["supportsTextToVideo"] ?: caps?.get("textToVideo"))?.jsonPrimitive?.booleanOrNull ?: true,
            supportsImageToVideo = (obj["supportsImageToVideo"] ?: caps?.get("imageToVideo"))?.jsonPrimitive?.booleanOrNull ?: false,
            supportsFirstFrame = (obj["supportsFirstFrame"] ?: caps?.get("firstFrame"))?.jsonPrimitive?.booleanOrNull ?: false,
            supportsLastFrame = (obj["supportsLastFrame"] ?: caps?.get("lastFrame"))?.jsonPrimitive?.booleanOrNull ?: false,
            maxReferenceImages = (obj["maxReferenceImages"] ?: caps?.get("maxReferenceImages"))?.jsonPrimitive?.intOrNull ?: 0,
            supportedDurationsSeconds = durations,
            supportedResolutions = resolutions,
            supportedAspectRatios = ratios,
            supportedFps = fpsList,
            supportedOutputFormats = formats,
            supportsNegativePrompt = (obj["supportsNegativePrompt"] ?: caps?.get("negativePrompt"))?.jsonPrimitive?.booleanOrNull ?: false,
            supportsSeed = (obj["supportsSeed"] ?: caps?.get("seed"))?.jsonPrimitive?.booleanOrNull ?: false,
            accountAccessStatus = obj["accessStatus"]?.jsonPrimitive?.contentOrNull ?: "Authorized",
            endpointPath = obj["endpointPath"]?.jsonPrimitive?.contentOrNull ?: "/v1/videos",
            description = (obj["description"] ?: caps?.get("description"))?.jsonPrimitive?.contentOrNull.orEmpty(),
            category = (obj["category"] ?: caps?.get("category"))?.jsonPrimitive?.contentOrNull.orEmpty(),
            supportedImageFormats = parseStringList(obj["supportedImageFormats"] ?: caps?.get("imageFormats")),
            maxFileSizeMb = (obj["maxFileSizeMb"] ?: caps?.get("maxFileSizeMb"))?.jsonPrimitive?.intOrNull,
            availabilityStatus = obj["availabilityStatus"]?.jsonPrimitive?.contentOrNull ?: "Available",
            authRequired = true,
        )
    }
}

private fun parseIntList(element: JsonElement?): List<Int> =
    (element as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull } ?: emptyList()

private fun parseStringList(element: JsonElement?): List<String> =
    (element as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull?.takeIf { s -> s.isNotBlank() } } ?: emptyList()

private fun mapStatus(raw: String?): FilmStudioJobStatus = when (raw?.uppercase(Locale.US)) {
    "PENDING", "QUEUED", "WAITING", "SUBMITTED" -> FilmStudioJobStatus.QUEUED
    "RUNNING", "PROCESSING", "DREAMING", "IN_PROGRESS", "THROTTLED" -> FilmStudioJobStatus.PROCESSING
    "SUCCEEDED", "COMPLETED", "DONE", "READY" -> FilmStudioJobStatus.COMPLETED
    "CANCELLED", "CANCELED" -> FilmStudioJobStatus.CANCELLED
    "FAILED", "ERROR" -> FilmStudioJobStatus.FAILED
    else -> FilmStudioJobStatus.PROCESSING
}
