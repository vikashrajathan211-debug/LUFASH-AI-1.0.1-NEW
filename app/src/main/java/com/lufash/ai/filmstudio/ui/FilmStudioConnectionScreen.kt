package com.lufash.ai.filmstudio.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.R
import com.lufash.ai.filmstudio.model.FilmStudioUiState
import com.lufash.ai.filmstudio.model.ScanStageStatus
import com.lufash.ai.filmstudio.viewmodel.FilmStudioViewModel
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors

@Composable
fun FilmStudioConnectionScreen(
    state: FilmStudioUiState,
    viewModel: FilmStudioViewModel,
    onBack: () -> Unit,
) {
    var showApiKey by remember { mutableStateOf(false) }
    var showProxyField by remember { mutableStateOf(state.proxyUrlInput.isNotBlank()) }

    val completedCount = state.scanStages.count { it.status == ScanStageStatus.COMPLETED }
    val progressRatio = if (state.scanStages.isEmpty()) 0f else completedCount.toFloat() / state.scanStages.size.toFloat()
    val hasStartedScan = state.isScanning || state.scanStages.any { it.status != ScanStageStatus.WAITING }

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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.film_studio_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = LufashColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Connect Official AI Video Provider",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            }
            if (state.connection != null) {
                GlassGradientButton(
                    onClick = { viewModel.openSubRoute(com.lufash.ai.filmstudio.model.FilmStudioSubRoute.WORKSPACE) },
                    variant = GlassButtonVariant.Subtle,
                    modifier = Modifier.testTag("film_conn_skip_to_workspace"),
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
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Hero Connection Header Card
                GlassCard(variant = GlassCardVariant.Active, contentPadding = PaddingValues(20.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(LufashColors.AccentBlue, LufashColors.AccentViolet, LufashColors.AccentPink)
                                    )
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.MovieCreation,
                                contentDescription = null,
                                tint = LufashColors.GlassWhite,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Connect Your Video API",
                                style = MaterialTheme.typography.headlineSmall,
                                color = LufashColors.InkPrimary,
                            )
                            Text(
                                text = "Only official REST/OpenAPI video endpoints are scanned. Private web portals and CAPTCHAs are never bypassed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Field 1: AI Website URL
                    OutlinedTextField(
                        value = state.websiteUrlInput,
                        onValueChange = { viewModel.updateWebsiteUrl(it) },
                        label = { Text("AI Website URL") },
                        placeholder = { Text("https://provider-website.com") },
                        leadingIcon = {
                            Icon(Icons.Filled.Language, contentDescription = null, tint = LufashColors.AccentBlue)
                        },
                        trailingIcon = {
                            if (state.websiteUrlInput.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateWebsiteUrl("") }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear URL")
                                }
                            }
                        },
                        singleLine = true,
                        enabled = !state.isScanning,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("film_website_url_input"),
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Field 2: Website API Key
                    OutlinedTextField(
                        value = state.apiKeyInput,
                        onValueChange = { viewModel.updateApiKey(it) },
                        label = { Text("Website API Key") },
                        placeholder = { Text("Enter your official API key") },
                        leadingIcon = {
                            Icon(Icons.Filled.Key, contentDescription = null, tint = LufashColors.AccentViolet)
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (state.apiKeyInput.isNotEmpty()) {
                                    IconButton(
                                        onClick = { viewModel.clearApiKey() },
                                        modifier = Modifier.testTag("film_clear_key_button"),
                                    ) {
                                        Icon(Icons.Filled.Clear, contentDescription = "Clear API key")
                                    }
                                }
                                IconButton(
                                    onClick = { showApiKey = !showApiKey },
                                    modifier = Modifier.testTag("film_toggle_key_visibility"),
                                ) {
                                    Icon(
                                        imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showApiKey) "Hide API key" else "Show API key",
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        enabled = !state.isScanning,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("film_api_key_input"),
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Optional Lufash Backend Proxy toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !state.isScanning) { showProxyField = !showProxyField }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Optional: Use Custom Lufash Backend Proxy",
                            style = MaterialTheme.typography.labelMedium,
                            color = LufashColors.AccentViolet,
                        )
                        Icon(
                            imageVector = if (showProxyField) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Toggle custom proxy input",
                            tint = LufashColors.AccentViolet,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    AnimatedVisibility(visible = showProxyField) {
                        OutlinedTextField(
                            value = state.proxyUrlInput,
                            onValueChange = { viewModel.updateProxyUrl(it) },
                            label = { Text("Custom Proxy HTTPS URL (optional)") },
                            placeholder = { Text("https://your-lufash-proxy.example.com") },
                            singleLine = true,
                            enabled = !state.isScanning,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .testTag("film_proxy_url_input"),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(LufashColors.GlassCool)
                            .border(1.dp, LufashColors.AccentBorderIndigo, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = LufashColors.StatusSuccess, modifier = Modifier.size(18.dp))
                        Text(
                            text = "API keys are encrypted with Android Keystore (AES-256-GCM) and never saved in plaintext or logged.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.InkSecondary,
                        )
                    }

                    if (!state.scanError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = state.scanError,
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.StatusError,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LufashColors.StatusErrorBg)
                                .border(1.dp, LufashColors.StatusErrorBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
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
                            Text("Scanning Provider API…")
                        } else {
                            Text("CONNECT & SCAN WEBSITE")
                        }
                    }
                }

                // Live 14-Stage Website Scanning Panel (only shown once scanning begins)
                AnimatedVisibility(visible = hasStartedScan) {
                    GlassCard(contentPadding = PaddingValues(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Live Connection Stages",
                                style = MaterialTheme.typography.titleSmall,
                                color = LufashColors.InkPrimary,
                            )
                            StatusBadge(
                                text = "$completedCount/${state.scanStages.size} DONE",
                                tone = if (state.scanError != null) BadgeTone.Error else BadgeTone.Info,
                            )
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
                        Spacer(modifier = Modifier.height(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.scanStages.forEach { stage ->
                                val bg = when (stage.status) {
                                    ScanStageStatus.COMPLETED -> LufashColors.StatusSuccessBg
                                    ScanStageStatus.PROCESSING -> LufashColors.AccentContainer
                                    ScanStageStatus.FAILED -> LufashColors.StatusErrorBg
                                    ScanStageStatus.WAITING -> LufashColors.GlassWhite.copy(alpha = 0.7f)
                                }
                                val border = when (stage.status) {
                                    ScanStageStatus.COMPLETED -> LufashColors.StatusSuccessBorder
                                    ScanStageStatus.PROCESSING -> LufashColors.AccentViolet.copy(alpha = 0.5f)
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
                                            color = LufashColors.AccentViolet,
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
                                    Text(
                                        text = stage.status.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (stage.status) {
                                            ScanStageStatus.COMPLETED -> LufashColors.StatusSuccess
                                            ScanStageStatus.PROCESSING -> LufashColors.AccentViolet
                                            ScanStageStatus.FAILED -> LufashColors.StatusError
                                            ScanStageStatus.WAITING -> LufashColors.InkMuted
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
