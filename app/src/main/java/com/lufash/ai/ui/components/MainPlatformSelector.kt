package com.lufash.ai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lufash.ai.filmstudio.model.FilmStudioUiState
import com.lufash.ai.filmstudio.model.NativeIntegrationPhase
import com.lufash.ai.filmstudio.viewmodel.FilmStudioViewModel
import com.lufash.ai.model.DeviceCompatibilityReport
import com.lufash.ai.network.OnlineConnectionState
import com.lufash.ai.ui.theme.LufashColors

enum class MainPlatformOption(val title: String, val subtitle: String, val icon: ImageVector) {
    SERVER(
        title = "Lufash Server Version",
        subtitle = "Cloud/server AI engine (internet-connected)",
        icon = Icons.Filled.Dns,
    ),
    MOBILE(
        title = "Lufash Mobile Version",
        subtitle = "On-device hardware check & local model runtime",
        icon = Icons.Filled.Smartphone,
    ),
    CONNECT_WEBSITE(
        title = "Website Scanner",
        subtitle = "Scan public pages & recreate modules natively",
        icon = Icons.Filled.Language,
    ),
}

/**
 * Compact expandable Model Selector with animated arrow dropdown containing all three
 * platform options plus an inline Website Link + Username connection panel and native model chips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainPlatformSelector(
    selectedPlatform: MainPlatformOption,
    onSelectPlatform: (MainPlatformOption) -> Unit,
    deviceReport: DeviceCompatibilityReport?,
    filmState: FilmStudioUiState,
    filmViewModel: FilmStudioViewModel,
    onOpenDeviceCompatibility: () -> Unit,
    onOpenManageConnection: () -> Unit,
    onRequestDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenWebsiteConnectionScreen: (() -> Unit)? = null,
    onOpenConnectedWebsite: (() -> Unit)? = null,
    onOpenLiquidGlassBrowser: ((String) -> Unit)? = null,
) {
    val bubble = LocalBubbleFeedback.current
    val onlineState by filmViewModel.onlineConnectionState.collectAsStateWithLifecycle()
    val connectivity by filmViewModel.connectivitySnapshot.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "platform_arrow_rotation",
    )

    val fieldColors = OutlinedTextFieldDefaults.colors(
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

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Compact dropdown trigger card
        GlassCard(
            cornerRadius = 18.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    bubble?.playSound(BubbleSoundKind.TOGGLE)
                    expanded = !expanded
                }
                .testTag("main_model_selector_trigger"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(LufashColors.AccentRoyalPurple, LufashColors.AccentViolet, LufashColors.AccentPink)
                            )
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = selectedPlatform.icon,
                        contentDescription = null,
                        tint = LufashColors.GlassWhite,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MODEL SELECTOR · ${connectivity.transportLabel.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = selectedPlatform.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LufashColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val badgeText = when {
                    !connectivity.hasInternet -> "NO INTERNET"
                    selectedPlatform == MainPlatformOption.CONNECT_WEBSITE -> when {
                        filmState.hasAuthorizedExecutionSession -> "GEN READY"
                        filmState.websiteRecord != null -> "GEN N/A"
                        else -> "CONNECT"
                    }
                    selectedPlatform == MainPlatformOption.MOBILE -> if (deviceReport?.vulkanSupported == true) "CHECKED" else "ONLINE"
                    else -> "SERVER N/A"
                }
                val badgeTone = when {
                    !connectivity.hasInternet -> BadgeTone.Error
                    selectedPlatform == MainPlatformOption.CONNECT_WEBSITE && filmState.hasAuthorizedExecutionSession -> BadgeTone.Success
                    selectedPlatform == MainPlatformOption.CONNECT_WEBSITE && filmState.websiteRecord != null -> BadgeTone.Warning
                    selectedPlatform == MainPlatformOption.MOBILE -> BadgeTone.Info
                    else -> BadgeTone.Warning
                }
                StatusBadge(text = badgeText, tone = badgeTone)
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse model selector" else "Expand model selector",
                    tint = LufashColors.InkSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(arrowRotation),
                )
            }
        }

        // Expandable 3 platform options
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            GlassCard(
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MainPlatformOption.entries.forEach { option ->
                        val isSelected = option == selectedPlatform
                        val shape = RoundedCornerShape(14.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(
                                    if (isSelected) LufashColors.AccentContainer.copy(alpha = 0.72f)
                                    else LufashColors.GlassCool.copy(alpha = 0.65f),
                                )
                                .border(
                                    BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) LufashColors.AccentPink else LufashColors.SlateBorder,
                                    ),
                                    shape = shape,
                                )
                                .clickable {
                                    bubble?.playSound(BubbleSoundKind.SELECT)
                                    onSelectPlatform(option)
                                    expanded = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("platform_option_${option.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = null,
                                tint = if (isSelected) LufashColors.AccentPinkSoft else LufashColors.InkSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = LufashColors.InkPrimary,
                                )
                                Text(
                                    text = option.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = LufashColors.AccentPink,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Contextual compact panel for the selected platform
        when (selectedPlatform) {
            MainPlatformOption.SERVER -> {
                GlassCard(
                    variant = GlassCardVariant.Warning,
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Text(
                        text = if (connectivity.hasInternet) {
                            "Internet is connected (${connectivity.transportLabel}). ${OnlineConnectionState.SERVER_UNAVAILABLE.label} — use Connect Website to link your existing online AI account."
                        } else {
                            "${OnlineConnectionState.INTERNET_UNAVAILABLE.label} — turn on Wi-Fi or mobile data (4G/5G)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.StatusWarning,
                    )
                }
            }

            MainPlatformOption.MOBILE -> {
                GlassCard(
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Filled.Memory, contentDescription = null, tint = LufashColors.AccentBlue, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = deviceReport?.verdictLabel ?: "Scanning hardware...",
                                style = MaterialTheme.typography.labelLarge,
                                color = LufashColors.InkPrimary,
                            )
                            Text(
                                text = "Network: ${onlineState.label} (${connectivity.transportLabel}). On-device check does not mean offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                            )
                        }
                        GlassGradientButton(
                            onClick = onOpenDeviceCompatibility,
                            variant = GlassButtonVariant.Subtle,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("mobile_compat_shortcut"),
                        ) {
                            Text("Details")
                        }
                    }
                }
            }

            MainPlatformOption.CONNECT_WEBSITE -> {
                val record = filmState.websiteRecord
                GlassCard(
                    variant = if (record?.isAccountVerified == true) GlassCardVariant.Active else GlassCardVariant.Default,
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    if (record != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = record.websiteName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = LufashColors.InkPrimary,
                                    )
                                    Text(
                                        text = "@${record.username} · ${record.latestReport.host}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LufashColors.InkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                val phaseTone = when (record.integrationPhase) {
                                    NativeIntegrationPhase.NATIVE_INTEGRATION_COMPLETE,
                                    NativeIntegrationPhase.MODELS_DISCOVERED,
                                    NativeIntegrationPhase.AUTHENTICATION_COMPLETE -> BadgeTone.Success
                                    NativeIntegrationPhase.API_INTEGRATION_REQUIRED,
                                    NativeIntegrationPhase.PARTIALLY_INTEGRATED -> BadgeTone.Warning
                                    NativeIntegrationPhase.CONNECTION_FAILED -> BadgeTone.Error
                                    else -> BadgeTone.Info
                                }
                                StatusBadge(
                                    text = record.integrationPhase.label.uppercase(),
                                    tone = phaseTone,
                                    showDot = true,
                                )
                            }
                            filmState.authorizedSession?.takeIf { filmState.hasAuthorizedExecutionSession }?.let { session ->
                                val creditsPart = session.remainingCredits?.let { " · $it credits" }.orEmpty()
                                Text(
                                    text = "Connected (${session.planName}$creditsPart)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LufashColors.StatusSuccess,
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                StatusBadge(
                                    text = if (record.latestReport.httpStatusCode in 200..399) "Site Reachable" else "Site Not Verified",
                                    tone = if (record.latestReport.httpStatusCode in 200..399) BadgeTone.Success else BadgeTone.Neutral,
                                )
                                StatusBadge(
                                    text = "Models: ${filmState.models.size}",
                                    tone = if (filmState.models.isNotEmpty()) BadgeTone.Info else BadgeTone.Neutral,
                                )
                                StatusBadge(
                                    text = if (filmState.hasAuthorizedExecutionSession) "Gen: Ready" else "Gen: Unavailable",
                                    tone = if (filmState.hasAuthorizedExecutionSession) BadgeTone.Success else BadgeTone.Warning,
                                )
                            }
                            if (filmState.models.isNotEmpty()) {
                                Text(
                                    text = if (filmState.hasAuthorizedExecutionSession) {
                                        "${filmState.models.size} Live Authorized Model(s)"
                                    } else {
                                        "${filmState.models.size} Discovered Model(s) — Not Verified for generation"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LufashColors.InkSecondary,
                                )
                                if (filmState.modelCategories.size > 2) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        filmState.modelCategories.forEach { category ->
                                            GlassChipPill(
                                                label = category,
                                                active = filmState.selectedModelCategory == category,
                                                onClick = { filmViewModel.selectModelCategory(category) },
                                                modifier = Modifier.testTag("inline_model_cat_$category"),
                                            )
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    filmState.filteredModels.forEach { model ->
                                        val isModelSelected = model.id == filmState.selectedModel?.id
                                        val mShape = RoundedCornerShape(12.dp)
                                        val detailLine = if (!model.featureInfoAvailable) {
                                            "${model.availabilityStatus} · Feature information unavailable"
                                        } else {
                                            "${model.resolvedCategory} · ${model.availabilityStatus}"
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clip(mShape)
                                                .background(
                                                    if (isModelSelected) LufashColors.AccentContainer.copy(alpha = 0.72f)
                                                    else LufashColors.GlassCool.copy(alpha = 0.58f),
                                                )
                                                .border(
                                                    BorderStroke(
                                                        width = if (isModelSelected) 1.5.dp else 1.dp,
                                                        color = if (isModelSelected) LufashColors.AccentPink else LufashColors.SlateBorder,
                                                    ),
                                                    shape = mShape,
                                                )
                                                .clickable {
                                                    bubble?.playSound(BubbleSoundKind.SELECT)
                                                    filmViewModel.selectModel(model.id)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                                .testTag("inline_model_${model.id}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = model.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = LufashColors.InkPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = detailLine,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = LufashColors.InkMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            if (isModelSelected) {
                                                Icon(
                                                    imageVector = Icons.Filled.CheckCircle,
                                                    contentDescription = "Selected model",
                                                    tint = LufashColors.AccentPink,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = filmState.scanLimitation.ifBlank {
                                        "No public video models discovered yet. Tap Scan Now to inspect accessible public pages."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LufashColors.InkSecondary,
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                GlassGradientButton(
                                    onClick = { filmViewModel.connectAndScan(moveToScanScreen = false) },
                                    enabled = !filmState.isScanning,
                                    minHeight = 48.dp,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("inline_scan_now_button"),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Text(if (filmState.isScanning) "Scanning…" else "Scan Now")
                                }
                                GlassGradientButton(
                                    onClick = { filmViewModel.rescanModels() },
                                    enabled = !filmState.isScanning,
                                    variant = GlassButtonVariant.Subtle,
                                    minHeight = 48.dp,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("inline_refresh_models_button"),
                                ) {
                                    Text("Refresh Models")
                                }
                                GlassGradientButton(
                                    onClick = { onOpenWebsiteConnectionScreen?.invoke() ?: onOpenManageConnection() },
                                    variant = GlassButtonVariant.Subtle,
                                    minHeight = 48.dp,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("inline_website_manager_button"),
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Text("Website Manager")
                                }
                                if (onOpenLiquidGlassBrowser != null) {
                                    GlassGradientButton(
                                        onClick = { onOpenLiquidGlassBrowser(record.resolvedUrl) },
                                        minHeight = 48.dp,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("inline_open_liquid_glass_button"),
                                    ) {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Text("Liquid Glass Studio")
                                    }
                                }
                                if (onOpenConnectedWebsite != null) {
                                    GlassGradientButton(
                                        onClick = onOpenConnectedWebsite,
                                        variant = GlassButtonVariant.Subtle,
                                        minHeight = 48.dp,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("inline_open_studio_button"),
                                    ) {
                                        Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Text("Open Studio")
                                    }
                                }
                                GlassGradientButton(
                                    onClick = onRequestDisconnect,
                                    variant = GlassButtonVariant.Subtle,
                                    minHeight = 48.dp,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Filled.LinkOff, contentDescription = null, tint = LufashColors.StatusError, modifier = Modifier.size(15.dp))
                                    Text("Disconnect", color = LufashColors.StatusError)
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Connect Website Account",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.InkPrimary,
                            )
                            OutlinedTextField(
                                value = filmState.websiteUrlInput,
                                onValueChange = { filmViewModel.updateWebsiteUrl(it) },
                                label = { Text("Website Link") },
                                placeholder = { Text("Paste Your Website URL or Share Link") },
                                singleLine = true,
                                enabled = !filmState.isScanning,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                ),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("inline_website_url_input"),
                            )
                            OutlinedTextField(
                                value = filmState.websiteUsernameInput,
                                onValueChange = { filmViewModel.updateWebsiteUsername(it) },
                                label = { Text("Website Username") },
                                placeholder = { Text("Enter Your Existing Website Username") },
                                singleLine = true,
                                enabled = !filmState.isScanning,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                ),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("inline_website_username_input"),
                            )
                            Text(
                                text = "Scans accessible public pages and recreates supported modules natively — no browser, WebView, password, or API key required.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkMuted,
                            )
                            if (filmState.isScanning) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().height(5.dp),
                                    color = LufashColors.AccentViolet,
                                    trackColor = LufashColors.SlateBorder,
                                )
                                Text(
                                    text = "${filmState.liveScan.pagesAnalyzedCount} page(s) analyzed · ${filmState.liveScan.modulesDiscoveredCount} module(s) discovered",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LufashColors.InkMuted,
                                )
                            }
                            if (!filmState.scanError.isNullOrBlank()) {
                                Text(
                                    text = filmState.scanError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.StatusError,
                                )
                            }
                            GlassGradientButton(
                                onClick = {
                                    if (onOpenWebsiteConnectionScreen != null &&
                                        (filmState.websiteUrlInput.isBlank() || filmState.websiteUsernameInput.isBlank())
                                    ) {
                                        onOpenWebsiteConnectionScreen()
                                    } else {
                                        filmViewModel.connectAndScan()
                                    }
                                },
                                enabled = !filmState.isScanning,
                                fullWidth = true,
                                minHeight = 48.dp,
                                modifier = Modifier.testTag("inline_connect_scan_button"),
                            ) {
                                if (filmState.isScanning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = LufashColors.GlassWhite,
                                        strokeWidth = 2.dp,
                                    )
                                    Text("Scanning Website…")
                                } else {
                                    Text("CONNECT & SCAN WEBSITE")
                                }
                            }
                            if (onOpenLiquidGlassBrowser != null) {
                                GlassGradientButton(
                                    onClick = { onOpenLiquidGlassBrowser(filmState.websiteUrlInput) },
                                    fullWidth = true,
                                    minHeight = 48.dp,
                                    modifier = Modifier.testTag("inline_launch_liquid_glass_studio_button"),
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Open Liquid Glass Studio")
                                }
                            }
                            if (onOpenWebsiteConnectionScreen != null) {
                                GlassGradientButton(
                                    onClick = onOpenWebsiteConnectionScreen,
                                    variant = GlassButtonVariant.Subtle,
                                    fullWidth = true,
                                    minHeight = 48.dp,
                                    modifier = Modifier.testTag("inline_open_full_scanner_button"),
                                ) {
                                    Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Open Website Scanner")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
