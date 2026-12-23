package com.lufash.ai.liquidglass.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lufash.ai.filmstudio.model.ManagedWebsiteEntry
import com.lufash.ai.filmstudio.network.UrlSecurityValidator
import com.lufash.ai.filmstudio.network.UrlValidationResult
import com.lufash.ai.liquidglass.data.LiquidGlassPreferences
import com.lufash.ai.liquidglass.engine.LiquidGlassScriptEngine
import com.lufash.ai.liquidglass.model.BrowserErrorEntry
import com.lufash.ai.liquidglass.model.LiquidGlassTheme
import com.lufash.ai.liquidglass.model.TransformationMode
import com.lufash.ai.liquidglass.model.WebLoadStatus
import com.lufash.ai.liquidglass.model.WebsiteScanSnapshot
import com.lufash.ai.network.OnlineConnectivityMonitor
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.theme.LufashColors

/**
 * Integrated Universal Website Scanner & Native Liquid Glass Transformation Screen.
 * Renders the real website inside a hardened Android WebView (NO APIs, NO backend proxy),
 * preserving original JavaScript, sessions, forms, and native Android file uploads while
 * applying reversible Liquid Glass styling, 6 live themes, and floating Bubble Rings.
 */
@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LiquidGlassBrowserScreen(
    initialUrl: String,
    savedWebsites: List<ManagedWebsiteEntry>,
    onBack: () -> Unit,
    onShowToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember(context) { LiquidGlassPreferences(context) }

    var theme by remember { mutableStateOf(prefs.loadTheme()) }
    var mode by remember { mutableStateOf(prefs.loadMode()) }
    var bubblesEnabled by remember { mutableStateOf(prefs.isBubbleEffectsEnabled()) }
    var lowPowerMode by remember { mutableStateOf(prefs.isLowPowerMode()) }

    var activeUrl by remember(initialUrl) {
        val candidate = initialUrl.trim().ifBlank { prefs.loadLastUrl() }
        val valid = UrlSecurityValidator.validateHttpsUrl(candidate)
        mutableStateOf(if (valid is UrlValidationResult.Valid) valid.fullUrl else "")
    }
    var urlInput by remember(activeUrl) { mutableStateOf(activeUrl) }
    var urlError by remember { mutableStateOf<String?>(null) }
    var pageTitle by remember { mutableStateOf("") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var loadStatus by remember { mutableStateOf(if (activeUrl.isBlank()) WebLoadStatus.IDLE else WebLoadStatus.LOADING) }
    var lastErrorText by remember { mutableStateOf<String?>(null) }
    var scanSnapshot by remember { mutableStateOf<WebsiteScanSnapshot?>(null) }
    var showDashboard by remember { mutableStateOf(false) }
    var showBubbleMenu by remember { mutableStateOf(false) }
    var showUrlDialog by remember { mutableStateOf(false) }
    val errorLog = remember { mutableStateListOf<BrowserErrorEntry>() }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingCameraRequest by remember { mutableStateOf<PermissionRequest?>(null) }

    val recordError: (String, String) -> Unit = { source, msg ->
        if (errorLog.size >= 30) errorLog.removeAt(0)
        errorLog.add(BrowserErrorEntry(System.currentTimeMillis(), source, msg.take(240)))
    }

    val openExternalBrowser: (String) -> Unit = { target ->
        val valid = UrlSecurityValidator.validateHttpsUrl(target.ifBlank { activeUrl })
        if (valid is UrlValidationResult.Valid) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(valid.fullUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }.onFailure {
                onShowToast("Could not launch external browser for ${valid.host}.")
            }
        } else {
            onShowToast("Enter a valid HTTPS website URL first.")
        }
    }

    // Native Android Photo Picker & Document Picker launchers (zero broad storage permissions)
    val resolveFileCallback: (Array<Uri>?) -> Unit = { uris ->
        pendingFileCallback?.onReceiveValue(uris)
        pendingFileCallback = null
    }
    val singleMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        resolveFileCallback(uri?.let { arrayOf(it) })
    }
    val multiMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        resolveFileCallback(if (uris.isNotEmpty()) uris.toTypedArray() else null)
    }
    val singleDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        resolveFileCallback(uri?.let { arrayOf(it) })
    }
    val multiDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        resolveFileCallback(if (uris.isNotEmpty()) uris.toTypedArray() else null)
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val req = pendingCameraRequest
        pendingCameraRequest = null
        if (req != null) {
            if (granted) req.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
            else {
                req.deny()
                onShowToast("Camera permission denied.")
            }
        }
    }

    val applyTransformation: (WebView?, TransformationMode, LiquidGlassTheme, Boolean) -> Unit =
        { wv, nextMode, nextTheme, lp ->
            if (wv != null) {
                val script = LiquidGlassScriptEngine.buildTransformationScript(nextMode, nextTheme, lp)
                wv.evaluateJavascript(script) { result ->
                    if (result != null && result.contains("ERROR:")) {
                        recordError("Transform", result)
                    }
                }
            }
        }

    val runDomScan: (WebView?) -> Unit = { wv ->
        if (wv == null) {
            onShowToast("Load a website first before scanning.")
        } else {
            wv.evaluateJavascript(LiquidGlassScriptEngine.buildDomScanScript()) { raw ->
                val parsed = LiquidGlassScriptEngine.parseScanResult(raw)
                scanSnapshot = parsed
                if (parsed.title.isNotBlank()) pageTitle = parsed.title
                if (parsed.hasCaptchaOrChallengeDetected) {
                    loadStatus = WebLoadStatus.BLOCKED
                }
                if (parsed.scanFailed) {
                    recordError("Scanner", parsed.failureReason)
                    onShowToast("Scan failed: ${parsed.failureReason}")
                }
            }
        }
    }

    val navigateToUrl: (String) -> Unit = { raw ->
        val check = UrlSecurityValidator.validateHttpsUrl(raw)
        if (check is UrlValidationResult.Invalid) {
            urlError = check.reason
            onShowToast(check.reason)
        } else {
            val valid = check as UrlValidationResult.Valid
            urlError = null
            if (!OnlineConnectivityMonitor.hasActiveInternet(context)) {
                loadStatus = WebLoadStatus.OFFLINE
                lastErrorText = "No active internet connection. Turn on Wi-Fi or mobile data."
                activeUrl = valid.fullUrl
            } else {
                activeUrl = valid.fullUrl
                urlInput = valid.fullUrl
                prefs.saveLastUrl(valid.fullUrl)
                lastErrorText = null
                loadStatus = WebLoadStatus.LOADING
                scanSnapshot = null
                showUrlDialog = false
                webViewRef?.loadUrl(valid.fullUrl)
            }
        }
    }

    // Re-apply CSS instantaneously when theme, mode, or low-power toggles change (NO page reload)
    LaunchedEffect(theme, mode, lowPowerMode) {
        prefs.saveTheme(theme)
        prefs.saveMode(mode)
        prefs.setLowPowerMode(lowPowerMode)
        applyTransformation(webViewRef, mode, theme, lowPowerMode)
    }

    LaunchedEffect(bubblesEnabled) {
        prefs.setBubbleEffectsEnabled(bubblesEnabled)
    }

    // Proper WebView lifecycle management for battery & memory hygiene
    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> webViewRef?.onPause()
                Lifecycle.Event.ON_RESUME -> webViewRef?.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            pendingCameraRequest?.deny()
            pendingCameraRequest = null
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    // Navigate WebView back before exiting the screen
    BackHandler {
        when {
            showDashboard -> showDashboard = false
            showBubbleMenu -> showBubbleMenu = false
            showUrlDialog -> showUrlDialog = false
            webViewRef?.canGoBack() == true -> webViewRef?.goBack()
            else -> onBack()
        }
    }

    BubbleRingOverlay(
        theme = theme,
        enabled = bubblesEnabled,
        lowPower = lowPowerMode,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Slim translucent Liquid Glass Top Bar (keeps website as primary working area)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                theme.surfaceColor.copy(alpha = 0.94f),
                                theme.surfaceColor.copy(alpha = 0.80f),
                            )
                        )
                    )
                    .border(BorderStroke(1.dp, theme.rimColor.copy(alpha = 0.30f)))
                    .windowInsetsPadding(WindowInsets.statusBars),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            if (webViewRef?.canGoBack() == true) webViewRef?.goBack() else onBack()
                        },
                        modifier = Modifier.testTag("liquid_glass_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = theme.inkColor,
                        )
                    }
                    // Address / Title pill (tap to enter or switch URL)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, theme.rimColor.copy(alpha = 0.32f), RoundedCornerShape(14.dp))
                            .clickable {
                                urlInput = activeUrl
                                urlError = null
                                showUrlDialog = true
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("liquid_glass_url_pill"),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = pageTitle.ifBlank { if (activeUrl.isBlank()) "Enter Website URL" else "Loading…" },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = theme.inkColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (activeUrl.isBlank()) "Tap to open any HTTPS AI website" else "${mode.shortName} · ${activeUrl.removePrefix("https://")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.inkColor.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (activeUrl.isNotBlank()) {
                                lastErrorText = null
                                loadStatus = WebLoadStatus.LOADING
                                webViewRef?.reload()
                            } else {
                                showUrlDialog = true
                            }
                        },
                        modifier = Modifier.testTag("liquid_glass_reload_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reload page", tint = theme.inkColor)
                    }
                    IconButton(
                        onClick = { showDashboard = true },
                        modifier = Modifier.testTag("liquid_glass_dashboard_button"),
                    ) {
                        Icon(Icons.Filled.Dashboard, contentDescription = "Scanner Dashboard", tint = theme.primaryColor)
                    }
                }
                if (loadStatus == WebLoadStatus.LOADING && loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier.fillMaxWidth().height(2.5.dp),
                        color = theme.primaryColor,
                        trackColor = Color.Transparent,
                    )
                }
            }

            // Primary Working Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                if (activeUrl.isBlank()) {
                    // Clean Liquid Glass URL launcher when no website is active yet
                    EmptyBrowserLauncher(
                        urlInput = urlInput,
                        urlError = urlError,
                        savedWebsites = savedWebsites,
                        theme = theme,
                        onUrlChange = {
                            urlInput = it
                            urlError = null
                        },
                        onOpenUrl = navigateToUrl,
                        onSelectTheme = { theme = it },
                    )
                } else {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("liquid_glass_webview"),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    @Suppress("DEPRECATION")
                                    databaseEnabled = true
                                    loadsImagesAutomatically = true
                                    allowFileAccess = false
                                    allowContentAccess = true
                                    setSupportMultipleWindows(false)
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        safeBrowsingEnabled = true
                                    }
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                    mediaPlaybackRequiresUserGesture = false
                                }
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val targetUri = request?.url ?: return false
                                        val scheme = targetUri.scheme?.lowercase().orEmpty()
                                        if (scheme == "https") {
                                            val check = UrlSecurityValidator.validateHttpsUrl(targetUri.toString())
                                            return check is UrlValidationResult.Invalid
                                        }
                                        // Block unsafe schemes; hand external schemes off only via user tap
                                        return true
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        loadStatus = WebLoadStatus.LOADING
                                        lastErrorText = null
                                        if (!url.isNullOrBlank() && url.startsWith("https://", ignoreCase = true)) {
                                            activeUrl = url
                                            prefs.saveLastUrl(url)
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        if (loadStatus != WebLoadStatus.FAILED && loadStatus != WebLoadStatus.OFFLINE) {
                                            loadStatus = WebLoadStatus.LOADED
                                        }
                                        pageTitle = view?.title.orEmpty()
                                        applyTransformation(view, mode, theme, lowPowerMode)
                                        runDomScan(view)
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?,
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        if (request?.isForMainFrame == true) {
                                            val desc = error?.description?.toString().orEmpty()
                                            loadStatus = if (!OnlineConnectivityMonitor.hasActiveInternet(ctx)) {
                                                WebLoadStatus.OFFLINE
                                            } else if (desc.contains("ERR_BLOCKED", ignoreCase = true)) {
                                                WebLoadStatus.BLOCKED
                                            } else {
                                                WebLoadStatus.FAILED
                                            }
                                            lastErrorText = desc.ifBlank { "The website failed to load." }
                                            recordError("PageError", lastErrorText.orEmpty())
                                        }
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: WebResourceResponse?,
                                    ) {
                                        super.onReceivedHttpError(view, request, errorResponse)
                                        if (request?.isForMainFrame == true) {
                                            val code = errorResponse?.statusCode ?: 0
                                            if (code == 403 || code == 401 || code == 429) {
                                                loadStatus = WebLoadStatus.BLOCKED
                                                lastErrorText = "Website returned HTTP $code. It may require login or restrict embedded browsing."
                                            }
                                            recordError("HTTP", "HTTP $code on main frame")
                                        }
                                    }
                                }

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                    }

                                    override fun onReceivedTitle(view: WebView?, title: String?) {
                                        if (!title.isNullOrBlank()) pageTitle = title
                                    }

                                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                        if (consoleMessage?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                            recordError("JS", consoleMessage.message().orEmpty())
                                        }
                                        return true
                                    }

                                    override fun onShowFileChooser(
                                        webView: WebView?,
                                        filePathCallback: ValueCallback<Array<Uri>>?,
                                        fileChooserParams: FileChooserParams?,
                                    ): Boolean {
                                        pendingFileCallback?.onReceiveValue(null)
                                        pendingFileCallback = filePathCallback
                                        val accepts = fileChooserParams?.acceptTypes.orEmpty()
                                            .map { it.trim().lowercase() }
                                            .filter { it.isNotBlank() }
                                        val multiple = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                                        val imageOnly = accepts.isNotEmpty() && accepts.all { it.startsWith("image/") }
                                        val videoOnly = accepts.isNotEmpty() && accepts.all { it.startsWith("video/") }
                                        return runCatching {
                                            when {
                                                imageOnly && multiple -> multiMediaPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                                imageOnly -> singleMediaPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                                videoOnly && multiple -> multiMediaPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                                )
                                                videoOnly -> singleMediaPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                                )
                                                multiple -> multiDocPicker.launch(
                                                    if (accepts.isNotEmpty()) accepts.toTypedArray() else arrayOf("*/*")
                                                )
                                                else -> singleDocPicker.launch(
                                                    if (accepts.isNotEmpty()) accepts.toTypedArray() else arrayOf("*/*")
                                                )
                                            }
                                            true
                                        }.getOrElse {
                                            pendingFileCallback?.onReceiveValue(null)
                                            pendingFileCallback = null
                                            onShowToast("Could not open the Android file picker.")
                                            false
                                        }
                                    }

                                    override fun onPermissionRequest(request: PermissionRequest?) {
                                        if (request == null) return
                                        val wantsVideo = request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                                        if (!wantsVideo) {
                                            request.deny()
                                            return
                                        }
                                        val hasCamera = ContextCompat.checkSelfPermission(
                                            ctx,
                                            Manifest.permission.CAMERA,
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasCamera) {
                                            request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                                        } else {
                                            pendingCameraRequest?.deny()
                                            pendingCameraRequest = request
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    }
                                }

                                webViewRef = this
                                loadUrl(activeUrl)
                            }
                        },
                        update = { view ->
                            webViewRef = view
                        },
                    )
                }

                // Clear, honest warning overlay when website blocks embedding, fails, or is offline
                androidx.compose.animation.AnimatedVisibility(
                    visible = !lastErrorText.isNullOrBlank() && activeUrl.isNotBlank(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = theme.surfaceColor.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, LufashColors.StatusWarning.copy(alpha = 0.7f)),
                        shadowElevation = 8.dp,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = LufashColors.StatusWarning, modifier = Modifier.size(18.dp))
                                Text(
                                    text = loadStatus.label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = theme.inkColor,
                                )
                            }
                            Text(
                                text = lastErrorText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.inkColor.copy(alpha = 0.85f),
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassGradientButton(
                                    onClick = {
                                        lastErrorText = null
                                        loadStatus = WebLoadStatus.LOADING
                                        webViewRef?.reload()
                                    },
                                    minHeight = 48.dp,
                                ) {
                                    Text("Retry")
                                }
                                GlassGradientButton(
                                    onClick = { openExternalBrowser(activeUrl) },
                                    variant = GlassButtonVariant.Subtle,
                                    minHeight = 48.dp,
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Open External Browser")
                                }
                            }
                        }
                    }
                }

                // Contextual floating Liquid Glass bubble control menu (NO permanent bottom bar!)
                if (activeUrl.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(14.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimatedVisibility(
                            visible = showBubbleMenu,
                            enter = fadeIn() + scaleIn(initialScale = 0.85f),
                            exit = fadeOut() + scaleOut(targetScale = 0.85f),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = theme.surfaceColor.copy(alpha = 0.95f),
                                border = BorderStroke(1.2.dp, theme.rimColor.copy(alpha = 0.55f)),
                                shadowElevation = 12.dp,
                                modifier = Modifier
                                    .widthIn(max = 280.dp)
                                    .testTag("liquid_glass_quick_menu"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "Mode",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = theme.inkColor.copy(alpha = 0.72f),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TransformationMode.entries.forEach { m ->
                                            val sel = m == mode
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(
                                                        if (sel) theme.primaryColor.copy(alpha = 0.35f)
                                                        else Color.White.copy(alpha = 0.08f)
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (sel) theme.rimColor else Color.White.copy(alpha = 0.16f),
                                                        RoundedCornerShape(12.dp),
                                                    )
                                                    .clickable { mode = m }
                                                    .padding(horizontal = 4.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = m.shortName,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = theme.inkColor,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "Theme",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = theme.inkColor.copy(alpha = 0.72f),
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        LiquidGlassTheme.entries.forEach { t ->
                                            val sel = t == theme
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Brush.linearGradient(listOf(t.primaryColor, t.secondaryColor))
                                                    )
                                                    .border(
                                                        width = if (sel) 2.5.dp else 1.dp,
                                                        color = if (sel) Color.White else t.rimColor.copy(alpha = 0.5f),
                                                        shape = CircleShape,
                                                    )
                                                    .clickable { theme = t }
                                                    .testTag("quick_theme_${t.name.lowercase()}"),
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        GlassGradientButton(
                                            onClick = {
                                                runDomScan(webViewRef)
                                                showBubbleMenu = false
                                                onShowToast("Scanning accessible page elements…")
                                            },
                                            minHeight = 48.dp,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text("Scan")
                                        }
                                        GlassGradientButton(
                                            onClick = {
                                                mode = TransformationMode.ORIGINAL
                                                showBubbleMenu = false
                                                onShowToast("Original website restored.")
                                            },
                                            variant = GlassButtonVariant.Subtle,
                                            minHeight = 48.dp,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text("Original")
                                        }
                                    }
                                    GlassGradientButton(
                                        onClick = {
                                            showBubbleMenu = false
                                            showDashboard = true
                                        },
                                        variant = GlassButtonVariant.Subtle,
                                        fullWidth = true,
                                        minHeight = 48.dp,
                                    ) {
                                        Icon(Icons.Filled.Dashboard, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("Scanner Dashboard")
                                    }
                                }
                            }
                        }

                        // Compact floating glass bubble trigger
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .shadow(12.dp, CircleShape, ambientColor = theme.primaryColor)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(theme.primaryColor.copy(alpha = 0.88f), theme.secondaryColor.copy(alpha = 0.88f)))
                                )
                                .border(1.5.dp, Color.White.copy(alpha = 0.72f), CircleShape)
                                .clickable { showBubbleMenu = !showBubbleMenu }
                                .testTag("liquid_glass_fab"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (showBubbleMenu) Icons.Filled.Close else Icons.Filled.AutoAwesome,
                                contentDescription = if (showBubbleMenu) "Close controls" else "Open Liquid Glass controls",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDashboard) {
        ScannerDashboardSheet(
            currentUrl = activeUrl,
            pageTitle = pageTitle,
            loadStatus = loadStatus,
            scan = scanSnapshot,
            mode = mode,
            theme = theme,
            bubblesEnabled = bubblesEnabled,
            lowPowerMode = lowPowerMode,
            errors = errorLog,
            onSelectMode = { mode = it },
            onSelectTheme = { theme = it },
            onToggleBubbles = { bubblesEnabled = it },
            onToggleLowPower = { lowPowerMode = it },
            onRescan = { runDomScan(webViewRef) },
            onRestoreOriginal = {
                mode = TransformationMode.ORIGINAL
                onShowToast("Original website restored.")
            },
            onOpenExternalBrowser = { openExternalBrowser(activeUrl) },
            onDismiss = { showDashboard = false },
        )
    }

    if (showUrlDialog) {
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            containerColor = theme.surfaceColor,
            titleContentColor = theme.inkColor,
            textContentColor = theme.inkColor,
            title = { Text("Open Website URL", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = {
                            urlInput = it
                            urlError = null
                        },
                        label = { Text("HTTPS Website URL") },
                        placeholder = { Text("https://example.com") },
                        singleLine = true,
                        isError = urlError != null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Go,
                        ),
                        keyboardActions = KeyboardActions(onGo = { navigateToUrl(urlInput) }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = theme.inkColor,
                            unfocusedTextColor = theme.inkColor,
                            focusedBorderColor = theme.primaryColor,
                            unfocusedBorderColor = theme.rimColor.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("liquid_glass_url_dialog_input"),
                    )
                    if (urlError != null) {
                        Text(urlError.orEmpty(), style = MaterialTheme.typography.labelSmall, color = LufashColors.StatusError)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { navigateToUrl(urlInput) }) {
                    Text("Open", color = theme.primaryColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) {
                    Text("Cancel", color = theme.inkColor.copy(alpha = 0.7f))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyBrowserLauncher(
    urlInput: String,
    urlError: String?,
    savedWebsites: List<ManagedWebsiteEntry>,
    theme: LiquidGlassTheme,
    onUrlChange: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onSelectTheme: (LiquidGlassTheme) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(18.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlassCard(
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(18.dp),
            modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.Language, contentDescription = null, tint = theme.primaryColor)
                Text(
                    text = "Liquid Glass Website Studio",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = theme.inkColor,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Enter any HTTPS AI website to scan its accessible interface and transform compatible controls into Lufash AI Liquid Glass without APIs.",
                style = MaterialTheme.typography.bodySmall,
                color = theme.inkColor.copy(alpha = 0.78f),
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = urlInput,
                onValueChange = onUrlChange,
                label = { Text("Website URL") },
                placeholder = { Text("https://example.com") },
                singleLine = true,
                isError = urlError != null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { onOpenUrl(urlInput) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.inkColor,
                    unfocusedTextColor = theme.inkColor,
                    focusedBorderColor = theme.primaryColor,
                    unfocusedBorderColor = theme.rimColor.copy(alpha = 0.45f),
                ),
                modifier = Modifier.fillMaxWidth().testTag("liquid_glass_launcher_url_input"),
            )
            if (urlError != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(urlError, style = MaterialTheme.typography.labelSmall, color = LufashColors.StatusError)
            }
            Spacer(modifier = Modifier.height(12.dp))
            GlassGradientButton(
                onClick = { onOpenUrl(urlInput) },
                fullWidth = true,
                minHeight = 50.dp,
                modifier = Modifier.testTag("liquid_glass_open_button"),
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("OPEN & TRANSFORM WEBSITE")
            }
            if (savedWebsites.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Saved Websites",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = theme.inkColor.copy(alpha = 0.72f),
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    savedWebsites.take(6).forEach { entry ->
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, theme.rimColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                                .clickable { onOpenUrl(entry.url) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(entry.name, style = MaterialTheme.typography.labelMedium, color = theme.inkColor)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LiquidGlassTheme.entries.forEach { t ->
                    val sel = t == theme
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(t.primaryColor, t.secondaryColor)))
                            .border(if (sel) 2.5.dp else 1.dp, if (sel) Color.White else t.rimColor.copy(alpha = 0.4f), CircleShape)
                            .clickable { onSelectTheme(t) },
                    )
                }
            }
        }
    }
}
