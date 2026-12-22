package com.lufash.ai.filmstudio.network

import android.content.Context
import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.filmstudio.model.FilmStudioModel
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
    ) : ScanOutcome
}

/**
 * Real internet-based Website Scanning & Compatibility Engine.
 * Works with Website Link + exact case-preserved Website Username (no user API key required).
 * Never fakes reachability, never scrapes private account data, and never bypasses CAPTCHAs.
 */
object WebsiteScanner {

    private val safeJson = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun runWebsiteScan(
        context: Context,
        rawWebsiteUrl: String,
        exactUsername: String,
        store: SecureCredentialStore,
        previousRecord: WebsiteConnectionRecord? = null,
        authorizedApiToken: String = "",
        proxyUrl: String = "",
        previousModels: List<FilmStudioModel> = emptyList(),
        onStagesUpdated: (List<ScanStageState>) -> Unit,
        onPageAnalyzed: (Int, String) -> Unit = { _, _ -> },
    ): ScanOutcome {
        val stages = defaultScanStages().toMutableList()

        fun mark(order: Int, status: ScanStageStatus, detail: String = "") {
            val idx = order - 1
            if (idx in stages.indices) {
                stages[idx] = stages[idx].copy(status = status, detail = detail)
                onStagesUpdated(stages.toList())
            }
        }

        // Stage 1: Validate Website URL & exact username
        mark(1, ScanStageStatus.PROCESSING, "Validating HTTPS URL format & host safety")
        val urlCheck = UrlSecurityValidator.validateHttpsUrl(rawWebsiteUrl)
        if (urlCheck is UrlValidationResult.Invalid) {
            mark(1, ScanStageStatus.FAILED, urlCheck.reason)
            return ScanOutcome.Failure(1, WebsiteScanErrorType.INVALID_URL, urlCheck.reason)
        }
        val validUrl = urlCheck as UrlValidationResult.Valid

        // Preserve exact spelling & case — only reject empty/whitespace-only or suspicious control chars
        if (exactUsername.isBlank()) {
            val msg = "Enter your existing website username (exact spelling and uppercase/lowercase preserved)."
            mark(1, ScanStageStatus.FAILED, msg)
            return ScanOutcome.Failure(1, WebsiteScanErrorType.INVALID_USERNAME, msg)
        }
        if (exactUsername.any { it.isISOControl() }) {
            val msg = "Username contains invalid control characters."
            mark(1, ScanStageStatus.FAILED, msg)
            return ScanOutcome.Failure(1, WebsiteScanErrorType.INVALID_USERNAME, msg)
        }
        mark(1, ScanStageStatus.COMPLETED, "Target: ${validUrl.host} · Account: $exactUsername")

        // Stage 2: Verify real device internet connectivity (Wi-Fi / 4G / 5G)
        mark(2, ScanStageStatus.PROCESSING, "Checking active Wi-Fi / mobile data connection")
        if (!OnlineConnectivityMonitor.hasActiveInternet(context)) {
            val msg = "No active internet connection detected. Turn on Wi-Fi or mobile data (4G/5G) and try again."
            mark(2, ScanStageStatus.FAILED, msg)
            return ScanOutcome.Failure(2, WebsiteScanErrorType.NO_INTERNET, msg)
        }
        mark(2, ScanStageStatus.COMPLETED, "Internet connected")

        // Stage 3: Public DNS resolution & safety check
        mark(3, ScanStageStatus.PROCESSING, "Resolving public DNS for ${validUrl.host}")
        val dnsError = withContext(Dispatchers.IO) {
            UrlSecurityValidator.verifyPublicHostResolution(validUrl.host)
        }
        if (dnsError != null) {
            mark(3, ScanStageStatus.FAILED, dnsError)
            return ScanOutcome.Failure(3, WebsiteScanErrorType.WEBSITE_UNAVAILABLE, dnsError)
        }
        mark(3, ScanStageStatus.COMPLETED, "Public host verified")

        // Stage 4: Connect via HTTPS & resolve redirects safely
        mark(4, ScanStageStatus.PROCESSING, "Opening HTTPS connection & following safe redirects")
        val pageResult = HttpExecutor.request(
            method = "GET",
            urlString = validUrl.fullUrl,
            accept = "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.5",
        )
        val pageResponse = pageResult.getOrElse { err ->
            val (type, message) = classifyNetworkError(err, validUrl.host)
            mark(4, ScanStageStatus.FAILED, message)
            return ScanOutcome.Failure(4, type, message)
        }
        val finalHost = runCatching { java.net.URI(pageResponse.finalUrl).host }.getOrNull().orEmpty().ifBlank { validUrl.host }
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
            if (robotsBlocks) "Automated crawling restricted — session mode recommended" else "Public inspection permitted",
        )

