package com.lufash.ai.filmstudio.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.VideoLibrary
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lufash.ai.R
import com.lufash.ai.filmstudio.model.ConnectionWizardStep
import com.lufash.ai.filmstudio.model.FilmStudioUiState
import com.lufash.ai.filmstudio.model.IntegrationReadinessReport
import com.lufash.ai.filmstudio.model.ModelAvailabilityState
import com.lufash.ai.filmstudio.model.RegisteredModelFamily
import com.lufash.ai.filmstudio.model.ScanStageStatus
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
 * Clean 3-Step Universal Website Connection Workflow:
 * 1. Website Details (URL, Name, Username / Account Email)
 * 2. Secure Account Authentication (OAuth 2.1 + PKCE, optional encrypted official API key, Disconnect)
 * 3. Deep Website Scanner (9 real stages) & Integration Readiness Report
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

    val handleTopBack = {
        when (state.connectionStep) {
            ConnectionWizardStep.SCAN_REPORT -> viewModel.setConnectionStep(ConnectionWizardStep.AUTH)
            ConnectionWizardStep.AUTH -> viewModel.setConnectionStep(ConnectionWizardStep.DETAILS)
            ConnectionWizardStep.DETAILS -> onBack()
        }
    }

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
                onClick = handleTopBack,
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
                    text = when (state.connectionStep) {
                        ConnectionWizardStep.DETAILS -> "Website Manager"
                        ConnectionWizardStep.AUTH -> "Website Sign-In"
                        ConnectionWizardStep.SCAN_REPORT -> "Website Overview"
                    },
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
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Step Indicator Bar (1 Details -> 2 Auth -> 3 Scanner)
                WizardStepBar(
                    activeStep = state.connectionStep,
                    onSelectStep = { step ->
                        if (step == ConnectionWizardStep.DETAILS || state.websiteUrlInput.isNotBlank()) {
                            viewModel.setConnectionStep(step)
                        }
                    },
                )

                // Live Internet Connectivity Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(LufashColors.GlassPearl.copy(alpha = 0.6f))
                        .border(1.dp, LufashColors.SlateBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (connectivity.hasInternet) "Connected (${connectivity.transportLabel})"
                        else "Offline — turn on Wi-Fi or mobile data",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.InkSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    GlassIconChipButton(
                        onClick = { viewModel.refreshNetworkStatus() },
                        contentDescription = "Refresh network status",
                        modifier = Modifier.testTag("refresh_network_status_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }

                when (state.connectionStep) {
                    ConnectionWizardStep.DETAILS -> StepWebsiteDetails(
                        state = state,
                        textFieldColors = textFieldColors,
                        viewModel = viewModel,
                    )

                    ConnectionWizardStep.AUTH -> StepAccountAuth(
                        state = state,
                        viewModel = viewModel,
                        onRequestDisconnect = { showDisconnectConfirm = true },
                    )

                    ConnectionWizardStep.SCAN_REPORT -> StepDeepScannerAndReport(
                        state = state,
                        liveTickMillis = liveTickMillis,
                        viewModel = viewModel,
                        onRequestDisconnect = { showDisconnectConfirm = true },
                    )
                }
            }
        }
    }

    if (showDisconnectConfirm) {
        val target = state.websiteRecord?.websiteName ?: state.websiteNameInput.ifBlank { "Connected Website" }
        DisconnectConfirmDialog(
            targetName = target,
            detailText = "Disconnecting clears saved tokens, encrypted developer credentials, and the connection profile for $target. Your saved Lufash AI projects, downloads, and drafts stay safe.",
            onConfirm = {
                showDisconnectConfirm = false
                viewModel.disconnect()
            },
            onDismiss = { showDisconnectConfirm = false },
        )
    }
}

