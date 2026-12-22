package com.lufash.ai.filmstudio.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.ProviderConnection
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassModal
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatFilmTimestamp(millis: Long): String {
    if (millis <= 0L) return "Never"
    val fmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US)
    return fmt.format(Date(millis))
}

/**
 * Premium 3D Liquid Glass launch card placed right below the existing engine version options.
 */
@Composable
fun FilmStudioLaunchCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(stiffness = 480f),
        label = "film_studio_card_scale",
    )
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .shadow(
                elevation = 12.dp,
                shape = shape,
                ambientColor = LufashColors.CardGlow,
                spotColor = LufashColors.AccentBlue.copy(alpha = 0.35f),
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        LufashColors.GlassCardActiveTint.copy(alpha = 0.92f),
                        LufashColors.GlassCardMid.copy(alpha = 0.90f),
                        LufashColors.GlassCardActiveRose.copy(alpha = 0.90f),
                    )
                ),
                shape,
            )
            .border(
                BorderStroke(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            LufashColors.AccentBlue.copy(alpha = 0.72f),
                            LufashColors.AccentViolet.copy(alpha = 0.78f),
                            LufashColors.AccentPink.copy(alpha = 0.72f),
                        )
                    ),
                ),
                shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = LufashColors.AccentViolet.copy(alpha = 0.16f)),
                onClick = onClick,
            )
            .padding(16.dp)
            .testTag("launch_film_studio_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .shadow(8.dp, RoundedCornerShape(16.dp), ambientColor = LufashColors.CardGlow)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                LufashColors.AccentBlue,
                                LufashColors.AccentViolet,
                                LufashColors.AccentPink,
                            )
                        )
                    )
                    .border(1.dp, LufashColors.GlassWhite.copy(alpha = 0.65f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.MovieCreation,
                    contentDescription = "Film Studio",
                    tint = LufashColors.GlassWhite,
                    modifier = Modifier.size(26.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "LUFASH AI FILM STUDIO",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LufashColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Connect official provider APIs, scan authorized video models & generate real cinematic clips.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LufashColors.InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                StatusBadge(text = "FULL STUDIO · LIVE API", tone = BadgeTone.Info, showDot = true)
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(LufashColors.GlassCool.copy(alpha = 0.85f))
                    .border(1.dp, LufashColors.AccentBorderViolet, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open Film Studio",
                    tint = LufashColors.AccentPinkSoft,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Compact circular top-right connection badge with live Green / Yellow / Red status indicator.
 */
@Composable
fun ConnectionStatusIconButton(
    health: ConnectionHealth,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dotColor by animateColorAsState(
        targetValue = when (health) {
            ConnectionHealth.CONNECTED -> LufashColors.StatusSuccess
            ConnectionHealth.ISSUE -> LufashColors.StatusWarning
            ConnectionHealth.DISCONNECTED -> LufashColors.StatusError
        },
        label = "conn_dot_color",
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("film_studio_connection_icon"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(LufashColors.GlassCool.copy(alpha = 0.9f))
                .border(1.dp, LufashColors.AccentBorderIndigo, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (health == ConnectionHealth.DISCONNECTED) Icons.Filled.LinkOff else Icons.Filled.Link,
                contentDescription = "Provider connection status: ${health.name}",
                tint = LufashColors.InkPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 6.dp, end = 6.dp)
                .size(11.dp)
                .clip(CircleShape)
                .background(LufashColors.AccentRoyalDeep)
                .padding(1.5.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
    }
}

@Composable
fun ConnectionManagementModal(
    connection: ProviderConnection?,
    onDismiss: () -> Unit,
    onReconnect: () -> Unit,
    onChangeWebsite: () -> Unit,
    onDisconnect: () -> Unit,
    connectedUsername: String = "",
    integrationMode: String = "",
    onOpenWebsite: (() -> Unit)? = null,
) {
    val health = connection?.health ?: ConnectionHealth.DISCONNECTED
    val badgeTone = when (health) {
        ConnectionHealth.CONNECTED -> BadgeTone.Success
        ConnectionHealth.ISSUE -> BadgeTone.Warning
        ConnectionHealth.DISCONNECTED -> BadgeTone.Error
    }

    GlassModal(
        title = "Website Connection",
        subtitle = "Authorized online account session",
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = connection?.providerName ?: "No Website Connected",
                    style = MaterialTheme.typography.titleSmall,
                    color = LufashColors.InkPrimary,
                )
                StatusBadge(text = health.name, tone = badgeTone, showDot = true)
            }

            if (connection != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(LufashColors.GlassCool)
                        .border(1.dp, LufashColors.SlateBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    InfoKV("Website URL", connection.websiteUrl)
                    if (connectedUsername.isNotBlank()) InfoKV("Username", connectedUsername)
                    InfoKV("Auth Status", connection.authStatus)
                    if (integrationMode.isNotBlank()) InfoKV("Integration", integrationMode)
                    InfoKV("Last Scan", formatFilmTimestamp(connection.lastSuccessfulScanMillis))
                }
                if (connection.lastErrorMessage.isNotBlank()) {
                    Text(
                        text = connection.lastErrorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.StatusWarning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(LufashColors.StatusWarningBg)
                            .padding(10.dp),
                    )
                }
            }

            HorizontalDivider(color = LufashColors.SlateBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassGradientButton(
                    onClick = onReconnect,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("conn_reconnect_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Scan Again", maxLines = 1)
                }
                if (onOpenWebsite != null) {
                    GlassGradientButton(
                        onClick = onOpenWebsite,
                        variant = GlassButtonVariant.Subtle,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("conn_open_studio_button"),
                    ) {
                        Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Model Studio", maxLines = 1)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassGradientButton(
                    onClick = onChangeWebsite,
                    variant = GlassButtonVariant.Subtle,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("conn_change_site_button"),
                ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Manage", maxLines = 1)
                }
                GlassGradientButton(
                    onClick = onDisconnect,
                    variant = GlassButtonVariant.Subtle,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("conn_disconnect_button"),
                ) {
                    Icon(Icons.Filled.LinkOff, contentDescription = null, tint = LufashColors.StatusError, modifier = Modifier.size(16.dp))
                    Text("Disconnect", color = LufashColors.StatusError, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun InfoKV(label: String, value: String) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilmStudioModelCard(
    model: FilmStudioModel,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("film_model_card_${model.id}"),
        variant = if (selected) GlassCardVariant.Active else GlassCardVariant.Default,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LufashColors.InkPrimary,
                )
                Text(
                    text = "${model.providerName} · ${model.version}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Selected model",
                    tint = LufashColors.AccentViolet,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                StatusBadge(text = "AUTHORIZED", tone = BadgeTone.Success)
            }
        }

        if (model.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = model.description,
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.InkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusBadge(text = model.resolvedCategory.uppercase(), tone = BadgeTone.Info)
            if (model.supportsTextToVideo) StatusBadge(text = "T2V", tone = BadgeTone.Neutral)
            if (model.supportsImageToVideo) StatusBadge(text = "I2V", tone = BadgeTone.Neutral)
            if (model.supportsFirstFrame) StatusBadge(text = "FIRST FRAME", tone = BadgeTone.Neutral)
            if (model.supportsLastFrame) StatusBadge(text = "LAST FRAME", tone = BadgeTone.Neutral)
            if (model.maxReferenceImages > 0) StatusBadge(text = "MAX ${model.maxReferenceImages} REF", tone = BadgeTone.Neutral)
        }

        Spacer(modifier = Modifier.height(8.dp))
        val durLabel = if (model.supportedDurationsSeconds.isEmpty()) "API default" else model.supportedDurationsSeconds.joinToString("/") { "${it}s" }
        val resLabel = if (model.supportedResolutions.isEmpty()) "API default" else model.supportedResolutions.joinToString(", ")
        val ratioLabel = if (model.supportedAspectRatios.isEmpty()) "Default" else model.supportedAspectRatios.take(4).joinToString(", ")
        val fpsLabel = if (model.supportedFps.isEmpty()) "Default" else model.supportedFps.joinToString("/") { "${it}fps" }

        Text(
            text = "ID: ${model.id} · Duration: $durLabel · Quality: $resLabel",
            style = MaterialTheme.typography.bodySmall,
            color = LufashColors.InkSecondary,
        )
        Text(
            text = "Ratios: $ratioLabel · FPS: $fpsLabel",
            style = MaterialTheme.typography.bodySmall,
            color = LufashColors.InkSecondary,
        )
        if (model.supportedImageFormats.isNotEmpty()) {
            Text(
                text = "Formats: ${model.supportedImageFormats.joinToString(", ")}${model.maxFileSizeMb?.let { " · Max ${it}MB" }.orEmpty()}",
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.InkSecondary,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Status: ${model.availabilityStatus} · ${model.accountAccessStatus}",
            style = MaterialTheme.typography.labelSmall,
            color = LufashColors.StatusSuccess,
        )
    }
}
