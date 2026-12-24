package com.lufash.ai.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lufash.ai.R
import com.lufash.ai.data.VideoModels
import com.lufash.ai.model.JobStatus
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassChipPill
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors
import com.lufash.ai.viewmodel.StudioUiState
import com.lufash.ai.viewmodel.StudioViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    onOpenLocalModels: () -> Unit,
    onOpenDeviceCompatibility: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenDriveStorage: () -> Unit = {},
) {
    val context = LocalContext.current
    var notifStatus by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    "Granted"
                } else {
                    "Not granted"
                }
            } else {
                "Enabled by system (Android < 13)"
            }
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifStatus = if (granted) "Granted" else "Denied"
        viewModel.showToast(
            if (granted) {
                "Local task notifications enabled."
            } else {
                "Notification permission denied. You can enable it later in Android Settings."
            }
        )
    }

    val activeLocalModel = VideoModels.findLocalModel(state.activeLocalModelId)
    val recentJobs = state.jobs.take(6)

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.back_content_description),
                modifier = Modifier.testTag("profile_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.mobile_engine_settings),
                    style = MaterialTheme.typography.titleMedium,
                    color = LufashColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Local-only session · Zero server fallback",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            }
            StatusBadge(text = "MOBILE", tone = BadgeTone.Info, showDot = true)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Local-Only Device Session Card
                item {
                    GlassCard(variant = GlassCardVariant.Active) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LufashColors.AccentContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.PhoneAndroid,
                                    contentDescription = null,
                                    tint = LufashColors.AccentViolet,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Local-Only Device Session",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = LufashColors.InkPrimary,
                                )
                                Text(
                                    text = "Guest ID: ${viewModel.formatShortGuestId(state.guestId)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LufashColors.AccentViolet,
                                )
                            }
                            StatusBadge(text = "OFFLINE", tone = BadgeTone.Neutral)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Full ID: ${state.guestId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.InkMuted,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Settings, checkpoints, preflight history, and saved creations stay strictly on this device. Cloud accounts are disabled during the Mobile-Only phase.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.InkSecondary,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        GlassGradientButton(
                            onClick = onOpenLogin,
                            fullWidth = true,
                            variant = com.lufash.ai.ui.components.GlassButtonVariant.Subtle,
                            modifier = Modifier.testTag("profile_open_signin_button"),
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Account Sign-In Status (Mobile-Only)")
                        }
                    }
                }

                // Engine Status Lock Cards
                item {
                    GlassCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Filled.Settings,
                                contentDescription = null,
                                tint = LufashColors.AccentViolet,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Engine Phase Lock",
                                style = MaterialTheme.typography.titleSmall,
                                color = LufashColors.InkPrimary,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Mobile Engine Active
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LufashColors.StatusSuccessBg)
                                    .border(1.dp, LufashColors.StatusSuccessBorder, RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Security,
                                    contentDescription = null,
                                    tint = LufashColors.StatusSuccess,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "LUFASH 1.0.0 — MOBILE DEVICE",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = LufashColors.InkPrimary,
                                    )
                                    Text(
                                        text = "Target model: ${activeLocalModel.displayName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LufashColors.InkSecondary,
                                    )
                                }
                                StatusBadge(text = "ACTIVE", tone = BadgeTone.Success)
                            }
                            // Server Engine Disabled
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LufashColors.DisabledSurface)
                                    .border(1.dp, LufashColors.SlateBorder, RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Filled.CloudOff,
                                    contentDescription = null,
                                    tint = LufashColors.InkMuted,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "LUFASH 1.0.0 — SERVER",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = LufashColors.InkMuted,
                                    )
                                    Text(
                                        text = "No cloud APIs or remote fallbacks are enabled.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LufashColors.InkMuted,
                                    )
                                }
                                StatusBadge(text = "LOCKED", tone = BadgeTone.Neutral)
                            }
                        }
                    }
                }

                // Performance Profile Selector
                item {
                    GlassCard {
                        Text(
                            text = "Performance Profile",
                            style = MaterialTheme.typography.titleSmall,
                            color = LufashColors.InkPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Guides safe memory targets and thermal pacing when a local runtime is loaded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.InkSecondary,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            VideoModels.PERFORMANCE_PROFILES.forEach { spec ->
                                GlassChipPill(
                                    label = spec.label,
                                    active = state.performanceProfile == spec.id,
                                    onClick = { viewModel.changeProfile(spec.id) },
                                    modifier = Modifier.testTag("profile_chip_${spec.id.name.lowercase()}"),
                                )
                            }
                        }
                        val currentSpec = VideoModels.PERFORMANCE_PROFILES.first { it.id == state.performanceProfile }
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LufashColors.GlassCool)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = currentSpec.shortNote,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LufashColors.InkPrimary,
                            )
                            Text(
                                text = currentSpec.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.toggleLongGenerationMode(!state.longGenerationMode) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = state.longGenerationMode,
                                onCheckedChange = { viewModel.toggleLongGenerationMode(it) },
                                colors = CheckboxDefaults.colors(checkedColor = LufashColors.AccentViolet),
                                modifier = Modifier.testTag("profile_long_gen_checkbox"),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Long Generation Mode",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = LufashColors.InkPrimary,
                                )
                                Text(
                                    text = "Allow extended local inference windows (20–60+ min) on supported devices.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.InkSecondary,
                                )
                            }
                        }
                    }
                }

                // Quick Navigation Cards
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsNavCard(
                            icon = Icons.Filled.Storage,
                            title = stringResource(R.string.local_model_manager),
                            subtitle = "${state.installedModels.size} weight record(s) · SHA-256 verification",
                            testTag = "profile_open_models_card",
                            onClick = onOpenLocalModels,
                        )
                        SettingsNavCard(
                            icon = Icons.Filled.Cloud,
                            title = "Storage → Google Drive Model Storage",
                            subtitle = "Optional SAF cloud model library & smart local cache",
                            testTag = "profile_open_drive_storage_card",
                            onClick = onOpenDriveStorage,
                        )
                        SettingsNavCard(
                            icon = Icons.Filled.Memory,
                            title = stringResource(R.string.device_compatibility),
                            subtitle = state.compatibilityReport?.verdictLabel ?: "Scan CPU, RAM, storage, codecs & Vulkan",
                            testTag = "profile_open_compat_card",
                            onClick = onOpenDeviceCompatibility,
                        )
                    }
                }

                // Local Task Alerts (POST_NOTIFICATIONS)
                item {
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Filled.Notifications,
                                contentDescription = null,
                                tint = LufashColors.AccentViolet,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Local Task Alerts",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = LufashColors.InkPrimary,
                                )
                                Text(
                                    text = "Status: $notifStatus",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.InkSecondary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        GlassGradientButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    if (ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) == PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notifStatus = "Granted"
                                        viewModel.showToast("Local task notification permission is already granted.")
                                    } else {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    viewModel.showToast("Notifications are enabled by default on this Android version.")
                                }
                            },
                            fullWidth = true,
                            modifier = Modifier.testTag("request_notifications_button"),
                        ) {
                            Icon(Icons.Filled.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Enable Local Task Alerts")
                        }
                    }
                }

                // Local Engine Preflight History
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Icon(
                            Icons.Filled.History,
                            contentDescription = null,
                            tint = LufashColors.AccentViolet,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Local Engine Preflight History",
                            style = MaterialTheme.typography.titleSmall,
                            color = LufashColors.InkPrimary,
                        )
                    }
                }

                if (recentJobs.isEmpty()) {
                    item {
                        GlassCard {
                            Text(
                                text = "No local preflight runs recorded yet. Start a check from the Studio Workspace to inspect hardware readiness and checkpointing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                            )
                        }
                    }
                } else {
                    items(recentJobs, key = { it.id }) { job ->
                        val tone = when (job.status) {
                            JobStatus.COMPLETED -> BadgeTone.Success
                            JobStatus.FAILED -> BadgeTone.Warning
                            JobStatus.CANCELLED -> BadgeTone.Neutral
                            else -> BadgeTone.Info
                        }
                        GlassCard(contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = VideoModels.getModeMeta(job.mode).shortTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = LufashColors.InkPrimary,
                                )
                                StatusBadge(text = job.status.name, tone = tone)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = job.prompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(color = LufashColors.SlateBorder)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${job.durationSeconds}s · ${job.aspectRatio.label} · ${job.resolution.label} · Stage: ${job.stage.ifBlank { "Queued" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkMuted,
                            )
                            if (job.errorMessage.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = job.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.StatusWarning,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(LufashColors.AccentContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = LufashColors.AccentViolet, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.labelLarge, color = LufashColors.InkPrimary)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LufashColors.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = LufashColors.InkMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
