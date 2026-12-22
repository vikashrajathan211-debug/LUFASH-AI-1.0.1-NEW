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
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Wifi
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lufash.ai.R
import com.lufash.ai.filmstudio.model.AuthorizedSessionStatus
import com.lufash.ai.filmstudio.model.DiscoveredExecutionWorkflow
import com.lufash.ai.filmstudio.model.FeatureSupportStatus
import com.lufash.ai.filmstudio.model.FilmStudioUiState
import com.lufash.ai.filmstudio.model.ModelCatalogDiff
import com.lufash.ai.filmstudio.model.NativeIntegrationPhase
import com.lufash.ai.filmstudio.model.ScanStageStatus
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
import com.lufash.ai.ui.components.GlassChipPill
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassLogoHalo
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors

/**
 * Online Website Scanner & Native Studio Recreation Screen.
 * Preserves Lufash AI branding, logo, and Pink-Purple 3D Liquid Glass aesthetic.
 * Displays Studio Version selection, Website URL, Username (exact case preserved),
 * Connect button, and real non-percentage numeric scanner progress counters.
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
            if (state.websiteRecord != null) {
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

                // Website Scanner & Studio Recreation Form
                GlassCard(variant = GlassCardVariant.Active, contentPadding = PaddingValues(18.dp)) {
                    Text(
                        text = "Website Scanner & Studio Recreation",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LufashColors.InkPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Enter a public website URL and your username to scan accessible pages and recreate supported modules inside Lufash AI's native interface — no browser, WebView, password, or API key required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkSecondary,
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // STUDIO VERSION SELECTION
                    Text(
                        text = "Studio Version",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = LufashColors.InkPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GlassChipPill(
                            label = "Website Scanner",
                            active = state.selectedStudioVersion == "WEBSITE_SCANNER",
                            onClick = { viewModel.selectStudioVersion("WEBSITE_SCANNER") },
                            modifier = Modifier.testTag("studio_version_website"),
                        )
                        GlassChipPill(
                            label = "Server Version",
                            active = state.selectedStudioVersion == "SERVER",
                            onClick = { viewModel.selectStudioVersion("SERVER") },
                            modifier = Modifier.testTag("studio_version_server"),
                        )
                        GlassChipPill(
                            label = "Mobile Version",
                            active = state.selectedStudioVersion == "MOBILE",
                            onClick = { viewModel.selectStudioVersion("MOBILE") },
                            modifier = Modifier.testTag("studio_version_mobile"),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // WEBSITE URL INPUT
                    Text(
                        text = "Website URL",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = LufashColors.InkPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.websiteUrlInput,
                        onValueChange = { viewModel.updateWebsiteUrl(it) },
                        placeholder = { Text("https://example.com") },
                        leadingIcon = {
                            Icon(Icons.Filled.Language, contentDescription = null, tint = LufashColors.AccentBlueSoft)
                        },
                        trailingIcon = {
                            if (state.websiteUrlInput.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateWebsiteUrl("") }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear website URL", tint = LufashColors.InkSecondary)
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

                    // USERNAME INPUT (exact case & spelling preserved — no password)
                    Text(
                        text = "Username",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = LufashColors.InkPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.websiteUsernameInput,
                        onValueChange = { viewModel.updateWebsiteUsername(it) },
                        placeholder = { Text("Enter Your Exact Username") },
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
                                text = "Exact spelling and uppercase/lowercase are preserved. Never enter your password.",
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

                    Spacer(modifier = Modifier.height(10.dp))

                    // Honest Security Note (No Browser / No WebView / No Fake Generation)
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
                            text = "Scans public pages and probes for official OAuth 2.1 + MCP workflows. No password, API key, cookie scraping, or dashboard browsing is used.",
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

                    // CONNECT & SCAN BUTTON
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

                // Live Real-Counter Website Scanning Progress (zero fabricated percentages)
                AnimatedVisibility(visible = hasStartedScan) {
                    GlassCard(contentPadding = PaddingValues(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Live Website Scan Status",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.InkPrimary,
                            )
                            StatusBadge(
                                text = when {
                                    state.isScanning -> "SCANNING"
                                    state.scanError != null -> "ERROR"
                                    else -> "COMPLETE"
                                },
                                tone = when {
                                    state.isScanning -> BadgeTone.Info
                                    state.scanError != null -> BadgeTone.Error
                                    else -> BadgeTone.Success
                                },
                                showDot = true,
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
                            if (state.liveScan.currentStageLabel.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = state.liveScan.currentStageLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LufashColors.InkMuted,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        // Real numeric counters — never fake percentages
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusBadge("Pages Analyzed: ${state.liveScan.pagesAnalyzedCount}", BadgeTone.Info)
                            StatusBadge("Modules Discovered: ${state.liveScan.modulesDiscoveredCount}", BadgeTone.Neutral)
                            StatusBadge("Models Discovered: ${state.liveScan.modelsDiscoveredCount}", BadgeTone.Info)
                            StatusBadge("Features Recreated: ${state.liveScan.featuresRecreatedCount}", BadgeTone.Success)
                            StatusBadge("Unsupported: ${state.liveScan.unsupportedFeaturesCount}", BadgeTone.Warning)
                            StatusBadge(
                                "Scan Errors: ${state.liveScan.scanErrorCount}",
                                if (state.liveScan.scanErrorCount > 0) BadgeTone.Error else BadgeTone.Neutral,
                            )
                        }
                        if (state.isScanning) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = LufashColors.AccentViolet,
                                trackColor = LufashColors.SlateBorder,
                            )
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
                    record.executionWorkflow?.let { workflow ->
                        AuthorizedExecutionWorkflowCard(
                            websiteName = record.websiteName,
                            workflow = workflow,
                            session = state.authorizedSession,
                            isAuthorizing = state.isAuthorizingSession,
                            statusMessage = state.authStatusMessage,
                            onAuthorize = { viewModel.startAuthorizedSession() },
                            onRefreshSession = { viewModel.refreshAuthorizedSessionAndModels() },
                        )
                    }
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
            detailText = "Disconnecting will remove the saved website scan profile for $target. Your saved Lufash AI projects, downloads, and reference images stay safe.",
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
                enabled = true,
                fullWidth = true,
                minHeight = 50.dp,
                modifier = Modifier.testTag("dashboard_open_native_studio_button"),
            ) {
                Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    if (discoveredModelsCount > 0) "OPEN RECREATED STUDIO ($discoveredModelsCount)"
                    else "OPEN RECREATED STUDIO"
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
private fun AuthorizedExecutionWorkflowCard(
    websiteName: String,
    workflow: DiscoveredExecutionWorkflow,
    session: AuthorizedSessionStatus?,
    isAuthorizing: Boolean,
    statusMessage: String?,
    onAuthorize: () -> Unit,
    onRefreshSession: () -> Unit,
) {
    val supported = workflow.supportsAuthorizedExecution
    val isConnected = session != null && supported

    GlassCard(
        variant = when {
            isConnected -> GlassCardVariant.Active
            supported -> GlassCardVariant.Default
            else -> GlassCardVariant.Warning
        },
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.testTag("authorized_execution_workflow_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (supported) "Authorized Execution Workflow" else "Execution Workflow Unavailable",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = LufashColors.InkPrimary,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            StatusBadge(
                text = when {
                    isConnected -> "SESSION AUTHORIZED"
                    supported -> "OAUTH 2.1 + MCP"
                    else -> "MISSING REQUIREMENT"
                },
                tone = when {
                    isConnected -> BadgeTone.Success
                    supported -> BadgeTone.Info
                    else -> BadgeTone.Warning
                },
                showDot = true,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (supported) {
            Text(
                text = workflow.summary.ifBlank {
                    "Official MCP + OAuth 2.1 (PKCE) execution server detected for $websiteName. Approve once in your system browser — no password, API key, or external dashboard needed for video generation."
                },
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.InkSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(LufashColors.GlassCool.copy(alpha = 0.72f))
                    .border(1.dp, LufashColors.SlateBorder, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                DashRow("Protocol", workflow.type.label)
                DashRow("MCP Endpoint", workflow.resourceUrl)
                DashRow("Browser Scraping", "Not permitted (official OAuth used)")
                session?.let { s ->
                    if (s.accountIdentity.isNotBlank()) DashRow("Account", s.accountIdentity)
                    DashRow("Plan", s.planName)
                    s.remainingCredits?.let { DashRow("Credits", "$it remaining") }
                    if (s.resolutionLimit.isNotBlank()) DashRow("Max Resolution", s.resolutionLimit)
                    DashRow("MCP Tools", "${s.toolsDiscovered.size} discovered")
                }
            }
            if (!session?.limitationMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = session!!.limitationMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = LufashColors.StatusWarning,
                )
            }
            if (!statusMessage.isNullOrBlank() && statusMessage != session?.limitationMessage) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = LufashColors.AccentCyan,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (isConnected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassGradientButton(
                        onClick = onRefreshSession,
                        enabled = !isAuthorizing,
                        minHeight = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sync_mcp_models_button"),
                    ) {
                        if (isAuthorizing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = LufashColors.GlassWhite,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Text("Sync Models", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    GlassGradientButton(
                        onClick = onAuthorize,
                        enabled = !isAuthorizing,
                        variant = GlassButtonVariant.Subtle,
                        minHeight = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reauthorize_mcp_session_button"),
                    ) {
                        Text("Re-Authorize", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                GlassGradientButton(
                    onClick = onAuthorize,
                    enabled = !isAuthorizing,
                    fullWidth = true,
                    minHeight = 50.dp,
                    modifier = Modifier.testTag("authorize_mcp_session_button"),
                ) {
                    if (isAuthorizing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = LufashColors.GlassWhite,
                            strokeWidth = 2.dp,
                        )
                        Text("AUTHORIZING…")
                    } else {
                        Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("AUTHORIZE EXECUTION SESSION")
                    }
                }
            }
        } else {
            Text(
                text = workflow.missingRequirement.ifBlank {
                    "No official OAuth 2.1 + MCP execution endpoint was advertised by $websiteName. Automated browser scraping and cookie extraction are not permitted."
                },
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.StatusWarning,
            )
            if (!statusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            }
        }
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
