package com.lufash.ai.filmstudio.network

import android.content.Context
import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.filmstudio.model.FeatureClassification
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.IntegrationReadinessReport
import com.lufash.ai.filmstudio.model.LiveScanState
import com.lufash.ai.filmstudio.model.NativeIntegrationPhase
import com.lufash.ai.filmstudio.model.ProviderConnection
import com.lufash.ai.filmstudio.model.ProviderType
import com.lufash.ai.filmstudio.model.ScanStageState
import com.lufash.ai.filmstudio.model.ScanStageStatus
import com.lufash.ai.filmstudio.model.SixStageStatus
import com.lufash.ai.filmstudio.model.StageVerificationItem
import com.lufash.ai.filmstudio.model.VerificationStatus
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
        preferredWebsiteName: String = "",
        hasAuthorizedSession: Boolean = false,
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

        // Preserve exact spelling & case when provided — reject only control characters
        if (exactUsername.any { it.isISOControl() }) {
            val msg = "Username contains invalid control characters."
            scanErrors += 1
            mark(1, ScanStageStatus.FAILED, msg)
            emitProgress(isRunning = false, label = "Invalid username", completedAt = System.currentTimeMillis())
            return ScanOutcome.Failure(1, WebsiteScanErrorType.INVALID_USERNAME, msg, pagesAnalyzed, scanErrors)
        }
        // Stage 1: Website Connection (URL validation, internet check, DNS safety, HTTPS connect & redirects)
        mark(1, ScanStageStatus.PROCESSING, "Connecting via HTTPS to ${validUrl.host} (Account: $exactUsername)")
        if (!OnlineConnectivityMonitor.hasActiveInternet(context)) {
            val msg = "No active internet connection detected. Turn on Wi-Fi or mobile data (4G/5G) and try again."
            scanErrors += 1
            mark(1, ScanStageStatus.FAILED, msg)
            emitProgress(isRunning = false, label = "No internet connection", completedAt = System.currentTimeMillis())
            return ScanOutcome.Failure(1, WebsiteScanErrorType.NO_INTERNET, msg, pagesAnalyzed, scanErrors)
        }
        val dnsError = withContext(Dispatchers.IO) {
            UrlSecurityValidator.verifyPublicHostResolution(validUrl.host)
        }
        if (dnsError != null) {
            scanErrors += 1
            mark(1, ScanStageStatus.FAILED, dnsError)
            emitProgress(isRunning = false, label = "DNS verification failed", completedAt = System.currentTimeMillis())
            return ScanOutcome.Failure(1, WebsiteScanErrorType.WEBSITE_UNAVAILABLE, dnsError, pagesAnalyzed, scanErrors)
        }
        val pageResult = HttpExecutor.request(
            method = "GET",
            urlString = validUrl.fullUrl,
            accept = "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.5",
        )
        val pageResponse = pageResult.getOrElse { err ->
            val (type, message) = classifyNetworkError(err, validUrl.host)
            scanErrors += 1
            mark(1, ScanStageStatus.FAILED, message)
            emitProgress(isRunning = false, label = type.title, completedAt = System.currentTimeMillis())
            return ScanOutcome.Failure(1, type, message, pagesAnalyzed, scanErrors)
        }
        val finalHost = runCatching { java.net.URI(pageResponse.finalUrl).host }
            .getOrNull()
            .orEmpty()
            .ifBlank { validUrl.host }
        val redirectInfo = if (pageResponse.redirectChain.isNotEmpty()) {
            "Connected (${pageResponse.redirectChain.size} redirect) → $finalHost"
        } else {
            "Connected HTTP ${pageResponse.code} · $finalHost"
        }
        mark(1, ScanStageStatus.COMPLETED, redirectInfo)

        // Stage 2: Account Authorization Verification
        mark(2, ScanStageStatus.PROCESSING, "Verifying account authorization & official auth endpoints")
        val baseOrigin = runCatching {
            val u = java.net.URI(pageResponse.finalUrl)
            "https://${u.host}${if (u.port != -1 && u.port != 443) ":${u.port}" else ""}"
        }.getOrDefault(validUrl.normalizedBaseUrl)
        val executionWorkflow = McpWorkflowDiscovery.discover(baseOrigin, pageResponse.body)
        val authDetail = when {
            hasAuthorizedSession -> "Account verified for $exactUsername"
            executionWorkflow.supportsAuthorizedExecution -> "Direct sign-in ready for $exactUsername"
            else -> "Sign in manually on the official website in your browser"
        }
        mark(2, ScanStageStatus.COMPLETED, authDetail)

        // Stage 3: Website Capability Discovery (robots.txt + OpenAPI + accessible public pages)
        mark(3, ScanStageStatus.PROCESSING, "Checking robots.txt & probing public capabilities")
        val robotsBlocks = checkRobotsDisallowRoot(baseOrigin)
        val (openApiUrl, openApiModels) = probePublicOpenApi(baseOrigin)
        modelsDiscovered = openApiModels.size
        mark(
            3,
            ScanStageStatus.COMPLETED,
            buildString {
                append(if (robotsBlocks) "robots.txt restricts crawling" else "Public scan allowed")
                if (openApiUrl.isNotBlank()) append(" · OpenAPI found")
            },
        )

        currentCoroutineContext().ensureActive()
        val analyzedPages = mutableListOf(pageResponse.finalUrl)
        pagesAnalyzed = analyzedPages.size
        emitProgress(label = "Analyzed home page: $finalHost")

        // Stage 4: Model Discovery (public pages + specs)
        mark(4, ScanStageStatus.PROCESSING, "Scanning accessible pages for models & capabilities")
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

        val resolvedSiteName = preferredWebsiteName.trim().ifBlank { homeReport.websiteName }
        emitProgress(label = "Discovered $modulesDiscovered module(s) · $modelsDiscovered model(s)")
        mark(
            4,
            ScanStageStatus.COMPLETED,
            "$resolvedSiteName · $pagesAnalyzed page(s) · $modelsDiscovered public spec model(s)",
        )

        // Stage 5: Model Settings Discovery
        mark(5, ScanStageStatus.PROCESSING, "Extracting durations, resolutions, aspect ratios & frame controls")
        val settingsCount = initialReport.models.count {
            it.supportedDurationsSeconds.isNotEmpty() ||
                it.supportedResolutions.isNotEmpty() ||
                it.supportedAspectRatios.isNotEmpty() ||
                it.supportsFirstFrame != null ||
                it.supportsLastFrame != null
        }
        mark(
            5,
            ScanStageStatus.COMPLETED,
            if (settingsCount > 0) "$settingsCount model(s) exposed parameter schemas"
            else "Detailed model parameters load after authorization",
        )

        // Stage 6: Generation Execution Availability (strictly truthful — never fakes access)
        mark(6, ScanStageStatus.PROCESSING, "Checking in-app generation execution availability")
        mark(
            6,
            if (hasAuthorizedSession) ScanStageStatus.COMPLETED else ScanStageStatus.FAILED,
            when {
                hasAuthorizedSession -> "Authorized native generation mechanism active"
                else -> "Unavailable — public scanning does not provide access to private generation engines"
            },
        )

        // Stage 7: Account Sign-In Verification (never faked)
        mark(7, ScanStageStatus.PROCESSING, "Checking account sign-in confirmation")
        mark(
            7,
            if (hasAuthorizedSession) ScanStageStatus.COMPLETED else ScanStageStatus.WAITING,
            when {
                hasAuthorizedSession -> "Sign-in confirmed by provider"
                else -> "Not verified — public pages cannot confirm signed-in account status"
            },
        )

        // Stage 8: Native Device & Media Picker Verification
        mark(8, ScanStageStatus.PROCESSING, "Verifying Android browser, document picker & notification permission")
        val envSnapshot = ConnectionAndMediaVerifier.verifyConnectionEnvironment(
            context = context,
            websiteUrl = pageResponse.finalUrl,
            signInConfirmedByProvider = hasAuthorizedSession,
            generationMechanismAvailable = hasAuthorizedSession,
        )
        mark(
            8,
            if (envSnapshot.documentPickerStatus == VerificationStatus.VERIFIED) ScanStageStatus.COMPLETED else ScanStageStatus.FAILED,
            "Picker: ${envSnapshot.documentPickerStatus.label} · Browser: ${envSnapshot.externalBrowserStatus.label} · Notifications: ${envSnapshot.notificationPermissionStatus.label}",
        )

        // Stage 9: Integration Readiness Report & 6-Stage Breakdown
        mark(9, ScanStageStatus.PROCESSING, "Compiling truthful 6-stage status & readiness report")
        val isSameSite = previousRecord != null &&
            UrlSecurityValidator.isSameSiteOrSubdomain(previousRecord.host, initialReport.host)
        val previousReport = if (isSameSite) previousRecord?.latestReport else null
        val diff = WebsiteHtmlAnalyzer.computeScanDiff(previousReport, initialReport)

        val specModels = initialReport.models.map { cap ->
            val hasParams = cap.featureInfoAvailable && (
                cap.supportedDurationsSeconds.isNotEmpty() ||
                    cap.supportedResolutions.isNotEmpty() ||
                    cap.supportedAspectRatios.isNotEmpty() ||
                    cap.supportsFirstFrame != null ||
                    cap.supportsLastFrame != null ||
                    cap.maxReferenceImages != null ||
                    cap.supportsNegativePrompt != null ||
                    cap.supportsSeed != null
                )
            FilmStudioModel(
                id = cap.id,
                name = cap.name,
                version = cap.version.ifBlank { "Version not specified" },
                providerName = resolvedSiteName,
                providerType = ProviderType.PUBLIC_SCANNER,
                supportsTextToVideo = cap.supportsTextToVideo ?: false,
                supportsImageToVideo = cap.supportsImageToVideo ?: false,
                supportsFirstFrame = cap.supportsFirstFrame ?: false,
                supportsLastFrame = cap.supportsLastFrame ?: false,
                maxReferenceImages = cap.maxReferenceImages ?: 0,
                supportedDurationsSeconds = cap.supportedDurationsSeconds,
                supportedResolutions = cap.supportedResolutions,
                supportedAspectRatios = cap.supportedAspectRatios,
                supportedImageFormats = cap.supportedImageFormats,
                maxFileSizeMb = cap.maxFileSizeMb,
                supportsNegativePrompt = cap.supportsNegativePrompt ?: false,
                supportsSeed = cap.supportsSeed ?: false,
                description = cap.notes.ifBlank {
                    if (hasParams) "Discovered from publicly accessible page metadata." else "Feature information unavailable"
                },
                accountAccessStatus = "Public Scan (Not Verified)",
                availabilityStatus = "Not Verified",
                authRequired = true,
                featureInfoAvailable = hasParams,
                inspectionLimitation = if (hasParams) "" else "Feature information unavailable",
            )
        }

        modelsDiscovered = specModels.size
        val modelCatalogDiff = WebsiteHtmlAnalyzer.computeModelCatalogDiff(
            previousModels = if (isSameSite) previousModels else emptyList(),
            currentModels = specModels,
            comparedAgainstMillis = if (isSameSite) previousRecord?.lastScanMillis ?: 0L else 0L,
        )

        val scanLimitationText = initialReport.unsupportedReasons.joinToString(" ")
        val jsOnlyDetected = WebsiteHtmlAnalyzer.detectJavaScriptOnlyShell(pageResponse.body)

        val websiteConnStage = StageVerificationItem(
            stageNumber = 1,
            title = "Website Connection",
            status = if (pageResponse.code in 200..399) VerificationStatus.VERIFIED else VerificationStatus.CONNECTION_FAILED,
            detail = "HTTP ${pageResponse.code} · $finalHost (${envSnapshot.websiteLatencyMs}ms)",
        )
        val publicScanStage = StageVerificationItem(
            stageNumber = 2,
            title = "Public Interface Scanning",
            status = when {
                initialReport.botProtectionDetected -> VerificationStatus.PROVIDER_UNAVAILABLE
                robotsBlocks -> VerificationStatus.PERMISSION_REQUIRED
                jsOnlyDetected && specModels.isEmpty() -> VerificationStatus.NOT_VERIFIED
                pageResponse.code in 200..299 -> VerificationStatus.VERIFIED
                else -> VerificationStatus.CONNECTION_FAILED
            },
            detail = when {
                initialReport.botProtectionDetected -> "Blocked by bot protection or CAPTCHA."
                robotsBlocks -> "robots.txt restricts automated inspection."
                jsOnlyDetected && specModels.isEmpty() -> "Client-side JavaScript renders the interface; public HTML scan could not inspect dynamic controls."
                pageResponse.code in 200..299 -> "Scanned $pagesAnalyzed publicly accessible page(s)."
                else -> "Website returned HTTP ${pageResponse.code}."
            },
        )
        val modelDiscoveryStage = StageVerificationItem(
            stageNumber = 3,
            title = "Model Discovery",
            status = when {
                specModels.isNotEmpty() -> VerificationStatus.VERIFIED
                initialReport.botProtectionDetected || robotsBlocks -> VerificationStatus.PROVIDER_UNAVAILABLE
                else -> VerificationStatus.NOT_VERIFIED
            },
            detail = when {
                specModels.isNotEmpty() -> "Found ${specModels.size} publicly declared model(s) (execution availability still separate)."
                jsOnlyDetected -> "No models exposed in static HTML (client-side JavaScript site)."
                else -> "No publicly declared models found on accessible pages."
            },
        )
        val modelsWithFeaturesCount = specModels.count { it.featureInfoAvailable }
        val featureDiscoveryStage = StageVerificationItem(
            stageNumber = 4,
            title = "Feature Discovery",
            status = when {
                modelsWithFeaturesCount > 0 -> VerificationStatus.VERIFIED
                specModels.isNotEmpty() -> VerificationStatus.NOT_VERIFIED
                else -> VerificationStatus.NOT_VERIFIED
            },
            detail = when {
                modelsWithFeaturesCount > 0 -> "$modelsWithFeaturesCount of ${specModels.size} model(s) exposed parameter metadata."
                specModels.isNotEmpty() -> "Feature information unavailable for discovered model(s)."
                else -> "No per-model feature settings found in public pages."
            },
        )
        val nativeUiStage = StageVerificationItem(
            stageNumber = 5,
            title = "Native UI Integration",
            status = when {
                modelsWithFeaturesCount > 0 -> VerificationStatus.VERIFIED
                specModels.isNotEmpty() -> VerificationStatus.NOT_VERIFIED
                else -> VerificationStatus.NOT_VERIFIED
            },
            detail = when {
                modelsWithFeaturesCount > 0 -> "Native selectors dynamically synced with discovered model settings."
                specModels.isNotEmpty() -> "Models listed with 'Feature information unavailable' (no settings invented)."
                else -> "Using empty/unverified state until models are discovered."
            },
        )
        val generationStage = StageVerificationItem(
            stageNumber = 6,
            title = "Generation Execution Availability",
            status = if (hasAuthorizedSession) VerificationStatus.VERIFIED else VerificationStatus.PROVIDER_UNAVAILABLE,
            detail = if (hasAuthorizedSession) {
                "Authorized native generation mechanism verified."
            } else {
                "Unavailable. Public scanning does not provide access to the website's private generation engine."
            },
        )
        val sixStageStatus = SixStageStatus(
            websiteConnection = websiteConnStage,
            publicInterfaceScanning = publicScanStage,
            modelDiscovery = modelDiscoveryStage,
            featureDiscovery = featureDiscoveryStage,
            nativeUiIntegration = nativeUiStage,
            generationExecution = generationStage,
        )

        val integrationMethod = WebsiteIntegrationMethod.NO_AUTHORIZED_API
        val integrationPhase = when {
            specModels.isNotEmpty() -> NativeIntegrationPhase.MODELS_DISCOVERED
            featuresRecreated > 0 -> NativeIntegrationPhase.PARTIALLY_INTEGRATED
            else -> NativeIntegrationPhase.ANALYSIS_COMPLETE
        }

        val finalAuthState = initialReport.authVerificationState
        val finalReport = initialReport.copy(
            authVerificationState = finalAuthState,
            integrationMethod = integrationMethod,
            scanSummary = when {
                specModels.isNotEmpty() ->
                    "Scanned $pagesAnalyzed public page(s) and found ${specModels.size} publicly declared model(s) ($modelsWithFeaturesCount with parameter details). Generation execution availability is separate and unavailable."
                initialReport.botProtectionDetected ->
                    "The site returned bot protection / CAPTCHA. Public scan stopped without bypassing controls."
                jsOnlyDetected ->
                    "Website reached (HTTP ${pageResponse.code}), but models are rendered client-side with JavaScript and could not be inspected from static HTML."
                else -> initialReport.scanSummary
            },
        )

        val readinessItems = ConnectionAndMediaVerifier.buildReadinessItems(
            snapshot = envSnapshot,
            publicScanStatus = publicScanStage.status,
            publicScanDetail = publicScanStage.detail,
            modelDiscoveryStatus = modelDiscoveryStage.status,
            modelDiscoveryDetail = modelDiscoveryStage.detail,
            featureDiscoveryStatus = featureDiscoveryStage.status,
            featureDiscoveryDetail = featureDiscoveryStage.detail,
        )

        val readinessReport = IntegrationReadinessReport(
            officialApiSupported = false,
            authorizedEmbeddedSupported = false,
            authorizedSessionSupported = hasAuthorizedSession,
            jobStatusRetrievalSupported = hasAuthorizedSession,
            videoRetrievalSupported = envSnapshot.documentPickerStatus == VerificationStatus.VERIFIED,
            notificationsSupported = envSnapshot.notificationPermissionStatus == VerificationStatus.VERIFIED,
            readinessSummary = when {
                specModels.isNotEmpty() -> "Website reachable. ${specModels.size} model(s) discovered from public pages. Generation remains unavailable inside Lufash AI."
                else -> "Website check finished. Each capability below reflects its actual verification result."
            },
            missingCapabilitySummary = scanLimitationText,
            items = readinessItems,
        )

        val doneAt = System.currentTimeMillis()
        val scanSucceeded = publicScanStage.status == VerificationStatus.VERIFIED
        val lastScanLabel = when {
            scanSucceeded && specModels.isNotEmpty() -> "Scan Complete (${specModels.size} model(s))"
            scanSucceeded -> "Scan Complete (0 models exposed)"
            initialReport.botProtectionDetected -> "Blocked by Site Protection"
            robotsBlocks -> "Restricted by robots.txt"
            jsOnlyDetected -> "Limited (JavaScript-rendered site)"
            else -> "Failed (HTTP ${pageResponse.code})"
        }
        val lastSuccessMillis = if (scanSucceeded) doneAt else (previousRecord?.lastSuccessfulScanMillis ?: 0L)

        val record = WebsiteConnectionRecord(
            websiteUrl = validUrl.fullUrl,
            resolvedUrl = finalReport.resolvedUrl,
            host = finalReport.host,
            websiteName = resolvedSiteName,
            username = exactUsername,
            integrationMethod = integrationMethod,
            authState = finalAuthState,
            lastScanMillis = doneAt,
            latestReport = finalReport.copy(websiteName = resolvedSiteName),
            previousReport = previousReport,
            lastDiff = diff,
            importedFeatureIds = if (isSameSite) previousRecord?.importedFeatureIds.orEmpty() else emptyList(),
            sessionVerifiedAtMillis = 0L,
            universalProfile = universalProfile,
            integrationPhase = integrationPhase,
            modelCatalogDiff = modelCatalogDiff,
            discoveredModelCount = specModels.size,
            executionWorkflow = executionWorkflow,
            readinessReport = readinessReport,
            sixStageStatus = sixStageStatus,
            lastScanStatus = lastScanLabel,
            lastSuccessfulScanMillis = lastSuccessMillis,
            modelDiscoveryStatus = "${modelDiscoveryStage.status.label} (${specModels.size})",
            featureDiscoveryStatus = if (modelsWithFeaturesCount > 0) "Verified ($modelsWithFeaturesCount/${specModels.size})" else "Feature information unavailable",
            scanLimitation = scanLimitationText,
        )

        val connectionRecord = ProviderConnection(
            websiteUrl = record.resolvedUrl,
            proxyUrl = "",
            providerName = resolvedSiteName,
            providerType = ProviderType.PUBLIC_SCANNER,
            apiBaseUrl = baseOrigin,
            health = if (pageResponse.code in 200..399) ConnectionHealth.CONNECTED else ConnectionHealth.ISSUE,
            authStatus = "Website Reachable · Generation Unavailable",
            lastSuccessfulScanMillis = lastSuccessMillis,
            modelCount = specModels.size,
            lastErrorMessage = scanLimitationText,
            apiKeyHint = "",
        )

        store.saveWebsiteConnectionRecord(record)
        store.saveConnection(connectionRecord)
        store.saveDiscoveredModels(specModels)

        mark(
            9,
            ScanStageStatus.COMPLETED,
            lastScanLabel,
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
