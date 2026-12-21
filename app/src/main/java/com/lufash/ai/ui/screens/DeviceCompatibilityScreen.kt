package com.lufash.ai.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lufash.ai.R
import com.lufash.ai.model.CompatibilityStatus
import com.lufash.ai.model.DeviceCompatibilityReport
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors

private fun CompatibilityStatus.toBadgeTone(): BadgeTone = when (this) {
    CompatibilityStatus.COMPATIBLE -> BadgeTone.Success
    CompatibilityStatus.LIMITED -> BadgeTone.Warning
    CompatibilityStatus.UNSUPPORTED -> BadgeTone.Error
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceCompatibilityScreen(
    report: DeviceCompatibilityReport?,
    scanning: Boolean,
    onRescan: () -> Unit,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.back_content_description),
                modifier = Modifier.testTag("compat_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.device_compatibility), style = MaterialTheme.typography.titleMedium, color = LufashColors.InkPrimary)
                Text("Capability-Based Scan (No Brand Hardcoding)", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
            }
            GlassGradientButton(
                onClick = onRescan,
                enabled = !scanning,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("rescan_device_button"),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(if (scanning) "…" else "Scan")
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (report == null) {
                GlassCard(modifier = Modifier.padding(24.dp)) {
                    Text("Running local hardware scan…", style = MaterialTheme.typography.bodyMedium, color = LufashColors.InkSecondary)
                }
            } else {
                val sections = listOf(
                    report.deviceDetected,
                    report.platformCompatibility,
                    report.screenCompatibility,
                    report.memoryStatus,
                    report.graphicsCompatibility,
                    report.videoPlaybackCompatibility,
                    report.storageStatus,
                )

                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "overall") {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            variant = GlassCardVariant.Active,
                        ) {
                            StatusBadge(
                                text = report.overallCompatibility.status.name,
                                tone = report.overallCompatibility.status.toBadgeTone(),
                                showDot = true,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(report.overallCompatibility.summary, style = MaterialTheme.typography.titleMedium, color = LufashColors.InkPrimary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(report.overallCompatibility.detail, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkSecondary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Recommended Profile: ${report.recommendedProfile.name} · ${report.networkLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LufashColors.InkMuted,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Detected dynamically across all Android devices — never hardcoded by brand name.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(LufashColors.GlassWhite.copy(alpha = 0.78f))
                                    .padding(10.dp),
                            )
                        }
                    }

                    item(key = "battery_thermal") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            GlassCard(
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(12.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.BatteryChargingFull, contentDescription = null, tint = LufashColors.AccentBlue, modifier = Modifier.size(16.dp))
                                    Text("Battery", style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (report.thermalBattery.batteryApiSupported && report.thermalBattery.batteryLevelPercent != null) {
                                        "${report.thermalBattery.batteryLevelPercent}% · ${if (report.thermalBattery.isCharging == true) "Charging" else "Discharging"}"
                                    } else {
                                        "Unavailable"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LufashColors.InkPrimary,
                                )
                            }
                            GlassCard(
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(12.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Thermostat, contentDescription = null, tint = LufashColors.AccentViolet, modifier = Modifier.size(16.dp))
                                    Text("Thermal", style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = report.thermalBattery.thermalStateLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.InkSecondary,
                                )
                            }
                        }
                    }

                    items(sections, key = { it.title }) { sec ->
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(sec.title, style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                                StatusBadge(text = sec.status.name, tone = sec.status.toBadgeTone(), showDot = true)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(sec.summary, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = LufashColors.InkPrimary)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(sec.detail, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkSecondary)
                        }
                    }

                    item(key = "runtimes") {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Memory, contentDescription = null, tint = LufashColors.AccentViolet, modifier = Modifier.size(18.dp))
                                Text("Local AI Runtime Evaluation Matrix", style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                report.runtimeEvaluations.forEach { rt ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(LufashColors.GlassWhite.copy(alpha = 0.85f))
                                            .border(1.dp, LufashColors.AccentBorderIndigo.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(rt.label, style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary, modifier = Modifier.weight(1f))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            StatusBadge(text = rt.status.name, tone = rt.status.toBadgeTone(), showDot = true)
                                        }
                                        Text(rt.summary, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = LufashColors.InkPrimary)
                                        Text(rt.note, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkSecondary)
                                    }
                                }
                            }
                        }
                    }

                    item(key = "codecs") {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Video Codec Playback Support", style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                            Spacer(modifier = Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                report.codecs.forEach { codec ->
                                    val bg = if (codec.isSupported) LufashColors.StatusSuccessBg else LufashColors.GlassWhite
                                    val fg = if (codec.isSupported) LufashColors.StatusSuccess else LufashColors.InkMuted
                                    val border = if (codec.isSupported) LufashColors.StatusSuccessBorder else LufashColors.SlateBorder
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(bg)
                                            .border(1.dp, border, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (codec.isSupported) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                                            contentDescription = null,
                                            tint = fg,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            text = if (codec.isHardwareAccelerated) "${codec.label} (HW)" else codec.label,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = fg,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "adaptations") {
                        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                            Text("Applied Adaptations", style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                            Spacer(modifier = Modifier.height(6.dp))
                            report.adaptationsApplied.forEach { line ->
                                Text("• $line", style = MaterialTheme.typography.bodySmall, color = LufashColors.InkSecondary)
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Verified Limitations", style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                            Spacer(modifier = Modifier.height(6.dp))
                            report.limitations.forEach { line ->
                                Text("• $line", style = MaterialTheme.typography.bodySmall, color = LufashColors.InkSecondary)
                            }
                        }
                    }

                    item(key = "privacy") {
                        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Filled.Shield, contentDescription = null, tint = LufashColors.StatusSuccess, modifier = Modifier.size(18.dp))
                                Text(
                                    "All device diagnostics execute strictly offline on your Android device. Zero hardware data is sent to any server.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.InkSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
