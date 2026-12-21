package com.lufash.ai.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.ui.theme.LufashColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Compact top-corner Connection Status indicator + three-dot dropdown menu.
 * Displays status, provider name, Manage Connection, Refresh Models, and Disconnect
 * (disconnect always routes through an explicit confirmation dialog).
 */
@Composable
fun ConnectionCornerMenuButton(
    health: ConnectionHealth,
    providerName: String,
    statusLabel: String,
    canRefresh: Boolean,
    canDisconnect: Boolean,
    onManageConnection: () -> Unit,
    onRefreshModels: () -> Unit,
    onRequestDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bubble = LocalBubbleFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    val dotColor by animateColorAsState(
        targetValue = when (health) {
            ConnectionHealth.CONNECTED -> LufashColors.StatusSuccess
            ConnectionHealth.ISSUE -> LufashColors.StatusWarning
            ConnectionHealth.DISCONNECTED -> LufashColors.StatusError
        },
        label = "top_conn_dot_color",
    )

    Box(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Compact status dot + link icon button
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        bubble?.playSound(BubbleSoundKind.TAP)
                        menuExpanded = true
                    }
                    .testTag("corner_connection_status_button"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(Color(0xC8461A76), Color(0xBC2F0E54)))
                        )
                        .border(1.dp, LufashColors.AccentBorderIndigo.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (health == ConnectionHealth.DISCONNECTED) Icons.Filled.LinkOff else Icons.Filled.Link,
                        contentDescription = "Connection status: $statusLabel",
                        tint = LufashColors.InkPrimary,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 7.dp, end = 7.dp)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(LufashColors.AccentRoyalDeep)
                        .padding(1.5.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }

            // Three-dot menu trigger beside the status indicator
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        bubble?.playSound(BubbleSoundKind.TAP)
                        menuExpanded = true
                    }
                    .testTag("corner_connection_more_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Connection menu",
                    tint = LufashColors.InkSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = LufashColors.ModalSurface,
            modifier = Modifier
                .border(1.dp, LufashColors.ActiveBorder.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                .testTag("corner_connection_dropdown"),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .width(220.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "CONNECTION",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.InkMuted,
                    )
                    StatusBadge(
                        text = statusLabel,
                        tone = when (health) {
                            ConnectionHealth.CONNECTED -> BadgeTone.Success
                            ConnectionHealth.ISSUE -> BadgeTone.Warning
                            ConnectionHealth.DISCONNECTED -> BadgeTone.Error
                        },
                        showDot = true,
                    )
                }
                Text(
                    text = providerName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LufashColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider(color = LufashColors.SlateBorder)

            DropdownMenuItem(
                text = { Text("Manage Connection", color = LufashColors.InkPrimary) },
                leadingIcon = {
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = LufashColors.AccentLavender)
                },
                onClick = {
                    bubble?.playSound(BubbleSoundKind.TAP)
                    menuExpanded = false
                    onManageConnection()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        "Refresh Models",
                        color = if (canRefresh) LufashColors.InkPrimary else LufashColors.InkMuted,
                    )
                },
                enabled = canRefresh,
                leadingIcon = {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = if (canRefresh) LufashColors.AccentBlueSoft else LufashColors.InkMuted,
                    )
                },
                onClick = {
                    bubble?.playSound(BubbleSoundKind.TAP)
                    menuExpanded = false
                    onRefreshModels()
                },
            )
            HorizontalDivider(color = LufashColors.SlateBorder)
            DropdownMenuItem(
                text = {
                    Text(
                        "Disconnect",
                        color = if (canDisconnect) LufashColors.StatusError else LufashColors.InkMuted,
                    )
                },
                enabled = canDisconnect,
                leadingIcon = {
                    Icon(
                        Icons.Filled.LinkOff,
                        contentDescription = null,
                        tint = if (canDisconnect) LufashColors.StatusError else LufashColors.InkMuted,
                    )
                },
                onClick = {
                    bubble?.playSound(BubbleSoundKind.TAP)
                    menuExpanded = false
                    onRequestDisconnect()
                },
                modifier = Modifier.testTag("menu_disconnect_item"),
            )
        }
    }
}

/**
 * Loads a Google profile photo safely over HTTPS with strict timeouts and byte cap,
 * falling back cleanly to initials if unavailable or offline.
 */
