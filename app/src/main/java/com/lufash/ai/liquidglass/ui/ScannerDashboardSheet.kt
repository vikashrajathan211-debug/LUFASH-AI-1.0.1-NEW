package com.lufash.ai.liquidglass.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lufash.ai.liquidglass.model.BrowserErrorEntry
import com.lufash.ai.liquidglass.model.ComponentCompatibilityState
import com.lufash.ai.liquidglass.model.LiquidGlassTheme
import com.lufash.ai.liquidglass.model.TransformationMode
import com.lufash.ai.liquidglass.model.WebLoadStatus
import com.lufash.ai.liquidglass.model.WebsiteScanSnapshot
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors

/**
 * Liquid Glass Scanner Dashboard presenting strictly real DOM scan output,
 * compatibility counts, responsive metadata, transformation modes, 6 live themes,
 * bubble controls, and captured page/JS errors.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScannerDashboardSheet(
    currentUrl: String,
    pageTitle: String,
    loadStatus: WebLoadStatus,
    scan: WebsiteScanSnapshot?,
    mode: TransformationMode,
    theme: LiquidGlassTheme,
    bubblesEnabled: Boolean,
    lowPowerMode: Boolean,
    errors: List<BrowserErrorEntry>,
    onSelectMode: (TransformationMode) -> Unit,
    onSelectTheme: (LiquidGlassTheme) -> Unit,
    onToggleBubbles: (Boolean) -> Unit,
    onToggleLowPower: (Boolean) -> Unit,
    onRescan: () -> Unit,
    onRestoreOriginal: () -> Unit,
    onOpenExternalBrowser: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = theme.surfaceColor,
        contentColor = theme.inkColor,
        scrimColor = Color.Black.copy(alpha = 0.55f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("liquid_glass_scanner_dashboard"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Scanner Dashboard",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = theme.inkColor,
                    )
                    Text(
                        text = pageTitle.ifBlank { scan?.title.orEmpty() }.ifBlank { "No page title" },
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.inkColor.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = currentUrl.ifBlank { "No website loaded" },
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.inkColor.copy(alpha = 0.60f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dashboard_close_button"),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close dashboard", tint = theme.inkColor)
                }
            }

            // Live Status Pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusBadge(
                    text = loadStatus.label,
                    tone = when (loadStatus) {
                        WebLoadStatus.LOADED -> BadgeTone.Success
                        WebLoadStatus.LOADING -> BadgeTone.Info
                        WebLoadStatus.FAILED, WebLoadStatus.OFFLINE -> BadgeTone.Error
                        WebLoadStatus.BLOCKED -> BadgeTone.Warning
                        WebLoadStatus.IDLE -> BadgeTone.Neutral
                    },
                    showDot = true,
                )
                StatusBadge(
                    text = scan?.scannerStatus ?: "Not Scanned",
                    tone = when {
                        scan == null -> BadgeTone.Neutral
                        scan.scanFailed -> BadgeTone.Error
                        scan.hasCaptchaOrChallengeDetected -> BadgeTone.Warning
                        else -> BadgeTone.Success
                    },
                )
                StatusBadge(text = mode.shortName, tone = BadgeTone.Info)
                StatusBadge(text = theme.shortName, tone = BadgeTone.Neutral)
            }

            // Real Component Metric Grid
            if (scan != null && !scan.scanFailed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricChip("Detected", scan.totalDetectedElements, theme.primaryColor, theme, Modifier.weight(1f))
                    MetricChip("Compatible", scan.fullyCompatibleCount, LufashColors.StatusSuccess, theme, Modifier.weight(1f))
                    MetricChip("Partial", scan.partiallyCompatibleCount, LufashColors.StatusWarning, theme, Modifier.weight(1f))
                    MetricChip("Unsupp.", scan.unsupportedCount, LufashColors.StatusError, theme, Modifier.weight(1f))
                }
            } else if (scan?.scanFailed == true) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LufashColors.StatusErrorBg,
                    border = BorderStroke(1.dp, LufashColors.StatusErrorBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = scan.failureReason.ifBlank { "Scan could not inspect this page." },
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.StatusError,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            // Warnings (Cross-origin iframes / CAPTCHA / Login protection)
            AnimatedVisibility(
                visible = !scan?.compatibilityNote.isNullOrBlank(),
                enter = fadeIn() + expandVertically(),
                exit = shrinkVertically(),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LufashColors.StatusWarningBg,
                    border = BorderStroke(1.dp, LufashColors.StatusWarning.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = LufashColors.StatusWarning,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = scan?.compatibilityNote.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.inkColor,
                        )
                    }
                }
            }

            HorizontalDivider(color = theme.rimColor.copy(alpha = 0.25f))

            // Transformation Mode Selector
            Text(
                text = "Transformation Mode",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = theme.inkColor,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TransformationMode.entries.forEach { option ->
                    val selected = option == mode
                    val shape = RoundedCornerShape(14.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(shape)
                            .background(
                                if (selected) theme.primaryColor.copy(alpha = 0.28f)
                                else Color.White.copy(alpha = 0.06f),
                            )
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) theme.rimColor else theme.rimColor.copy(alpha = 0.22f),
                                shape = shape,
                            )
                            .clickable { onSelectMode(option) }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("mode_option_${option.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.displayName,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = theme.inkColor,
                            )
                            Text(
                                text = option.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.inkColor.copy(alpha = 0.72f),
                            )
                        }
                        if (selected) {
                            StatusBadge("Active", BadgeTone.Success)
                        }
                    }
                }
            }

            // 6 Live Themes (instant switch, zero reload)
            Text(
                text = "Liquid Glass Theme (Live Switch)",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = theme.inkColor,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LiquidGlassTheme.entries.forEach { option ->
                    val selected = option == theme
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        option.surfaceColor.copy(alpha = 0.9f),
                                        option.primaryColor.copy(alpha = if (selected) 0.45f else 0.18f),
                                    )
                                )
                            )
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) option.rimColor else Color.White.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { onSelectTheme(option) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("theme_option_${option.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(option.primaryColor)
                                .border(1.dp, option.rimColor, CircleShape),
                        )
                        Text(
                            text = option.displayName,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = option.inkColor,
                        )
                    }
                }
            }

            // Visual Performance Toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Floating Bubble Rings", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = theme.inkColor)
                    Text("Non-blocking ambient rings & touch ripples", style = MaterialTheme.typography.labelSmall, color = theme.inkColor.copy(alpha = 0.65f))
                }
                Switch(
                    checked = bubblesEnabled,
                    onCheckedChange = onToggleBubbles,
                    modifier = Modifier.testTag("toggle_bubbles_switch"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Battery & Low-Power Mode", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = theme.inkColor)
                    Text("Reduces blur, animations & observer rate", style = MaterialTheme.typography.labelSmall, color = theme.inkColor.copy(alpha = 0.65f))
                }
                Switch(
                    checked = lowPowerMode,
                    onCheckedChange = onToggleLowPower,
                    modifier = Modifier.testTag("toggle_low_power_switch"),
                )
            }

            // Quick Actions
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassGradientButton(
                    onClick = onRescan,
                    minHeight = 48.dp,
                    modifier = Modifier.testTag("dashboard_rescan_page_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Re-Scan Page")
                }
                GlassGradientButton(
                    onClick = onRestoreOriginal,
                    variant = GlassButtonVariant.Subtle,
                    minHeight = 48.dp,
                    modifier = Modifier.testTag("dashboard_restore_original_button"),
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Restore Original")
                }
                GlassGradientButton(
                    onClick = onOpenExternalBrowser,
                    variant = GlassButtonVariant.Subtle,
                    minHeight = 48.dp,
                    modifier = Modifier.testTag("dashboard_external_browser_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("External Browser")
                }
            }

            // Detected Component Conversion Mapping
            if (scan != null && scan.components.isNotEmpty()) {
                HorizontalDivider(color = theme.rimColor.copy(alpha = 0.25f))
                Text(
                    text = "Component Mapping (${scan.components.size} categories)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = theme.inkColor,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    scan.components.forEach { entry ->
                        val tone = when (entry.compatibility) {
                            ComponentCompatibilityState.FULLY_COMPATIBLE -> BadgeTone.Success
                            ComponentCompatibilityState.PARTIALLY_COMPATIBLE -> BadgeTone.Warning
                            ComponentCompatibilityState.ORIGINAL_INTERFACE_REQUIRED -> BadgeTone.Info
                            ComponentCompatibilityState.UNSUPPORTED -> BadgeTone.Error
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(1.dp, theme.rimColor.copy(alpha = 0.20f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${entry.originalName} (${entry.count})",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = theme.inkColor,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    StatusBadge(text = entry.compatibility.label, tone = tone)
                                }
                                Text(
                                    text = "→ ${entry.lufashTargetName}${if (entry.note.isNotBlank()) " · ${entry.note}" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = theme.inkColor.copy(alpha = 0.70f),
                                )
                            }
                        }
                    }
                }
            }

            // Responsive Layout Summary
            if (scan != null && !scan.scanFailed) {
                val r = scan.responsive
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.05f),
                    border = BorderStroke(1.dp, theme.rimColor.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text("Layout & Responsive Info", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = theme.inkColor)
                        Text(
                            text = "Viewport meta: ${if (r.hasViewportMeta) "Present" else "Missing"} · Width: ${r.viewportWidth}px / Scroll: ${r.scrollWidth}px",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.inkColor.copy(alpha = 0.78f),
                        )
                        if (r.hasHorizontalOverflow) {
                            Text("Horizontal overflow detected on this mobile screen.", style = MaterialTheme.typography.labelSmall, color = LufashColors.StatusWarning)
                        }
                        if (r.landmarks.isNotEmpty()) {
                            Text("Landmarks: ${r.landmarks.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = theme.inkColor.copy(alpha = 0.72f))
                        }
                        Text(
                            text = "Stylesheets: ${r.accessibleStylesheetCount} accessible, ${r.restrictedStylesheetCount} cross-origin restricted",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.inkColor.copy(alpha = 0.65f),
                        )
                    }
                }
            }

            // Real Captured Errors
            if (errors.isNotEmpty()) {
                HorizontalDivider(color = theme.rimColor.copy(alpha = 0.25f))
                Text(
                    text = "Captured Errors (${errors.size})",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = LufashColors.StatusError,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    errors.takeLast(8).reversed().forEach { err ->
                        Text(
                            text = "[${err.source}] ${err.message}",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.inkColor.copy(alpha = 0.80f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun MetricChip(
    label: String,
    value: Int,
    accent: Color,
    theme: LiquidGlassTheme,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
            color = theme.inkColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = theme.inkColor.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
