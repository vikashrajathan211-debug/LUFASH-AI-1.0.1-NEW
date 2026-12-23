package com.lufash.ai.filmstudio.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.viewModelScope
import com.lufash.ai.filmstudio.data.ImageImportResult
import com.lufash.ai.filmstudio.data.ReferenceImageManager
import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.filmstudio.model.ConnectionWizardStep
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
import com.lufash.ai.filmstudio.model.LiveProcessingJob
import com.lufash.ai.filmstudio.model.LiveScanState
import com.lufash.ai.filmstudio.model.ManagedWebsiteEntry
import com.lufash.ai.filmstudio.model.NativeIntegrationPhase
import com.lufash.ai.filmstudio.model.ProviderConnection
import com.lufash.ai.filmstudio.model.ProviderType
import com.lufash.ai.filmstudio.model.ScanStageStatus
import com.lufash.ai.filmstudio.model.SixStageStatus
import com.lufash.ai.filmstudio.model.StageVerificationItem
import com.lufash.ai.filmstudio.model.VerificationStatus
import com.lufash.ai.filmstudio.model.WebsiteAuthVerificationState
import com.lufash.ai.filmstudio.model.WebsiteCompatibilityReport
import com.lufash.ai.filmstudio.model.WebsiteConnectionRecord
import com.lufash.ai.filmstudio.model.WebsiteIntegrationMethod
import com.lufash.ai.filmstudio.model.WebsiteScanErrorType
import com.lufash.ai.filmstudio.model.defaultScanStages
import com.lufash.ai.filmstudio.network.ConnectionAndMediaVerifier
import com.lufash.ai.filmstudio.network.LiveMirrorEngine
import com.lufash.ai.filmstudio.network.McpOAuthClient
import com.lufash.ai.filmstudio.network.McpVideoExecutionClient
import com.lufash.ai.filmstudio.network.ModelRegistryEngine
import com.lufash.ai.filmstudio.network.ModelTimingManager
import com.lufash.ai.filmstudio.network.RealTimeJobTracker
import com.lufash.ai.filmstudio.network.ScanOutcome
import com.lufash.ai.filmstudio.network.UrlSecurityValidator
import com.lufash.ai.filmstudio.network.UrlValidationResult
import com.lufash.ai.filmstudio.network.VideoExecutionAdapter
import com.lufash.ai.filmstudio.network.VideoRetrievalManager
import com.lufash.ai.filmstudio.network.VidoGridMcpAdapter
import com.lufash.ai.filmstudio.network.WebsiteScanner
import com.lufash.ai.filmstudio.notifications.VideoJobMonitorWorker
import com.lufash.ai.filmstudio.notifications.VideoNotificationHelper
import com.lufash.ai.filmstudio.security.SecureCredentialStore
import java.net.URI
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
    private val executionAdapter: VideoExecutionAdapter = VidoGridMcpAdapter()

    private var scanJob: Job? = null
    private var tickerJob: Job? = null
    private var toastJob: Job? = null
    private var lastHadInternet: Boolean = true
    private val jobPollers = mutableMapOf<String, Job>()

    private val _uiState = MutableStateFlow(FilmStudioUiState())
    val uiState: StateFlow<FilmStudioUiState> = _uiState.asStateFlow()

    private val _pendingAuthLaunchUrl = MutableStateFlow<String?>(null)
    val pendingAuthLaunchUrl: StateFlow<String?> = _pendingAuthLaunchUrl.asStateFlow()

    private val _liveTickMillis = MutableStateFlow(System.currentTimeMillis())
    val liveTickMillis: StateFlow<Long> = _liveTickMillis.asStateFlow()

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
        observeNetworkRecovery()
    }

    override fun onCleared() {
        jobPollers.values.forEach { it.cancel() }
        jobPollers.clear()
        connectivityMonitor.stop()
        super.onCleared()
    }

    private fun observeNetworkRecovery() {
        viewModelScope.launch {
            connectivityMonitor.snapshot.collect { snap ->
                val returnedOnline = !lastHadInternet && snap.hasInternet
                lastHadInternet = snap.hasInternet
                if (returnedOnline) {
                    val interrupted = _uiState.value.liveJobs.filter {
                        it.isActive && it.networkInterrupted && it.remoteJobId.isNotBlank()
                    }
                    interrupted.forEach { job ->
                        if (jobPollers[job.localId]?.isActive != true) {
                            resumeJobPolling(job.localId)
                        }
                    }
                }
            }
        }
    }

    private fun restoreSavedState() {
        // Safely purge any legacy stored API keys or OAuth tokens without touching user history or drafts
        store.purgeLegacyApiCredentials()

        val savedRecord = store.loadWebsiteConnectionRecord()
        val savedWebsites = store.loadManagedWebsites()
        val savedConn = store.loadConnection()
        val savedAuthSession = store.loadAuthorizedSessionStatus()
        val savedModels = store.loadDiscoveredModels()
        val jobs = store.loadJobsHistory()
        val savedLiveJobs = store.loadLiveJobs()
        val timingHistory = store.loadModelTimingHistory()
        val library = store.loadProjectLibrary()
        val downloads = store.loadDownloadHistory()
        val draftRefs = store.loadReferenceImagesDraft()
        val draftFirst = store.loadFirstFrameDraft()
        val draftLast = store.loadLastFrameDraft()
        val draftPrompt = store.loadDraftPrompt()
        val resolvedRegistry = ModelRegistryEngine.resolveRegistry(savedModels)

        val firstModel = savedModels.firstOrNull()
        _uiState.update { cur ->
            val base = cur.copy(
                initialized = true,
                subRoute = FilmStudioSubRoute.CONNECTION,
                connectionStep = if (savedRecord != null) ConnectionWizardStep.SCAN_REPORT else ConnectionWizardStep.DETAILS,
                connection = savedConn,
                websiteRecord = savedRecord,
                managedWebsites = savedWebsites,
                authorizedSession = savedAuthSession,
                websiteUrlInput = savedRecord?.websiteUrl ?: savedConn?.websiteUrl.orEmpty(),
                websiteNameInput = savedRecord?.websiteName ?: savedConn?.providerName.orEmpty(),
                websiteUsernameInput = savedRecord?.username.orEmpty(),
                models = savedModels,
                modelRegistry = resolvedRegistry,
                modelTimingHistory = timingHistory,
                referenceImages = draftRefs,
                firstFrame = draftFirst,
                lastFrame = draftLast,
                mainPrompt = draftPrompt,
                jobsHistory = jobs,
                liveJobs = savedLiveJobs,
                projectLibrary = library,
                downloadHistory = downloads,
                sixStageStatus = savedRecord?.sixStageStatus ?: SixStageStatus(),
                lastScanStatus = savedRecord?.lastScanStatus ?: "Not Scanned",
                lastSuccessfulScanMillis = savedRecord?.lastSuccessfulScanMillis ?: 0L,
                modelDiscoveryStatus = savedRecord?.modelDiscoveryStatus ?: "Not Verified",
                featureDiscoveryStatus = savedRecord?.featureDiscoveryStatus ?: "Not Verified",
                scanLimitation = savedRecord?.scanLimitation.orEmpty(),
            )
            if (firstModel != null) base.applyModelSelection(firstModel) else base
        }
        ensureTickerRunningIfNeeded()

        // Automatically resume live mirror polling for active persisted jobs without resetting timers
        if (savedAuthSession != null && savedConn?.providerType == ProviderType.MCP_OAUTH) {
            savedLiveJobs
                .filter { it.isActive && it.remoteJobId.isNotBlank() && !it.cancelRequested }
                .forEach { resumeJobPolling(it.localId) }
        }
    }

    fun refreshNetworkStatus() {
        connectivityMonitor.refreshNow()
    }

    fun dismissVideoImportMessages() {
        _uiState.update { it.copy(videoImportMessage = null, videoImportError = null) }
    }

    fun runConnectionVerification() {
        if (_uiState.value.connectionVerification.isChecking) return
        val snap = _uiState.value
        val targetUrl = snap.websiteRecord?.resolvedUrl?.takeIf { it.isNotBlank() }
            ?: snap.websiteUrlInput.trim()
        _uiState.update {
            it.copy(connectionVerification = it.connectionVerification.copy(isChecking = true))
        }
        viewModelScope.launch {
            connectivityMonitor.refreshNow()
            val result = ConnectionAndMediaVerifier.verifyConnectionEnvironment(
                context = getApplication(),
                websiteUrl = targetUrl,
                signInConfirmedByProvider = snap.isAccountVerified,
                generationMechanismAvailable = snap.hasAuthorizedExecutionSession,
            )
            _uiState.update { it.copy(connectionVerification = result) }
            val summary = when {
                result.internetStatus != VerificationStatus.VERIFIED -> "No active internet connection."
                targetUrl.isBlank() -> "Environment checked. Add a website URL to test reachability."
                result.websiteStatus == VerificationStatus.VERIFIED -> "Website reachable (${result.websiteHttpCode}, ${result.websiteLatencyMs}ms)."
                else -> "Website check failed: ${result.websiteDetail}"
            }
            showToast(summary)
        }
    }

    fun refreshModelSettings() {
        connectAndScan(moveToScanScreen = false)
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

    fun updateWebsiteName(value: String) {
        _uiState.update { it.copy(websiteNameInput = value, scanError = null, scanErrorType = null) }
    }

    /**
     * Strictly preserves exact spelling and uppercase/lowercase characters.
     */
    fun updateWebsiteUsername(value: String) {
        _uiState.update { it.copy(websiteUsernameInput = value, scanError = null, scanErrorType = null) }
    }

    fun setConnectionStep(step: ConnectionWizardStep) {
        _uiState.update { it.copy(connectionStep = step, scanError = null, scanErrorType = null) }
    }

    fun continueFromDetailsToAuth() {
        val snap = _uiState.value
        val urlCheck = UrlSecurityValidator.validateHttpsUrl(snap.websiteUrlInput)
        if (urlCheck is UrlValidationResult.Invalid) {
            _uiState.update {
                it.copy(scanError = urlCheck.reason, scanErrorType = WebsiteScanErrorType.INVALID_URL)
            }
            return
        }
        val valid = urlCheck as UrlValidationResult.Valid
        if (snap.websiteUsernameInput.isBlank()) {
            _uiState.update {
                it.copy(
                    scanError = "Enter your username or account email (exact case preserved).",
                    scanErrorType = WebsiteScanErrorType.INVALID_USERNAME,
                )
            }
            return
        }
        val suggestedName = snap.websiteNameInput.trim().ifBlank {
            valid.host.removePrefix("www.").substringBefore('.').replaceFirstChar { it.uppercase() }
        }
        _uiState.update {
            it.copy(
                websiteUrlInput = valid.fullUrl,
                websiteNameInput = suggestedName,
                scanError = null,
                scanErrorType = null,
                connectionStep = ConnectionWizardStep.AUTH,
            )
        }
        // Perform a light background check so Step 2 reflects available sign-in options
        connectAndScan(moveToScanScreen = false)
    }

    fun saveManagedWebsite(name: String, rawUrl: String, username: String = ""): Boolean {
        val urlCheck = UrlSecurityValidator.validateHttpsUrl(rawUrl)
        if (urlCheck is UrlValidationResult.Invalid) {
            _uiState.update {
                it.copy(scanError = urlCheck.reason, scanErrorType = WebsiteScanErrorType.INVALID_URL)
            }
            showToast(urlCheck.reason)
            return false
        }
        val valid = urlCheck as UrlValidationResult.Valid
        val resolvedName = name.trim().ifBlank {
            valid.host.removePrefix("www.").substringBefore('.').replaceFirstChar { it.uppercase() }
        }
        val now = System.currentTimeMillis()
        val currentList = _uiState.value.managedWebsites
        val existing = currentList.firstOrNull { it.url.equals(valid.fullUrl, ignoreCase = true) }
        val entry = ManagedWebsiteEntry(
            id = existing?.id ?: "site_$now",
            name = resolvedName,
            url = valid.fullUrl,
            username = username,
            addedAtMillis = now,
        )
        val updatedList = (listOf(entry) + currentList.filterNot { it.id == entry.id }).take(50)
        store.saveManagedWebsites(updatedList)

        val record = buildManualWebsiteRecord(entry)
        val conn = ProviderConnection(
            websiteUrl = entry.url,
            providerName = entry.name,
            providerType = ProviderType.PUBLIC_SCANNER,
            apiBaseUrl = valid.normalizedBaseUrl,
            health = ConnectionHealth.CONNECTED,
            authStatus = "Open in External Browser",
            lastSuccessfulScanMillis = now,
            modelCount = 0,
        )
        store.saveWebsiteConnectionRecord(record)
        store.saveConnection(conn)

        _uiState.update {
            it.copy(
                managedWebsites = updatedList,
                websiteRecord = record,
                connection = conn,
                websiteUrlInput = entry.url,
                websiteNameInput = entry.name,
                websiteUsernameInput = entry.username,
                scanError = null,
                scanErrorType = null,
                generationError = null,
            )
        }
        showToast("Saved ${entry.name}. Tap Open Website to sign in and generate videos.")
        return true
    }

    fun selectManagedWebsite(entry: ManagedWebsiteEntry) {
        val now = System.currentTimeMillis()
        val record = buildManualWebsiteRecord(entry)
        val validOrigin = (UrlSecurityValidator.validateHttpsUrl(entry.url) as? UrlValidationResult.Valid)?.normalizedBaseUrl.orEmpty()
        val conn = ProviderConnection(
            websiteUrl = entry.url,
            providerName = entry.name,
            providerType = ProviderType.PUBLIC_SCANNER,
            apiBaseUrl = validOrigin,
            health = ConnectionHealth.CONNECTED,
            authStatus = "Open in External Browser",
            lastSuccessfulScanMillis = now,
            modelCount = 0,
        )
        store.saveWebsiteConnectionRecord(record)
        store.saveConnection(conn)
        _uiState.update {
            it.copy(
                websiteRecord = record,
                connection = conn,
                websiteUrlInput = entry.url,
                websiteNameInput = entry.name,
                websiteUsernameInput = entry.username,
                scanError = null,
                scanErrorType = null,
                generationError = null,
            )
        }
        showToast("Selected ${entry.name}.")
    }

    fun deleteManagedWebsite(id: String) {
        val currentList = _uiState.value.managedWebsites
        val target = currentList.firstOrNull { it.id == id } ?: return
        val next = currentList.filterNot { it.id == id }
        store.saveManagedWebsites(next)
        val clearActive = _uiState.value.websiteRecord?.websiteUrl.equals(target.url, ignoreCase = true)
        if (clearActive) {
            store.clearWebsiteConnection()
        }
        _uiState.update { cur ->
            cur.copy(
                managedWebsites = next,
                websiteRecord = if (clearActive) null else cur.websiteRecord,
                connection = if (clearActive) null else cur.connection,
            )
        }
        showToast("Removed ${target.name} from Website Manager.")
    }

    private fun buildManualWebsiteRecord(entry: ManagedWebsiteEntry): WebsiteConnectionRecord {
        val valid = UrlSecurityValidator.validateHttpsUrl(entry.url) as? UrlValidationResult.Valid
        val host = valid?.host ?: entry.url.removePrefix("https://").substringBefore('/')
        val report = WebsiteCompatibilityReport(
            websiteUrl = entry.url,
            resolvedUrl = entry.url,
            host = host,
            websiteName = entry.name,
            scanSummary = "Saved in Website Manager. Open in your external browser to sign in manually and generate videos, then import them here.",
        )
        return WebsiteConnectionRecord(
            websiteUrl = entry.url,
            resolvedUrl = entry.url,
            host = host,
            websiteName = entry.name,
            username = entry.username,
            integrationMethod = WebsiteIntegrationMethod.NO_AUTHORIZED_API,
            authState = WebsiteAuthVerificationState.UNVERIFIED_LOGIN_REQUIRED,
            lastScanMillis = entry.addedAtMillis,
            latestReport = report,
            integrationPhase = NativeIntegrationPhase.PARTIALLY_INTEGRATED,
        )
    }

    fun openWebsiteInExternalBrowser(context: Context, rawUrl: String? = null) {
        val candidate = rawUrl?.takeIf { it.isNotBlank() }
            ?: _uiState.value.websiteRecord?.resolvedUrl?.takeIf { it.isNotBlank() }
            ?: _uiState.value.websiteUrlInput
        val check = UrlSecurityValidator.validateHttpsUrl(candidate)
        if (check is UrlValidationResult.Invalid) {
            showToast("Enter a valid HTTPS website URL first.")
            return
        }
        val valid = check as UrlValidationResult.Valid
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(valid.fullUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            showToast("Could not open your external browser for ${valid.host}.")
        }
    }

    fun importGeneratedVideo(
        uri: Uri,
        durationSeconds: Int?,
        resolution: String,
        aspectRatio: String,
        prompt: String,
        onImported: (() -> Unit)? = null,
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isImportingVideo = true,
                    videoImportMessage = null,
                    videoImportError = null,
                )
            }
            val ctx = getApplication<Application>()
            val copyResult = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(ctx.filesDir, "imported_videos").apply { mkdirs() }
                    val mime = ctx.contentResolver.getType(uri).orEmpty()
                    val ext = when {
                        mime.contains("webm", ignoreCase = true) -> "webm"
                        mime.contains("quicktime", ignoreCase = true) || mime.contains("mov", ignoreCase = true) -> "mov"
                        else -> "mp4"
                    }
                    val dest = File(dir, "lufash_import_${System.currentTimeMillis()}.$ext")
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@runCatching Pair<File?, String>(null, mime)
                    Pair<File?, String>(dest, mime)
                }.getOrElse { Pair<File?, String>(null, "") }
            }
            val savedFile = copyResult.first
            val reportedMime = copyResult.second
            if (savedFile == null || !savedFile.exists() || savedFile.length() == 0L) {
                val err = "Could not read the selected video file. Please pick a valid video from your device."
                _uiState.update { it.copy(isImportingVideo = false, videoImportError = err) }
                showToast(err)
                return@launch
            }
            val verified = withContext(Dispatchers.IO) {
                ConnectionAndMediaVerifier.verifyImportedVideoFile(savedFile, reportedMime)
            }
            if (!verified.isValid) {
                withContext(Dispatchers.IO) { runCatching { savedFile.delete() } }
                val err = verified.errorReason.ifBlank { "Selected file is not a valid playable video." }
                _uiState.update { it.copy(isImportingVideo = false, videoImportError = err) }
                showToast(err)
                return@launch
            }
            val now = System.currentTimeMillis()
            val siteName = _uiState.value.websiteRecord?.websiteName
                ?: _uiState.value.websiteNameInput.ifBlank { "External Website" }
            val cleanPrompt = prompt.trim().ifBlank { "Imported video from $siteName" }
            val resolvedDuration = verified.durationSeconds ?: durationSeconds
            val resolvedResolution = verified.resolutionLabel.ifBlank { resolution }
            val resolvedRatio = verified.aspectRatioLabel.ifBlank { aspectRatio }
            val job = FilmStudioJob(
                localId = "import_$now",
                providerName = siteName,
                providerType = ProviderType.PUBLIC_SCANNER,
                modelId = "imported_video",
                modelName = "Imported Video",
                modeLabel = "IMPORTED",
                prompt = cleanPrompt,
                durationSeconds = resolvedDuration,
                resolution = resolvedResolution,
                aspectRatio = resolvedRatio,
                videoUrl = Uri.fromFile(savedFile).toString(),
                status = FilmStudioJobStatus.COMPLETED,
                statusDetail = "Verified (${verified.widthPx}x${verified.heightPx}, ${verified.durationSeconds ?: 0}s)",
                createdAtMillis = now,
                updatedAtMillis = now,
            )
            persistJobInHistory(job)
            saveJobToLibrary(job)
            val successMsg = "Verified & imported video (${verified.widthPx}x${verified.heightPx}, ${verified.durationSeconds ?: 0}s)."
            _uiState.update {
                it.copy(
                    isImportingVideo = false,
                    videoImportMessage = successMsg,
                    videoImportError = null,
                    resultJob = job,
                    generationError = null,
                    subRoute = FilmStudioSubRoute.RESULT,
                )
            }
            showToast(successMsg)
            onImported?.invoke()
        }
    }

    fun openOfficialWebsiteInCustomTab() {
        val rawUrl = _uiState.value.websiteRecord?.resolvedUrl?.ifBlank { null }
            ?: _uiState.value.websiteUrlInput
        val check = UrlSecurityValidator.validateHttpsUrl(rawUrl)
        if (check is UrlValidationResult.Invalid) {
            showToast("Enter a valid HTTPS website URL first.")
            return
        }
        val valid = check as UrlValidationResult.Valid
        _pendingAuthLaunchUrl.value = valid.fullUrl
        showToast("Opening official provider site in your browser.")
    }

    fun rescanModels() {
        if (_uiState.value.hasAuthorizedExecutionSession) {
            refreshAuthorizedSessionAndModels()
        } else {
            rescanWebsite()
        }
    }

    fun openNotificationResult(localId: String) {
        val live = _uiState.value.liveJobs.firstOrNull { it.localId == localId }
        if (live != null && live.isVideoReadyForDownload) {
            openCompletedLiveJob(localId)
            return
        }
        val job = _uiState.value.jobsHistory.firstOrNull { it.localId == localId }
        if (job != null && job.videoUrl.isNotBlank()) {
            _uiState.update { it.copy(resultJob = job, subRoute = FilmStudioSubRoute.RESULT) }
        } else {
            _uiState.update { it.copy(subRoute = FilmStudioSubRoute.WORKSPACE) }
        }
    }

    fun selectStudioVersion(version: String) {
        _uiState.update { it.copy(selectedStudioVersion = version) }
    }

    fun selectModelCategory(category: String) {
        _uiState.update { it.copy(selectedModelCategory = category) }
    }

    fun toggleConnectionSheet(show: Boolean) {
        _uiState.update { it.copy(showConnectionSheet = show) }
    }

    fun openSubRoute(route: FilmStudioSubRoute) {
        _uiState.update { it.copy(subRoute = route, showConnectionSheet = false) }
    }

    fun connectAndScan(moveToScanScreen: Boolean = true) {
        if (_uiState.value.isScanning) return
        val snap = _uiState.value
        val rawUrl = snap.websiteUrlInput
        val exactUsername = snap.websiteUsernameInput // Exact case & spelling preserved
        val preferredName = snap.websiteNameInput
        val scanStartedAt = System.currentTimeMillis()

        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            connectivityMonitor.refreshNow()
            _uiState.update {
                it.copy(
                    connectionStep = if (moveToScanScreen) ConnectionWizardStep.SCAN_REPORT else it.connectionStep,
                    isScanning = true,
                    scanError = null,
                    scanErrorType = null,
                    scanStages = defaultScanStages(),
                    liveScan = LiveScanState(
                        isScanning = true,
                        startedAtMillis = scanStartedAt,
                        completedAtMillis = 0L,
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
                        preferredWebsiteName = preferredName,
                        hasAuthorizedSession = snap.hasAuthorizedExecutionSession,
                        previousRecord = snap.websiteRecord,
                        previousModels = snap.models,
                        onStagesUpdated = { updatedStages ->
                            val activeLabel = updatedStages.firstOrNull { it.status == ScanStageStatus.PROCESSING }?.title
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
                        onProgressUpdate = { live ->
                            _uiState.update { cur -> cur.copy(liveScan = live) }
                        },
                    )
                ) {
                    is ScanOutcome.Success -> {
                        val activeAuthSession = _uiState.value.authorizedSession
                        val keepAuthorized = activeAuthSession != null &&
                            activeAuthSession.host.equals(outcome.record.host, ignoreCase = true)
                        val mergedRecord = if (keepAuthorized) {
                            outcome.record.copy(
                                authState = WebsiteAuthVerificationState.SESSION_AUTHORIZED,
                                integrationMethod = WebsiteIntegrationMethod.NATIVE_OFFICIAL_API,
                                integrationPhase = if (_uiState.value.models.isNotEmpty()) {
                                    NativeIntegrationPhase.NATIVE_INTEGRATION_COMPLETE
                                } else {
                                    NativeIntegrationPhase.AUTHENTICATION_COMPLETE
                                },
                                sessionVerifiedAtMillis = activeAuthSession!!.checkedAtMillis,
                            )
                        } else {
                            outcome.record
                        }
                        val mergedConn = if (keepAuthorized) {
                            outcome.connection.copy(
                                providerType = ProviderType.MCP_OAUTH,
                                apiBaseUrl = activeAuthSession!!.resourceUrl,
                                health = ConnectionHealth.CONNECTED,
                                authStatus = "Authorized OAuth 2.1 (MCP)",
                                modelCount = _uiState.value.models.size,
                            )
                        } else {
                            outcome.connection
                        }
                        val mergedModels = if (keepAuthorized && _uiState.value.models.isNotEmpty()) {
                            _uiState.value.models
                        } else {
                            outcome.models
                        }
                        if (keepAuthorized) {
                            store.saveWebsiteConnectionRecord(mergedRecord)
                            store.saveConnection(mergedConn)
                            store.saveDiscoveredModels(mergedModels)
                        }
                        val previousSelectionId = _uiState.value.selectedModelId
                        val preservedModel = mergedModels.firstOrNull { it.id == previousSelectionId }
                            ?: mergedModels.firstOrNull()
                        val pages = mergedRecord.universalProfile?.pagesAnalyzedCount
                            ?: _uiState.value.liveScan.pagesAnalyzedCount.coerceAtLeast(1)
                        val modules = mergedRecord.universalProfile?.featureRegistry?.size
                            ?: _uiState.value.liveScan.modulesDiscoveredCount
                        val resolvedRegistry = ModelRegistryEngine.resolveRegistry(mergedModels)
                        _uiState.update { cur ->
                            val base = cur.copy(
                                isScanning = false,
                                scanError = null,
                                scanErrorType = null,
                                websiteRecord = mergedRecord,
                                connection = mergedConn,
                                models = mergedModels,
                                modelRegistry = resolvedRegistry,
                                selectedModelId = preservedModel?.id,
                                selectedModelCategory = "All",
                                showConnectionSheet = false,
                                sixStageStatus = mergedRecord.sixStageStatus ?: cur.sixStageStatus,
                                lastScanStatus = mergedRecord.lastScanStatus,
                                lastSuccessfulScanMillis = mergedRecord.lastSuccessfulScanMillis
                                    .takeIf { it > 0L } ?: cur.lastSuccessfulScanMillis,
                                modelDiscoveryStatus = mergedRecord.modelDiscoveryStatus,
                                featureDiscoveryStatus = mergedRecord.featureDiscoveryStatus,
                                scanLimitation = mergedRecord.scanLimitation,
                            )
                            if (preservedModel != null) base.applyModelSelection(preservedModel) else base
                        }
                        val syncMsg = if (mergedRecord.modelCatalogDiff?.hasChanges == true) {
                            " Catalog changes detected."
                        } else {
                            ""
                        }
                        showToast(
                            "Scanned ${mergedRecord.websiteName}: $pages page(s), $modules module(s), ${mergedModels.size} model(s).$syncMsg"
                        )
                    }

                    is ScanOutcome.Failure -> {
                        val finishedAt = System.currentTimeMillis()
                        val failedSixStage = SixStageStatus(
                            websiteConnection = StageVerificationItem(
                                1,
                                "Website Connection",
                                if (outcome.errorType == WebsiteScanErrorType.NO_INTERNET ||
                                    outcome.errorType == WebsiteScanErrorType.WEBSITE_UNAVAILABLE ||
                                    outcome.errorType == WebsiteScanErrorType.SERVER_TIMEOUT ||
                                    outcome.errorType == WebsiteScanErrorType.INVALID_URL
                                ) {
                                    VerificationStatus.CONNECTION_FAILED
                                } else {
                                    VerificationStatus.PROVIDER_UNAVAILABLE
                                },
                                outcome.reason,
                            ),
                            publicInterfaceScanning = StageVerificationItem(
                                2,
                                "Public Interface Scanning",
                                VerificationStatus.CONNECTION_FAILED,
                                outcome.reason,
                            ),
                            modelDiscovery = StageVerificationItem(
                                3,
                                "Model Discovery",
                                VerificationStatus.NOT_VERIFIED,
                                "Scan failed before model discovery completed.",
                            ),
                            featureDiscovery = StageVerificationItem(
                                4,
                                "Feature Discovery",
                                VerificationStatus.NOT_VERIFIED,
                                "Feature information unavailable.",
                            ),
                            nativeUiIntegration = StageVerificationItem(
                                5,
                                "Native UI Integration",
                                VerificationStatus.NOT_VERIFIED,
                                "Previous verified state preserved.",
                            ),
                            generationExecution = StageVerificationItem(
                                6,
                                "Generation Execution Availability",
                                VerificationStatus.PROVIDER_UNAVAILABLE,
                                "No authorized native generation mechanism connected.",
                            ),
                        )
                        _uiState.update { cur ->
                            cur.copy(
                                isScanning = false,
                                scanError = outcome.reason,
                                scanErrorType = outcome.errorType,
                                lastScanStatus = "Failed: ${outcome.errorType.title}",
                                // Never overwrite lastSuccessfulScanMillis on a failed scan
                                modelDiscoveryStatus = "Not Verified (last scan failed)",
                                featureDiscoveryStatus = "Feature information unavailable",
                                scanLimitation = outcome.reason,
                                sixStageStatus = failedSixStage,
                                liveScan = cur.liveScan.copy(
                                    isScanning = false,
                                    completedAtMillis = finishedAt,
                                    pagesAnalyzedCount = outcome.pagesAnalyzed,
                                    scanErrorCount = outcome.scanErrors,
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
            showToast("No compatible public modules were detected to recreate yet.")
            return
        }
        val updated = record.copy(importedFeatureIds = eligibleIds)
        store.saveWebsiteConnectionRecord(updated)
        _uiState.update { it.copy(websiteRecord = updated) }
        showToast("Recreated ${eligibleIds.size} compatible module(s) inside Lufash AI.")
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
        showToast("Updated record for ${updated.username} on ${updated.websiteName}.")
    }

    fun consumeAuthLaunchUrl() {
        _pendingAuthLaunchUrl.value = null
    }

    /**
     * Initiates standards-based OAuth 2.1 + PKCE (S256) authorization for a website's
     * discovered official MCP execution server. Never collects passwords or raw API keys.
     */
    fun startAuthorizedSession() {
        val snap = _uiState.value
        val record = snap.websiteRecord
        if (record == null) {
            showToast("Scan a website first to detect an authorized execution workflow.")
            return
        }
        val workflow = record.executionWorkflow
        if (workflow == null || !workflow.supportsAuthorizedExecution) {
            val reason = "Open ${record.websiteName} in your external browser to sign in manually and continue."
            _uiState.update { it.copy(authStatusMessage = reason, isAuthorizingSession = false) }
            showToast("Open the official website in your browser to continue.")
            return
        }

        viewModelScope.launch {
            connectivityMonitor.refreshNow()
            if (!connectivityMonitor.snapshot.value.hasInternet) {
                val msg = "No internet connection. Turn on Wi-Fi or mobile data (4G/5G) to authorize."
                _uiState.update { it.copy(authStatusMessage = msg, isAuthorizingSession = false) }
                showToast(msg)
                return@launch
            }
            _uiState.update {
                it.copy(
                    isAuthorizingSession = true,
                    authStatusMessage = "Preparing secure OAuth 2.1 + PKCE authorization…",
                    generationError = null,
                )
            }
            val startResult = McpOAuthClient.beginAuthorization(
                workflow = workflow,
                accountIdentity = record.username.ifBlank { snap.websiteUsernameInput },
            )
            startResult.onSuccess { start ->
                val saved = store.savePendingOAuthSession(start.pendingSession)
                if (!saved) {
                    val msg = "Could not securely store OAuth PKCE state in Android Keystore."
                    _uiState.update { it.copy(isAuthorizingSession = false, authStatusMessage = msg) }
                    showToast(msg)
                    return@onSuccess
                }
                _uiState.update {
                    it.copy(
                        isAuthorizingSession = true,
                        authStatusMessage = "Complete the one-time sign-in approval in your system browser to return to Lufash AI.",
                    )
                }
                _pendingAuthLaunchUrl.value = start.authorizationUrl
            }.onFailure { err ->
                val msg = err.message ?: "Could not start OAuth 2.1 authorization."
                _uiState.update { it.copy(isAuthorizingSession = false, authStatusMessage = msg) }
                showToast(msg)
            }
        }
    }

    /**
     * Handles the OAuth 2.1 redirect callback URI (`com.aistudio.lufashai.kxqmzp://oauth/callback`),
     * verifies CSRF state constant-time, exchanges the PKCE code for tokens, and syncs live MCP models/credits.
     */
    fun handleOAuthCallbackUri(uri: Uri) {
        if (uri.scheme != "com.aistudio.lufashai.kxqmzp" || uri.host != "oauth") return

        val oauthError = uri.getQueryParameter("error")
        if (!oauthError.isNullOrBlank()) {
            store.clearPendingOAuthSession()
            val desc = uri.getQueryParameter("error_description").orEmpty()
            val msg = if (desc.isNotBlank()) "Authorization declined: $desc" else "Authorization declined: $oauthError"
            _uiState.update { it.copy(isAuthorizingSession = false, authStatusMessage = msg) }
            showToast(msg)
            return
        }

        val code = uri.getQueryParameter("code").orEmpty()
        val returnedState = uri.getQueryParameter("state")
        val pending = store.loadPendingOAuthSession()
        store.clearPendingOAuthSession()

        if (pending == null) {
            val msg = "No pending OAuth session found. Please tap Authorize Execution Session again."
            _uiState.update { it.copy(isAuthorizingSession = false, authStatusMessage = msg) }
            showToast(msg)
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAuthorizingSession = true,
                    authStatusMessage = "Exchanging OAuth 2.1 PKCE code for encrypted session…",
                )
            }
            val tokenRes = McpOAuthClient.exchangeAuthorizationCode(
                pending = pending,
                returnedCode = code,
                returnedState = returnedState,
            )
            tokenRes.onSuccess { tokens ->
                val stored = store.saveAuthorizedSessionCredentials(
                    accessToken = tokens.accessToken,
                    refreshToken = tokens.refreshToken,
                    clientId = pending.clientId,
                    tokenEndpoint = pending.tokenEndpoint,
                    resourceUrl = pending.resourceUrl,
                    expiresInSeconds = tokens.expiresInSeconds,
                )
                if (!stored) {
                    val msg = "Failed to encrypt and save OAuth session credentials."
                    _uiState.update { it.copy(isAuthorizingSession = false, authStatusMessage = msg) }
                    showToast(msg)
                    return@onSuccess
                }
                val record = _uiState.value.websiteRecord
                inspectAndPersistAuthorizedSession(
                    host = pending.host,
                    resourceUrl = pending.resourceUrl,
                    providerName = record?.websiteName ?: pending.host,
                    accountIdentity = pending.accountIdentity.ifBlank { record?.username.orEmpty() },
                    accessToken = tokens.accessToken,
                )
            }.onFailure { err ->
                val msg = err.message ?: "OAuth token exchange failed."
                _uiState.update { it.copy(isAuthorizingSession = false, authStatusMessage = msg) }
                showToast(msg)
            }
        }
    }

    /**
     * Refreshes the authorized MCP session's credits/plan info and live video model catalog.
     */
    fun refreshAuthorizedSessionAndModels() {
        val snap = _uiState.value
        val record = snap.websiteRecord ?: return
        val session = snap.authorizedSession ?: run {
            startAuthorizedSession()
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAuthorizingSession = true,
                    authStatusMessage = "Syncing credits and live video models from ${record.websiteName}…",
                )
            }
            val token = getValidMcpAccessToken().getOrElse { err ->
                val msg = err.message ?: "Session expired. Please authorize again."
                _uiState.update { it.copy(isAuthorizingSession = false, authStatusMessage = msg) }
                showToast(msg)
                return@launch
            }
            inspectAndPersistAuthorizedSession(
                host = session.host,
                resourceUrl = session.resourceUrl,
                providerName = record.websiteName,
                accountIdentity = session.accountIdentity.ifBlank { record.username },
                accessToken = token,
            )
        }
    }

    private suspend fun getValidMcpAccessToken(): Result<String> {
        val currentToken = store.loadMcpAccessToken()
            ?: return Result.failure(SecurityException("No authorized session stored. Please authorize first."))
        val expiresAt = store.loadMcpExpiresAtMillis()
        if (expiresAt == 0L || System.currentTimeMillis() < expiresAt - 60_000L) {
            return Result.success(currentToken)
        }
        val refreshToken = store.loadMcpRefreshToken()
            ?: return Result.failure(SecurityException("Authorized session expired. Please re-authorize."))
        val tokenEndpoint = store.loadMcpTokenEndpoint()
            ?: return Result.failure(SecurityException("Missing OAuth token endpoint. Please re-authorize."))
        val clientId = store.loadMcpClientId().orEmpty().ifBlank { "lufash-ai-android" }
        val resourceUrl = store.loadMcpResourceUrl().orEmpty()

        return McpOAuthClient.refreshAccessToken(
            tokenEndpoint = tokenEndpoint,
            clientId = clientId,
            refreshToken = refreshToken,
            resourceUrl = resourceUrl,
        ).map { refreshed ->
            store.saveAuthorizedSessionCredentials(
                accessToken = refreshed.accessToken,
                refreshToken = refreshed.refreshToken ?: refreshToken,
                clientId = clientId,
                tokenEndpoint = tokenEndpoint,
                resourceUrl = resourceUrl,
                expiresInSeconds = refreshed.expiresInSeconds,
            )
            refreshed.accessToken
        }
    }

    private suspend fun inspectAndPersistAuthorizedSession(
        host: String,
        resourceUrl: String,
        providerName: String,
        accountIdentity: String,
        accessToken: String,
    ) {
        val inspection = McpVideoExecutionClient.inspectSessionAndModels(
            resourceUrl = resourceUrl,
            host = host,
            providerName = providerName,
            accountIdentity = accountIdentity,
            accessToken = accessToken,
        )
        store.saveAuthorizedSessionStatus(inspection.status)

        val currentRecord = _uiState.value.websiteRecord
        val hasGenTool = inspection.status.toolsDiscovered.any { it.contains("generate_video", ignoreCase = true) }
        val phase = when {
            inspection.errorMessage.isNotBlank() -> NativeIntegrationPhase.CONNECTION_FAILED
            hasGenTool && inspection.models.isNotEmpty() -> NativeIntegrationPhase.NATIVE_INTEGRATION_COMPLETE
            hasGenTool -> NativeIntegrationPhase.AUTHENTICATION_COMPLETE
            inspection.models.isNotEmpty() -> NativeIntegrationPhase.MODELS_DISCOVERED
            else -> NativeIntegrationPhase.PARTIALLY_INTEGRATED
        }
        val updatedRecord = currentRecord?.copy(
            authState = if (inspection.errorMessage.isBlank()) {
                WebsiteAuthVerificationState.SESSION_AUTHORIZED
            } else {
                WebsiteAuthVerificationState.AUTH_EXPIRED
            },
            integrationMethod = if (hasGenTool) WebsiteIntegrationMethod.NATIVE_OFFICIAL_API else currentRecord.integrationMethod,
            integrationPhase = phase,
            discoveredModelCount = if (inspection.models.isNotEmpty()) inspection.models.size else currentRecord.discoveredModelCount,
            sessionVerifiedAtMillis = if (inspection.errorMessage.isBlank()) System.currentTimeMillis() else currentRecord.sessionVerifiedAtMillis,
        )
        if (updatedRecord != null) {
            store.saveWebsiteConnectionRecord(updatedRecord)
        }

        val updatedConnection = ProviderConnection(
            websiteUrl = updatedRecord?.websiteUrl ?: "https://$host",
            providerName = providerName,
            providerType = if (inspection.errorMessage.isBlank() && hasGenTool) {
                ProviderType.MCP_OAUTH
            } else {
                ProviderType.PUBLIC_SCANNER
            },
            apiBaseUrl = resourceUrl,
            health = if (inspection.errorMessage.isBlank()) ConnectionHealth.CONNECTED else ConnectionHealth.ISSUE,
            authStatus = if (inspection.errorMessage.isBlank()) {
                "Authorized OAuth 2.1 (MCP)"
            } else {
                "Authorization Error"
            },
            lastSuccessfulScanMillis = System.currentTimeMillis(),
            modelCount = inspection.models.size,
            lastErrorMessage = inspection.errorMessage,
        )
        store.saveConnection(updatedConnection)

        val finalModels = if (inspection.models.isNotEmpty()) {
            store.saveDiscoveredModels(inspection.models)
            inspection.models
        } else {
            _uiState.value.models
        }

        val preservedModel = finalModels.firstOrNull { it.id == _uiState.value.selectedModelId }
            ?: finalModels.firstOrNull()

        val statusMsg = when {
            inspection.errorMessage.isNotBlank() -> inspection.errorMessage
            inspection.status.limitationMessage.isNotBlank() -> inspection.status.limitationMessage
            else -> {
                val creditsLabel = inspection.status.remainingCredits?.let { " · $it credits" }.orEmpty()
                "Authorized on $providerName (${inspection.status.planName}$creditsLabel): ${finalModels.size} live video model(s) ready."
            }
        }

        val resolvedRegistry = ModelRegistryEngine.resolveRegistry(finalModels)
        _uiState.update { cur ->
            val base = cur.copy(
                authorizedSession = if (inspection.errorMessage.isBlank()) inspection.status else cur.authorizedSession,
                websiteRecord = updatedRecord ?: cur.websiteRecord,
                connection = updatedConnection,
                models = finalModels,
                modelRegistry = resolvedRegistry,
                selectedModelId = preservedModel?.id,
                selectedModelCategory = "All",
                isAuthorizingSession = false,
                authStatusMessage = statusMsg,
                generationError = null,
            )
            if (preservedModel != null) base.applyModelSelection(preservedModel) else base
        }
        showToast(statusMsg)
    }

    fun openNativeStudioOrConnection() {
        val snap = _uiState.value
        if (snap.websiteRecord != null) {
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
            showToast("Scan a website first to recreate its supported modules inside Lufash AI.")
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
        val isAuthorized = _uiState.value.hasAuthorizedExecutionSession
        val isRecreated = entry.classification == FeatureClassification.FULLY_INTEGRATABLE ||
            entry.classification == FeatureClassification.PARTIALLY_SUPPORTED
        if (isRecreated || isAuthorized) {
            _uiState.update { it.copy(subRoute = FilmStudioSubRoute.WORKSPACE, showConnectionSheet = false) }
            val note = if (isAuthorized) {
                "Opened ${entry.name} with authorized execution session."
            } else {
                "Opened ${entry.name} inside Lufash AI (authorize session to execute)."
            }
            showToast(note)
            return
        }
        showToast("${entry.name} requires an authorized execution session.")
    }

    fun disconnect() {
        scanJob?.cancel()
        jobPollers.values.forEach { it.cancel() }
        jobPollers.clear()
        val currentHost = _uiState.value.websiteRecord?.resolvedUrl
        store.clearWebsiteConnection()
        _pendingAuthLaunchUrl.value = null
        _uiState.update {
            it.copy(
                connection = null,
                websiteRecord = null,
                connectionStep = ConnectionWizardStep.DETAILS,
                websiteNameInput = "",
                authorizedSession = null,
                isAuthorizingSession = false,
                authStatusMessage = null,
                models = emptyList(),
                modelRegistry = emptyList(),
                selectedModelId = null,
                selectedModelCategory = "All",
                scanError = null,
                scanErrorType = null,
                scanStages = defaultScanStages(),
                liveScan = LiveScanState(),
                showConnectionSheet = false,
                subRoute = FilmStudioSubRoute.CONNECTION,
                activeJob = null,
                generationError = null,
            )
        }
        val label = currentHost?.let { runCatching { URI(it).host }.getOrNull() } ?: "website"
        showToast("Disconnected and cleared saved session for $label.")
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

    /**
     * Submits a direct video generation job when an active direct workflow is connected.
     * Never shows API/MCP error warnings and never fabricates mock videos or progress.
     */
    fun generateCinematicVideo() {
        val snap = _uiState.value
        val record = snap.websiteRecord
        if (record == null) {
            val msg = "Generation is currently unavailable inside Lufash AI because no website is selected."
            _uiState.update { it.copy(generationError = msg) }
            showToast(msg)
            return
        }
        val combinedPromptCheck = buildList {
            if (snap.mainPrompt.isNotBlank()) add(snap.mainPrompt.trim())
            if (snap.sceneDescription.isNotBlank()) add(snap.sceneDescription.trim())
            if (snap.cameraMovement.isNotBlank()) add(snap.cameraMovement.trim())
            if (snap.actionDescription.isNotBlank()) add(snap.actionDescription.trim())
        }.joinToString(" ")
        if (combinedPromptCheck.isBlank()) {
            val msg = "Please write a video prompt before generating."
            _uiState.update { it.copy(generationError = msg) }
            showToast(msg)
            return
        }
        val selected = snap.selectedModel
        if (snap.models.isNotEmpty() && selected == null) {
            val msg = "Select a discovered video model first."
            _uiState.update { it.copy(generationError = msg) }
            showToast(msg)
            return
        }
        if (selected != null && selected.featureInfoAvailable) {
            if (selected.supportedDurationsSeconds.isNotEmpty() &&
                snap.selectedDuration != null &&
                snap.selectedDuration !in selected.supportedDurationsSeconds
            ) {
                val msg = "Selected duration (${snap.selectedDuration}s) is not supported by ${selected.name}."
                _uiState.update { it.copy(generationError = msg) }
                showToast(msg)
                return
            }
            if (selected.supportedResolutions.isNotEmpty() &&
                snap.selectedResolution.isNotBlank() &&
                snap.selectedResolution !in selected.supportedResolutions
            ) {
                val msg = "Selected resolution (${snap.selectedResolution}) is not supported by ${selected.name}."
                _uiState.update { it.copy(generationError = msg) }
                showToast(msg)
                return
            }
            if (selected.supportedAspectRatios.isNotEmpty() &&
                snap.selectedAspectRatio.isNotBlank() &&
                snap.selectedAspectRatio !in selected.supportedAspectRatios
            ) {
                val msg = "Selected aspect ratio (${snap.selectedAspectRatio}) is not supported by ${selected.name}."
                _uiState.update { it.copy(generationError = msg) }
                showToast(msg)
                return
            }
            if (selected.maxReferenceImages > 0 && snap.referenceImages.size > selected.maxReferenceImages) {
                val msg = "${selected.name} accepts at most ${selected.maxReferenceImages} reference image(s)."
                _uiState.update { it.copy(generationError = msg) }
                showToast(msg)
                return
            }
        }
        val session = snap.authorizedSession
        if (!snap.hasAuthorizedExecutionSession || session == null) {
            val msg = "Generation is currently unavailable inside Lufash AI because no authorized native generation mechanism is connected for ${record.websiteName}. Public scanning only reads visible interface options and does not provide access to the website's private generation engine."
            _uiState.update { it.copy(generationError = msg) }
            showToast("Generation is currently unavailable inside Lufash AI.")
            return
        }
        val requiresI2v = snap.generationMode == "IMAGE_TO_VIDEO" ||
            snap.referenceImages.isNotEmpty() ||
            snap.firstFrame != null ||
            snap.lastFrame != null
        val routedModel = ModelRegistryEngine.validateModelForRouting(
            selectedModel = snap.selectedModel,
            liveCatalog = snap.models,
            requiresImageToVideo = requiresI2v,
        ).getOrElse { err ->
            val msg = err.message ?: "Selected model is unavailable."
            _uiState.update { it.copy(generationError = msg) }
            showToast(msg)
            return
        }

        val combinedPrompt = buildList {
            if (snap.mainPrompt.isNotBlank()) add(snap.mainPrompt.trim())
            if (snap.sceneDescription.isNotBlank()) add("Scene: ${snap.sceneDescription.trim()}")
            if (snap.cameraMovement.isNotBlank()) add("Camera: ${snap.cameraMovement.trim()}")
            if (snap.actionDescription.isNotBlank()) add("Action: ${snap.actionDescription.trim()}")
        }.joinToString(". ")
        if (combinedPrompt.isBlank()) {
            val msg = "Write a video prompt before generating."
            _uiState.update { it.copy(generationError = msg) }
            showToast(msg)
            return
        }

        val now = System.currentTimeMillis()
        val localId = "job_$now"
        val filmJob = FilmStudioJob(
            localId = localId,
            providerName = record.websiteName,
            providerType = ProviderType.MCP_OAUTH,
            modelId = routedModel.id,
            modelName = routedModel.name,
            modeLabel = snap.generationMode,
            prompt = combinedPrompt,
            negativePrompt = snap.negativePrompt.trim(),
            cameraMovement = snap.cameraMovement.trim(),
            actionDescription = snap.actionDescription.trim(),
            sceneDescription = snap.sceneDescription.trim(),
            seed = snap.seedInput.toLongOrNull(),
            durationSeconds = snap.selectedDuration,
            resolution = snap.selectedResolution,
            aspectRatio = snap.selectedAspectRatio,
            fps = snap.selectedFps,
            outputFormat = snap.selectedOutputFormat,
            referenceImageUris = snap.referenceImages.map { it.uriString },
            firstFrameUri = snap.firstFrame?.uriString,
            lastFrameUri = snap.lastFrame?.uriString,
            status = FilmStudioJobStatus.VALIDATING,
            statusDetail = "Preparing authorized request for ${record.websiteName}…",
            createdAtMillis = now,
            updatedAtMillis = now,
        )
        val initialEstimate = ModelTimingManager.resolveEstimate(
            providerEstimatedRemainingSeconds = null,
            modelId = routedModel.id,
            modelVersion = routedModel.version,
            elapsedSeconds = 0,
            history = snap.modelTimingHistory,
        )
        val liveJob = LiveProcessingJob(
            localId = localId,
            providerName = record.websiteName,
            providerType = ProviderType.MCP_OAUTH,
            modelId = routedModel.id,
            modelName = routedModel.name,
            modelVersion = routedModel.version,
            prompt = combinedPrompt,
            stage = LiveGenerationStage.GENERATION_STARTED,
            stageDetail = "Submitting authorized request to ${record.websiteName}…",
            providerStatusRaw = "submitted",
            estimatedRemainingSeconds = initialEstimate.remainingSeconds,
            providerEtaSource = initialEstimate.source,
            startedAtMillis = now,
            lastSyncedAtMillis = now,
            connectionStatus = "Connecting",
            cancelSupported = false,
            referenceImageUris = filmJob.referenceImageUris,
            firstFrameUri = filmJob.firstFrameUri,
            lastFrameUri = filmJob.lastFrameUri,
        )

        _uiState.update {
            it.copy(
                activeJob = filmJob,
                generationError = null,
            )
        }
        upsertLiveJob(liveJob)
        persistJobInHistory(filmJob)

        jobPollers[localId]?.cancel()
        jobPollers[localId] = viewModelScope.launch {
            try {
                val accessToken = getValidMcpAccessToken().getOrElse { err ->
                    val classified = LiveMirrorEngine.classifyError(err)
                    markJobFailed(filmJob, liveJob, classified.message, sessionExpired = classified.sessionExpired, errorCode = classified.errorCode, retryable = classified.retryable)
                    return@launch
                }
                val submittingLive = liveJob.copy(
                    stage = LiveGenerationStage.REQUEST_SUBMITTED,
                    stageDetail = "Sending original image & prompt to ${record.websiteName} (${routedModel.name})…",
                    connectionStatus = "Connected",
                    lastSyncedAtMillis = System.currentTimeMillis(),
                )
                upsertLiveJob(submittingLive)

                val submitRes = executionAdapter.submitJob(
                    context = getApplication(),
                    resourceUrl = session.resourceUrl,
                    accessToken = accessToken,
                    model = routedModel,
                    job = filmJob,
                ).getOrElse { err ->
                    val classified = LiveMirrorEngine.classifyError(err)
                    markJobFailed(filmJob, submittingLive, "${classified.category.label}: ${classified.message}", sessionExpired = classified.sessionExpired, errorCode = classified.errorCode, retryable = classified.retryable)
                    return@launch
                }

                // Server may return the video immediately or return an async task ID for live mirror polling
                if (submitRes.status == FilmStudioJobStatus.COMPLETED && submitRes.videoUrl.isNotBlank()) {
                    verifyAndCompleteJobWithVideo(
                        filmJob.copy(remoteJobId = submitRes.remoteTaskId),
                        submittingLive.copy(remoteJobId = submitRes.remoteTaskId),
                        submitRes.videoUrl,
                    )
                    return@launch
                }

                val acceptTime = System.currentTimeMillis()
                val acceptedJob = filmJob.copy(
                    remoteJobId = submitRes.remoteTaskId,
                    status = FilmStudioJobStatus.QUEUED,
                    statusDetail = submitRes.statusDetail,
                    updatedAtMillis = acceptTime,
                )
                val acceptedLive = submittingLive.copy(
                    remoteJobId = submitRes.remoteTaskId,
                    stage = LiveGenerationStage.QUEUED,
                    providerStatusRaw = "queued",
                    stageDetail = submitRes.statusDetail.ifBlank { "Accepted by ${record.websiteName} — waiting in queue…" },
                    queueEnteredAtMillis = acceptTime,
                    lastSyncedAtMillis = acceptTime,
                    connectionStatus = "Live Polling",
                )
                _uiState.update { cur -> cur.copy(activeJob = if (cur.activeJob?.localId == localId) acceptedJob else cur.activeJob) }
                persistJobInHistory(acceptedJob)
                upsertLiveJob(acceptedLive)
                VideoJobMonitorWorker.enqueue(getApplication(), localId, delaySeconds = 15L)
                pollMcpJobLoop(session.resourceUrl, acceptedJob, acceptedLive)
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                jobPollers.remove(localId)
            }
        }
    }

    private suspend fun pollMcpJobLoop(
        resourceUrl: String,
        initialJob: FilmStudioJob,
        initialLive: LiveProcessingJob,
    ) {
        var currentJob = initialJob
        var currentLive = initialLive
        var consecutiveNetworkErrors = 0
        val maxAttempts = 120 // ~8 minutes at 4s intervals

        repeat(maxAttempts) {
            delay(4000L)
            val token = getValidMcpAccessToken().getOrElse { err ->
                val classified = LiveMirrorEngine.classifyError(err)
                markJobFailed(currentJob, currentLive, classified.message, sessionExpired = classified.sessionExpired, errorCode = classified.errorCode, retryable = false)
                return
            }
            val pollRes = executionAdapter.pollJob(
                resourceUrl = resourceUrl,
                accessToken = token,
                remoteTaskId = currentJob.remoteJobId,
            )
            pollRes.onSuccess { poll ->
                consecutiveNetworkErrors = 0
                val now = System.currentTimeMillis()
                val mappedStage = LiveMirrorEngine.mapProviderStatusToStage(poll.status, poll.providerStatusRaw)
                when (mappedStage) {
                    LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO -> {
                        if (poll.videoUrl.isNotBlank()) {
                            val retrieving = LiveMirrorEngine.applyIdempotentMirrorUpdate(
                                current = currentLive,
                                incomingStage = LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO,
                                providerStatusRaw = poll.providerStatusRaw.ifBlank { "success" },
                                stageDetail = "SUCCESS — retrieving and verifying video file…",
                                reportedProgressPercent = poll.reportedProgressPercent ?: 100,
                                estimatedRemainingSeconds = 0,
                                etaSource = if (poll.estimatedRemainingSeconds != null) "provider" else "",
                                eventSequence = poll.eventSequence,
                                syncedAtMillis = now,
                                videoUrl = poll.videoUrl,
                            )
                            currentLive = retrieving
                            upsertLiveJob(retrieving)
                            verifyAndCompleteJobWithVideo(currentJob, retrieving, poll.videoUrl)
                        } else {
                            markJobFailed(
                                currentJob,
                                currentLive,
                                "Provider reported success without returning a video URL.",
                                errorCode = "NO_VIDEO_URL",
                                retryable = true,
                            )
                        }
                        return
                    }
                    LiveGenerationStage.FAILED -> {
                        val errText = poll.errorMessage.ifBlank { poll.statusDetail.ifBlank { "Video generation failed on provider." } }
                        markJobFailed(currentJob, currentLive, errText, errorCode = "PROVIDER_FAILED", retryable = false)
                        return
                    }
                    LiveGenerationStage.TIMEOUT -> {
                        markJobFailed(currentJob, currentLive, poll.errorMessage.ifBlank { "Provider reported generation timeout." }, errorCode = "PROVIDER_TIMEOUT", retryable = true, isTimeoutStage = true)
                        return
                    }
                    LiveGenerationStage.CANCELLED -> {
                        val cancelledLive = RealTimeJobTracker.applyConfirmedCancellation(currentLive, detail = poll.statusDetail.ifBlank { "Cancelled on server." })
                        val cancelledJob = currentJob.copy(status = FilmStudioJobStatus.CANCELLED, statusDetail = cancelledLive.stageDetail, updatedAtMillis = now)
                        persistJobInHistory(cancelledJob)
                        upsertLiveJob(cancelledLive)
                        _uiState.update { cur -> cur.copy(activeJob = if (cur.activeJob?.localId == currentJob.localId) null else cur.activeJob) }
                        return
                    }
                    else -> {
                        val elapsedSec = ((now - currentLive.startedAtMillis).coerceAtLeast(0L) / 1000L).toInt()
                        val timing = ModelTimingManager.resolveEstimate(
                            providerEstimatedRemainingSeconds = poll.estimatedRemainingSeconds,
                            modelId = currentLive.modelId,
                            modelVersion = currentLive.modelVersion,
                            elapsedSeconds = elapsedSec,
                            history = _uiState.value.modelTimingHistory,
                        )
                        val updatedLive = LiveMirrorEngine.applyIdempotentMirrorUpdate(
                            current = currentLive,
                            incomingStage = mappedStage,
                            providerStatusRaw = poll.providerStatusRaw,
                            stageDetail = poll.statusDetail.ifBlank { mappedStage.label },
                            reportedProgressPercent = poll.reportedProgressPercent,
                            estimatedRemainingSeconds = timing.remainingSeconds,
                            etaSource = timing.source,
                            eventSequence = poll.eventSequence,
                            syncedAtMillis = now,
                        )
                        currentLive = updatedLive
                        currentJob = currentJob.copy(
                            status = poll.status,
                            statusDetail = updatedLive.stageDetail,
                            providerProgressPercent = updatedLive.reportedProgressPercent,
                            updatedAtMillis = now,
                        )
                        persistJobInHistory(currentJob)
                        upsertLiveJob(updatedLive)
                    }
                }
            }.onFailure { err ->
                val classified = LiveMirrorEngine.classifyError(err)
                if (classified.sessionExpired) {
                    markJobFailed(currentJob, currentLive, classified.message, sessionExpired = true, errorCode = classified.errorCode, retryable = false)
                    return
                }
                consecutiveNetworkErrors++
                currentLive = currentLive.copy(
                    networkInterrupted = true,
                    connectionStatus = "CONNECTION INTERRUPTED",
                    stageDetail = "Connection interrupted (${classified.message}). Preserving job ID and last verified status — will reconnect automatically.",
                )
                upsertLiveJob(currentLive)
                if (consecutiveNetworkErrors >= 6) {
                    return
                }
            }
        }
        val timeoutLive = currentLive.copy(
            stage = LiveGenerationStage.TIMEOUT,
            networkInterrupted = true,
            connectionStatus = "Polling Window Ended",
            retryable = true,
            stageDetail = "Still processing on server after monitoring window. Tap Retry Status Check to re-sync without creating a duplicate job.",
        )
        upsertLiveJob(timeoutLive)
    }

    private suspend fun verifyAndCompleteJobWithVideo(
        job: FilmStudioJob,
        live: LiveProcessingJob,
        videoUrl: String,
    ) {
        val check = VideoRetrievalManager.verifyVideoAccessible(videoUrl)
        if (!check.ready) {
            val now = System.currentTimeMillis()
            val failStage = if (check.expired) LiveGenerationStage.FAILED else LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO
            val failedLive = live.copy(
                stage = failStage,
                videoUrl = videoUrl,
                videoRetrievalVerified = false,
                videoExpired = check.expired,
                errorMessage = check.errorMessage,
                errorCode = if (check.expired) "VIDEO_EXPIRED" else "VIDEO_RETRIEVAL_PENDING",
                retryable = !check.expired,
                stageDetail = if (check.expired) check.errorMessage else "SUCCESS — RETRIEVING VIDEO (${check.errorMessage})",
                completedAtMillis = if (check.expired) now else null,
            )
            upsertLiveJob(failedLive)
            if (check.expired) {
                persistJobInHistory(job.copy(status = FilmStudioJobStatus.FAILED, videoUrl = videoUrl, errorMessage = check.errorMessage, updatedAtMillis = now))
                _uiState.update { cur -> cur.copy(activeJob = if (cur.activeJob?.localId == job.localId) null else cur.activeJob, generationError = check.errorMessage) }
            }
            showToast(if (check.expired) check.errorMessage else "Video not yet accessible — tap Retry to verify.")
            return
        }

        val now = System.currentTimeMillis()
        val elapsedSec = ((now - live.startedAtMillis).coerceAtLeast(0L) / 1000L).toInt()
        val nextTimings = ModelTimingManager.recordCompletedRun(
            existing = _uiState.value.modelTimingHistory,
            modelId = live.modelId,
            modelVersion = live.modelVersion,
            durationSeconds = elapsedSec,
            completedAtMillis = now,
        )
        store.saveModelTimingHistory(nextTimings)

        val doneJob = job.copy(
            status = FilmStudioJobStatus.COMPLETED,
            statusDetail = "VIDEO READY",
            videoUrl = videoUrl,
            providerProgressPercent = live.reportedProgressPercent ?: 100,
            updatedAtMillis = now,
        )
        val doneLive = live.copy(
            stage = LiveGenerationStage.VIDEO_READY,
            stageDetail = "VIDEO READY — verified and saved to Project History.",
            videoUrl = videoUrl,
            videoRetrievalVerified = true,
            videoContentLengthBytes = check.contentLengthBytes,
            videoExpired = false,
            errorMessage = "",
            errorCode = "",
            retryable = false,
            networkInterrupted = false,
            connectionStatus = "Connected",
            lastSyncedAtMillis = now,
            completedAtMillis = now,
        )
        persistJobInHistory(doneJob)
        upsertLiveJob(doneLive)
        saveJobToLibrary(doneJob)
        VideoJobMonitorWorker.cancel(getApplication(), doneJob.localId)
        VideoNotificationHelper.notifyVideoReady(getApplication(), doneLive)
        _uiState.update { cur ->
            cur.copy(
                modelTimingHistory = nextTimings,
                activeJob = if (cur.activeJob?.localId == doneJob.localId) null else cur.activeJob,
                resultJob = doneJob,
                subRoute = FilmStudioSubRoute.RESULT,
            )
        }
        showToast("VIDEO READY on ${doneJob.providerName}!")
    }

    private fun markJobFailed(
        job: FilmStudioJob,
        live: LiveProcessingJob,
        errorMessage: String,
        sessionExpired: Boolean = false,
        errorCode: String = "",
        retryable: Boolean = false,
        isTimeoutStage: Boolean = false,
    ) {
        val now = System.currentTimeMillis()
        val failedJob = job.copy(
            status = FilmStudioJobStatus.FAILED,
            statusDetail = errorMessage,
            errorMessage = errorMessage,
            updatedAtMillis = now,
        )
        val failedLive = live.copy(
            stage = if (isTimeoutStage) LiveGenerationStage.TIMEOUT else LiveGenerationStage.FAILED,
            stageDetail = errorMessage,
            errorMessage = errorMessage,
            errorCode = errorCode,
            retryable = retryable,
            sessionExpired = sessionExpired,
            connectionStatus = if (sessionExpired) "Session Expired" else "Error",
            lastSyncedAtMillis = now,
            completedAtMillis = now,
        )
        persistJobInHistory(failedJob)
        upsertLiveJob(failedLive)
        VideoJobMonitorWorker.cancel(getApplication(), job.localId)
        VideoNotificationHelper.notifyJobFailed(getApplication(), failedLive, errorMessage)
        _uiState.update { cur ->
            cur.copy(
                activeJob = if (cur.activeJob?.localId == job.localId) null else cur.activeJob,
                generationError = errorMessage,
            )
        }
        showToast(errorMessage)
    }

    private fun persistJobInHistory(job: FilmStudioJob) {
        _uiState.update { cur ->
            val next = (listOf(job) + cur.jobsHistory.filterNot { it.localId == job.localId }).take(50)
            store.saveJobsHistory(next)
            cur.copy(jobsHistory = next)
        }
    }

    fun cancelLiveJob(localId: String) {
        jobPollers[localId]?.cancel()
        jobPollers.remove(localId)
        VideoJobMonitorWorker.cancel(getApplication(), localId)
        val current = _uiState.value.liveJobs.firstOrNull { it.localId == localId } ?: return
        if (current.isTerminal || current.cancelRequested) return
        val pendingCancel = RealTimeJobTracker.beginCancelRequest(current)
        val confirmed = if (current.remoteJobId.isBlank()) {
            RealTimeJobTracker.applyConfirmedCancellation(
                pendingCancel,
                detail = "Cancelled locally before submission.",
            )
        } else {
            RealTimeJobTracker.applyCancelUnavailable(
                pendingCancel,
                reason = "Remote cancellation is not advertised by this MCP server. Status polling stopped locally.",
            )
        }
        upsertLiveJob(confirmed)
        _uiState.update { cur ->
            cur.copy(activeJob = if (cur.activeJob?.localId == localId) null else cur.activeJob)
        }
        showToast(if (current.remoteJobId.isBlank()) "Job cancelled." else "Polling stopped locally.")
    }

    fun resumeJobPolling(localId: String) {
        val snap = _uiState.value
        val live = snap.liveJobs.firstOrNull { it.localId == localId } ?: return
        if (live.stage == LiveGenerationStage.VIDEO_READY || live.stage == LiveGenerationStage.COMPLETED) return
        val session = snap.authorizedSession
        if (!snap.hasAuthorizedExecutionSession || session == null) {
            upsertLiveJob(
                live.copy(
                    networkInterrupted = false,
                    stageDetail = "Status polling requires an active authorized session.",
                )
            )
            showToast("Authorize your execution session to resume live polling.")
            return
        }
        val historyJob = snap.jobsHistory.firstOrNull { it.localId == localId }
            ?: FilmStudioJob(
                localId = live.localId,
                remoteJobId = live.remoteJobId,
                providerName = live.providerName,
                providerType = ProviderType.MCP_OAUTH,
                modelId = live.modelId,
                modelName = live.modelName,
                modeLabel = "LIVE",
                prompt = live.prompt,
                status = FilmStudioJobStatus.PROCESSING,
                createdAtMillis = live.startedAtMillis,
            )

        // If provider already reported SUCCESS and returned a videoUrl, just re-verify video retrieval!
        if (live.stage == LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO && live.videoUrl.isNotBlank()) {
            jobPollers[localId]?.cancel()
            jobPollers[localId] = viewModelScope.launch {
                try {
                    verifyAndCompleteJobWithVideo(historyJob, live, live.videoUrl)
                } finally {
                    jobPollers.remove(localId)
                }
            }
            return
        }

        if (live.remoteJobId.isBlank()) {
            showToast("No remote job ID recorded for this entry.")
            return
        }

        val resumed = live.copy(
            stage = if (live.stage == LiveGenerationStage.TIMEOUT) LiveGenerationStage.PROCESSING_STARTED else live.stage,
            networkInterrupted = false,
            connectionStatus = "Reconnecting…",
            stageDetail = "Resuming live mirror sync for task ${live.remoteJobId}…",
        )
        upsertLiveJob(resumed)
        jobPollers[localId]?.cancel()
        jobPollers[localId] = viewModelScope.launch {
            try {
                pollMcpJobLoop(session.resourceUrl, historyJob, resumed)
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                jobPollers.remove(localId)
            }
        }
    }

    fun dismissLiveJob(localId: String) {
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
            providerType = _uiState.value.connection?.providerType ?: ProviderType.PUBLIC_SCANNER,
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

    /**
     * Manual user-initiated download only (never auto-downloads).
     * Verifies HTTPS validity and probes that temporary/signed video URLs have not expired.
     */
    fun downloadVideo(job: FilmStudioJob) {
        if (job.videoUrl.startsWith("file://") || job.videoUrl.startsWith("content://")) {
            showToast("This imported video is already saved locally on your device.")
            return
        }
        val check = UrlSecurityValidator.validateHttpsUrl(job.videoUrl)
        if (check is UrlValidationResult.Invalid) {
            showToast("Cannot download video: ${check.reason}")
            return
        }
        viewModelScope.launch {
            val probe = VideoRetrievalManager.verifyVideoAccessible(job.videoUrl)
            if (!probe.ready) {
                val msg = if (probe.expired) {
                    "Video download link has expired. Re-sync or regenerate the video."
                } else {
                    "Video file is not accessible yet: ${probe.errorMessage}"
                }
                showToast(msg)
                return@launch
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
