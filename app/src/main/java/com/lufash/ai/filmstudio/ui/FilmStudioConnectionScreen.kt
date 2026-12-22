package com.lufash.ai.filmstudio.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lufash.ai.R
import com.lufash.ai.filmstudio.model.FeatureSupportStatus
import com.lufash.ai.filmstudio.model.FilmStudioUiState
import com.lufash.ai.filmstudio.model.ModelCatalogDiff
import com.lufash.ai.filmstudio.model.NativeIntegrationPhase
import com.lufash.ai.filmstudio.model.ScanStageStatus
import com.lufash.ai.filmstudio.model.WebsiteAuthVerificationState
import com.lufash.ai.filmstudio.model.WebsiteConnectionRecord
import com.lufash.ai.filmstudio.model.WebsiteScanDiff
import com.lufash.ai.filmstudio.network.RealTimeJobTracker
import com.lufash.ai.filmstudio.viewmodel.FilmStudioViewModel
import com.lufash.ai.network.NetworkTransportType
import com.lufash.ai.network.OnlineConnectionState
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.DisconnectConfirmDialog
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassLogoHalo
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors

/**
 * Online Website Connection Screen & Compatibility Dashboard.
 * Preserves Lufash AI branding, logo, and Pink-Purple 3D Liquid Glass aesthetic.
 * Exact required field order:
 * 1. Website Link
 * 2. Website Username (exact spelling & case preserved)
 * 3. CONNECT & SCAN WEBSITE button
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilmStudioConnectionScreen(
    state: FilmStudioUiState,
    viewModel: FilmStudioViewModel,
    onBack: () -> Unit,
) {
    val connectivity by viewModel.connectivitySnapshot.collectAsStateWithLifecycle()
    val onlineState by viewModel.onlineConnectionState.collectAsStateWithLifecycle()
    val liveTickMillis by viewModel.liveTickMillis.collectAsStateWithLifecycle()
    var showDisconnectConfirm by remember { mutableStateOf(false) }

    val completedCount = state.scanStages.count { it.status == ScanStageStatus.COMPLETED }
    val progressRatio = if (state.scanStages.isEmpty()) 0f else completedCount.toFloat() / state.scanStages.size.toFloat()
    val hasStartedScan = state.isScanning || state.scanStages.any { it.status != ScanStageStatus.WAITING }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = LufashColors.InkPrimary,
        unfocusedTextColor = LufashColors.InkPrimary,
        focusedLabelColor = LufashColors.AccentPinkSoft,
        unfocusedLabelColor = LufashColors.InkMuted,
        focusedPlaceholderColor = LufashColors.InkMuted,
        unfocusedPlaceholderColor = LufashColors.InkMuted,
        cursorColor = LufashColors.AccentPink,
        focusedBorderColor = LufashColors.AccentPink,
        unfocusedBorderColor = LufashColors.AccentBorderIndigo,
        focusedContainerColor = LufashColors.GlassCool.copy(alpha = 0.72f),
        unfocusedContainerColor = LufashColors.GlassPearl.copy(alpha = 0.62f),
    )

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.back_content_description),
                modifier = Modifier.testTag("film_conn_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            GlassLogoHalo(size = 32.dp, spin = state.isScanning)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Website Connection",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LufashColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${onlineState.label} · ${connectivity.transportLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = when (onlineState) {
                        OnlineConnectionState.ONLINE -> LufashColors.StatusSuccess
                        OnlineConnectionState.CONNECTING -> LufashColors.AccentCyan
                        OnlineConnectionState.INTERNET_UNAVAILABLE,
                        OnlineConnectionState.SERVER_UNAVAILABLE -> LufashColors.StatusError
                        OnlineConnectionState.WEBSITE_CONNECTION_REQUIRED -> LufashColors.StatusWarning
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.models.isNotEmpty()) {
                GlassGradientButton(
                    onClick = { viewModel.openNativeStudioOrConnection() },
                    variant = GlassButtonVariant.Subtle,
                    minHeight = 48.dp,
                    modifier = Modifier.testTag("film_conn_open_studio_chip"),
                ) {
                    Text("Studio")
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Live Internet Connectivity Status Bar
                GlassCard(
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                !connectivity.hasInternet -> Icons.Filled.CloudOff
                                connectivity.transport == NetworkTransportType.CELLULAR -> Icons.Filled.SignalCellularAlt
                                connectivity.transport == NetworkTransportType.WIFI -> Icons.Filled.Wifi
                                else -> Icons.Filled.CloudDone
                            },
                            contentDescription = "Network status",
                            tint = if (connectivity.hasInternet) LufashColors.StatusSuccess else LufashColors.StatusError,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = onlineState.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.InkPrimary,
                            )
                            Text(
                                text = if (connectivity.hasInternet) {
                                    "Active connection: ${connectivity.transportLabel}"
                                } else {
                                    "Turn on Wi-Fi or mobile data (4G/5G) to scan and connect."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkMuted,
                            )
                        }
                        GlassIconChipButton(
                            onClick = { viewModel.refreshNetworkStatus() },
                            contentDescription = "Refresh network status",
                            modifier = Modifier.testTag("refresh_network_status_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Dedicated VidoGrid Official Free-Account OAuth 2.1 + MCP Card
                GlassCard(
                    variant = when (state.vidoGridStatus?.freeApiAccessSupported) {
                        true -> GlassCardVariant.Active
                        false -> GlassCardVariant.Warning
                        null -> GlassCardVariant.Default
                    },
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Connect VidoGrid Account",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.InkPrimary,
                            )
                            Text(
                                text = "Official OAuth 2.1 + PKCE · Free & Paid Accounts",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.AccentCyan,
                            )
                        }
                        val vg = state.vidoGridStatus
                        if (vg != null) {
                            StatusBadge(
                                text = when (vg.freeApiAccessSupported) {
                                    true -> "AUTHORIZED"
                                    false -> "RESTRICTED"
                                    null -> "CHECKED"
                                },
                                tone = when (vg.freeApiAccessSupported) {
                                    true -> BadgeTone.Success
                                    false -> BadgeTone.Warning
                                    null -> BadgeTone.Info
                                },
                                showDot = true,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Sign in with your VidoGrid username or email via VidoGrid's official OAuth 2.1 consent page in your system browser. No password or paid API key is required to connect — Lufash AI checks your real plan, credits, and permitted models directly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkSecondary,
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.vidoGridAccountInput,
                        onValueChange = { viewModel.updateVidoGridAccountInput(it) },
                        label = { Text("VidoGrid Username or Email") },
                        placeholder = { Text("you@example.com or username") },
                        leadingIcon = {
                            Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = LufashColors.AccentPinkSoft)
                        },
                        trailingIcon = {
                            if (state.vidoGridAccountInput.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateVidoGridAccountInput("") }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear VidoGrid account", tint = LufashColors.InkSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        enabled = !state.isAuthorizingOAuth,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                        ),
                        supportingText = {
                            Text(
                                text = "Used as login_hint only — never converted into an API key.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkMuted,
                            )
                        },
                        colors = textFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vidogrid_account_input"),
                    )

                    val vgStatus = state.vidoGridStatus
                    if (vgStatus != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LufashColors.GlassCool.copy(alpha = 0.72f))
                                .border(1.dp, LufashColors.AccentBorderIndigo, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Account: ${vgStatus.accountIdentity.ifBlank { "Authorized VidoGrid User" }}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = LufashColors.InkPrimary,
                            )
                            Text(
                                text = buildString {
                                    append("Plan: ${vgStatus.planName}")
                                    vgStatus.remainingCredits?.let { append(" · Credits: $it") }
                                    if (vgStatus.resolutionLimit.isNotBlank()) append(" · Max: ${vgStatus.resolutionLimit}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                            )
                            Text(
                                text = "Auth Method: ${vgStatus.authMethod} · Tools: ${vgStatus.toolsDiscovered.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkMuted,
                            )
                            if (vgStatus.limitationMessage.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = vgStatus.limitationMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.StatusWarning,
                                )
                            }
                        }
                    }

                    if (!state.oauthStatusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.oauthStatusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = LufashColors.InkSecondary,
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassGradientButton(
                            onClick = { viewModel.startVidoGridOAuth() },
                            enabled = !state.isAuthorizingOAuth,
                            minHeight = 48.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vidogrid_connect_oauth_button"),
                        ) {
                            if (state.isAuthorizingOAuth) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = LufashColors.GlassWhite,
                                    strokeWidth = 2.dp,
                                )
                                Text("Authorizing…")
                            } else {
                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(17.dp))
                                Text(if (vgStatus != null) "Reconnect VidoGrid" else "Connect VidoGrid")
                            }
                        }
                        if (vgStatus != null) {
                            GlassGradientButton(
                                onClick = { viewModel.refreshVidoGridAccountAndModels() },
                                enabled = !state.isAuthorizingOAuth,
                                variant = GlassButtonVariant.Subtle,
                                minHeight = 48.dp,
                                modifier = Modifier.testTag("vidogrid_refresh_button"),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Sync")
                            }
                        }
                    }
                }

                // Connection Form Card — EXACT REQUIRED ORDER
                GlassCard(variant = GlassCardVariant.Active, contentPadding = PaddingValues(18.dp)) {
                    Text(
                        text = "Connect Your Existing Website Account",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LufashColors.InkPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "No API key needed. Enter your website link and existing username to scan compatible features and open a secure sign-in session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkSecondary,
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // FIRST FIELD — WEBSITE LINK
                    Text(
                        text = "Website Link",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = LufashColors.InkPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.websiteUrlInput,
                        onValueChange = { viewModel.updateWebsiteUrl(it) },
                        placeholder = { Text("Paste Your Website URL or Share Link") },
                        leadingIcon = {
                            Icon(Icons.Filled.Language, contentDescription = null, tint = LufashColors.AccentBlueSoft)
                        },
                        trailingIcon = {
                            if (state.websiteUrlInput.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateWebsiteUrl("") }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear website link", tint = LufashColors.InkSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        enabled = !state.isScanning,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                        ),
                        colors = textFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("film_website_url_input"),
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // SECOND FIELD — WEBSITE USERNAME / ACCOUNT ID (exact case & spelling preserved)
                    Text(
                        text = "Website Username / Account ID",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = LufashColors.InkPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.websiteUsernameInput,
                        onValueChange = { viewModel.updateWebsiteUsername(it) },
                        placeholder = { Text("Enter Your Existing Username or Account ID") },
                        leadingIcon = {
                            Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = LufashColors.AccentViolet)
                        },
                        trailingIcon = {
                            if (state.websiteUsernameInput.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateWebsiteUsername("") }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear username", tint = LufashColors.InkSecondary)
                                }
                            }
                        },
                        supportingText = {
                            Text(
                                text = "Exact spelling and uppercase/lowercase are preserved. Never enter your password here.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkMuted,
                            )
                        },
                        singleLine = true,
                        enabled = !state.isScanning,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                        ),
                        colors = textFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("film_website_username_input"),
                    )

                    // Optional Secure Authorized API Token (Android Keystore AES-256-GCM)
                    Spacer(modifier = Modifier.height(10.dp))
                    var showToken by remember { mutableStateOf(false) }
                    Text(
                        text = "Official API Token (Optional — Required for Native Generation)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = LufashColors.InkPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.apiTokenInput,
                        onValueChange = { viewModel.updateApiToken(it) },
                        placeholder = {
                            Text(if (state.hasStoredApiToken) "Encrypted token saved — enter to replace" else "Paste official API key / bearer token")
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Key, contentDescription = null, tint = LufashColors.AccentCyan)
                        },
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showToken) "Hide token" else "Show token",
                                    tint = LufashColors.InkSecondary,
                                )
                            }
                        },
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        enabled = !state.isScanning,
                        supportingText = {
                            Text(
                                text = "Encrypted in Android Keystore (AES-256-GCM). Never enter raw website login passwords unless using an official API token.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkMuted,
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                        ),
                        colors = textFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("film_api_token_input"),
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.proxyUrlInput,
                        onValueChange = { viewModel.updateProxyUrl(it) },
                        label = { Text("Authorized Backend Proxy URL (Optional)") },
                        placeholder = { Text("https://your-backend.example.com") },
                        singleLine = true,
                        enabled = !state.isScanning,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                        ),
                        colors = textFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("film_proxy_url_input"),
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Honest Security Note (Zero Browser / Zero WebView)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(LufashColors.GlassCool.copy(alpha = 0.72f))
                            .border(1.dp, LufashColors.AccentBorderIndigo, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = LufashColors.StatusSuccess, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Lufash AI integrates natively via official APIs and authorized proxies only — it never opens external websites in a browser or WebView.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.InkSecondary,
                        )
                    }

                    if (!state.scanError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LufashColors.StatusErrorBg)
                                .border(1.dp, LufashColors.StatusErrorBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            state.scanErrorType?.let { errType ->
                                Text(
                                    text = errType.title,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = LufashColors.StatusError,
                                )
                            }
                            Text(
                                text = state.scanError,
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkPrimary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // THIRD FIELD — CONNECT & SCAN WEBSITE BUTTON
                    GlassGradientButton(
                        onClick = { viewModel.connectAndScan() },
                        enabled = !state.isScanning,
                        fullWidth = true,
                        minHeight = 52.dp,
                        modifier = Modifier.testTag("film_connect_scan_button"),
                    ) {
                        if (state.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = LufashColors.GlassWhite,
                                strokeWidth = 2.dp,
                            )
                            Text("SCANNING WEBSITE…")
                        } else {
                            Text("CONNECT & SCAN WEBSITE")
                        }
                    }
                }

                // Live 8-Stage Online Scanning Progress
                AnimatedVisibility(visible = hasStartedScan) {
                    GlassCard(contentPadding = PaddingValues(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Live Website Scan Progress",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.InkPrimary,
                            )
                            StatusBadge(
                                text = "$completedCount/${state.scanStages.size} DONE",
                                tone = if (state.scanError != null) BadgeTone.Error else BadgeTone.Info,
                            )
                        }
                        if (state.liveScan.startedAtMillis > 0L) {
                            val endClock = if (state.liveScan.isScanning) {
                                liveTickMillis
                            } else {
                                state.liveScan.completedAtMillis.takeIf { it > 0L } ?: liveTickMillis
                            }
                            val scanElapsed = RealTimeJobTracker.formatElapsed(state.liveScan.startedAtMillis, endClock)
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Filled.Schedule, contentDescription = null, tint = LufashColors.AccentCyan, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = if (state.liveScan.isScanning) "Elapsed: $scanElapsed" else "Scan Time: $scanElapsed",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = LufashColors.InkPrimary,
                                    )
                                }
                                Text(
                                    text = "Pages analyzed: ${state.liveScan.pagesAnalyzedCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LufashColors.AccentPinkSoft,
                                )
                            }
                            if (state.liveScan.currentStageLabel.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = state.liveScan.currentStageLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LufashColors.InkMuted,
                                )
                            }
                        }
                        if (state.isScanning) {
                            Spacer(modifier = Modifier.height(8.dp))
                            GlassGradientButton(
                                onClick = { viewModel.cancelWebsiteScan() },
                                enabled = !state.liveScan.cancelRequested,
                                variant = GlassButtonVariant.Subtle,
                                fullWidth = true,
                                minHeight = 48.dp,
                                modifier = Modifier.testTag("cancel_website_scan_button"),
                            ) {
                                Icon(Icons.Filled.Cancel, contentDescription = null, tint = LufashColors.StatusError, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (state.liveScan.cancelRequested) "CANCELLING SCAN…" else "CANCEL SCAN",
                                    color = LufashColors.StatusError,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { progressRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = if (state.scanError != null) LufashColors.StatusError else LufashColors.AccentViolet,
                            trackColor = LufashColors.SlateBorder,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.scanStages.forEach { stage ->
                                val bg = when (stage.status) {
                                    ScanStageStatus.COMPLETED -> LufashColors.StatusSuccessBg
                                    ScanStageStatus.PROCESSING -> LufashColors.AccentContainer
                                    ScanStageStatus.FAILED -> LufashColors.StatusErrorBg
                                    ScanStageStatus.WAITING -> LufashColors.GlassCool.copy(alpha = 0.45f)
                                }
                                val border = when (stage.status) {
                                    ScanStageStatus.COMPLETED -> LufashColors.StatusSuccessBorder
                                    ScanStageStatus.PROCESSING -> LufashColors.AccentViolet.copy(alpha = 0.6f)
                                    ScanStageStatus.FAILED -> LufashColors.StatusErrorBorder
                                    ScanStageStatus.WAITING -> LufashColors.SlateBorder
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(bg)
                                        .border(1.dp, border, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    when (stage.status) {
                                        ScanStageStatus.COMPLETED -> Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = "Completed",
                                            tint = LufashColors.StatusSuccess,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        ScanStageStatus.PROCESSING -> CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = LufashColors.AccentCyan,
                                        )
                                        ScanStageStatus.FAILED -> Icon(
                                            Icons.Filled.Error,
                                            contentDescription = "Failed",
                                            tint = LufashColors.StatusError,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        ScanStageStatus.WAITING -> Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .border(1.5.dp, LufashColors.SlateTrack, CircleShape),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${stage.order}. ${stage.title}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = LufashColors.InkPrimary,
                                        )
                                        if (stage.detail.isNotBlank()) {
                                            Text(
                                                text = stage.detail,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (stage.status == ScanStageStatus.FAILED) LufashColors.StatusError else LufashColors.InkMuted,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Website Connection Dashboard & Compatibility Report (real scanned data only)
                state.websiteRecord?.let { record ->
                    WebsiteConnectionDashboardCard(
                        record = record,
                        discoveredModelsCount = state.models.size,
                        isScanning = state.isScanning,
                        onRescan = { viewModel.rescanWebsite() },
                        onImportFeatures = { viewModel.importAvailableFeatures() },
                        onOpenNativeStudio = { viewModel.openNativeStudioOrConnection() },
                        onRequestDisconnect = { showDisconnectConfirm = true },
                    )
                    record.universalProfile?.let { profile ->
                        ReconstructedFeaturePanel(
                            profile = profile,
                            onOpenFeature = { entry -> viewModel.openReconstructedFeature(entry) },
                        )
                    }
                }
            }
        }
    }

    if (showDisconnectConfirm) {
        val target = state.websiteRecord?.websiteName ?: "Connected Website"
        DisconnectConfirmDialog(
            targetName = target,
            detailText = "Disconnecting will remove the connection to $target and clear its in-app browser session cookies. Your saved Lufash AI projects and reference images stay safe.",
            onConfirm = {
                showDisconnectConfirm = false
                viewModel.disconnect()
            },
            onDismiss = { showDisconnectConfirm = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WebsiteConnectionDashboardCard(
    record: WebsiteConnectionRecord,
    discoveredModelsCount: Int,
    isScanning: Boolean,
    onRescan: () -> Unit,
    onImportFeatures: () -> Unit,
    onOpenNativeStudio: () -> Unit,
    onRequestDisconnect: () -> Unit,
) {
    val report = record.latestReport
    val authTone = when (record.integrationPhase) {
        NativeIntegrationPhase.NATIVE_INTEGRATION_COMPLETE -> BadgeTone.Success
        NativeIntegrationPhase.MODELS_DISCOVERED,
        NativeIntegrationPhase.AUTHENTICATION_COMPLETE,
        NativeIntegrationPhase.PARTIALLY_INTEGRATED -> BadgeTone.Info
        NativeIntegrationPhase.CONNECTION_FAILED -> BadgeTone.Error
        else -> BadgeTone.Warning
    }

    GlassCard(
        variant = if (record.isAccountVerified) GlassCardVariant.Active else GlassCardVariant.Default,
        contentPadding = PaddingValues(18.dp),
        modifier = Modifier.testTag("website_connection_dashboard"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.websiteName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LufashColors.InkPrimary,
                )
                Text(
                    text = record.resolvedUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusBadge(
                text = record.integrationPhase.label.uppercase(),
                tone = authTone,
                showDot = true,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Key-Value Overview
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(LufashColors.GlassCool.copy(alpha = 0.72f))
                .border(1.dp, LufashColors.SlateBorder, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DashRow("Connected Account", record.username)
            DashRow("Integration Phase", record.integrationPhase.label)
            DashRow("Auth Status", record.authState.label)
            DashRow("Integration Mode", record.integrationMethod.label)
            DashRow("Models Discovered", "$discoveredModelsCount model(s)")
            DashRow("Last Scan Time", formatFilmTimestamp(record.lastScanMillis))
            DashRow("Imported Features", "${record.importedFeatureIds.size} imported")
            if (report.redirectChain.isNotEmpty()) {
                DashRow("Redirects Followed", "${report.redirectChain.size} hop(s)")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = report.scanSummary,
            style = MaterialTheme.typography.bodySmall,
            color = LufashColors.InkSecondary,
        )

        // Model Catalog Sync Diff (when rescanned)
        record.modelCatalogDiff?.takeIf { it.hasChanges }?.let { mDiff ->
            Spacer(modifier = Modifier.height(10.dp))
            ModelCatalogDiffCard(diff = mDiff)
        }

        // Rescan Diff Banner (if rescanned)
        record.lastDiff?.takeIf { it.hasChanges }?.let { diff ->
            Spacer(modifier = Modifier.height(12.dp))
            ScanDiffCard(diff = diff)
        }

        // Available & Scanned Features
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Website Compatibility Report",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = LufashColors.InkPrimary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            report.features.forEach { feature ->
                val isImported = feature.id in record.importedFeatureIds
                val tone = when {
                    isImported -> BadgeTone.Success
                    feature.status == FeatureSupportStatus.VERIFIED_SUPPORTED -> BadgeTone.Success
                    feature.status == FeatureSupportStatus.REQUIRES_LOGIN_SESSION -> BadgeTone.Info
                    feature.status == FeatureSupportStatus.UNSUPPORTED -> BadgeTone.Error
                    else -> BadgeTone.Neutral
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(LufashColors.GlassPearl.copy(alpha = 0.65f))
                        .border(1.dp, LufashColors.SlateBorder, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = feature.title,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LufashColors.InkPrimary,
                        )
                        Text(
                            text = feature.detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = LufashColors.InkMuted,
                        )
                    }
                    StatusBadge(
                        text = if (isImported) "IMPORTED" else feature.status.label.uppercase(),
                        tone = tone,
                    )
                }
            }
        }

        // Unsupported / Limitation Notes
        if (report.unsupportedReasons.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Limitations & Security Notes",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = LufashColors.StatusWarning,
            )
            Spacer(modifier = Modifier.height(4.dp))
            report.unsupportedReasons.forEach { reason ->
                Text(
                    text = "• $reason",
                    style = MaterialTheme.typography.bodySmall,
                    color = LufashColors.InkSecondary,
                )
            }
        }

        // Supported Models (from verified spec only)
        if (report.models.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Verified Models (${report.models.size})",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = LufashColors.InkPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                report.models.forEach { m ->
                    StatusBadge(text = m.name, tone = BadgeTone.Success)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = LufashColors.SlateBorder)
        Spacer(modifier = Modifier.height(14.dp))

        // Dashboard Controls — Strict Native Only (No Browser / No WebView)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassGradientButton(
                onClick = onOpenNativeStudio,
                enabled = discoveredModelsCount > 0,
                fullWidth = true,
                minHeight = 50.dp,
                modifier = Modifier.testTag("dashboard_open_native_studio_button"),
            ) {
                Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    if (discoveredModelsCount > 0) "OPEN NATIVE MODEL STUDIO ($discoveredModelsCount)"
                    else "API AUTHORIZATION REQUIRED FOR MODELS"
                )
            }

            GlassGradientButton(
                onClick = onImportFeatures,
                variant = GlassButtonVariant.Subtle,
                fullWidth = true,
                minHeight = 48.dp,
                modifier = Modifier.testTag("dashboard_import_features_button"),
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, tint = LufashColors.AccentCyan, modifier = Modifier.size(18.dp))
                Text("SYNC AVAILABLE FEATURES")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassGradientButton(
                    onClick = onRescan,
                    enabled = !isScanning,
                    variant = GlassButtonVariant.Subtle,
                    minHeight = 48.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_rescan_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("SCAN WEBSITE AGAIN", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            GlassGradientButton(
                onClick = onRequestDisconnect,
                variant = GlassButtonVariant.Subtle,
                fullWidth = true,
                minHeight = 48.dp,
                modifier = Modifier.testTag("dashboard_disconnect_button"),
            ) {
                Icon(Icons.Filled.LinkOff, contentDescription = null, tint = LufashColors.StatusError, modifier = Modifier.size(18.dp))
                Text("DISCONNECT WEBSITE", color = LufashColors.StatusError)
            }
        }
    }
}

@Composable
private fun ModelCatalogDiffCard(diff: ModelCatalogDiff) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LufashColors.StatusInfoBg)
            .border(1.dp, LufashColors.StatusInfoBorder, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "Model Catalog Sync Changes",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = LufashColors.InkPrimary,
        )
        diff.addedModels.forEach { Text("+ Added model: $it", style = MaterialTheme.typography.bodySmall, color = LufashColors.StatusSuccess) }
        diff.removedModels.forEach { Text("− Removed model: $it", style = MaterialTheme.typography.bodySmall, color = LufashColors.StatusError) }
        diff.changedModels.forEach { Text("• Updated capabilities: $it", style = MaterialTheme.typography.bodySmall, color = LufashColors.AccentCyan) }
    }
}

@Composable
private fun ScanDiffCard(diff: WebsiteScanDiff) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LufashColors.StatusInfoBg)
            .border(1.dp, LufashColors.StatusInfoBorder, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, tint = LufashColors.AccentCyan, modifier = Modifier.size(16.dp))
            Text(
                text = "Changes Since Previous Scan",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = LufashColors.InkPrimary,
            )
        }
        diff.addedFeatures.forEach { Text("+ Feature: $it", style = MaterialTheme.typography.bodySmall, color = LufashColors.StatusSuccess) }
        diff.removedFeatures.forEach { Text("− Removed: $it", style = MaterialTheme.typography.bodySmall, color = LufashColors.StatusError) }
        diff.changedFeatures.forEach { Text("• Updated: $it", style = MaterialTheme.typography.bodySmall, color = LufashColors.AccentCyan) }
        diff.addedModels.forEach { Text("+ Model: $it", style = MaterialTheme.typography.bodySmall, color = LufashColors.StatusSuccess) }
        diff.removedModels.forEach { Text("− Model removed: $it", style = MaterialTheme.typography.bodySmall, color = LufashColors.StatusWarning) }
        diff.referenceLimitChanged?.let { Text("• Reference limit: $it", style = MaterialTheme.typography.bodySmall, color = LufashColors.AccentCyan) }
    }
}

@Composable
private fun DashRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LufashColors.InkMuted,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = LufashColors.InkPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
