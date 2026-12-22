package com.lufash.ai.filmstudio.network

import android.content.Context
import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.filmstudio.model.FeatureClassification
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.LiveScanState
import com.lufash.ai.filmstudio.model.NativeIntegrationPhase
import com.lufash.ai.filmstudio.model.ProviderConnection
import com.lufash.ai.filmstudio.model.ProviderType
import com.lufash.ai.filmstudio.model.ScanStageState
import com.lufash.ai.filmstudio.model.ScanStageStatus
import com.lufash.ai.filmstudio.model.WebsiteAuthVerificationState
import com.lufash.ai.filmstudio.model.WebsiteCompatibilityReport
import com.lufash.ai.filmstudio.model.WebsiteConnectionRecord
import com.lufash.ai.filmstudio.model.WebsiteIntegrationMethod
import com.lufash.ai.filmstudio.model.WebsiteModelCapability
import com.lufash.ai.filmstudio.model.WebsiteScanDiff
import com.lufash.ai.filmstudio.model.WebsiteScanErrorType
import com.lufash.ai.filmstudio.model.defaultScanStages
import com.lufash.ai.filmstudio.security.SecureCredentialStore
import com.lufash.ai.network.OnlineConnectivityMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

sealed interface ScanOutcome {
    data class Success(
        val record: WebsiteConnectionRecord,
        val connection: ProviderConnection,
        val models: List<FilmStudioModel>,
        val diff: WebsiteScanDiff? = null,
    ) : ScanOutcome

    data class Failure(
        val failedStageOrder: Int,
        val errorType: WebsiteScanErrorType,
        val reason: String,
        val pagesAnalyzed: Int = 0,
        val scanErrors: Int = 1,
    ) : ScanOutcome
}

/**
 * Pure Public Website Scanner & Native Studio Recreation Engine.
 * Works with Website URL + exact case-preserved Username (no passwords, no API tokens, no WebView/browser).
 * Never fakes reachability, never invents unavailable models/features, and never reports fabricated percentages.
 */
object WebsiteScanner {

    private val safeJson = Json { ignoreUnknownKeys = true; isLenient = true }
    private const val MAX_ADDITIONAL_PUBLIC_PAGES = 5

