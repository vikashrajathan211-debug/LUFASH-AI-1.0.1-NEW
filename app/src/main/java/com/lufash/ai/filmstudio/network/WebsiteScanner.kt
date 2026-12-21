package com.lufash.ai.filmstudio.network

import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.ProviderConnection
import com.lufash.ai.filmstudio.model.ScanStageState
import com.lufash.ai.filmstudio.model.ScanStageStatus
import com.lufash.ai.filmstudio.model.defaultScanStages
import com.lufash.ai.filmstudio.security.SecureCredentialStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface ScanOutcome {
    data class Success(
        val connection: ProviderConnection,
        val models: List<FilmStudioModel>,
    ) : ScanOutcome

    data class Failure(
        val failedStageOrder: Int,
        val reason: String,
    ) : ScanOutcome
}

object WebsiteScanner {

    suspend fun runScan(
        rawWebsiteUrl: String,
        rawApiKey: String,
        rawProxyUrl: String,
        store: SecureCredentialStore,
        onStagesUpdated: (List<ScanStageState>) -> Unit,
    ): ScanOutcome {
        val stages = defaultScanStages().toMutableList()

        fun mark(order: Int, status: ScanStageStatus, detail: String = "") {
            val idx = order - 1
            if (idx in stages.indices) {
                stages[idx] = stages[idx].copy(status = status, detail = detail)
                onStagesUpdated(stages.toList())
            }
        }

        // Stage 1: Validating Website URL
        mark(1, ScanStageStatus.PROCESSING, "Checking HTTPS format and host safety")
        val targetUrlToCheck = rawProxyUrl.trim().ifBlank { rawWebsiteUrl.trim() }
        val websiteCheck = UrlSecurityValidator.validateHttpsUrl(rawWebsiteUrl)
        if (websiteCheck is UrlValidationResult.Invalid) {
            mark(1, ScanStageStatus.FAILED, websiteCheck.reason)
            return ScanOutcome.Failure(1, websiteCheck.reason)
        }
        val validWebsite = websiteCheck as UrlValidationResult.Valid

        val validProxy: UrlValidationResult.Valid? = if (rawProxyUrl.isNotBlank()) {
            val proxyCheck = UrlSecurityValidator.validateHttpsUrl(rawProxyUrl)
            if (proxyCheck is UrlValidationResult.Invalid) {
                mark(1, ScanStageStatus.FAILED, "Proxy URL invalid: ${proxyCheck.reason}")
                return ScanOutcome.Failure(1, "Proxy URL invalid: ${proxyCheck.reason}")
            }
            proxyCheck as UrlValidationResult.Valid
        } else {
            null
        }
        if (rawApiKey.trim().length < 4) {
            val msg = "Enter a valid provider API key before scanning."
            mark(1, ScanStageStatus.FAILED, msg)
            return ScanOutcome.Failure(1, msg)
        }
        mark(1, ScanStageStatus.COMPLETED, "Verified ${validWebsite.host}")

        // Stage 2: Connecting to Provider
        mark(2, ScanStageStatus.PROCESSING, "Resolving DNS and checking public HTTPS reachability")
        val hostToResolve = validProxy?.host ?: validWebsite.host
        val dnsError = withContext(Dispatchers.IO) {
            UrlSecurityValidator.verifyPublicHostResolution(hostToResolve)
        }
        if (dnsError != null) {
            mark(2, ScanStageStatus.FAILED, dnsError)
            return ScanOutcome.Failure(2, dnsError)
        }

        val providerType = ProviderAdapterFactory.resolveProviderType(validWebsite.normalizedBaseUrl, validProxy?.normalizedBaseUrl.orEmpty())
        val adapter = ProviderAdapterFactory.getAdapter(providerType)
        val effectiveBase = validProxy?.normalizedBaseUrl ?: validWebsite.normalizedBaseUrl
        mark(2, ScanStageStatus.COMPLETED, "Reachable: $hostToResolve")

        // Stage 3: Authenticating API Key
        mark(3, ScanStageStatus.PROCESSING, "Verifying credentials via official API endpoint")
        val authResult = adapter.verifyAuth(effectiveBase, rawApiKey.trim())
        if (!authResult.success) {
            val reason = authResult.errorMessage.ifBlank { authResult.authStatus }
            mark(3, ScanStageStatus.FAILED, reason)
            return ScanOutcome.Failure(3, reason)
        }
        mark(3, ScanStageStatus.COMPLETED, authResult.authStatus)

        // Stage 4: Identifying AI Provider
        mark(4, ScanStageStatus.PROCESSING, "Matching official adapter")
        mark(4, ScanStageStatus.COMPLETED, providerType.label)

        // Stage 5: Scanning Official API Capabilities
        mark(5, ScanStageStatus.PROCESSING, "Querying authorized endpoints for ${targetUrlToCheck.take(48)}")
        val discovery = adapter.discover(validWebsite.normalizedBaseUrl, effectiveBase, rawApiKey.trim())
        if (discovery.models.isEmpty()) {
            val reason = discovery.errorMessage.ifBlank {
                "No authorized video generation models were returned by the official API."
            }
            mark(5, ScanStageStatus.FAILED, reason)
            return ScanOutcome.Failure(5, reason)
        }
        mark(5, ScanStageStatus.COMPLETED, discovery.rawCapabilitiesSummary)

        // Stage 6: Discovering Available Video Models
        mark(6, ScanStageStatus.PROCESSING, "Parsing model catalog")
        val models = adapter.normalizeCapabilities(discovery.models)
        mark(6, ScanStageStatus.COMPLETED, "${models.size} authorized model(s) found")

        // Stage 7: Checking Model Versions
        mark(7, ScanStageStatus.PROCESSING, "Inspecting model versions")
        val versionsSummary = models.map { it.version }.distinct().joinToString(", ").ifBlank { "Reported by API" }
        mark(7, ScanStageStatus.COMPLETED, versionsSummary)

        // Stage 8: Reading Supported Image Upload Limits
        mark(8, ScanStageStatus.PROCESSING, "Reading image upload limits")
        val maxRefs = models.maxOfOrNull { it.maxReferenceImages } ?: 0
        val i2vCount = models.count { it.supportsImageToVideo }
        mark(8, ScanStageStatus.COMPLETED, "$i2vCount I2V model(s) · up to $maxRefs ref image(s)")

        // Stage 9: Detecting Video Duration Options
        mark(9, ScanStageStatus.PROCESSING, "Extracting supported durations")
        val durations = models.flatMap { it.supportedDurationsSeconds }.distinct().sorted()
        mark(
            9,
            ScanStageStatus.COMPLETED,
            if (durations.isEmpty()) "No fixed durations advertised" else durations.joinToString(", ") { "${it}s" },
        )

        // Stage 10: Detecting Resolution and Quality Options
        mark(10, ScanStageStatus.PROCESSING, "Reading output resolutions")
        val resolutions = models.flatMap { it.supportedResolutions }.distinct()
        mark(
            10,
            ScanStageStatus.COMPLETED,
            if (resolutions.isEmpty()) "Provider default resolution" else resolutions.joinToString(", "),
        )

        // Stage 11: Checking Aspect Ratios and FPS
        mark(11, ScanStageStatus.PROCESSING, "Checking ratios and frame rates")
        val ratios = models.flatMap { it.supportedAspectRatios }.distinct()
        val fpsValues = models.flatMap { it.supportedFps }.distinct().sorted()
        mark(
            11,
            ScanStageStatus.COMPLETED,
            "${if (ratios.isEmpty()) "Default ratio" else "${ratios.size} ratio(s)"} · ${if (fpsValues.isEmpty()) "Default FPS" else fpsValues.joinToString("/") { "${it}fps" }}",
        )

        // Stage 12: Verifying Account Access
        mark(12, ScanStageStatus.PROCESSING, "Confirming authorized account access")
        mark(12, ScanStageStatus.COMPLETED, authResult.authStatus)

        // Stage 13: Saving Secure Connection
        mark(13, ScanStageStatus.PROCESSING, "Encrypting API key in Android Keystore (AES-256-GCM)")
        val savedKey = store.saveApiKey(rawApiKey.trim())
        if (!savedKey) {
            val err = "Android Keystore failed to encrypt API key on this device."
            mark(13, ScanStageStatus.FAILED, err)
            return ScanOutcome.Failure(13, err)
        }
        val connection = ProviderConnection(
            websiteUrl = validWebsite.normalizedBaseUrl,
            proxyUrl = validProxy?.normalizedBaseUrl.orEmpty(),
            providerName = discovery.providerName.ifBlank { validWebsite.host },
            providerType = providerType,
            apiBaseUrl = discovery.apiBaseUrl.ifBlank { effectiveBase },
            health = ConnectionHealth.CONNECTED,
            authStatus = authResult.authStatus,
            lastSuccessfulScanMillis = System.currentTimeMillis(),
            modelCount = models.size,
            apiKeyHint = store.maskApiKey(rawApiKey),
        )
        store.saveConnection(connection)
        store.saveDiscoveredModels(models)
        mark(13, ScanStageStatus.COMPLETED, "Key encrypted & connection saved")

        // Stage 14: Loading Film Studio Workspace
        mark(14, ScanStageStatus.PROCESSING, "Preparing dynamic studio controls")
        mark(14, ScanStageStatus.COMPLETED, "Ready")

        return ScanOutcome.Success(connection = connection, models = models)
    }
}
