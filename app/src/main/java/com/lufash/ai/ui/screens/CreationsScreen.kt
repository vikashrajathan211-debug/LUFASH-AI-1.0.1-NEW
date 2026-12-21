package com.lufash.ai.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.R
import com.lufash.ai.data.VideoModels
import com.lufash.ai.model.VideoCreation
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassModal
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.LocalUriImage
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors

@Composable
fun CreationsScreen(
    creations: List<VideoCreation>,
    onBack: () -> Unit,
    onPlay: (VideoCreation) -> Unit,
    onDelete: (String) -> Unit,
    onSignIn: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf<VideoCreation?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.back_content_description),
                modifier = Modifier.testTag("creations_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.my_creations), style = MaterialTheme.typography.titleMedium, color = LufashColors.InkPrimary)
                Text(
                    "${creations.size} saved video${if (creations.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            }
            GlassGradientButton(
                onClick = onBack,
                variant = GlassButtonVariant.Subtle,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text("Studio")
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "guest_banner") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(LufashColors.AccentContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Security, contentDescription = null, tint = LufashColors.AccentViolet, modifier = Modifier.size(18.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Guest Library (Local Device Storage)", style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                                Text(
                                    "Videos created in Guest Mode stay stored locally on this device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.InkSecondary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        GlassGradientButton(
                            onClick = onSignIn,
                            fullWidth = true,
                            modifier = Modifier.testTag("creations_signin_button"),
                        ) {
                            Text("Account Options")
                        }
                    }
                }

                if (creations.isEmpty()) {
                    item(key = "empty") {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(24.dp),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_empty_creations),
                                    contentDescription = "Empty creations library",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .border(1.dp, LufashColors.AccentBorderIndigo, RoundedCornerShape(16.dp)),
                                )
                                Spacer(modifier = Modifier.height(18.dp))
                                Text("No creations yet", style = MaterialTheme.typography.titleLarge, color = LufashColors.InkPrimary)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "Install a verified local neural video runtime and model weights to render and save real AI videos here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LufashColors.InkSecondary,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(18.dp))
                                GlassGradientButton(
                                    onClick = onBack,
                                    modifier = Modifier.testTag("open_studio_from_empty_button"),
                                ) {
                                    Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("Open Studio Workspace")
                                }
                            }
                        }
                    }
                } else {
                    items(creations, key = { it.id }) { item ->
                        val modeMeta = VideoModels.getModeMeta(item.mode)
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LufashColors.VideoStage)
                                    .clickable { onPlay(item) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (item.thumbnailUrl.isNotBlank()) {
                                    LocalUriImage(
                                        uriString = item.thumbnailUrl,
                                        contentDescription = item.title,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(Icons.Filled.Movie, contentDescription = null, tint = LufashColors.GlassWhite.copy(alpha = 0.35f), modifier = Modifier.size(44.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(LufashColors.GlassWhite.copy(alpha = 0.92f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = LufashColors.AccentViolet, modifier = Modifier.size(28.dp))
                                }
                                Text(
                                    text = "${item.durationSeconds}s · ${item.resolution.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LufashColors.GlassWhite,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(LufashColors.VideoStage.copy(alpha = 0.78f))
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StatusBadge(text = modeMeta.shortTitle, tone = BadgeTone.Info)
                                Text(item.aspectRatio.label, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                item.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = LufashColors.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                item.prompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = LufashColors.IndigoHairline)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                GlassGradientButton(
                                    onClick = { onPlay(item) },
                                    variant = GlassButtonVariant.Subtle,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = LufashColors.AccentViolet, modifier = Modifier.size(18.dp))
                                    Text("Play", color = LufashColors.AccentViolet)
                                }
                                GlassIconChipButton(
                                    onClick = { confirmDelete = item },
                                    contentDescription = "Delete ${item.title}",
                                    tint = LufashColors.StatusError,
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val target = confirmDelete
    if (target != null) {
        GlassModal(
            title = "Delete Creation",
            subtitle = target.title,
            onDismiss = { confirmDelete = null },
        ) {
            Text(
                "Remove this video entry from your local library? This cannot be undone.",
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.InkSecondary,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassGradientButton(
                    onClick = { confirmDelete = null },
                    variant = GlassButtonVariant.Subtle,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel")
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(LufashColors.StatusError)
                        .clickable {
                            onDelete(target.id)
                            confirmDelete = null
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Delete", style = MaterialTheme.typography.labelLarge, color = LufashColors.GlassWhite)
                }
            }
        }
    }
}