@Composable
private fun WizardStepBar(
    activeStep: ConnectionWizardStep,
    onSelectStep: (ConnectionWizardStep) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val items = listOf(
            ConnectionWizardStep.DETAILS to "1. Website",
            ConnectionWizardStep.AUTH to "2. Auth",
            ConnectionWizardStep.SCAN_REPORT to "3. Scan",
        )
        items.forEach { (step, label) ->
            val selected = step == activeStep
            val completed = step.ordinal < activeStep.ordinal
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        when {
                            selected -> LufashColors.AccentContainer
                            completed -> LufashColors.StatusSuccessBg
                            else -> LufashColors.GlassPearl.copy(alpha = 0.55f)
                        },
                    )
                    .border(
                        1.dp,
                        when {
                            selected -> LufashColors.AccentPink.copy(alpha = 0.7f)
                            completed -> LufashColors.StatusSuccessBorder
                            else -> LufashColors.SlateBorder
                        },
                        RoundedCornerShape(14.dp),
                    )
                    .clickable { onSelectStep(step) }
                    .testTag("wizard_step_${step.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                    color = when {
                        selected -> LufashColors.InkPrimary
                        completed -> LufashColors.StatusSuccess
                        else -> LufashColors.InkMuted
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepWebsiteDetails(
    state: FilmStudioUiState,
    textFieldColors: androidx.compose.material3.TextFieldColors,
    viewModel: FilmStudioViewModel,
) {
    val context = LocalContext.current
    val pickVideoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importGeneratedVideo(
                uri = uri,
                durationSeconds = state.selectedDuration,
                resolution = state.selectedResolution,
                aspectRatio = state.selectedAspectRatio,
                prompt = state.mainPrompt,
            )
        }
    }

    if (state.managedWebsites.isNotEmpty()) {
        GlassCard(contentPadding = PaddingValues(16.dp)) {
            Text(
                text = "Saved Websites",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = LufashColors.InkPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.managedWebsites.forEach { entry ->
                    val isActive = state.websiteRecord?.websiteUrl.equals(entry.url, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isActive) LufashColors.AccentContainer.copy(alpha = 0.72f) else LufashColors.GlassCool.copy(alpha = 0.6f))
                            .border(
                                1.dp,
                                if (isActive) LufashColors.AccentPink else LufashColors.SlateBorder,
                                RoundedCornerShape(12.dp),
                            )
                            .clickable { viewModel.selectManagedWebsite(entry) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("saved_website_${entry.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = LufashColors.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = entry.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { viewModel.openWebsiteInExternalBrowser(context, entry.url) },
                            modifier = Modifier.testTag("open_saved_website_${entry.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open ${entry.name} in browser",
                                tint = LufashColors.AccentPinkSoft,
                            )
                        }
                        IconButton(
                            onClick = { viewModel.deleteManagedWebsite(entry.id) },
                            modifier = Modifier.testTag("delete_saved_website_${entry.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Remove ${entry.name}",
                                tint = LufashColors.StatusError,
                            )
                        }
                    }
                }
            }
        }
    }

    GlassCard(variant = GlassCardVariant.Active, contentPadding = PaddingValues(18.dp)) {
        Text(
            text = "Add or Open Website",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = LufashColors.InkPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Save a website name and URL, open it in your external Android browser to sign in manually (or with Google Sign-In when available), generate your video there, then return to Lufash AI to import it.",
            style = MaterialTheme.typography.bodySmall,
            color = LufashColors.InkSecondary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChipPill(
                label = "VidoGrid",
                active = state.websiteUrlInput.contains("vidogrid.net", ignoreCase = true),
                onClick = {
                    viewModel.updateWebsiteUrl("https://vidogrid.net")
                    if (state.websiteNameInput.isBlank()) viewModel.updateWebsiteName("VidoGrid")
                },
                modifier = Modifier.testTag("preset_vidogrid_chip"),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        OutlinedTextField(
            value = state.websiteUrlInput,
            onValueChange = { viewModel.updateWebsiteUrl(it) },
            label = { Text("Website URL") },
            placeholder = { Text("https://vidogrid.net") },
            leadingIcon = { Icon(Icons.Filled.Language, contentDescription = null, tint = LufashColors.AccentBlueSoft) },
            trailingIcon = {
                if (state.websiteUrlInput.isNotEmpty()) {
                    IconButton(onClick = { viewModel.updateWebsiteUrl("") }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Clear URL", tint = LufashColors.InkSecondary)
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
            colors = textFieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("film_website_url_input"),
        )

        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = state.websiteNameInput,
            onValueChange = { viewModel.updateWebsiteName(it) },
            label = { Text("Website Name") },
            placeholder = { Text("e.g. VidoGrid") },
            leadingIcon = { Icon(Icons.Filled.Badge, contentDescription = null, tint = LufashColors.AccentCyan) },
            singleLine = true,
            colors = textFieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("film_website_name_input"),
        )

        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = state.websiteUsernameInput,
            onValueChange = { viewModel.updateWebsiteUsername(it) },
            label = { Text("Username / Account Email (optional)") },
            placeholder = { Text("Your note for which account you use") },
            leadingIcon = { Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = LufashColors.AccentViolet) },
            trailingIcon = {
                if (state.websiteUsernameInput.isNotEmpty()) {
                    IconButton(onClick = { viewModel.updateWebsiteUsername("") }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Clear username", tint = LufashColors.InkSecondary)
                    }
                }
            },
            supportingText = {
                Text(
                    "Sign in manually on the official website — never enter passwords here.",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
            colors = textFieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("film_website_username_input"),
        )

        if (!state.scanError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            ErrorBanner(title = state.scanErrorType?.title ?: "Validation Error", message = state.scanError)
        }

        Spacer(modifier = Modifier.height(16.dp))
        GlassGradientButton(
            onClick = {
                viewModel.saveManagedWebsite(
                    name = state.websiteNameInput,
                    rawUrl = state.websiteUrlInput,
                    username = state.websiteUsernameInput,
                )
            },
            fullWidth = true,
            minHeight = 52.dp,
            modifier = Modifier.testTag("save_website_button"),
        ) {
            Text("SAVE WEBSITE")
        }

        Spacer(modifier = Modifier.height(10.dp))
        GlassGradientButton(
            onClick = {
                if (state.websiteUrlInput.isNotBlank()) {
                    viewModel.saveManagedWebsite(
                        name = state.websiteNameInput,
                        rawUrl = state.websiteUrlInput,
                        username = state.websiteUsernameInput,
                    )
                }
                viewModel.openWebsiteInExternalBrowser(context)
            },
            variant = GlassButtonVariant.Subtle,
            fullWidth = true,
            minHeight = 48.dp,
            modifier = Modifier.testTag("open_external_browser_button"),
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("OPEN IN EXTERNAL BROWSER")
        }

        Spacer(modifier = Modifier.height(10.dp))
        GlassGradientButton(
            onClick = {
                pickVideoLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            },
            variant = GlassButtonVariant.Subtle,
            fullWidth = true,
            minHeight = 48.dp,
            modifier = Modifier.testTag("manager_import_video_button"),
        ) {
            Icon(Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("IMPORT GENERATED VIDEO")
        }
    }
}

@Composable
private fun StepAccountAuth(
    state: FilmStudioUiState,
    viewModel: FilmStudioViewModel,
    onRequestDisconnect: () -> Unit,
) {
    val workflow = state.websiteRecord?.executionWorkflow
    val supportsOAuth = workflow?.supportsAuthorizedExecution == true
    val isConnected = state.hasAuthorizedExecutionSession

    val context = LocalContext.current
    GlassCard(variant = if (isConnected) GlassCardVariant.Active else GlassCardVariant.Default, contentPadding = PaddingValues(18.dp)) {
        Text(
            text = "Open Official Website",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = LufashColors.InkPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${state.websiteNameInput.ifBlank { "External Site" }} · ${state.websiteUsernameInput.ifBlank { "Manual Sign-In" }}",
            style = MaterialTheme.typography.labelSmall,
            color = LufashColors.AccentCyan,
        )
        Spacer(modifier = Modifier.height(8.dp))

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
                text = "Open the official website in your external Android browser to sign in manually using your username/password or Google Sign-In when available, then return to Lufash AI.",
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.InkSecondary,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        GlassGradientButton(
            onClick = { viewModel.openWebsiteInExternalBrowser(context) },
            fullWidth = true,
            minHeight = 50.dp,
            modifier = Modifier.testTag("open_official_site_external_browser_button"),
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("OPEN WEBSITE IN BROWSER")
        }

        if (supportsOAuth) {
            Spacer(modifier = Modifier.height(10.dp))
            GlassGradientButton(
                onClick = { viewModel.startAuthorizedSession() },
                enabled = !state.isAuthorizingSession,
                variant = GlassButtonVariant.Subtle,
                fullWidth = true,
                minHeight = 48.dp,
                modifier = Modifier.testTag("authorize_mcp_session_button"),
            ) {
                if (state.isAuthorizingSession) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = LufashColors.GlassWhite, strokeWidth = 2.dp)
                    Text("OPENING BROWSER…")
                } else {
                    Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(if (isConnected) "RE-SIGN IN" else "SIGN IN")
                }
            }
        }

        if (!state.authStatusMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(state.authStatusMessage, style = MaterialTheme.typography.labelSmall, color = LufashColors.AccentCyan)
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = LufashColors.SlateBorder)
        Spacer(modifier = Modifier.height(14.dp))

        GlassGradientButton(
            onClick = { viewModel.connectAndScan(moveToScanScreen = true) },
            enabled = !state.isScanning,
            fullWidth = true,
            minHeight = 52.dp,
            modifier = Modifier.testTag("continue_to_deep_scan_button"),
        ) {
            Text("CONTINUE TO DEEP SCAN")
        }

        if (state.websiteRecord != null || isConnected) {
            Spacer(modifier = Modifier.height(10.dp))
            GlassGradientButton(
                onClick = onRequestDisconnect,
                variant = GlassButtonVariant.Subtle,
                fullWidth = true,
                minHeight = 48.dp,
                modifier = Modifier.testTag("auth_disconnect_account_button"),
            ) {
                Icon(Icons.Filled.LinkOff, contentDescription = null, tint = LufashColors.StatusError, modifier = Modifier.size(18.dp))
                Text("DISCONNECT ACCOUNT", color = LufashColors.StatusError)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepDeepScannerAndReport(
    state: FilmStudioUiState,
    liveTickMillis: Long,
    viewModel: FilmStudioViewModel,
    onRequestDisconnect: () -> Unit,
) {
    // 9-Stage Real Deep Website Scanner Card
    GlassCard(contentPadding = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "9-Stage Deep Scanner",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = LufashColors.InkPrimary,
            )
            StatusBadge(
                text = when {
                    state.isScanning -> "SCANNING"
                    state.scanError != null -> "ERROR"
                    state.websiteRecord != null -> "COMPLETE"
                    else -> "READY"
                },
                tone = when {
                    state.isScanning -> BadgeTone.Info
                    state.scanError != null -> BadgeTone.Error
                    state.websiteRecord != null -> BadgeTone.Success
                    else -> BadgeTone.Neutral
                },
                showDot = true,
            )
        }

        if (state.liveScan.startedAtMillis > 0L) {
            val endClock = if (state.liveScan.isScanning) liveTickMillis
            else state.liveScan.completedAtMillis.takeIf { it > 0L } ?: liveTickMillis
            val elapsed = RealTimeJobTracker.formatElapsed(state.liveScan.startedAtMillis, endClock)
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Filled.Schedule, contentDescription = null, tint = LufashColors.AccentCyan, modifier = Modifier.size(14.dp))
                Text(
                    text = if (state.liveScan.isScanning) "Elapsed: $elapsed" else "Scan Duration: $elapsed",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LufashColors.InkPrimary,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusBadge("Pages: ${state.liveScan.pagesAnalyzedCount}", BadgeTone.Info)
            StatusBadge("Modules: ${state.liveScan.modulesDiscoveredCount}", BadgeTone.Neutral)
            StatusBadge("Models: ${state.models.size}", BadgeTone.Info)
            StatusBadge("Errors: ${state.liveScan.scanErrorCount}", if (state.liveScan.scanErrorCount > 0) BadgeTone.Error else BadgeTone.Neutral)
        }

        if (state.isScanning) {
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                color = LufashColors.AccentViolet,
                trackColor = LufashColors.SlateBorder,
            )
            Spacer(modifier = Modifier.height(8.dp))
            GlassGradientButton(
                onClick = { viewModel.cancelWebsiteScan() },
                variant = GlassButtonVariant.Subtle,
                fullWidth = true,
                minHeight = 48.dp,
                modifier = Modifier.testTag("cancel_website_scan_button"),
            ) {
                Icon(Icons.Filled.Cancel, contentDescription = null, tint = LufashColors.StatusError, modifier = Modifier.size(18.dp))
                Text("CANCEL SCAN", color = LufashColors.StatusError)
            }
        }

        if (!state.scanError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            ErrorBanner(title = state.scanErrorType?.title ?: "Scan Failed", message = state.scanError)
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
                        ScanStageStatus.COMPLETED -> Icon(Icons.Filled.CheckCircle, contentDescription = "Completed", tint = LufashColors.StatusSuccess, modifier = Modifier.size(18.dp))
                        ScanStageStatus.PROCESSING -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = LufashColors.AccentCyan)
                        ScanStageStatus.FAILED -> Icon(Icons.Filled.Error, contentDescription = "Failed", tint = LufashColors.StatusError, modifier = Modifier.size(18.dp))
                        ScanStageStatus.WAITING -> Box(modifier = Modifier.size(16.dp).clip(CircleShape).border(1.5.dp, LufashColors.SlateTrack, CircleShape))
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

    // Integration Readiness Report & Action Controls
    state.websiteRecord?.let { record ->
        record.readinessReport?.let { readiness ->
            IntegrationReadinessCard(
                websiteName = record.websiteName,
                username = record.username,
                readiness = readiness,
                hasAuthorizedSession = state.hasAuthorizedExecutionSession,
            )
        }

        if (state.modelRegistry.isNotEmpty()) {
            ModelFamilyRegistryCard(registry = state.modelRegistry)
        }

        GlassCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassGradientButton(
                    onClick = { viewModel.openNativeStudioOrConnection() },
                    fullWidth = true,
                    minHeight = 52.dp,
                    modifier = Modifier.testTag("dashboard_open_native_studio_button"),
                ) {
                    Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        if (state.models.isNotEmpty()) "OPEN GENERATION STUDIO (${state.models.size})"
                        else "OPEN GENERATION STUDIO",
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassGradientButton(
                        onClick = { viewModel.rescanModels() },
                        enabled = !state.isScanning && !state.isAuthorizingSession,
                        variant = GlassButtonVariant.Subtle,
                        minHeight = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rescan_models_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Rescan Models", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    GlassGradientButton(
                        onClick = { viewModel.connectAndScan(moveToScanScreen = true) },
                        enabled = !state.isScanning,
                        variant = GlassButtonVariant.Subtle,
                        minHeight = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_rescan_button"),
                    ) {
                        Text("Full Rescan", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    Text("DISCONNECT ACCOUNT", color = LufashColors.StatusError)
                }
            }
        }
    }
}

@Composable
private fun IntegrationReadinessCard(
    websiteName: String,
    username: String,
    readiness: IntegrationReadinessReport,
    hasAuthorizedSession: Boolean,
) {
    GlassCard(
        variant = if (hasAuthorizedSession) GlassCardVariant.Active else GlassCardVariant.Warning,
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.testTag("integration_readiness_card"),
    ) {
        Text(
            text = "Integration Readiness Report",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = LufashColors.InkPrimary,
        )
        Text(
            text = "$websiteName · Account: $username",
            style = MaterialTheme.typography.labelSmall,
            color = LufashColors.InkMuted,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = readiness.readinessSummary,
            style = MaterialTheme.typography.bodySmall,
            color = if (hasAuthorizedSession) LufashColors.StatusSuccess else LufashColors.InkSecondary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            CapabilityRow("Native UI Only (No WebView)", true)
            CapabilityRow("External Browser Sign-In", true)
            CapabilityRow("Video Import & Playback", true)
            CapabilityRow("Android Notifications", readiness.notificationsSupported)
        }
    }
}

@Composable
private fun CapabilityRow(label: String, supported: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkPrimary)
        StatusBadge(
            text = if (supported) "SUPPORTED" else "UNAVAILABLE",
            tone = if (supported) BadgeTone.Success else BadgeTone.Neutral,
        )
    }
}

@Composable
private fun ErrorBanner(title: String, message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LufashColors.StatusErrorBg)
            .border(1.dp, LufashColors.StatusErrorBorder, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = LufashColors.StatusError)
        Text(message, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkPrimary)
    }
}