@Composable
fun ProfileAvatarCircle(
    displayName: String,
    photoUrl: String?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val safeUrl = remember(photoUrl) {
        photoUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }
    }
    var bitmap by remember(safeUrl) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(safeUrl) {
        if (safeUrl == null) {
            bitmap = null
            return@LaunchedEffect
        }
        bitmap = withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(safeUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 5000
                    readTimeout = 5000
                    doInput = true
                }
                if (connection.responseCode !in 200..299) return@withContext null
                if (!connection.url.protocol.equals("https", ignoreCase = true)) return@withContext null
                val maxBytes = 512 * 1024
                val buffer = ByteArrayOutputStream()
                connection.inputStream.use { input ->
                    val chunk = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val read = input.read(chunk)
                        if (read <= 0) break
                        total += read
                        if (total > maxBytes) return@withContext null
                        buffer.write(chunk, 0, read)
                    }
                }
                val bytes = buffer.toByteArray()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (_: Exception) {
                null
            } finally {
                connection?.disconnect()
            }
        }
    }

    val initials = remember(displayName) {
        val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.size == 1 -> parts[0].take(1).uppercase()
            else -> "G"
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(LufashColors.AccentViolet, LufashColors.AccentPink)
                )
            )
            .border(1.dp, LufashColors.GlassWhite.copy(alpha = 0.72f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = "$displayName profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = initials,
                color = LufashColors.GlassWhite,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp,
                maxLines = 1,
            )
        }
    }
}

/**
 * Compact Account / Profile dropdown menu in the top corner.
 * Displays real Google name, email, and profile photo (or Guest Session ID),
 * persistent status badge, Sound On/Off toggle, Settings, and manual Logout.
 */
@Composable
fun AccountCornerMenuButton(
    loginTypeLabel: String,
    sessionSubtitle: String,
    isGoogleAccount: Boolean,
    photoUrl: String?,
    onTriggerGoogleSignIn: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onOpenDeviceCompatibility: () -> Unit,
    onRequestLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bubble = LocalBubbleFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        if (isGoogleAccount) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        bubble?.playSound(BubbleSoundKind.TAP)
                        menuExpanded = true
                    }
                    .testTag("main_account_button"),
                contentAlignment = Alignment.Center,
            ) {
                ProfileAvatarCircle(
                    displayName = loginTypeLabel,
                    photoUrl = photoUrl,
                    size = 34.dp,
                )
            }
        } else {
            GlassIconChipButton(
                onClick = { menuExpanded = true },
                contentDescription = "Account menu: $loginTypeLabel",
                tint = LufashColors.AccentPinkSoft,
                modifier = Modifier.testTag("main_account_button"),
            ) {
                Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = LufashColors.ModalSurface,
            modifier = Modifier
                .border(1.dp, LufashColors.ActiveBorder.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                .testTag("corner_account_dropdown"),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .width(240.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isGoogleAccount) {
                        ProfileAvatarCircle(
                            displayName = loginTypeLabel,
                            photoUrl = photoUrl,
                            size = 36.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            tint = LufashColors.AccentPinkSoft,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = loginTypeLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LufashColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = sessionSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = LufashColors.InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                StatusBadge(
                    text = if (isGoogleAccount) "GOOGLE ACCOUNT" else "GUEST SESSION",
                    tone = BadgeTone.Success,
                    showDot = true,
                )
            }
            HorizontalDivider(color = LufashColors.SlateBorder)

            if (!isGoogleAccount) {
                DropdownMenuItem(
                    text = { Text("Sign in with Google", color = LufashColors.AccentPinkSoft, fontWeight = FontWeight.SemiBold) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(LufashColors.GlassWhite.copy(alpha = 0.92f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "G",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.AccentRoyalPurple,
                            )
                        }
                    },
                    onClick = {
                        bubble?.playSound(BubbleSoundKind.TAP)
                        menuExpanded = false
                        onTriggerGoogleSignIn()
                    },
                    modifier = Modifier.testTag("menu_sign_in_google_item"),
                )
                HorizontalDivider(color = LufashColors.SlateBorder)
            }

            // Sound On / Sound Off setting persisted locally
            val soundOn = bubble?.soundEnabled ?: true
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { bubble?.toggleSound() }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("account_sound_toggle_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (soundOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = null,
                    tint = if (soundOn) LufashColors.AccentPinkSoft else LufashColors.InkMuted,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = if (soundOn) "Bubble Sound: On" else "Bubble Sound: Off",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LufashColors.InkPrimary,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = soundOn,
                    onCheckedChange = { bubble?.toggleSound() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LufashColors.GlassWhite,
                        checkedTrackColor = LufashColors.AccentPink,
                        uncheckedThumbColor = LufashColors.InkSecondary,
                        uncheckedTrackColor = LufashColors.SlateSurface,
                    ),
                )
            }

            HorizontalDivider(color = LufashColors.SlateBorder)

            DropdownMenuItem(
                text = { Text("Account & Login Options", color = LufashColors.InkPrimary) },
                leadingIcon = {
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = LufashColors.AccentLavender)
                },
                onClick = {
                    bubble?.playSound(BubbleSoundKind.TAP)
                    menuExpanded = false
                    onOpenAccountSettings()
                },
            )
            DropdownMenuItem(
                text = { Text("Device Compatibility", color = LufashColors.InkPrimary) },
                leadingIcon = {
                    Icon(Icons.Filled.Memory, contentDescription = null, tint = LufashColors.AccentBlueSoft)
                },
                onClick = {
                    bubble?.playSound(BubbleSoundKind.TAP)
                    menuExpanded = false
                    onOpenDeviceCompatibility()
                },
            )
            HorizontalDivider(color = LufashColors.SlateBorder)
            DropdownMenuItem(
                text = { Text("Logout", color = LufashColors.StatusError) },
                leadingIcon = {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = LufashColors.StatusError)
                },
                onClick = {
                    bubble?.playSound(BubbleSoundKind.TAP)
                    menuExpanded = false
                    onRequestLogout()
                },
                modifier = Modifier.testTag("menu_logout_item"),
            )
        }
    }
}

