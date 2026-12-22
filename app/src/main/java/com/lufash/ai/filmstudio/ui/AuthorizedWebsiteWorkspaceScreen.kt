package com.lufash.ai.filmstudio.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lufash.ai.R
import com.lufash.ai.filmstudio.model.FilmStudioUiState
import com.lufash.ai.filmstudio.viewmodel.FilmStudioViewModel
import com.lufash.ai.ui.components.DisconnectConfirmDialog
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassLogoHalo
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.theme.LufashColors

/**
 * Method A: Authorized Website Session Workspace.
 * Displays the user's real connected website inside Lufash AI's own branding and top bar.
 * - Strictly enforces HTTPS (SslError is always cancelled, never bypassed).
 * - Blocks file:, content:, javascript:, and data: top-level navigations.
 * - Wires native Android Photo Picker into `<input type="file">` so gallery uploads work seamlessly.
 * - Never reads, extracts, or transmits cookies or passwords outside WebView's own session.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AuthorizedWebsiteWorkspaceScreen(
    state: FilmStudioUiState,
    viewModel: FilmStudioViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val record = state.websiteRecord
    val startUrl = state.activeBrowserUrl.ifBlank { record?.resolvedUrl.orEmpty() }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentTitle by remember { mutableStateOf(record?.websiteName ?: "Connected Website") }
    var currentUrl by remember { mutableStateOf(startUrl) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isLoading by remember { mutableStateOf(true) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var showDisconnectConfirm by remember { mutableStateOf(false) }

    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val multiFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
        pendingFileCallback = null
    }
    val singleFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        pendingFileCallback?.onReceiveValue(if (uri == null) null else arrayOf(uri))
        pendingFileCallback = null
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            runCatching { CookieManager.getInstance().flush() }
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Lufash AI Branded Header wrapping the connected website session
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = {
                    val wv = webViewRef
                    if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
                },
                contentDescription = stringResource(R.string.back_content_description),
                modifier = Modifier.testTag("authorized_browser_back"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            GlassLogoHalo(size = 30.dp, spin = isLoading)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LufashColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = record?.username?.let { "@$it · " }.orEmpty() + currentUrl.removePrefix("https://"),
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            GlassIconChipButton(
                onClick = {
                    pageError = null
                    webViewRef?.reload()
                },
                contentDescription = "Reload website",
                modifier = Modifier.testTag("authorized_browser_reload"),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            GlassIconChipButton(
                onClick = {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl.ifBlank { startUrl }))
                        context.startActivity(intent)
                    }
                },
                contentDescription = "Open in system browser",
                modifier = Modifier.testTag("authorized_browser_external"),
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }

        if (isLoading && progress < 1f) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = LufashColors.AccentPink,
                trackColor = LufashColors.GlassCool,
            )
        }

        if (!pageError.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(LufashColors.StatusErrorBg)
                    .border(1.dp, LufashColors.StatusErrorBorder, RoundedCornerShape(12.dp))
                    .padding(10.dp),
            ) {
                Text(
                    text = pageError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = LufashColors.InkPrimary,
                )
            }
        }

        // Secure WebView viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (startUrl.startsWith("https://", ignoreCase = true)) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("authorized_website_webview"),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true) // Required for official OAuth/MFA

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                allowFileAccess = false
                                allowContentAccess = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                setSupportMultipleWindows(false)
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val target = request?.url ?: return true
                                    val scheme = target.scheme?.lowercase().orEmpty()
                                    if (scheme == "https") {
                                        return false
                                    }
                                    // Block non-HTTPS, file:, javascript:, data:, etc.
                                    pageError = "Blocked non-HTTPS navigation ($scheme://) for account safety."
                                    return true
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoading = true
                                    pageError = null
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        viewModel.setBrowserLoading(true, url)
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    progress = 1f
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        viewModel.setBrowserLoading(false, url)
                                    }
                                    runCatching { CookieManager.getInstance().flush() }
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?,
                                ) {
                                    // Never bypass TLS certificate errors.
                                    handler?.cancel()
                                    isLoading = false
                                    pageError = "Secure HTTPS certificate verification failed. Connection halted for your safety."
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        pageError = "Could not load page: ${error?.description ?: "Network error"}"
                                    }
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress / 100f
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) currentTitle = title
                                }

                                override fun onShowFileChooser(
                                    webView: WebView?,
                                    filePathCallback: ValueCallback<Array<Uri>>?,
                                    fileChooserParams: FileChooserParams?,
                                ): Boolean {
                                    pendingFileCallback?.onReceiveValue(null)
                                    pendingFileCallback = filePathCallback
                                    val allowMulti = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                                    val mimeTypes = fileChooserParams?.acceptTypes
                                        ?.filter { it.isNotBlank() }
                                        ?.takeIf { it.isNotEmpty() }
                                        ?.toTypedArray()
                                        ?: arrayOf("image/jpeg", "image/png", "image/webp")
                                    return runCatching {
                                        if (allowMulti) {
                                            multiFileLauncher.launch(mimeTypes)
                                        } else {
                                            singleFileLauncher.launch(mimeTypes)
                                        }
                                        true
                                    }.getOrElse {
                                        pendingFileCallback?.onReceiveValue(null)
                                        pendingFileCallback = null
                                        false
                                    }
                                }
                            }

                            loadUrl(startUrl)
                            webViewRef = this
                        }
                    },
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Invalid or non-HTTPS website link. Go back and enter a secure https:// URL.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LufashColors.StatusError,
                    )
                }
            }
        }

        // Bottom Lufash AI Authorized Session Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LufashColors.AccentRoyalDeep.copy(alpha = 0.96f))
                .border(1.dp, LufashColors.SlateBorder)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassGradientButton(
                onClick = { viewModel.markAuthorizedSessionVerified() },
                minHeight = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("authorized_verify_session_button"),
            ) {
                Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(
                    text = if (state.isAccountVerified) "Session Verified" else "I'm Signed In — Verify",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            GlassGradientButton(
                onClick = { showDisconnectConfirm = true },
                variant = GlassButtonVariant.Subtle,
                minHeight = 48.dp,
                modifier = Modifier.testTag("authorized_disconnect_button"),
            ) {
                Icon(Icons.Filled.LinkOff, contentDescription = "Disconnect website", tint = LufashColors.StatusError, modifier = Modifier.size(18.dp))
            }
        }
    }

    if (showDisconnectConfirm) {
        DisconnectConfirmDialog(
            targetName = record?.websiteName ?: "Connected Website",
            detailText = "This will sign out and clear cookies for this website inside Lufash AI.",
            onConfirm = {
                showDisconnectConfirm = false
                viewModel.disconnect()
            },
            onDismiss = { showDisconnectConfirm = false },
        )
    }
}