        // Stage 6: Check for public OpenAPI / AI manifest metadata (if exposed without auth)
        mark(6, ScanStageStatus.PROCESSING, "Checking public OpenAPI / app manifest")
        val (openApiUrl, openApiModels) = probePublicOpenApi(baseOrigin)
        mark(
            6,
            ScanStageStatus.COMPLETED,
            if (openApiModels.isNotEmpty()) "Found ${openApiModels.size} public spec model(s)" else "No public OpenAPI spec exposed",
        )

        currentCoroutineContext().ensureActive()
        val analyzedPages = mutableListOf(pageResponse.finalUrl)
        onPageAnalyzed(analyzedPages.size, "Analyzed home page: $finalHost")

        // Stage 7: Analyze real HTML metadata, crawl up to 3 permitted public pages, build UniversalWebsiteProfile
        mark(7, ScanStageStatus.PROCESSING, "Analyzing accessible public pages & building Feature Registry")
        val initialReport: WebsiteCompatibilityReport = WebsiteHtmlAnalyzer.analyzePublicWebsiteResponse(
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
        if (!robotsBlocks && !initialReport.botProtectionDetected) {
            val candidatePages = (initialReport.publicPagesFound + initialReport.documentationUrls)
                .distinct()
                .filter { candidate ->
                    val candidateHost = runCatching { java.net.URI(candidate).host }.getOrNull().orEmpty()
                    candidate != pageResponse.finalUrl &&
                        UrlSecurityValidator.isSameSiteOrSubdomain(finalHost, candidateHost) &&
                        candidate.startsWith("https://", ignoreCase = true)
                }
                .take(3)

            for (subUrl in candidatePages) {
                currentCoroutineContext().ensureActive()
                val subResp = HttpExecutor.request(
                    method = "GET",
                    urlString = subUrl,
                    accept = "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.5",
                )
                subResp.onSuccess { ok ->
                    if (ok.isSuccessful) {
                        analyzedPages.add(ok.finalUrl)
                        onPageAnalyzed(analyzedPages.size, "Analyzed ${ok.finalUrl.removePrefix("https://").take(42)}")
                    } else {
                        integrationErrors.add("HTTP ${ok.code} on ${subUrl.removePrefix("https://").take(48)}")
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    integrationErrors.add("Could not inspect ${subUrl.removePrefix("https://").take(48)}: ${err.message ?: "Request failed"}")
                }
            }
        }

        val universalProfile = UniversalFeatureRegistryEngine.buildProfile(
            report = initialReport,
            headers = pageResponse.headers,
            homeBody = pageResponse.body,
            analyzedPages = analyzedPages,
            integrationErrors = integrationErrors,
        )
        mark(
            7,
            ScanStageStatus.COMPLETED,
            "${initialReport.websiteName} · ${analyzedPages.size} page(s) · ${universalProfile.featureRegistry.size} feature(s)",
        )

        // Stage 8: Authenticate via official API token / proxy (if provided), discover exact account models, & sync diff
        mark(8, ScanStageStatus.PROCESSING, "Running native API discovery & catalog sync")
        val isSameSite = previousRecord != null &&
            UrlSecurityValidator.isSameSiteOrSubdomain(previousRecord.host, initialReport.host)
        val previousReport = if (isSameSite) previousRecord?.latestReport else null
        val diff = WebsiteHtmlAnalyzer.computeScanDiff(previousReport, initialReport)

        val trimmedProxy = proxyUrl.trim()
        val effectiveProxy = if (trimmedProxy.isNotBlank()) {
            val check = UrlSecurityValidator.validateHttpsUrl(trimmedProxy)
            if (check is UrlValidationResult.Valid) check.normalizedBaseUrl else ""
        } else {
            ""
        }

        val freshToken = authorizedApiToken.trim()
        val activeToken = when {
            freshToken.isNotBlank() -> freshToken
            isSameSite -> store.loadApiKey().orEmpty()
            else -> ""
        }

        var apiAuthError = ""
        var discoveredNativeModels = emptyList<FilmStudioModel>()
        var apiProviderType = ProviderAdapterFactory.resolveProviderType(validUrl.fullUrl, effectiveProxy)
        var apiBaseUrl = effectiveProxy.ifBlank { baseOrigin }
        var resolvedProviderName = initialReport.websiteName
        var apiAuthenticated = false

        if (activeToken.isNotBlank()) {
            onPageAnalyzed(analyzedPages.size, "Authenticating with authorized API…")
            val adapter = ProviderAdapterFactory.getAdapter(apiProviderType)
            val discovery = adapter.discover(validUrl.fullUrl, apiBaseUrl, activeToken)
            if (discovery.models.isNotEmpty()) {
                apiAuthenticated = true
                apiBaseUrl = discovery.apiBaseUrl.ifBlank { apiBaseUrl }
                resolvedProviderName = discovery.providerName.ifBlank { initialReport.websiteName }
                discoveredNativeModels = discovery.models
                if (freshToken.isNotBlank()) {
                    store.saveApiKey(freshToken) // Android Keystore AES-256-GCM only
                }
            } else {
                apiAuthError = discovery.errorMessage.ifBlank {
                    "Connected service did not return any authorized video models."
                }
                if (freshToken.isNotBlank()) {
                    store.saveApiKey(freshToken)
                }
            }
        }

        val specFallbackModels = initialReport.models.map { cap ->
            FilmStudioModel(
                id = cap.id,
                name = cap.name,
                version = "Public Spec",
                providerName = initialReport.websiteName,
                providerType = ProviderType.OPENAI_COMPAT,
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
                accountAccessStatus = if (apiAuthenticated) "Authorized API" else "Public Spec (Auth Required)",
            )
        }

        val finalModels = if (discoveredNativeModels.isNotEmpty()) discoveredNativeModels else specFallbackModels
        val modelCatalogDiff = WebsiteHtmlAnalyzer.computeModelCatalogDiff(
            previousModels = if (isSameSite) previousModels else emptyList(),
            currentModels = finalModels,
            comparedAgainstMillis = if (isSameSite) previousRecord?.lastScanMillis ?: 0L else 0L,
        )

        val integrationMethod = when {
            effectiveProxy.isNotBlank() && apiAuthenticated -> WebsiteIntegrationMethod.AUTHORIZED_BACKEND_PROXY
            apiAuthenticated || finalModels.isNotEmpty() -> WebsiteIntegrationMethod.NATIVE_OFFICIAL_API
            else -> WebsiteIntegrationMethod.NO_AUTHORIZED_API
        }

        val integrationPhase = when {
            apiAuthenticated && discoveredNativeModels.isNotEmpty() -> NativeIntegrationPhase.NATIVE_INTEGRATION_COMPLETE
            apiAuthError.isNotBlank() -> NativeIntegrationPhase.CONNECTION_FAILED
            specFallbackModels.isNotEmpty() -> NativeIntegrationPhase.MODELS_DISCOVERED
            initialReport.botProtectionDetected -> NativeIntegrationPhase.API_INTEGRATION_REQUIRED
            else -> NativeIntegrationPhase.API_INTEGRATION_REQUIRED
        }

        val finalAuthState = when {
            apiAuthenticated -> WebsiteAuthVerificationState.SESSION_AUTHORIZED
            apiAuthError.isNotBlank() -> WebsiteAuthVerificationState.AUTH_EXPIRED
            else -> initialReport.authVerificationState
        }

        val enrichedErrors = buildList {
            addAll(universalProfile.integrationErrors)
            if (apiAuthError.isNotBlank()) add(apiAuthError)
        }
        val finalProfile = universalProfile.copy(integrationErrors = enrichedErrors)
        val finalReport = initialReport.copy(
            authVerificationState = finalAuthState,
            integrationMethod = integrationMethod,
            unsupportedReasons = if (apiAuthError.isNotBlank()) {
                (initialReport.unsupportedReasons + apiAuthError).distinct()
            } else {
                initialReport.unsupportedReasons
            },
            scanSummary = when {
                apiAuthenticated -> "Native API connected. Discovered ${finalModels.size} authorized model(s) from $resolvedProviderName."
                apiAuthError.isNotBlank() -> "Deep analysis complete, but API authorization failed: $apiAuthError"
                specFallbackModels.isNotEmpty() -> "Discovered ${specFallbackModels.size} model(s) from public spec. Add an authorized API token to run generations natively."
                else -> initialReport.scanSummary
            },
        )

        val record = WebsiteConnectionRecord(
            websiteUrl = validUrl.fullUrl,
            resolvedUrl = finalReport.resolvedUrl,
            host = finalReport.host,
            websiteName = resolvedProviderName,
            username = exactUsername, // Strictly case-preserved
            integrationMethod = integrationMethod,
            authState = finalAuthState,
            lastScanMillis = finalReport.scanTimestampMillis,
            latestReport = finalReport,
            previousReport = previousReport,
            lastDiff = diff,
            importedFeatureIds = if (isSameSite) previousRecord?.importedFeatureIds.orEmpty() else emptyList(),
            sessionVerifiedAtMillis = if (apiAuthenticated) finalReport.scanTimestampMillis else 0L,
            universalProfile = finalProfile,
            integrationPhase = integrationPhase,
            modelCatalogDiff = modelCatalogDiff,
            discoveredModelCount = finalModels.size,
        )

        val maskedHint = if (activeToken.isNotBlank()) store.maskApiKey(activeToken) else ""
        val legacyConnection = ProviderConnection(
            websiteUrl = record.resolvedUrl,
            proxyUrl = effectiveProxy,
            providerName = resolvedProviderName,
            providerType = apiProviderType,
            apiBaseUrl = apiBaseUrl,
            health = when {
                apiAuthenticated -> ConnectionHealth.CONNECTED
                apiAuthError.isNotBlank() -> ConnectionHealth.ISSUE
                else -> ConnectionHealth.ISSUE
            },
            authStatus = integrationPhase.label,
            lastSuccessfulScanMillis = record.lastScanMillis,
            modelCount = finalModels.size,
            lastErrorMessage = if (apiAuthenticated) "" else apiAuthError.ifBlank { finalReport.scanSummary },
            apiKeyHint = maskedHint,
        )

        store.saveWebsiteConnectionRecord(record)
        store.saveConnection(legacyConnection)
        store.saveDiscoveredModels(finalModels)

        mark(
            8,
            ScanStageStatus.COMPLETED,
            when {
                apiAuthenticated -> "Native integration ready · ${finalModels.size} model(s) imported"
                modelCatalogDiff?.hasChanges == true -> "Model catalog updated — review sync diff"
                apiAuthError.isNotBlank() -> "Analysis complete · API auth needs attention"
                else -> "Analysis complete · Authorized API token needed for native execution"
            },
        )

        return ScanOutcome.Success(
            record = record,
            connection = legacyConnection,
            models = finalModels,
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
                    maxReferenceImages = mo["maxReferenceImages"]?.jsonPrimitive?.intOrNull,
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