/**
 * Explicit confirmation dialog required before disconnecting a saved provider or server.
 */
@Composable
fun DisconnectConfirmDialog(
    targetName: String,
    detailText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    GlassModal(
        title = "Disconnect $targetName?",
        subtitle = "Connection stays active until you confirm.",
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = detailText,
                style = MaterialTheme.typography.bodyMedium,
                color = LufashColors.InkSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassGradientButton(
                    onClick = onDismiss,
                    variant = GlassButtonVariant.Subtle,
                    modifier = Modifier.weight(1f).testTag("disconnect_cancel_button"),
                ) {
                    Text("Keep Connected")
                }
                GlassGradientButton(
                    onClick = onConfirm,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier.weight(1f).testTag("disconnect_confirm_button"),
                ) {
                    Text("Disconnect")
                }
            }
        }
    }
}

/**
 * Explicit confirmation dialog required before ending a persistent login/guest session.
 */
@Composable
fun LogoutConfirmDialog(
    sessionLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    GlassModal(
        title = "Logout of Lufash AI?",
        subtitle = sessionLabel,
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = "Your session stays signed in automatically across app restarts until you log out here. Local guest history and saved models remain on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = LufashColors.InkSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassGradientButton(
                    onClick = onDismiss,
                    variant = GlassButtonVariant.Subtle,
                    modifier = Modifier.weight(1f).testTag("logout_cancel_button"),
                ) {
                    Text("Stay Signed In")
                }
                GlassGradientButton(
                    onClick = onConfirm,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier.weight(1f).testTag("logout_confirm_button"),
                ) {
                    Text("Logout")
                }
            }
        }
    }
}

/**
 * Explicit user-consent dialog shown after signing in with Google when local Guest history exists.
 * Never merges guest creations into a Google account without explicit approval.
 */
@Composable
fun GuestMigrationDialog(
    accountLabel: String,
    guestCreationCount: Int,
    isMigrating: Boolean,
    onConfirmMigrate: () -> Unit,
    onKeepSeparate: () -> Unit,
) {
    GlassModal(
        title = "Link Guest History?",
        subtitle = accountLabel,
        onDismiss = { if (!isMigrating) onKeepSeparate() },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudUpload,
                    contentDescription = null,
                    tint = LufashColors.AccentPinkSoft,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = "Found $guestCreationCount saved Guest item${if (guestCreationCount == 1) "" else "s"} on this device. Would you like to copy them to your Google Account cloud library, or keep them separate?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LufashColors.InkSecondary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassGradientButton(
                    onClick = onKeepSeparate,
                    enabled = !isMigrating,
                    variant = GlassButtonVariant.Subtle,
                    modifier = Modifier.weight(1f).testTag("guest_migration_skip_button"),
                ) {
                    Text("Keep Separate")
                }
                GlassGradientButton(
                    onClick = onConfirmMigrate,
                    enabled = !isMigrating,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier.weight(1f).testTag("guest_migration_confirm_button"),
                ) {
                    if (isMigrating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = LufashColors.GlassWhite,
                        )
                    } else {
                        Text("Link History")
                    }
                }
            }
        }
    }
}