    suspend fun runWebsiteScan(
        context: Context,
        rawWebsiteUrl: String,
        exactUsername: String,
        store: SecureCredentialStore,
        previousRecord: WebsiteConnectionRecord? = null,
        previousModels: List<FilmStudioModel> = emptyList(),
        onStagesUpdated: (List<ScanStageState>) -> Unit,
        onProgressUpdate: (LiveScanState) -> Unit = {},
    ): ScanOutcome {
        val stages = defaultScanStages().toMutableList()
        val scanStartedAt = System.currentTimeMillis()
        var pagesAnalyzed = 0
        var modulesDiscovered = 0
        var modelsDiscovered = 0
        var featuresRecreated = 0
        var unsupportedFeatures = 0
        var scanErrors = 0
        var currentLabel = "Starting website verification…"

        fun emitProgress(isRunning: Boolean = true, label: String = currentLabel, completedAt: Long = 0L) {
            currentLabel = label
            onProgressUpdate(
                LiveScanState(
                    isScanning = isRunning,
                    startedAtMillis = scanStartedAt,
                    completedAtMillis = completedAt,
                    pagesAnalyzedCount = pagesAnalyzed,
                    modulesDiscoveredCount = modulesDiscovered,
                    modelsDiscoveredCount = modelsDiscovered,
                    featuresRecreatedCount = featuresRecreated,
                    unsupportedFeaturesCount = unsupportedFeatures,
                    scanErrorCount = scanErrors,
                    currentStageLabel = currentLabel,
                    cancelRequested = false,
                )
            )
        }

        fun mark(order: Int, status: ScanStageStatus, detail: String = "") {
            val idx = order - 1
            if (idx in stages.indices) {
                stages[idx] = stages[idx].copy(status = status, detail = detail)
                onStagesUpdated(stages.toList())
            }
            if (status == ScanStageStatus.PROCESSING) {
                emitProgress(label = stages.getOrNull(idx)?.title ?: currentLabel)
            }
        }

        // Stage 1: Validate Website URL & exact username
        mark(1, ScanStageStatus.PROCESSING, "Validating HTTPS URL format & host safety")
        val urlCheck = UrlSecurityValidator.validateHttpsUrl(rawWebsiteUrl)
        if (urlCheck is UrlValidationResult.Invalid) {
            scanErrors += 1
            mark(1, ScanStageStatus.FAILED, urlCheck.reason)
            emitProgress(isRunning = false, label = "Invalid website URL", completedAt = System.currentTimeMillis())
            return ScanOutcome.Failure(1, WebsiteScanErrorType.INVALID_URL, urlCheck.reason, pagesAnalyzed, scanErrors)
        }
        val validUrl = urlCheck as UrlValidationResult.Valid

        // Preserve exact spelling & case — only reject blank or control characters
        if (exactUsername.isBlank()) {
            val msg = "Enter your existing website username (exact spelling and uppercase/lowercase preserved)."
            scanErrors += 1
            mark(1, ScanStageStatus.FAILED, msg)
            emitProgress(isRunning = false, label = "Missing username", completedAt = System.currentTimeMillis())
            return ScanOutcome.Failure(1, WebsiteScanErrorType.INVALID_USERNAME, msg, pagesAnalyzed, scanErrors)
        }
        if (exactUsername.any { it.isISOControl() }) {
            val msg = "Username contains invalid control characters."
            scanErrors += 1
            mark(1, ScanStageStatus.FAILED, msg)
            emitProgress(isRunning = false, label = "Invalid username", completedAt = System.currentTimeMillis())
            return ScanOutcome.Failure(1, WebsiteScanErrorType.INVALID_USERNAME, msg, pagesAnalyzed, scanErrors)
        }
        mark(1, ScanStageStatus.COMPLETED, "Target: ${validUrl.host} · Account: $exactUsername")

        // Stage 2: Verify active device internet connectivity (Wi-Fi / 4G / 5G)
        mark(2, ScanStageStatus.PROCESSING, "Checking active Wi-Fi / mobile data connection")
        if (!OnlineConnectivityMonitor.hasActiveInternet(context)) {
            val msg = "No active internet connection detected. Turn on Wi-Fi or mobile data (4G/5G) and try again."
            scanErrors += 1
            mark(2, ScanStageStatus.FAILED, msg)
            emitProgress(isRunning = false, label = "No internet connection", completedAt = System.currentTimeMillis())
            return ScanOutcome.Failure(2, WebsiteScanErrorType.NO_INTERNET, msg, pagesAnalyzed, scanErrors)
        }
        mark(2, ScanStageStatus.COMPLETED, "Internet connected")

        // Stage 3: Public DNS resolution & SSRF safety check
        mark(3, ScanStageStatus.PROCESSING, "Resolving public DNS for ${validUrl.host}")
        val dnsError = withContext(Dispatchers.IO) {
            UrlSecurityValidator.verifyPublicHostResolution(validUrl.host)
        }
        if (dnsError != null) {
            scanErrors += 1
            mark(3, ScanStageStatus.FAILED, dnsError)
            emitProgress(isRunning = false, label = "DNS verification failed", completedAt = System.currentTimeMillis())
            return ScanOutcome.Failure(3, WebsiteScanErrorType.WEBSITE_UNAVAILABLE, dnsError, pagesAnalyzed, scanErrors)
        }
        mark(3, ScanStageStatus.COMPLETED, "Public host verified")

        // Stage 4: Connect via HTTPS & follow safe redirects
        mark(4, ScanStageStatus.PROCESSING, "Opening HTTPS connection & following safe redirects")
        val pageResult = HttpExecutor.request(
            method = "GET",
            urlString = validUrl.fullUrl,
            accept = "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.5",
        )
        val pageResponse = pageResult.getOrElse { err ->
            val (type, message) = classifyNetworkError(err, validUrl.host)
            scanErrors += 1
            mark(4, ScanStageStatus.FAILED, message)
            emitProgress(isRunning = false, label = type.title, completedAt = System.currentTimeMillis())
            return ScanOutcome.Failure(4, type, message, pagesAnalyzed, scanErrors)
        }
        val finalHost = runCatching { java.net.URI(pageResponse.finalUrl).host }
            .getOrNull()
            .orEmpty()
            .ifBlank { validUrl.host }
        val redirectInfo = if (pageResponse.redirectChain.isNotEmpty()) {
            "Redirected (${pageResponse.redirectChain.size}) → $finalHost"
        } else {
            "HTTP ${pageResponse.code} from $finalHost"
        }
        mark(4, ScanStageStatus.COMPLETED, redirectInfo)

        // Stage 5: Check robots.txt politely (never crawl restricted paths)
        mark(5, ScanStageStatus.PROCESSING, "Checking public scanning rules (robots.txt)")
        val baseOrigin = runCatching {
            val u = java.net.URI(pageResponse.finalUrl)
            "https://${u.host}${if (u.port != -1 && u.port != 443) ":${u.port}" else ""}"
        }.getOrDefault(validUrl.normalizedBaseUrl)
        val robotsBlocks = checkRobotsDisallowRoot(baseOrigin)
        mark(
            5,
            ScanStageStatus.COMPLETED,
            if (robotsBlocks) "Automated crawling restricted by robots.txt" else "Public inspection permitted",
        )

        // Stage 6: Probe public OpenAPI / Swagger / AI plugin manifest AND official OAuth 2.1 + MCP execution workflows
        mark(6, ScanStageStatus.PROCESSING, "Checking OpenAPI spec & official OAuth 2.1 / MCP workflows")
        val (openApiUrl, openApiModels) = probePublicOpenApi(baseOrigin)
        val executionWorkflow = McpWorkflowDiscovery.discover(baseOrigin, pageResponse.body)
        modelsDiscovered = openApiModels.size
        emitProgress(
            label = when {
                executionWorkflow.supportsAuthorizedExecution -> "Official OAuth 2.1 + MCP workflow detected!"
                openApiModels.isNotEmpty() -> "Found $modelsDiscovered public spec model(s)"
                else -> "No official OAuth/MCP execution endpoint advertised"
            },
        )
        mark(
            6,
            ScanStageStatus.COMPLETED,
            buildString {
                if (executionWorkflow.supportsAuthorizedExecution) {
                    append("Authorized MCP + OAuth 2.1 workflow found")
                } else {
                    append("No official OAuth/MCP workflow found")
                }
                if (openApiModels.isNotEmpty()) append(" · ${openApiModels.size} spec model(s)")
            },
        )

        currentCoroutineContext().ensureActive()
        val analyzedPages = mutableListOf(pageResponse.finalUrl)
        pagesAnalyzed = analyzedPages.size
        emitProgress(label = "Analyzed home page: $finalHost")

        // Stage 7: Analyze real HTML metadata & crawl up to 5 permitted public pages
        mark(7, ScanStageStatus.PROCESSING, "Crawling accessible public pages & discovering modules")
        val combinedBody = StringBuilder(pageResponse.body)
        val homeReport = WebsiteHtmlAnalyzer.analyzePublicWebsiteResponse(
            originalUrl = validUrl.fullUrl,
            finalUrl = pageResponse.finalUrl,
            redirectChain = pageResponse.redirectChain,
            statusCode = pageResponse.code,
            headers = pageResponse.headers,
            body = pageResponse.body,
            contentType = pageResponse.contentType,
            openApiSpecUrl = openApiUrl,
            openApiModels = openApiModels,
            robotsBlocksScan = robotsBlocks,
        )

        val integrationErrors = mutableListOf<String>()
        if (!robotsBlocks && !homeReport.botProtectionDetected) {
            val candidatePages = (homeReport.publicPagesFound + homeReport.documentationUrls)
                .distinct()
                .filter { candidate ->
                    val candidateHost = runCatching { java.net.URI(candidate).host }.getOrNull().orEmpty()
                    candidate != pageResponse.finalUrl &&
                        UrlSecurityValidator.isSameSiteOrSubdomain(finalHost, candidateHost) &&
                        candidate.startsWith("https://", ignoreCase = true)
                }
                .take(MAX_ADDITIONAL_PUBLIC_PAGES)

            for (subUrl in candidatePages) {
                currentCoroutineContext().ensureActive()
                val shortName = subUrl.removePrefix("https://").take(42)
                emitProgress(label = "Inspecting $shortName…")
                val subResp = HttpExecutor.request(
                    method = "GET",
                    urlString = subUrl,
                    accept = "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.5",
                )
                subResp.onSuccess { ok ->
                    if (ok.isSuccessful) {
                        analyzedPages.add(ok.finalUrl)
                        pagesAnalyzed = analyzedPages.size
                        // Keep combined HTML bounded so memory stays light while still scanning subpage capabilities
                        if (combinedBody.length < 400_000 && ok.body.isNotBlank()) {
                            combinedBody.append('\n').append(ok.body.take(80_000))
                        }
                        emitProgress(label = "Analyzed $shortName")
                    } else {
                        scanErrors += 1
                        integrationErrors.add("HTTP ${ok.code} on $shortName")
                        emitProgress(label = "HTTP ${ok.code} on $shortName")
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    scanErrors += 1
                    integrationErrors.add("Could not inspect $shortName: ${err.message ?: "Request failed"}")
                    emitProgress(label = "Error on $shortName")
                }
            }
        }

        val initialReport: WebsiteCompatibilityReport = WebsiteHtmlAnalyzer.analyzePublicWebsiteResponse(
            originalUrl = validUrl.fullUrl,
            finalUrl = pageResponse.finalUrl,
            redirectChain = pageResponse.redirectChain,
            statusCode = pageResponse.code,
            headers = pageResponse.headers,
            body = combinedBody.toString(),
            contentType = pageResponse.contentType,
            openApiSpecUrl = openApiUrl,
            openApiModels = openApiModels,
            robotsBlocksScan = robotsBlocks,
        ).copy(
            websiteName = homeReport.websiteName,
            websiteDescription = homeReport.websiteDescription,
        )

        val universalProfile = UniversalFeatureRegistryEngine.buildProfile(
            report = initialReport,
            headers = pageResponse.headers,
            homeBody = pageResponse.body,
            analyzedPages = analyzedPages,
            integrationErrors = integrationErrors,
        )

        modulesDiscovered = universalProfile.featureRegistry.size
        modelsDiscovered = initialReport.models.size
        featuresRecreated = universalProfile.featureRegistry.count {
            it.classification == FeatureClassification.FULLY_INTEGRATABLE ||
                it.classification == FeatureClassification.PARTIALLY_SUPPORTED
        }
        unsupportedFeatures = universalProfile.unsupportedCount + universalProfile.browserOnlyCount + universalProfile.authRequiredCount

        emitProgress(label = "Discovered $modulesDiscovered module(s) · $modelsDiscovered model(s)")
        mark(
            7,
            ScanStageStatus.COMPLETED,
            "${initialReport.websiteName} · $pagesAnalyzed page(s) · $modulesDiscovered module(s)",
        )

        // Stage 8: Recreate native spec-only model catalog & compute diff against previous scan
        mark(8, ScanStageStatus.PROCESSING, "Recreating native studio profile & comparing previous scan")
        val isSameSite = previousRecord != null &&
            UrlSecurityValidator.isSameSiteOrSubdomain(previousRecord.host, initialReport.host)
        val previousReport = if (isSameSite) previousRecord?.latestReport else null
        val diff = WebsiteHtmlAnalyzer.computeScanDiff(previousReport, initialReport)

        val specModels = initialReport.models.map { cap ->
            FilmStudioModel(
                id = cap.id,
                name = cap.name,
                version = "Public Spec",
                providerName = initialReport.websiteName,
                providerType = ProviderType.PUBLIC_SCANNER,
                supportsTextToVideo = cap.supportsTextToVideo ?: true,
                supportsImageToVideo = cap.supportsImageToVideo ?: false,
                supportsFirstFrame = cap.supportsFirstFrame ?: false,
                supportsLastFrame = cap.supportsLastFrame ?: false,
                maxReferenceImages = cap.maxReferenceImages ?: 0,
                supportedDurationsSeconds = cap.supportedDurationsSeconds,
                supportedResolutions = cap.supportedResolutions,
                supportedAspectRatios = cap.supportedAspectRatios,
                supportedImageFormats = cap.supportedImageFormats,
                maxFileSizeMb = cap.maxFileSizeMb,
                description = cap.notes,
                accountAccessStatus = "Public Spec (Execution Unavailable)",
                availabilityStatus = "Unavailable (No Backend)",
                authRequired = true,
            )
        }

        modelsDiscovered = specModels.size
        val modelCatalogDiff = WebsiteHtmlAnalyzer.computeModelCatalogDiff(
            previousModels = if (isSameSite) previousModels else emptyList(),
            currentModels = specModels,
            comparedAgainstMillis = if (isSameSite) previousRecord?.lastScanMillis ?: 0L else 0L,
        )

        val integrationMethod = WebsiteIntegrationMethod.NO_AUTHORIZED_API
        val integrationPhase = when {
            specModels.isNotEmpty() -> NativeIntegrationPhase.MODELS_DISCOVERED
            featuresRecreated > 0 -> NativeIntegrationPhase.PARTIALLY_INTEGRATED
            else -> NativeIntegrationPhase.API_INTEGRATION_REQUIRED
        }

        val finalAuthState = initialReport.authVerificationState
        val finalReport = initialReport.copy(
            authVerificationState = finalAuthState,
            integrationMethod = integrationMethod,
            scanSummary = when {
                executionWorkflow.supportsAuthorizedExecution ->
                    "Official OAuth 2.1 + MCP execution workflow discovered at ${executionWorkflow.resourceUrl}. Tap Authorize Execution Session to load your real models, check credits, and generate videos inside Lufash AI — no password, API key, or external dashboard needed."
                specModels.isNotEmpty() ->
                    "Scanned $pagesAnalyzed public page(s) and discovered ${specModels.size} model spec(s) plus $modulesDiscovered module(s). ${executionWorkflow.missingRequirement}"
                featuresRecreated > 0 ->
                    "Scanned $pagesAnalyzed public page(s) and recreated $featuresRecreated module(s) inside Lufash AI. ${executionWorkflow.missingRequirement}"
                initialReport.botProtectionDetected ->
                    "The site returned bot protection / access restrictions. Public scan stopped politely without bypassing controls."
                else -> initialReport.scanSummary
            },
        )

        val record = WebsiteConnectionRecord(
            websiteUrl = validUrl.fullUrl,
            resolvedUrl = finalReport.resolvedUrl,
            host = finalReport.host,
            websiteName = finalReport.websiteName,
            username = exactUsername, // Strictly case-preserved
            integrationMethod = integrationMethod,
            authState = finalAuthState,
            lastScanMillis = finalReport.scanTimestampMillis,
            latestReport = finalReport,
            previousReport = previousReport,
            lastDiff = diff,
            importedFeatureIds = if (isSameSite) previousRecord?.importedFeatureIds.orEmpty() else emptyList(),
            sessionVerifiedAtMillis = 0L,
            universalProfile = universalProfile,
            integrationPhase = integrationPhase,
            modelCatalogDiff = modelCatalogDiff,
            discoveredModelCount = specModels.size,
            executionWorkflow = executionWorkflow,
        )

        val connectionRecord = ProviderConnection(
            websiteUrl = record.resolvedUrl,
            proxyUrl = "",
            providerName = finalReport.websiteName,
            providerType = ProviderType.PUBLIC_SCANNER,
            apiBaseUrl = baseOrigin,
            health = ConnectionHealth.ISSUE,
            authStatus = "Public Scan Complete · Execution Unavailable",
            lastSuccessfulScanMillis = record.lastScanMillis,
            modelCount = specModels.size,
            lastErrorMessage = finalReport.scanSummary,
            apiKeyHint = "",
        )

        store.saveWebsiteConnectionRecord(record)
        store.saveConnection(connectionRecord)
        store.saveDiscoveredModels(specModels)

        val doneAt = System.currentTimeMillis()
        mark(
            8,
            ScanStageStatus.COMPLETED,
            when {
                modelCatalogDiff?.hasChanges == true -> "Native studio updated · catalog changes detected"
                specModels.isNotEmpty() -> "Recreated natively · ${specModels.size} spec model(s) · backend unavailable"
                else -> "Scan complete · $featuresRecreated recreated · $unsupportedFeatures unavailable"
            },
        )
        emitProgress(
            isRunning = false,
            label = "Scan complete ($pagesAnalyzed page(s), $modulesDiscovered module(s))",
            completedAt = doneAt,
        )

        return ScanOutcome.Success(
            record = record,
            connection = connectionRecord,
            models = specModels,
            diff = diff,
        )
    }

    private suspend fun checkRobotsDisallowRoot(baseOrigin: String): Boolean {
        val resp = HttpExecutor.request(
            method = "GET",
            urlString = "$baseOrigin/robots.txt",
            accept = "text/plain",
        ).getOrNull() ?: return false
        if (!resp.isSuccessful || resp.body.isBlank()) return false
        var appliesToAll = false
        for (rawLine in resp.body.lineSequence().take(120)) {
            val line = rawLine.substringBefore('#').trim().lowercase(Locale.US)
            if (line.startsWith("user-agent:")) {
                val agent = line.removePrefix("user-agent:").trim()
                appliesToAll = (agent == "*")
            } else if (appliesToAll && line == "disallow: /") {
                return true
            }
        }
        return false
    }

    private suspend fun probePublicOpenApi(baseOrigin: String): Pair<String, List<WebsiteModelCapability>> {
        val candidates = listOf(
            "$baseOrigin/openapi.json",
            "$baseOrigin/swagger.json",
            "$baseOrigin/.well-known/ai-plugin.json",
        )
        for (candidate in candidates) {
            val resp = HttpExecutor.request("GET", candidate, accept = "application/json").getOrNull() ?: continue
            if (!resp.isSuccessful || !resp.contentType.contains("json", ignoreCase = true)) continue
            val obj = runCatching { safeJson.parseToJsonElement(resp.body) as? JsonObject }.getOrNull() ?: continue
            val modelsArray = obj["models"] as? JsonArray
            val parsed = modelsArray?.mapNotNull { el ->
                val mo = el as? JsonObject ?: return@mapNotNull null
                val id = mo["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val name = mo["name"]?.jsonPrimitive?.contentOrNull ?: id
                WebsiteModelCapability(
                    id = id,
                    name = name,
                    isVerifiedFromPublicSpec = true,
                    supportsTextToVideo = mo["supportsTextToVideo"]?.jsonPrimitive?.booleanOrNull,
                    supportsImageToVideo = mo["supportsImageToVideo"]?.jsonPrimitive?.booleanOrNull,
                    supportsFirstFrame = mo["supportsFirstFrame"]?.jsonPrimitive?.booleanOrNull,
                    supportsLastFrame = mo["supportsLastFrame"]?.jsonPrimitive?.booleanOrNull,
                    maxReferenceImages = mo["maxReferenceImages"]?.jsonPrimitive?.intOrNull,
                    notes = mo["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                )
            }.orEmpty()
            return candidate to parsed
        }
        return "" to emptyList()
    }

    private fun classifyNetworkError(err: Throwable, host: String): Pair<WebsiteScanErrorType, String> = when (err) {
        is SecurityException -> WebsiteScanErrorType.SCANNING_BLOCKED to (err.message ?: "Blocked unsafe host or redirect.")
        is SocketTimeoutException -> WebsiteScanErrorType.SERVER_TIMEOUT to "Connection to $host timed out. Check your internet connection or try again."
        is UnknownHostException -> WebsiteScanErrorType.WEBSITE_UNAVAILABLE to "Could not reach $host. Check the website link spelling and internet connection."
        is SSLException -> WebsiteScanErrorType.WEBSITE_UNAVAILABLE to "Secure HTTPS certificate check failed for $host. Connection stopped for safety."
        else -> WebsiteScanErrorType.WEBSITE_UNAVAILABLE to (err.message ?: "Unable to connect to $host over the internet.")
    }
}