@Composable
private fun ModelFamilyRegistryCard(registry: List<RegisteredModelFamily>) {
    GlassCard(
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.testTag("model_family_registry_card"),
    ) {
        Text(
            text = "Model Availability (${registry.size} Families)",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = LufashColors.InkPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Exact provider model ID matching — unavailable models are never substituted.",
            style = MaterialTheme.typography.labelSmall,
            color = LufashColors.InkMuted,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            registry.forEach { family ->
                val tone = when (family.availability) {
                    ModelAvailabilityState.AVAILABLE_VERIFIED -> BadgeTone.Success
                    ModelAvailabilityState.UPGRADE_REQUIRED -> BadgeTone.Warning
                    ModelAvailabilityState.IMAGE_ONLY_NOT_VIDEO -> BadgeTone.Info
                    ModelAvailabilityState.UNAVAILABLE_ON_PROVIDER -> BadgeTone.Neutral
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(LufashColors.GlassPearl.copy(alpha = 0.6f))
                        .border(1.dp, LufashColors.SlateBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = family.displayName,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LufashColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = family.matchedProviderModelName.ifBlank { family.exactVersionLabel },
                            style = MaterialTheme.typography.labelSmall,
                            color = LufashColors.InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    StatusBadge(text = family.availability.label.uppercase(), tone = tone)
                }
            }
        }
    }
}
