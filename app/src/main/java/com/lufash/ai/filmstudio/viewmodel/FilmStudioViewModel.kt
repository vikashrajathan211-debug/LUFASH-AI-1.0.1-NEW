package com.lufash.ai.filmstudio.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lufash.ai.filmstudio.data.ImageImportResult
import com.lufash.ai.filmstudio.data.ReferenceImageManager
import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.filmstudio.model.FeatureClassification
import com.lufash.ai.filmstudio.model.FeatureRegistryEntry
import com.lufash.ai.filmstudio.model.FeatureSupportStatus
import com.lufash.ai.filmstudio.model.FilmStudioDownloadRecord
import com.lufash.ai.filmstudio.model.FilmStudioImageItem
import com.lufash.ai.filmstudio.model.FilmStudioJob
import com.lufash.ai.filmstudio.model.FilmStudioJobStatus
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.FilmStudioProjectItem
import com.lufash.ai.filmstudio.model.FilmStudioSubRoute
import com.lufash.ai.filmstudio.model.FilmStudioUiState
import com.lufash.ai.filmstudio.model.LiveGenerationStage
import com.lufash.ai.filmstudio.model.LiveJobResourceInfo
import com.lufash.ai.filmstudio.model.LiveProcessingJob
import com.lufash.ai.filmstudio.model.LiveScanState
import com.lufash.ai.filmstudio.model.NativeIntegrationPhase
import com.lufash.ai.filmstudio.model.ProviderConnection
import com.lufash.ai.filmstudio.model.ProviderType
import com.lufash.ai.filmstudio.model.VidoGridAccountStatus
import com.lufash.ai.filmstudio.model.WebsiteAuthVerificationState
import com.lufash.ai.filmstudio.model.WebsiteCompatibilityReport
import com.lufash.ai.filmstudio.model.WebsiteConnectionRecord
import com.lufash.ai.filmstudio.model.WebsiteIntegrationMethod
import com.lufash.ai.filmstudio.model.WebsiteScanErrorType
import com.lufash.ai.filmstudio.model.defaultScanStages
import com.lufash.ai.filmstudio.network.CancelJobOutcome
import com.lufash.ai.filmstudio.network.ProviderAdapterFactory
import com.lufash.ai.filmstudio.network.RealTimeJobTracker
import com.lufash.ai.filmstudio.network.ScanOutcome
import com.lufash.ai.filmstudio.network.UrlSecurityValidator
import com.lufash.ai.filmstudio.network.UrlValidationResult
import com.lufash.ai.filmstudio.network.VidoGridOAuthClient
import com.lufash.ai.filmstudio.network.WebsiteHtmlAnalyzer
import com.lufash.ai.filmstudio.network.WebsiteScanner
import com.lufash.ai.filmstudio.security.SecureCredentialStore
import com.lufash.ai.network.ConnectivitySnapshot
import com.lufash.ai.network.OnlineConnectionState
import com.lufash.ai.network.OnlineConnectivityMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FilmStudioViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SecureCredentialStore(application)
    private val connectivityMonitor = OnlineConnectivityMonitor(application)

    private var scanJob: Job? = null
    private var tickerJob: Job? = null
    private val jobPollers = mutableMapOf<String, Job>()
    private var toastJob: Job? = null

    private val _uiState = MutableStateFlow(FilmStudioUiState())
    val uiState: StateFlow<FilmStudioUiState> = _uiState.asStateFlow()

    private val _liveTickMillis = MutableStateFlow(System.currentTimeMillis())
    val liveTickMillis: StateFlow<Long> = _liveTickMillis.asStateFlow()

    private val _pendingAuthLaunchUrl = MutableStateFlow<String?>(null)
    val pendingAuthLaunchUrl: StateFlow<String?> = _pendingAuthLaunchUrl.asStateFlow()

    val connectivitySnapshot: StateFlow<ConnectivitySnapshot> = connectivityMonitor.snapshot

    val onlineConnectionState: StateFlow<OnlineConnectionState> = combine(
        connectivityMonitor.snapshot,
        _uiState,
    ) { net, ui ->
        val record = ui.websiteRecord
        val hasWebsite = record != null
        val isReachable = when {
            record == null -> true
            ui.scanErrorType == WebsiteScanErrorType.WEBSITE_UNAVAILABLE ||
                ui.scanErrorType == WebsiteScanErrorType.SERVER_TIMEOUT -> false
            else -> true
        }
        net.resolveAppState(
            isWebsiteConnected = hasWebsite,
            isWebsiteReachable = isReachable,
            isConnecting = ui.isScanning,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = OnlineConnectionState.CONNECTING,
    )

    init {
        connectivityMonitor.start()
        restoreSavedState()
    }

    override fun onCleared() {
        connectivityMonitor.stop()
        super.onCleared()
    }

    private fun restoreSavedState() {
        val savedRecord = store.loadWebsiteConnectionRecord()
        val savedConn = store.loadConnection()
        val savedModels = store.loadDiscoveredModels()
        val jobs = store.loadJobsHistory()
        val savedLiveJobs = store.loadLiveJobs()
        val library = store.loadProjectLibrary()
        val downloads = store.loadDownloadHistory()
        val draftRefs = store.loadReferenceImagesDraft()
        val draftFirst = store.loadFirstFrameDraft()
        val draftLast = store.loadLastFrameDraft()
        val draftPrompt = store.loadDraftPrompt()

        val firstModel = savedModels.firstOrNull()
        val hasStoredToken = !store.loadApiKey().isNullOrBlank()
        _uiState.update { cur ->
            val base = cur.copy(
                initialized = true,
                subRoute = FilmStudioSubRoute.CONNECTION,
                connection = savedConn,
                websiteRecord = savedRecord,
                websiteUrlInput = savedRecord?.websiteUrl ?: savedConn?.websiteUrl.orEmpty(),
                websiteUsernameInput = savedRecord?.username.orEmpty(),
                proxyUrlInput = savedConn?.proxyUrl.orEmpty(),
                hasStoredApiToken = hasStoredToken,
                models = savedModels,
                referenceImages = draftRefs,
                firstFrame = draftFirst,
                lastFrame = draftLast,
                mainPrompt = draftPrompt,
                jobsHistory = jobs,
                liveJobs = savedLiveJobs,
                projectLibrary = library,
                downloadHistory = downloads,
                vidoGridStatus = store.loadVidoGridStatus(),
                vidoGridAccountInput = store.loadVidoGridStatus()?.accountIdentity.orEmpty(),
            )
            if (firstModel != null) base.applyModelSelection(firstModel) else base
        }
        ensureTickerRunningIfNeeded()
    }

    fun refreshNetworkStatus() {
        connectivityMonitor.refreshNow()
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(statusToast = message) }
        toastJob = viewModelScope.launch {
            delay(3600L)
            _uiState.update { it.copy(statusToast = null) }
        }
    }

    fun dismissToast() {
        toastJob?.cancel()
        _uiState.update { it.copy(statusToast = null) }
    }

    fun updateWebsiteUrl(value: String) {
        _uiState.update { it.copy(websiteUrlInput = value, scanError = null, scanErrorType = null) }
    }

    /**
     * Strictly preserves exact spelling and uppercase/lowercase characters.
     */
    fun updateWebsiteUsername(value: String) {
        _uiState.update { it.copy(websiteUsernameInput = value, scanError = null, scanErrorType = null) }
    }

    fun updateProxyUrl(value: String) {
        _uiState.update { it.copy(proxyUrlInput = value, scanError = null, scanErrorType = null) }
    }

    /**
     * Kept strictly transient in memory until encrypted into Android Keystore (AES-256-GCM).
     * Never logged or stored in plaintext SharedPreferences.
     */
    fun updateApiToken(value: String) {
        _uiState.update { it.copy(apiTokenInput = value, scanError = null, scanErrorType = null) }
    }

    fun selectModelCategory(category: String) {
        _uiState.update { it.copy(selectedModelCategory = category) }
    }

    fun updateVidoGridAccountInput(value: String) {
        _uiState.update { it.copy(vidoGridAccountInput = value, oauthStatusMessage = null, scanError = null) }
    }

    fun consumeAuthLaunchUrl() {
        _pendingAuthLaunchUrl.value = null
    }

    /**
     * Initiates VidoGrid's official OAuth 2.1 + PKCE + Dynamic Client Registration flow
     * against https://vidogrid.net/mcp via the Android system browser (NO WebView, NO password entry).
     */
    fun startVidoGridOAuth(accountIdentityOverride: String? = null) {
        val identity = (accountIdentityOverride ?: _uiState.value.vidoGridAccountInput).trim()
        if (identity.isBlank()) {
            _uiState.update {
                it.copy(
                    oauthStatusMessage = "Enter your VidoGrid username or email address first.",
                    scanError = "Enter your VidoGrid username or email address first.",
                )
            }
            return
        }
        if (_uiState.value.isAuthorizingOAuth) return

        viewModelScope.launch {
            connectivityMonitor.refreshNow()
            if (!connectivityMonitor.snapshot.value.hasInternet) {
                val msg = "No internet connection. Turn on Wi-Fi or mobile data (4G/5G) to authorize VidoGrid."
                _uiState.update { it.copy(oauthStatusMessage = msg, scanError = msg, scanErrorType = WebsiteScanErrorType.NO_INTERNET) }
                showToast(msg)
                return@launch
            }
            _uiState.update {
                it.copy(
                    vidoGridAccountInput = identity,
                    isAuthorizingOAuth = true,
                    oauthStatusMessage = "Discovering VidoGrid official OAuth 2.1 metadata…",
                    scanError = null,
                    scanErrorType = null,
                )
            }
            val startResult = VidoGridOAuthClient.beginAuthorization(accountIdentity = identity)
            startResult.onSuccess { authStart ->
                val saved = store.savePendingOAuthSession(authStart.pendingSession)
                if (!saved) {
                    val err = "Could not securely store OAuth PKCE session in Android Keystore."
                    _uiState.update { it.copy(isAuthorizingOAuth = false, oauthStatusMessage = err, scanError = err) }
                    return@onSuccess
                }
                _uiState.update {
                    it.copy(
                        isAuthorizingOAuth = true,
                        oauthStatusMessage = "Opening VidoGrid official sign-in & consent page in your browser…",
                    )
                }
                _pendingAuthLaunchUrl.value = authStart.authorizationUrl
            }.onFailure { err ->
                val msg = err.message ?: "Failed to start VidoGrid OAuth authorization."
                _uiState.update {
                    it.copy(
                        isAuthorizingOAuth = false,
                        oauthStatusMessage = msg,
                        scanError = msg,
                        scanErrorType = WebsiteScanErrorType.WEBSITE_UNAVAILABLE,
                    )
                }
                showToast(msg)
            }
        }
    }

    /**
     * Handles the OAuth 2.1 redirect callback URI (`com.aistudio.lufashai.kxqmzp://oauth/callback`).
     * Verifies CSRF state, exchanges code with PKCE verifier, stores tokens encrypted in Keystore,
     * and checks real VidoGrid plan credits + permitted models via official MCP tools.
     */
    fun handleOAuthCallbackUri(uri: Uri) {
        if (uri.scheme != "com.aistudio.lufashai.kxqmzp" || uri.host != "oauth") return

        val errorParam = uri.getQueryParameter("error")
        if (!errorParam.isNullOrBlank()) {
            store.clearPendingOAuthSession()
            val desc = uri.getQueryParameter("error_description").orEmpty()
            val msg = "VidoGrid authorization cancelled or denied: $errorParam${if (desc.isNotBlank()) " — $desc" else ""}"
            _uiState.update { it.copy(isAuthorizingOAuth = false, oauthStatusMessage = msg, scanError = msg) }
            showToast(msg)
            return
        }

        val code = uri.getQueryParameter("code").orEmpty()
        val returnedState = uri.getQueryParameter("state")
        val pending = store.loadPendingOAuthSession()
        if (pending == null) {
            val msg = "No active VidoGrid OAuth session found. Please tap Connect VidoGrid Account again."
            _uiState.update { it.copy(isAuthorizingOAuth = false, oauthStatusMessage = msg, scanError = msg) }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAuthorizingOAuth = true,
                    oauthStatusMessage = "Exchanging OAuth 2.1 authorization code securely…",
                    scanError = null,
                )
            }
            val tokenRes = VidoGridOAuthClient.exchangeAuthorizationCode(
                pending = pending,
                returnedCode = code,
                returnedState = returnedState,
            )
            store.clearPendingOAuthSession()

            val tokens = tokenRes.getOrElse { err ->
                val msg = err.message ?: "VidoGrid OAuth token exchange failed."
                _uiState.update {
                    it.copy(
                        isAuthorizingOAuth = false,
                        oauthStatusMessage = msg,
                        scanError = msg,
                        scanErrorType = WebsiteScanErrorType.AUTH_EXPIRED,
                    )
                }
                showToast(msg)
                return@launch
            }

            store.saveOAuthSessionCredentials(
                accessToken = tokens.accessToken,
                refreshToken = tokens.refreshToken,
                clientId = pending.clientId,
                tokenEndpoint = pending.tokenEndpoint,
                expiresInSeconds = tokens.expiresInSeconds,
            )

            _uiState.update {
                it.copy(
                    hasStoredApiToken = true,
                    oauthStatusMessage = "Authorized! Checking VidoGrid plan credits & available models…",
                )
            }
            inspectAndPersistVidoGrid(
                accountIdentity = pending.accountIdentity,
                accessToken = tokens.accessToken,
            )
        }
    }

    fun refreshVidoGridAccountAndModels() {
        val currentIdentity = _uiState.value.vidoGridStatus?.accountIdentity
            ?: _uiState.value.websiteRecord?.username
            ?: _uiState.value.vidoGridAccountInput
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAuthorizingOAuth = true,
                    oauthStatusMessage = "Checking VidoGrid credits & syncing permitted models…",
                    scanError = null,
                )
            }
            val freshToken = getValidVidoGridAccessToken()
            if (freshToken.isNullOrBlank()) {
                val msg = "VidoGrid session expired. Please reconnect your VidoGrid account."
                _uiState.update { it.copy(isAuthorizingOAuth = false, oauthStatusMessage = msg, scanError = msg) }
                showToast(msg)
                return@launch
            }
            inspectAndPersistVidoGrid(
                accountIdentity = currentIdentity,
                accessToken = freshToken,
            )
        }
    }

    private suspend fun getValidVidoGridAccessToken(): String? {
        val current = store.loadApiKey() ?: return null
        val expiresAt = store.loadOAuthExpiresAtMillis()
        val needsRefresh = expiresAt > 0L && System.currentTimeMillis() >= (expiresAt - 60_000L)
        if (!needsRefresh) return current

        val refresh = store.loadOAuthRefreshToken() ?: return current
        val clientId = store.loadOAuthClientId() ?: return current
        val tokenEndpoint = store.loadOAuthTokenEndpoint() ?: return current
        val refreshed = VidoGridOAuthClient.refreshAccessToken(
            tokenEndpoint = tokenEndpoint,
            clientId = clientId,
            refreshToken = refresh,
        ).getOrNull() ?: return null

        store.saveOAuthSessionCredentials(
            accessToken = refreshed.accessToken,
            refreshToken = refreshed.refreshToken ?: refresh,
            clientId = clientId,
            tokenEndpoint = tokenEndpoint,
            expiresInSeconds = refreshed.expiresInSeconds,
        )
        return refreshed.accessToken
    }

    private suspend fun inspectAndPersistVidoGrid(
        accountIdentity: String,
        accessToken: String,
    ) {
        val previousModels = _uiState.value.models
        val previousRecord = _uiState.value.websiteRecord
        val inspection = ProviderAdapterFactory.vidoGridAdapter.inspectAccountAndDiscoverModels(
            accountIdentity = accountIdentity,
            apiBaseUrl = VidoGridOAuthClient.MCP_RESOURCE_URL,
            accessToken = accessToken,
        )
        val now = System.currentTimeMillis()
        val diff = WebsiteHtmlAnalyzer.computeModelCatalogDiff(
            previousModels = previousModels,
            currentModels = inspection.models,
            comparedAgainstMillis = previousRecord?.lastScanMillis ?: now,
        )
        val phase = when {
            inspection.status.freeApiAccessSupported == true && inspection.models.isNotEmpty() ->
                NativeIntegrationPhase.NATIVE_INTEGRATION_COMPLETE
            inspection.models.isNotEmpty() ->
                NativeIntegrationPhase.PARTIALLY_INTEGRATED
            inspection.status.freeApiAccessSupported == false ->
                NativeIntegrationPhase.API_INTEGRATION_REQUIRED
            else ->
                NativeIntegrationPhase.PARTIALLY_INTEGRATED
        }
        val authState = if (inspection.status.freeApiAccessSupported == true && inspection.models.isNotEmpty()) {
            WebsiteAuthVerificationState.SESSION_AUTHORIZED
        } else {
            WebsiteAuthVerificationState.PUBLIC_SCAN_ONLY
        }
        val summary = buildString {
            append("Connected to VidoGrid via official OAuth 2.1 + MCP. ")
            append("Plan: ${inspection.status.planName}. ")
            inspection.status.remainingCredits?.let { append("Credits: $it. ") }
            append("${inspection.models.size} video model(s) discovered. ")
            if (inspection.status.limitationMessage.isNotBlank()) {
                append(inspection.status.limitationMessage)
            }
        }.trim()

        val report = WebsiteCompatibilityReport(
            websiteUrl = "https://vidogrid.net",
            resolvedUrl = VidoGridOAuthClient.MCP_RESOURCE_URL,
            host = "vidogrid.net",
            websiteName = "VidoGrid",
            websiteDescription = "Official VidoGrid MCP Server (OAuth 2.1 + PKCE)",
            httpStatusCode = 200,
            publicScanAllowed = true,
            embedsInWebViewAllowed = false,
            authRequired = true,
            integrationMethod = WebsiteIntegrationMethod.NATIVE_OFFICIAL_API,
            authVerificationState = authState,
            documentationUrls = listOf("https://vidogrid.net/mcp"),
            scanTimestampMillis = now,
            scanSummary = summary,
        )
        val record = WebsiteConnectionRecord(
            websiteUrl = "https://vidogrid.net",
            resolvedUrl = VidoGridOAuthClient.MCP_RESOURCE_URL,
            host = "vidogrid.net",
            websiteName = "VidoGrid",
            username = accountIdentity, // Exact case preserved — never converted into an API key
            integrationMethod = WebsiteIntegrationMethod.NATIVE_OFFICIAL_API,
            authState = authState,
            lastScanMillis = now,
            latestReport = report,
            previousReport = previousRecord?.latestReport,
            integrationPhase = phase,
            modelCatalogDiff = diff,
            discoveredModelCount = inspection.models.size,
        )
        val conn = ProviderConnection(
            websiteUrl = "https://vidogrid.net",
            providerName = "VidoGrid",
            providerType = ProviderType.VIDOGRID_MCP,
            apiBaseUrl = VidoGridOAuthClient.MCP_RESOURCE_URL,
            health = if (inspection.models.isNotEmpty()) ConnectionHealth.CONNECTED else ConnectionHealth.ISSUE,
            authStatus = "${inspection.status.planName} (OAuth 2.1)",
            lastSuccessfulScanMillis = now,
            modelCount = inspection.models.size,
            lastErrorMessage = inspection.status.limitationMessage,
            apiKeyHint = "OAuth 2.1 Token",
        )

        store.saveVidoGridStatus(inspection.status)
        store.saveWebsiteConnectionRecord(record)
        store.saveConnection(conn)
        store.saveDiscoveredModels(inspection.models)

        _uiState.update { cur ->
            val keptModel = inspection.models.firstOrNull { it.id == cur.selectedModelId }
                ?: inspection.models.firstOrNull()
            val updated = cur.copy(
                isAuthorizingOAuth = false,
                oauthStatusMessage = summary,
                vidoGridStatus = inspection.status,
                connection = conn,
                websiteRecord = record,
                websiteUrlInput = "https://vidogrid.net",
                websiteUsernameInput = accountIdentity,
                models = inspection.models,
                selectedModelCategory = "All",
                hasStoredApiToken = true,
                scanError = if (inspection.models.isEmpty()) inspection.status.limitationMessage else null,
            )
            if (keptModel != null) updated.applyModelSelection(keptModel) else updated.copy(selectedModelId = null)
        }
        showToast(
            if (inspection.models.isNotEmpty()) {
                "VidoGrid connected! ${inspection.models.size} model(s) loaded."
            } else {
                inspection.status.limitationMessage.ifBlank { "VidoGrid connected with account limitations." }
            }
        )
    }

    fun toggleConnectionSheet(show: Boolean) {
        _uiState.update { it.copy(showConnectionSheet = show) }
    }

    fun openSubRoute(route: FilmStudioSubRoute) {
        _uiState.update { it.copy(subRoute = route, showConnectionSheet = false) }
    }

    fun connectAndScan() {
        if (_uiState.value.isScanning) return
        val snap = _uiState.value
        val rawUrl = snap.websiteUrlInput
        val exactUsername = snap.websiteUsernameInput // Exact case & spelling preserved!
        val scanStartedAt = System.currentTimeMillis()

        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            connectivityMonitor.refreshNow()
            _uiState.update {
                it.copy(
                    isScanning = true,
                    scanError = null,
                    scanErrorType = null,
                    scanStages = defaultScanStages(),
                    liveScan = LiveScanState(
                        isScanning = true,
                        startedAtMillis = scanStartedAt,
                        completedAtMillis = 0L,
                        pagesAnalyzedCount = 0,
                        currentStageLabel = "Starting website verification…",
                        cancelRequested = false,
                    ),
                )
            }
            ensureTickerRunningIfNeeded()
            try {
                when (
                    val outcome = WebsiteScanner.runWebsiteScan(
                        context = getApplication(),
                        rawWebsiteUrl = rawUrl,
                        exactUsername = exactUsername,
                        store = store,
                        previousRecord = snap.websiteRecord,
                        authorizedApiToken = snap.apiTokenInput,
                        proxyUrl = snap.proxyUrlInput,
                        previousModels = snap.models,
                        onStagesUpdated = { updatedStages ->
                            val activeLabel = updatedStages.firstOrNull { it.status == com.lufash.ai.filmstudio.model.ScanStageStatus.PROCESSING }?.title
                            _uiState.update { cur ->
                                cur.copy(
                                    scanStages = updatedStages,
                                    liveScan = if (activeLabel != null) {
                                        cur.liveScan.copy(currentStageLabel = activeLabel)
                                    } else {
                                        cur.liveScan
                                    },
                                )
                            }
                        },
                        onPageAnalyzed = { count, label ->
                            _uiState.update { cur ->
                                cur.copy(
                                    liveScan = cur.liveScan.copy(
                                        pagesAnalyzedCount = count,
                                        currentStageLabel = label,
                                    ),
                                )
                            }
                        },
                    )
                ) {
                    is ScanOutcome.Success -> {
                        val finishedAt = System.currentTimeMillis()
                        val previousSelectionId = _uiState.value.selectedModelId
                        val preservedModel = outcome.models.firstOrNull { it.id == previousSelectionId }
                            ?: outcome.models.firstOrNull()
                        val pages = outcome.record.universalProfile?.pagesAnalyzedCount ?: _uiState.value.liveScan.pagesAnalyzedCount.coerceAtLeast(1)
                        val hasTokenNow = !store.loadApiKey().isNullOrBlank()
                        _uiState.update { cur ->
                            val base = cur.copy(
                                isScanning = false,
                                scanError = null,
                                scanErrorType = null,
                                websiteRecord = outcome.record,
                                connection = outcome.connection,
                                models = outcome.models,
                                selectedModelId = preservedModel?.id,
                                selectedModelCategory = "All",
                                apiTokenInput = "", // Clear plaintext secret from UI state immediately
                                hasStoredApiToken = hasTokenNow,
                                showConnectionSheet = false,
                                liveScan = cur.liveScan.copy(
                                    isScanning = false,
                                    completedAtMillis = finishedAt,
                                    pagesAnalyzedCount = pages,
                                    currentStageLabel = outcome.record.integrationPhase.label,
                                    cancelRequested = false,
                                ),
                            )
                            if (preservedModel != null) base.applyModelSelection(preservedModel) else base
                        }
                        val syncMsg = if (outcome.record.modelCatalogDiff?.hasChanges == true) {
                            " Model catalog synced."
                        } else {
                            ""
                        }
                        val summaryToast = if (outcome.record.isAccountVerified) {
                            "Connected ${outcome.record.websiteName}: ${outcome.models.size} native model(s) ready.$syncMsg"
                        } else {
                            "Analysis complete for ${outcome.record.websiteName} ($pages page(s)).$syncMsg"
                        }
                        showToast(summaryToast)
                    }

                    is ScanOutcome.Failure -> {
                        val finishedAt = System.currentTimeMillis()
                        _uiState.update { cur ->
                            cur.copy(
                                isScanning = false,
                                scanError = outcome.reason,
                                scanErrorType = outcome.errorType,
                                liveScan = cur.liveScan.copy(
                                    isScanning = false,
                                    completedAtMillis = finishedAt,
                                    currentStageLabel = "Scan failed: ${outcome.errorType.title}",
                                    cancelRequested = false,
                                ),
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                val stoppedAt = System.currentTimeMillis()
                _uiState.update { cur ->
                    cur.copy(
                        isScanning = false,
                        liveScan = cur.liveScan.copy(
                            isScanning = false,
                            completedAtMillis = stoppedAt,
                            currentStageLabel = "Scan cancelled by user",
                            cancelRequested = false,
                        ),
                    )
                }
                throw ce
            }
        }
    }

    fun cancelWebsiteScan() {
        if (!_uiState.value.isScanning) return
        val stoppedAt = System.currentTimeMillis()
        _uiState.update { cur ->
            cur.copy(
                liveScan = cur.liveScan.copy(
                    cancelRequested = true,
                    currentStageLabel = "Cancelling scan…",
                ),
            )
        }
        scanJob?.cancel()
        scanJob = null
        _uiState.update { cur ->
            cur.copy(
                isScanning = false,
                liveScan = cur.liveScan.copy(
                    isScanning = false,
                    completedAtMillis = stoppedAt,
                    currentStageLabel = "Scan cancelled by user",
                    cancelRequested = false,
                ),
            )
        }
        showToast("Website scan cancelled.")
    }

    fun rescanWebsite() {
        val conn = _uiState.value.connection
        if (conn?.providerType == ProviderType.VIDOGRID_MCP) {
            _uiState.update { it.copy(showConnectionSheet = false) }
            refreshVidoGridAccountAndModels()
            return
        }
        val record = _uiState.value.websiteRecord ?: return
        _uiState.update {
            it.copy(
                websiteUrlInput = record.websiteUrl,
                websiteUsernameInput = record.username, // Preserve exact case
                showConnectionSheet = false,
            )
        }
        connectAndScan()
    }

    fun importAvailableFeatures() {
        val record = _uiState.value.websiteRecord ?: return
        val eligibleIds = record.latestReport.features
            .filter {
                it.status == FeatureSupportStatus.VERIFIED_SUPPORTED ||
                    it.status == FeatureSupportStatus.REQUIRES_LOGIN_SESSION
            }
            .map { it.id }
        if (eligibleIds.isEmpty()) {
            showToast("No compatible features were detected to import yet.")
            return
        }
        val updated = record.copy(importedFeatureIds = eligibleIds)
        store.saveWebsiteConnectionRecord(updated)
        _uiState.update { it.copy(websiteRecord = updated) }
        showToast("Imported ${eligibleIds.size} compatible feature(s) into Lufash AI.")
    }

    fun markAuthorizedSessionVerified() {
        val record = _uiState.value.websiteRecord ?: return
        val now = System.currentTimeMillis()
        val updatedReport = record.latestReport.copy(
            authVerificationState = WebsiteAuthVerificationState.SESSION_AUTHORIZED,
        )
        val updated = record.copy(
            authState = WebsiteAuthVerificationState.SESSION_AUTHORIZED,
            latestReport = updatedReport,
            sessionVerifiedAtMillis = now,
        )
        store.saveWebsiteConnectionRecord(updated)
        val legacy = _uiState.value.connection?.copy(
            health = ConnectionHealth.CONNECTED,
            authStatus = WebsiteAuthVerificationState.SESSION_AUTHORIZED.label,
            lastErrorMessage = "",
        )
        if (legacy != null) store.saveConnection(legacy)
        _uiState.update { it.copy(websiteRecord = updated, connection = legacy ?: it.connection) }
        showToast("Session verified for ${updated.username} on ${updated.websiteName}.")
    }

    /**
     * Strict No-Browser / No-WebView rule:
     * Opens the native Lufash AI Model Studio if models are available;
     * otherwise stays on the native Connection Setup screen with an honest explanation.
     */
    fun openNativeStudioOrConnection() {
        val snap = _uiState.value
        if (snap.models.isNotEmpty() && snap.connection != null) {
            _uiState.update {
                it.copy(
                    showConnectionSheet = false,
                    subRoute = FilmStudioSubRoute.WORKSPACE,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    showConnectionSheet = false,
                    subRoute = FilmStudioSubRoute.CONNECTION,
                )
            }
            showToast("Connect an authorized API token or backend proxy to load models natively.")
        }
    }

    fun openChangeWebsite() {
        _uiState.update {
            it.copy(
                showConnectionSheet = false,
                subRoute = FilmStudioSubRoute.CONNECTION,
                scanError = null,
                scanErrorType = null,
                scanStages = defaultScanStages(),
            )
        }
    }

    fun openReconstructedFeature(entry: FeatureRegistryEntry) {
        val snap = _uiState.value
        val hasNativeModels = snap.models.isNotEmpty() && !store.loadApiKey().isNullOrBlank()
        if (entry.classification == FeatureClassification.FULLY_INTEGRATABLE && hasNativeModels) {
            _uiState.update { it.copy(subRoute = FilmStudioSubRoute.WORKSPACE, showConnectionSheet = false) }
            showToast("Opened ${entry.name} in Lufash AI Native Studio.")
            return
        }
        showToast("${entry.name} requires an authorized native API — Lufash AI does not open a browser or WebView.")
    }

    fun disconnect() {
        jobPollers.values.forEach { it.cancel() }
        jobPollers.clear()
        scanJob?.cancel()
        val currentHost = _uiState.value.websiteRecord?.resolvedUrl
        store.clearConnectionAndSecret()
        _uiState.update {
            it.copy(
                connection = null,
                websiteRecord = null,
                models = emptyList(),
                selectedModelId = null,
                selectedModelCategory = "All",
                apiTokenInput = "",
                hasStoredApiToken = false,
                proxyUrlInput = "",
                scanError = null,
                scanErrorType = null,
                scanStages = defaultScanStages(),
                liveScan = LiveScanState(),
                showConnectionSheet = false,
                subRoute = FilmStudioSubRoute.CONNECTION,
                activeJob = null,
                vidoGridStatus = null,
                isAuthorizingOAuth = false,
                oauthStatusMessage = null,
            )
        }
        val label = currentHost?.let { runCatching { Uri.parse(it).host }.getOrNull() } ?: "website"
        showToast("Disconnected from $label and cleared encrypted credentials.")
    }

    fun selectModel(modelId: String) {
        val model = _uiState.value.models.firstOrNull { it.id == modelId } ?: return
        _uiState.update { it.applyModelSelection(model) }
    }

    fun setGenerationMode(mode: String) {
        _uiState.update { it.copy(generationMode = mode) }
    }

    // ---- Native Android Gallery / File Reference Image System ----

    fun addReferenceImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val selectedModel = _uiState.value.selectedModel
        val modelMax = selectedModel?.maxReferenceImages?.takeIf { it > 0 }
        val current = _uiState.value.referenceImages

        val available = if (modelMax != null) (modelMax - current.size) else Int.MAX_VALUE
        if (modelMax != null && available <= 0) {
            _uiState.update {
                it.copy(imageImportError = "Maximum $modelMax reference image(s) allowed for ${selectedModel.name}.")
            }
            return
        }

        val toImport = uris.take(available)
        viewModelScope.launch {
            _uiState.update {
                it.copy(isImportingImages = true, imageImportProgress = 0.05f, imageImportError = null)
            }
            val ctx = getApplication<Application>()
            val imported = mutableListOf<FilmStudioImageItem>()
            var lastError: String? = null

            toImport.forEachIndexed { idx, uri ->
                val result = ReferenceImageManager.importImageUri(
                    context = ctx,
                    uri = uri,
                    onProgress = { pct ->
                        val overall = (idx + pct) / toImport.size.toFloat()
                        _uiState.update { it.copy(imageImportProgress = overall.coerceIn(0f, 1f)) }
                    },
                )
                when (result) {
                    is ImageImportResult.Success -> imported.add(result.item)
                    is ImageImportResult.Error -> lastError = result.reason
                }
            }

            _uiState.update { cur ->
                val merged = if (modelMax != null) {
                    (cur.referenceImages + imported).take(modelMax)
                } else {
                    cur.referenceImages + imported
                }
                store.saveReferenceImagesDraft(merged)
                cur.copy(
                    referenceImages = merged,
                    isImportingImages = false,
                    imageImportProgress = 0f,
                    imageImportError = lastError,
                )
            }
            if (imported.isNotEmpty()) {
                showToast("Added ${imported.size} image(s) from gallery.")
            } else if (lastError != null) {
                showToast(lastError!!)
            }
        }
    }

    fun replaceReferenceImage(targetId: String, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingImages = true, imageImportProgress = 0.1f, imageImportError = null) }
            val result = ReferenceImageManager.importImageUri(
                context = getApplication(),
                uri = uri,
                onProgress = { pct -> _uiState.update { it.copy(imageImportProgress = pct) } },
            )
            when (result) {
                is ImageImportResult.Success -> {
                    _uiState.update { cur ->
                        val old = cur.referenceImages.firstOrNull { it.id == targetId }
                        ReferenceImageManager.deletePersistedCopy(old)
                        val updated = cur.referenceImages.map { if (it.id == targetId) result.item else it }
                        store.saveReferenceImagesDraft(updated)
                        cur.copy(
                            referenceImages = updated,
                            isImportingImages = false,
                            imageImportProgress = 0f,
                        )
                    }
                    showToast("Reference image replaced.")
                }
                is ImageImportResult.Error -> {
                    _uiState.update {
                        it.copy(isImportingImages = false, imageImportProgress = 0f, imageImportError = result.reason)
                    }
                    showToast(result.reason)
                }
            }
        }
    }

    fun removeReferenceImage(id: String) {
        _uiState.update { cur ->
            val old = cur.referenceImages.firstOrNull { it.id == id }
            ReferenceImageManager.deletePersistedCopy(old)
            val next = cur.referenceImages.filterNot { it.id == id }
            store.saveReferenceImagesDraft(next)
            cur.copy(referenceImages = next, imageImportError = null)
        }
    }

    fun moveReferenceImage(index: Int, delta: Int) {
        _uiState.update { state ->
            val list = state.referenceImages.toMutableList()
            val target = index + delta
            if (index !in list.indices || target !in list.indices) return@update state
            val tmp = list[index]
            list[index] = list[target]
            list[target] = tmp
            store.saveReferenceImagesDraft(list)
            state.copy(referenceImages = list)
        }
    }

    fun setFirstFrame(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingImages = true, imageImportProgress = 0.1f, imageImportError = null) }
            when (val result = ReferenceImageManager.importImageUri(getApplication(), uri)) {
                is ImageImportResult.Success -> {
                    ReferenceImageManager.deletePersistedCopy(_uiState.value.firstFrame)
                    store.saveFirstFrameDraft(result.item)
                    _uiState.update {
                        it.copy(firstFrame = result.item, isImportingImages = false, imageImportProgress = 0f)
                    }
                    showToast("First frame saved.")
                }
                is ImageImportResult.Error -> {
                    _uiState.update {
                        it.copy(isImportingImages = false, imageImportProgress = 0f, imageImportError = result.reason)
                    }
                    showToast(result.reason)
                }
            }
        }
    }

    fun clearFirstFrame() {
        ReferenceImageManager.deletePersistedCopy(_uiState.value.firstFrame)
        store.saveFirstFrameDraft(null)
        _uiState.update { it.copy(firstFrame = null) }
    }

    fun setLastFrame(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingImages = true, imageImportProgress = 0.1f, imageImportError = null) }
            when (val result = ReferenceImageManager.importImageUri(getApplication(), uri)) {
                is ImageImportResult.Success -> {
                    ReferenceImageManager.deletePersistedCopy(_uiState.value.lastFrame)
                    store.saveLastFrameDraft(result.item)
                    _uiState.update {
                        it.copy(lastFrame = result.item, isImportingImages = false, imageImportProgress = 0f)
                    }
                    showToast("Last frame saved.")
                }
                is ImageImportResult.Error -> {
                    _uiState.update {
                        it.copy(isImportingImages = false, imageImportProgress = 0f, imageImportError = result.reason)
                    }
                    showToast(result.reason)
                }
            }
        }
    }

    fun clearLastFrame() {
        ReferenceImageManager.deletePersistedCopy(_uiState.value.lastFrame)
        store.saveLastFrameDraft(null)
        _uiState.update { it.copy(lastFrame = null) }
    }

    fun dismissImageImportError() {
        _uiState.update { it.copy(imageImportError = null) }
    }

    fun updatePrompt(value: String) {
        store.saveDraftPrompt(value)
        _uiState.update { it.copy(mainPrompt = value, generationError = null) }
    }

    fun clearPrompt() {
        store.saveDraftPrompt("")
        _uiState.update {
            it.copy(
                mainPrompt = "",
                negativePrompt = "",
                cameraMovement = "",
                actionDescription = "",
                sceneDescription = "",
                seedInput = "",
                generationError = null,
            )
        }
    }

    fun updateNegativePrompt(value: String) = _uiState.update { it.copy(negativePrompt = value) }
    fun updateCameraMovement(value: String) = _uiState.update { it.copy(cameraMovement = value) }
    fun updateActionDescription(value: String) = _uiState.update { it.copy(actionDescription = value) }
    fun updateSceneDescription(value: String) = _uiState.update { it.copy(sceneDescription = value) }
    fun updateSeed(value: String) = _uiState.update { it.copy(seedInput = value.filter { ch -> ch.isDigit() }.take(12)) }
    fun selectDuration(seconds: Int) = _uiState.update { it.copy(selectedDuration = seconds) }
    fun selectResolution(resolution: String) = _uiState.update { it.copy(selectedResolution = resolution) }
    fun selectAspectRatio(ratio: String) = _uiState.update { it.copy(selectedAspectRatio = ratio) }
    fun selectFps(fps: Int) = _uiState.update { it.copy(selectedFps = fps) }
    fun selectOutputFormat(format: String) = _uiState.update { it.copy(selectedOutputFormat = format) }

    fun generateCinematicVideo() {
        val snap = _uiState.value
        val record = snap.websiteRecord
        if (record == null) {
            _uiState.update { it.copy(generationError = "Connect your website account first.") }
            return
        }
        val conn = snap.connection
        val model = snap.selectedModel
        val apiKey = store.loadApiKey()

        // Strict No-Browser / No-WebView rule: never silently open a website browser.
        if (conn == null || model == null || apiKey.isNullOrBlank()) {
            val msg = "Authorized API credentials and discovered models are required for native generation. Lufash AI does not fall back to an embedded browser or WebView."
            _uiState.update { it.copy(generationError = msg) }
            showToast("Connect an authorized API token to generate natively.")
            return
        }

        val combinedPrompt = buildString {
            append(snap.mainPrompt.trim())
            if (snap.sceneDescription.isNotBlank()) append(". Scene: ${snap.sceneDescription.trim()}")
            if (snap.actionDescription.isNotBlank()) append(". Action: ${snap.actionDescription.trim()}")
            if (snap.cameraMovement.isNotBlank()) append(". Camera: ${snap.cameraMovement.trim()}")
        }.trim()

        if (combinedPrompt.length < 3) {
            _uiState.update { it.copy(generationError = "Describe your video before generating.") }
            return
        }

        val localId = "fs_job_${System.currentTimeMillis()}"
        val startedAt = System.currentTimeMillis()
        val seedVal = if (model.supportsSeed) snap.seedInput.toLongOrNull() else null
        val initialJob = FilmStudioJob(
            localId = localId,
            providerName = conn.providerName,
            providerType = conn.providerType,
            modelId = model.id,
            modelName = model.name,
            modeLabel = snap.generationMode,
            prompt = combinedPrompt,
            negativePrompt = if (model.supportsNegativePrompt) snap.negativePrompt.trim() else "",
            cameraMovement = snap.cameraMovement.trim(),
            actionDescription = snap.actionDescription.trim(),
            sceneDescription = snap.sceneDescription.trim(),
            seed = seedVal,
            durationSeconds = snap.selectedDuration,
            resolution = snap.selectedResolution,
            aspectRatio = snap.selectedAspectRatio,
            fps = snap.selectedFps,
            outputFormat = snap.selectedOutputFormat,
            referenceImageUris = snap.referenceImages.map { it.uriString },
            firstFrameUri = snap.firstFrame?.uriString,
            lastFrameUri = snap.lastFrame?.uriString,
            status = FilmStudioJobStatus.UPLOADING_IMAGES,
            statusDetail = "Validating inputs and submitting to ${conn.providerName}…",
            createdAtMillis = startedAt,
            updatedAtMillis = startedAt,
        )

        val initialLiveJob = LiveProcessingJob(
            localId = localId,
            providerName = conn.providerName,
            providerType = conn.providerType,
            modelId = model.id,
            modelName = model.name,
            prompt = combinedPrompt,
            stage = LiveGenerationStage.GENERATION_STARTED,
            stageDetail = "Validating inputs and submitting to ${conn.providerName}…",
            startedAtMillis = startedAt,
            referenceImageUris = initialJob.referenceImageUris,
            firstFrameUri = initialJob.firstFrameUri,
            lastFrameUri = initialJob.lastFrameUri,
        )

        upsertLiveJob(initialLiveJob)
        _uiState.update { it.copy(activeJob = initialJob, generationError = null) }
        ensureTickerRunningIfNeeded()

        launchLiveJobCoroutine(
            conn = conn,
            apiKey = apiKey,
            model = model,
            initialJob = initialJob,
            initialLiveJob = initialLiveJob,
            skipSubmit = false,
        )
    }

    private fun launchLiveJobCoroutine(
        conn: com.lufash.ai.filmstudio.model.ProviderConnection,
        apiKey: String,
        model: FilmStudioModel?,
        initialJob: FilmStudioJob,
        initialLiveJob: LiveProcessingJob,
        skipSubmit: Boolean,
    ) {
        val localId = initialLiveJob.localId
        jobPollers[localId]?.cancel()
        val jobCoroutine = viewModelScope.launch {
            val adapter = ProviderAdapterFactory.getAdapter(conn.providerType)
            var currentJob = initialJob
            var live = initialLiveJob

            if (!skipSubmit) {
                requireNotNull(model)
                live = live.copy(
                    stage = LiveGenerationStage.REQUEST_SUBMITTED,
                    stageDetail = "Submitting generation request to ${conn.providerName}…",
                )
                upsertLiveJob(live)

                val effectiveToken = if (conn.providerType == ProviderType.VIDOGRID_MCP) {
                    getValidVidoGridAccessToken() ?: apiKey
                } else {
                    apiKey
                }
                val submitResult = adapter.submitJob(
                    context = getApplication(),
                    apiBaseUrl = conn.apiBaseUrl,
                    apiKey = effectiveToken,
                    model = model,
                    job = initialJob,
                )

                val submitted = submitResult.getOrElse { err ->
                    val errText = err.message ?: "Provider rejected generation request."
                    val failedJob = initialJob.copy(
                        status = FilmStudioJobStatus.FAILED,
                        statusDetail = "Submission failed",
                        errorMessage = errText,
                        updatedAtMillis = System.currentTimeMillis(),
                    )
                    persistJob(failedJob)
                    upsertLiveJob(
                        live.copy(
                            stage = LiveGenerationStage.FAILED,
                            stageDetail = "Submission failed",
                            errorMessage = errText,
                            completedAtMillis = System.currentTimeMillis(),
                        )
                    )
                    _uiState.update { cur ->
                        cur.copy(
                            activeJob = if (cur.activeJob?.localId == localId) null else cur.activeJob,
                            generationError = errText,
                        )
                    }
                    return@launch
                }

                val now = System.currentTimeMillis()
                currentJob = initialJob.copy(
                    remoteJobId = submitted.remoteJobId,
                    status = submitted.status,
                    statusDetail = submitted.statusDetail,
                    videoUrl = submitted.videoUrl,
                    updatedAtMillis = now,
                )
                live = live.copy(
                    remoteJobId = submitted.remoteJobId,
                    stage = when (submitted.status) {
                        FilmStudioJobStatus.QUEUED -> LiveGenerationStage.QUEUED
                        FilmStudioJobStatus.PROCESSING -> LiveGenerationStage.PROCESSING_STARTED
                        FilmStudioJobStatus.COMPLETED -> LiveGenerationStage.COMPLETED
                        else -> LiveGenerationStage.REQUEST_ACCEPTED
                    },
                    stageDetail = submitted.statusDetail,
                    queueEnteredAtMillis = if (submitted.status == FilmStudioJobStatus.QUEUED) now else null,
                    processingStartedAtMillis = if (submitted.status == FilmStudioJobStatus.PROCESSING) now else null,
                    videoUrl = submitted.videoUrl,
                )
                persistJob(currentJob)
                upsertLiveJob(live)
                _uiState.update { cur ->
                    cur.copy(activeJob = if (cur.activeJob?.localId == localId) currentJob else cur.activeJob)
                }

                if (currentJob.status == FilmStudioJobStatus.COMPLETED && currentJob.videoUrl.isNotBlank()) {
                    val doneAt = System.currentTimeMillis()
                    upsertLiveJob(live.copy(stage = LiveGenerationStage.COMPLETED, completedAtMillis = doneAt))
                    _uiState.update { cur ->
                        cur.copy(
                            activeJob = if (cur.activeJob?.localId == localId) null else cur.activeJob,
                            resultJob = currentJob,
                        )
                    }
                    return@launch
                }
            }

            if (live.remoteJobId.isBlank()) return@launch

            repeat(90) {
                delay(4000L)
                val latestLive = _uiState.value.liveJobs.firstOrNull { it.localId == localId } ?: return@launch
                if (latestLive.isTerminal || latestLive.cancelRequested) return@launch

                val pollToken = if (conn.providerType == ProviderType.VIDOGRID_MCP) {
                    getValidVidoGridAccessToken() ?: apiKey
                } else {
                    apiKey
                }
                val poll = adapter.pollStatus(conn.apiBaseUrl, pollToken, latestLive.remoteJobId)
                    .getOrElse { err ->
                        val msg = err.message ?: "Network interruption while checking status."
                        val isAuthErr = msg.contains("HTTP 401") || msg.contains("HTTP 403")
                        // Preserve remoteJobId so user never accidentally submits a duplicate job!
                        upsertLiveJob(
                            latestLive.copy(
                                networkInterrupted = !isAuthErr,
                                sessionExpired = isAuthErr,
                                errorMessage = msg,
                                stageDetail = if (isAuthErr) "Session expired — sign in again to check status." else "Network interrupted — tap Retry Polling to resume.",
                            )
                        )
                        _uiState.update { cur ->
                            cur.copy(
                                activeJob = if (cur.activeJob?.localId == localId) null else cur.activeJob,
                                generationError = msg,
                            )
                        }
                        return@launch
                    }

                val now = System.currentTimeMillis()
                val mappedStage = when {
                    poll.status == FilmStudioJobStatus.QUEUED -> LiveGenerationStage.QUEUED
                    poll.status == FilmStudioJobStatus.PROCESSING && (poll.providerProgressPercent ?: 0) >= 90 -> LiveGenerationStage.FINALIZING
                    poll.status == FilmStudioJobStatus.PROCESSING && (poll.providerProgressPercent ?: 0) > 0 -> LiveGenerationStage.RENDERING
                    poll.status == FilmStudioJobStatus.PROCESSING -> LiveGenerationStage.PROCESSING_STARTED
                    poll.status == FilmStudioJobStatus.COMPLETED -> LiveGenerationStage.COMPLETED
                    poll.status == FilmStudioJobStatus.CANCELLED -> LiveGenerationStage.CANCELLED
                    poll.status == FilmStudioJobStatus.FAILED -> LiveGenerationStage.FAILED
                    else -> latestLive.stage
                }

                currentJob = currentJob.copy(
                    remoteJobId = latestLive.remoteJobId,
                    status = poll.status,
                    statusDetail = poll.statusDetail,
                    providerProgressPercent = poll.providerProgressPercent,
                    videoUrl = poll.videoUrl.ifBlank { currentJob.videoUrl },
                    errorMessage = poll.errorMessage,
                    updatedAtMillis = now,
                )
                live = latestLive.copy(
                    stage = mappedStage,
                    stageDetail = poll.statusDetail.ifBlank { mappedStage.label },
                    reportedProgressPercent = poll.providerProgressPercent,
                    estimatedRemainingSeconds = poll.estimatedRemainingSeconds,
                    queueEnteredAtMillis = latestLive.queueEnteredAtMillis ?: if (mappedStage == LiveGenerationStage.QUEUED) now else null,
                    processingStartedAtMillis = latestLive.processingStartedAtMillis
                        ?: if (mappedStage == LiveGenerationStage.PROCESSING_STARTED || mappedStage == LiveGenerationStage.RENDERING) now else null,
                    completedAtMillis = if (poll.status == FilmStudioJobStatus.COMPLETED || poll.status == FilmStudioJobStatus.FAILED || poll.status == FilmStudioJobStatus.CANCELLED) now else null,
                    videoUrl = poll.videoUrl.ifBlank { latestLive.videoUrl },
                    errorMessage = poll.errorMessage,
                    networkInterrupted = false,
                    sessionExpired = false,
                    resourceInfo = LiveJobResourceInfo(
                        processingEngine = poll.computeInfo,
                        renderingStatus = poll.renderingStatus,
                        computeInfo = poll.computeInfo,
                        queuePosition = poll.queuePosition,
                    ),
                )
                persistJob(currentJob)
                upsertLiveJob(live)
                _uiState.update { cur ->
                    cur.copy(activeJob = if (cur.activeJob?.localId == localId) currentJob else cur.activeJob)
                }

                when (poll.status) {
                    FilmStudioJobStatus.COMPLETED -> {
                        if (currentJob.videoUrl.isBlank()) {
                            upsertLiveJob(
                                live.copy(
                                    stage = LiveGenerationStage.FAILED,
                                    errorMessage = "Provider marked job complete without returning a video URL.",
                                )
                            )
                        } else {
                            _uiState.update { cur ->
                                cur.copy(
                                    activeJob = if (cur.activeJob?.localId == localId) null else cur.activeJob,
                                    resultJob = currentJob,
                                    subRoute = FilmStudioSubRoute.RESULT,
                                )
                            }
                        }
                        return@launch
                    }
                    FilmStudioJobStatus.FAILED, FilmStudioJobStatus.CANCELLED -> {
                        _uiState.update { cur ->
                            cur.copy(
                                activeJob = if (cur.activeJob?.localId == localId) null else cur.activeJob,
                                generationError = currentJob.errorMessage.ifBlank { "Generation ${currentJob.status.name.lowercase()}." },
                            )
                        }
                        return@launch
                    }
                    else -> Unit
                }
            }

            upsertLiveJob(
                live.copy(
                    networkInterrupted = true,
                    stageDetail = "Polling paused after timeout. Remote Job ID preserved — tap Retry Polling to check status.",
                )
            )
            _uiState.update { cur ->
                cur.copy(
                    activeJob = if (cur.activeJob?.localId == localId) null else cur.activeJob,
                    generationError = "Polling timed out while waiting for job ${live.remoteJobId}.",
                )
            }
        }
        jobPollers[localId] = jobCoroutine
        jobCoroutine.invokeOnCompletion { jobPollers.remove(localId) }
    }

    /**
     * Sends a real cancellation request to the connected backend.
     * Prevents duplicate requests and displays "Cancelled" ONLY after backend confirmation.
     * Preserves prompt & reference images!
     */
    fun cancelLiveJob(localId: String) {
        val current = _uiState.value.liveJobs.firstOrNull { it.localId == localId } ?: return
        if (current.isTerminal || current.cancelRequested) return

        val pendingCancel = RealTimeJobTracker.beginCancelRequest(current)
        upsertLiveJob(pendingCancel)
        jobPollers[localId]?.cancel()
        jobPollers.remove(localId)

        if (current.remoteJobId.isBlank()) {
            val confirmed = RealTimeJobTracker.applyConfirmedCancellation(
                pendingCancel,
                detail = "Cancelled before remote submission completed.",
            )
            upsertLiveJob(confirmed)
            _uiState.update { cur ->
                cur.copy(activeJob = if (cur.activeJob?.localId == localId) null else cur.activeJob)
            }
            showToast("Generation cancelled.")
            return
        }

        val conn = _uiState.value.connection
        val apiKey = store.loadApiKey()
        if (conn == null || apiKey.isNullOrBlank()) {
            upsertLiveJob(
                RealTimeJobTracker.applyCancelUnavailable(
                    pendingCancel,
                    reason = "No active API credentials to send cancellation. Local polling stopped.",
                )
            )
            showToast("Cancellation unavailable — stopped local polling.")
            return
        }

        viewModelScope.launch {
            val adapter = ProviderAdapterFactory.getAdapter(conn.providerType)
            when (val outcome = adapter.cancelJob(conn.apiBaseUrl, apiKey, current.remoteJobId)) {
                is CancelJobOutcome.Confirmed -> {
                    upsertLiveJob(RealTimeJobTracker.applyConfirmedCancellation(pendingCancel, detail = outcome.detail))
                    _uiState.update { cur ->
                        cur.copy(activeJob = if (cur.activeJob?.localId == localId) null else cur.activeJob)
                    }
                    showToast("Cancellation confirmed by ${current.providerName}.")
                }
                is CancelJobOutcome.Unavailable -> {
                    upsertLiveJob(RealTimeJobTracker.applyCancelUnavailable(pendingCancel, reason = outcome.reason))
                    _uiState.update { cur ->
                        cur.copy(activeJob = if (cur.activeJob?.localId == localId) null else cur.activeJob)
                    }
                    showToast("Cancellation unavailable on ${current.providerName}.")
                }
                is CancelJobOutcome.Failed -> {
                    upsertLiveJob(RealTimeJobTracker.applyCancelFailure(pendingCancel, error = outcome.error))
                    showToast("Cancellation failed: ${outcome.error}")
                }
            }
        }
    }

    fun resumeJobPolling(localId: String) {
        val live = _uiState.value.liveJobs.firstOrNull { it.localId == localId } ?: return
        val conn = _uiState.value.connection ?: return
        val apiKey = store.loadApiKey() ?: return
        if (live.remoteJobId.isBlank() || live.isTerminal) return

        val resumed = live.copy(
            networkInterrupted = false,
            sessionExpired = false,
            errorMessage = "",
            stageDetail = "Reconnecting status check for ${live.remoteJobId}…",
        )
        upsertLiveJob(resumed)
        ensureTickerRunningIfNeeded()

        val existingJob = _uiState.value.jobsHistory.firstOrNull { it.localId == localId }
            ?: FilmStudioJob(
                localId = live.localId,
                remoteJobId = live.remoteJobId,
                providerName = live.providerName,
                providerType = live.providerType,
                modelId = live.modelId,
                modelName = live.modelName,
                modeLabel = "RESUMED",
                prompt = live.prompt,
                videoUrl = live.videoUrl,
                status = FilmStudioJobStatus.PROCESSING,
                createdAtMillis = live.startedAtMillis,
            )

        launchLiveJobCoroutine(
            conn = conn,
            apiKey = apiKey,
            model = null,
            initialJob = existingJob,
            initialLiveJob = resumed,
            skipSubmit = true,
        )
        showToast("Resumed checking job ${live.remoteJobId}.")
    }

    fun dismissLiveJob(localId: String) {
        jobPollers[localId]?.cancel()
        jobPollers.remove(localId)
        _uiState.update { cur ->
            val next = cur.liveJobs.filterNot { it.localId == localId }
            store.saveLiveJobs(next)
            cur.copy(liveJobs = next)
        }
    }

    fun openCompletedLiveJob(localId: String) {
        val live = _uiState.value.liveJobs.firstOrNull { it.localId == localId } ?: return
        if (live.videoUrl.isBlank()) return
        val job = _uiState.value.jobsHistory.firstOrNull { it.localId == localId }
            ?: FilmStudioJob(
                localId = live.localId,
                remoteJobId = live.remoteJobId,
                providerName = live.providerName,
                providerType = live.providerType,
                modelId = live.modelId,
                modelName = live.modelName,
                modeLabel = "LIVE",
                prompt = live.prompt,
                videoUrl = live.videoUrl,
                status = FilmStudioJobStatus.COMPLETED,
                createdAtMillis = live.startedAtMillis,
                updatedAtMillis = live.completedAtMillis ?: System.currentTimeMillis(),
            )
        _uiState.update { it.copy(resultJob = job, subRoute = FilmStudioSubRoute.RESULT) }
    }

    fun cancelActiveJobPolling() {
        val active = _uiState.value.activeJob
        if (active != null) {
            cancelLiveJob(active.localId)
        }
    }

    private fun upsertLiveJob(job: LiveProcessingJob) {
        _uiState.update { cur ->
            val next = listOf(job) + cur.liveJobs.filterNot { it.localId == job.localId }
            val trimmed = next.take(25)
            store.saveLiveJobs(trimmed)
            cur.copy(liveJobs = trimmed)
        }
        ensureTickerRunningIfNeeded()
    }

    private fun ensureTickerRunningIfNeeded() {
        val needsTick = _uiState.value.liveScan.isScanning || _uiState.value.liveJobs.any { it.isActive }
        if (!needsTick) return
        if (tickerJob?.isActive == true) return
        tickerJob = viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _liveTickMillis.value = now
                val keepTicking = _uiState.value.liveScan.isScanning || _uiState.value.liveJobs.any { it.isActive }
                if (!keepTicking) break
                delay(1000L)
            }
        }
    }

    fun saveJobToLibrary(job: FilmStudioJob) {
        val current = _uiState.value.projectLibrary
        if (current.any { it.id == job.localId }) {
            showToast("Already saved in Project Library.")
            return
        }
        val item = FilmStudioProjectItem(
            id = job.localId,
            remoteJobId = job.remoteJobId,
            title = job.prompt.take(56).ifBlank { job.modelName },
            prompt = job.prompt,
            modelName = job.modelName,
            providerName = job.providerName,
            durationSeconds = job.durationSeconds,
            resolution = job.resolution,
            aspectRatio = job.aspectRatio,
            videoUrl = job.videoUrl,
            referenceImageUris = job.referenceImageUris,
        )
        val next = (listOf(item) + current).take(100)
        store.saveProjectLibrary(next)
        _uiState.update { it.copy(projectLibrary = next) }
        showToast("Saved to Film Studio Project Library.")
    }

    fun deleteProjectItem(id: String) {
        val next = _uiState.value.projectLibrary.filterNot { it.id == id }
        store.saveProjectLibrary(next)
        _uiState.update { it.copy(projectLibrary = next) }
        showToast("Removed from Project Library.")
    }

    fun openProjectItemInPlayer(item: FilmStudioProjectItem) {
        val pseudoJob = FilmStudioJob(
            localId = item.id,
            remoteJobId = item.remoteJobId,
            providerName = item.providerName,
            providerType = _uiState.value.connection?.providerType ?: com.lufash.ai.filmstudio.model.ProviderType.OPENAI_COMPAT,
            modelId = item.id,
            modelName = item.modelName,
            modeLabel = "SAVED",
            prompt = item.prompt,
            durationSeconds = item.durationSeconds,
            resolution = item.resolution,
            aspectRatio = item.aspectRatio,
            videoUrl = item.videoUrl,
            referenceImageUris = item.referenceImageUris,
            status = FilmStudioJobStatus.COMPLETED,
            createdAtMillis = item.savedAtMillis,
            updatedAtMillis = item.savedAtMillis,
        )
        _uiState.update { it.copy(resultJob = pseudoJob, subRoute = FilmStudioSubRoute.RESULT) }
    }

    fun downloadVideo(job: FilmStudioJob) {
        val check = UrlSecurityValidator.validateHttpsUrl(job.videoUrl)
        if (check is UrlValidationResult.Invalid) {
            showToast("Cannot download video: ${check.reason}")
            return
        }
        val fileName = "lufash_film_${System.currentTimeMillis()}.mp4"
        runCatching {
            val dm = getApplication<Application>().getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(job.videoUrl))
                .setTitle(job.modelName)
                .setDescription("Downloading Lufash AI video")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            val id = dm.enqueue(req)
            val rec = FilmStudioDownloadRecord(
                id = "dl_${System.currentTimeMillis()}",
                fileName = fileName,
                modelName = job.modelName,
                videoUrl = job.videoUrl,
                systemDownloadId = id,
            )
            val next = (listOf(rec) + _uiState.value.downloadHistory).take(100)
            store.saveDownloadHistory(next)
            _uiState.update { it.copy(downloadHistory = next) }
            showToast("Download started: $fileName")
        }.onFailure {
            showToast("Could not start download: ${it.message ?: "DownloadManager unavailable"}")
        }
    }

    private fun persistJob(job: FilmStudioJob) {
        val existing = _uiState.value.jobsHistory.filterNot { it.localId == job.localId }
        val next = (listOf(job) + existing).take(50)
        store.saveJobsHistory(next)
        _uiState.update { it.copy(jobsHistory = next) }
    }

    private fun FilmStudioUiState.applyModelSelection(model: FilmStudioModel): FilmStudioUiState {
        val nextRefs = if (model.maxReferenceImages <= 0) referenceImages else referenceImages.take(model.maxReferenceImages)
        val nextMode = when {
            model.supportsTextToVideo -> "TEXT_TO_VIDEO"
            model.supportsImageToVideo -> "IMAGE_TO_VIDEO"
            else -> "TEXT_TO_VIDEO"
        }
        return copy(
            selectedModelId = model.id,
            generationMode = nextMode,
            referenceImages = nextRefs,
            selectedDuration = model.supportedDurationsSeconds.firstOrNull(),
            selectedResolution = model.supportedResolutions.firstOrNull().orEmpty(),
            selectedAspectRatio = model.supportedAspectRatios.firstOrNull().orEmpty(),
            selectedFps = model.supportedFps.firstOrNull(),
            selectedOutputFormat = model.supportedOutputFormats.firstOrNull().orEmpty(),
            generationError = null,
        )
    }
}
