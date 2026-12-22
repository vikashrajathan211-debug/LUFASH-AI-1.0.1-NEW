package com.lufash.ai.filmstudio.network

import android.content.Context
import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.ProviderConnection
import com.lufash.ai.filmstudio.model.ProviderType
import com.lufash.ai.filmstudio.model.ScanStageState
import com.lufash.ai.filmstudio.model.ScanStageStatus
import com.lufash.ai.filmstudio.model.WebsiteCompatibilityReport
import com.lufash.ai.filmstudio.model.WebsiteConnectionRecord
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

        // Stage 8: Compare against previous scan if rescanning
        mark(8, ScanStageStatus.PROCESSING, "Checking compatibility & changes")
        val isSameSite = previousRecord != null &&
            UrlSecurityValidator.isSameSiteOrSubdomain(previousRecord.host, initialReport.host)
        val previousReport = if (isSameSite) previousRecord?.latestReport else null
        val diff = WebsiteHtmlAnalyzer.computeScanDiff(previousReport, initialReport)
        val preservedAuthState = if (isSameSite && previousRecord?.isAccountVerified == true && !initialReport.botProtectionDetected) {
            previousRecord.authState
        } else {
            initialReport.authVerificationState
        }
        val finalReport = initialReport.copy(authVerificationState = preservedAuthState)

        val record = WebsiteConnectionRecord(
            websiteUrl = validUrl.fullUrl,
            resolvedUrl = finalReport.resolvedUrl,
            host = finalReport.host,
            websiteName = finalReport.websiteName,
            username = exactUsername, // Strictly case-preserved
            integrationMethod = finalReport.integrationMethod,
            authState = preservedAuthState,
            lastScanMillis = finalReport.scanTimestampMillis,
            latestReport = finalReport,
            previousReport = previousReport,
            lastDiff = diff,
            importedFeatureIds = if (isSameSite) previousRecord?.importedFeatureIds.orEmpty() else emptyList(),
            sessionVerifiedAtMillis = if (isSameSite) previousRecord?.sessionVerifiedAtMillis ?: 0L else 0L,
            universalProfile = universalProfile,
        )

        val legacyConnection = ProviderConnection(
            websiteUrl = record.resolvedUrl,
            proxyUrl = "",
            providerName = record.websiteName,
            providerType = ProviderType.OPENAI_COMPAT,
            apiBaseUrl = baseOrigin,
            health = if (record.isAccountVerified) ConnectionHealth.CONNECTED else ConnectionHealth.ISSUE,
            authStatus = record.authState.label,
            lastSuccessfulScanMillis = record.lastScanMillis,
            modelCount = finalReport.models.size,
            lastErrorMessage = if (record.isAccountVerified) "" else finalReport.scanSummary,
            apiKeyHint = "",
        )
        val legacyModels = finalReport.models.map { cap ->
            FilmStudioModel(
                id = cap.id,
                name = cap.name,
                version = "Spec",
                providerName = record.websiteName,
                providerType = ProviderType.OPENAI_COMPAT,
                supportsTextToVideo = cap.supportsTextToVideo ?: true,
                supportsImageToVideo = cap.supportsImageToVideo ?: false,
                supportsFirstFrame = cap.supportsFirstFrame ?: false,
                supportsLastFrame = cap.supportsLastFrame ?: false,
                maxReferenceImages = cap.maxReferenceImages ?: 0,
                supportedDurationsSeconds = cap.supportedDurationsSeconds,
                supportedResolutions = cap.supportedResolutions,
                supportedAspectRatios = cap.supportedAspectRatios,
                accountAccessStatus = record.authState.label,
            )
        }

        store.saveWebsiteConnectionRecord(record)
        store.saveConnection(legacyConnection)
        store.saveDiscoveredModels(legacyModels)

        mark(
            8,
            ScanStageStatus.COMPLETED,
            when {
                diff?.hasChanges == true -> "Rescan diff detected — review changes"
                finalReport.botProtectionDetected -> "Security gate detected — open authorized browser"
                else -> "Compatibility report saved"
            },
        )

        return ScanOutcome.Success(
            record = record,
            connection = legacyConnection,
            models = legacyModels,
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
