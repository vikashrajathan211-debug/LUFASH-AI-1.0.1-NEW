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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.filmstudio.model.FilmStudioUiState
import com.lufash.ai.filmstudio.model.ScanStageStatus
import com.lufash.ai.filmstudio.viewmodel.FilmStudioViewModel
import com.lufash.ai.model.DeviceCompatibilityReport
import com.lufash.ai.ui.theme.LufashColors

enum class MainPlatformOption(val title: String, val subtitle: String, val icon: ImageVector) {
    SERVER(
        title = "Lufash Server Version",
        subtitle = "Cloud/server API engine (requires hosted backend)",
        icon = Icons.Filled.Dns,
    ),
    MOBILE(
        title = "Lufash Mobile Version",
        subtitle = "On-device hardware check & local model runtime",
        icon = Icons.Filled.Smartphone,
    ),
    CONNECT_WEBSITE(
        title = "Connect Website",
        subtitle = "Connect your own official video API provider",
        icon = Icons.Filled.Language,
    ),
}

/**
 * Compact expandable Model Selector with animated arrow dropdown containing all three
 * platform options plus an inline Connect Website panel.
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
) {
    val bubble = LocalBubbleFeedback.current
    var expanded by remember { mutableStateOf(false) }
    var showApiKey by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "platform_arrow_rotation",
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
                        text = "MODEL SELECTOR",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.InkMuted,
                    )
                    Text(
                        text = selectedPlatform.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LufashColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val badgeText = when (selectedPlatform) {
                    MainPlatformOption.SERVER -> "NO SERVER"
                    MainPlatformOption.MOBILE -> if (deviceReport?.vulkanSupported == true) "CHECKED" else "LOCAL"
                    MainPlatformOption.CONNECT_WEBSITE -> if (filmState.connection?.health == ConnectionHealth.CONNECTED) "CONNECTED" else "SETUP"
                }
                val badgeTone = when (selectedPlatform) {
                    MainPlatformOption.CONNECT_WEBSITE -> if (filmState.connection?.health == ConnectionHealth.CONNECTED) BadgeTone.Success else BadgeTone.Warning
                    MainPlatformOption.MOBILE -> BadgeTone.Info
                    MainPlatformOption.SERVER -> BadgeTone.Warning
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
                        text = "Lufash Server backend is not connected in this standalone Android build. Switch to Connect Website to use an official provider API, or inspect your device in Mobile Version.",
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
                                text = "Local device only — never silently switches to cloud. Neural video runtime is not bundled yet.",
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
                val conn = filmState.connection
                val isConnected = conn != null && conn.health == ConnectionHealth.CONNECTED
                GlassCard(
                    variant = if (isConnected) GlassCardVariant.Active else GlassCardVariant.Default,
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    if (isConnected) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = conn.providerName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = LufashColors.InkPrimary,
                                    )
                                    Text(
                                        text = "${conn.websiteUrl} · ${filmState.models.size} model(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LufashColors.InkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                StatusBadge(text = "CONNECTED", tone = BadgeTone.Success, showDot = true)
                            }
                            if (filmState.models.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    filmState.models.forEach { m ->
                                        GlassChipPill(
                                            label = "${m.name} (${m.version})",
                                            active = m.id == filmState.selectedModel?.id,
                                            onClick = { filmViewModel.selectModel(m.id) },
                                        )
                                    }
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                GlassGradientButton(
                                    onClick = { filmViewModel.reconnectSavedConnection() },
                                    variant = GlassButtonVariant.Subtle,
                                    minHeight = 48.dp,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Text("Refresh Models")
                                }
                                GlassGradientButton(
                                    onClick = onOpenManageConnection,
                                    variant = GlassButtonVariant.Subtle,
                                    minHeight = 48.dp,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Text("Manage")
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
                                text = "Connect Official Provider API",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.InkPrimary,
                            )
                            OutlinedTextField(
                                value = filmState.websiteUrlInput,
                                onValueChange = { filmViewModel.updateWebsiteUrl(it) },
                                label = { Text("Website URL") },
                                placeholder = { Text("https://api.provider.com") },
                                singleLine = true,
                                enabled = !filmState.isScanning,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                colors = OutlinedTextFieldDefaults.colors(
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
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("inline_website_url_input"),
                            )
                            OutlinedTextField(
                                value = filmState.apiKeyInput,
                                onValueChange = { filmViewModel.updateApiKey(it) },
                                label = { Text("Official API Key") },
                                singleLine = true,
                                enabled = !filmState.isScanning,
                                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (filmState.apiKeyInput.isNotEmpty()) {
                                            IconButton(onClick = { filmViewModel.clearApiKey() }) {
                                                Icon(Icons.Filled.Clear, contentDescription = "Clear key", tint = LufashColors.InkSecondary)
                                            }
                                        }
                                        IconButton(onClick = { showApiKey = !showApiKey }) {
                                            Icon(
                                                imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                contentDescription = if (showApiKey) "Hide key" else "Show key",
                                                tint = LufashColors.InkSecondary,
                                            )
                                        }
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = LufashColors.InkPrimary,
                                    unfocusedTextColor = LufashColors.InkPrimary,
                                    focusedLabelColor = LufashColors.AccentPinkSoft,
                                    unfocusedLabelColor = LufashColors.InkMuted,
                                    cursorColor = LufashColors.AccentPink,
                                    focusedBorderColor = LufashColors.AccentPink,
                                    unfocusedBorderColor = LufashColors.AccentBorderIndigo,
                                    focusedContainerColor = LufashColors.GlassCool.copy(alpha = 0.72f),
                                    unfocusedContainerColor = LufashColors.GlassPearl.copy(alpha = 0.62f),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("inline_api_key_input"),
                            )
                            Text(
                                text = "API key is encrypted in Android Keystore (AES-256-GCM) and never logged.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkMuted,
                            )
                            if (filmState.isScanning) {
                                val done = filmState.scanStages.count { it.status == ScanStageStatus.COMPLETED }
                                LinearProgressIndicator(
                                    progress = { done.toFloat() / filmState.scanStages.size.coerceAtLeast(1) },
                                    modifier = Modifier.fillMaxWidth().height(5.dp),
                                    color = LufashColors.AccentViolet,
                                    trackColor = LufashColors.SlateBorder,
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
                                onClick = { filmViewModel.connectAndScan() },
                                enabled = !filmState.isScanning,
                                fullWidth = true,
                                modifier = Modifier.testTag("inline_connect_scan_button"),
                            ) {
                                if (filmState.isScanning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = LufashColors.GlassWhite,
                                        strokeWidth = 2.dp,
                                    )
                                    Text("Scanning API…")
                                } else {
                                    Text("Connect & Scan")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
