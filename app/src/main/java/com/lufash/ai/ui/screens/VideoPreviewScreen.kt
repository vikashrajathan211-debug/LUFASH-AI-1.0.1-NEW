package com.lufash.ai.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lufash.ai.R
import com.lufash.ai.data.VideoModels
import com.lufash.ai.model.VideoCreation
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoPreviewScreen(
    creation: VideoCreation?,
    isSaved: Boolean,
    onBack: () -> Unit,
    onSave: (VideoCreation) -> Unit,
    onGenerateAgain: (VideoCreation) -> Unit,
) {
    var loadError by remember(creation?.id) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.back_content_description),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = creation?.title ?: "Video Preview",
                    style = MaterialTheme.typography.titleMedium,
                    color = LufashColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (creation != null) {
                    Text(
                        text = "${VideoModels.getModeMeta(creation.mode).title} · ${creation.engineName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            StatusBadge(text = "VERIFIED", tone = BadgeTone.Success, showDot = true)
        }

        if (creation == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlassCard {
                    Text("No video selected.", style = MaterialTheme.typography.bodyMedium, color = LufashColors.InkSecondary)
                }
            }
            return@Column
        }

        val hasQc = creation.verifiedDurationSeconds != null ||
            creation.verifiedWidth != null ||
            creation.verifiedFps != null ||
            creation.verifiedHasAudio != null

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Dark #0A0D14 video stage inside crystal-glass bezel
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(LufashColors.VideoStage),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (loadError != null || creation.videoUrl.isBlank()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(16.dp),
                            ) {
                                Text(
                                    text = loadError ?: "No local video URI available.",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = LufashColors.GlassWhite,
                                    textAlign = TextAlign.Center,
                                )
                                GlassGradientButton(
                                    onClick = {
                                        loadError = null
                                        reloadNonce++
                                    },
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Retry Playback")
                                }
                            }
                        } else {
                            androidx.compose.runtime.key(creation.id, reloadNonce) {
                                AndroidView(
                                    factory = { ctx ->
                                        VideoView(ctx).apply {
                                            val controller = MediaController(ctx)
                                            controller.setAnchorView(this)
                                            setMediaController(controller)
                                            setVideoURI(Uri.parse(creation.videoUrl))
                                            setOnErrorListener { _, _, _ ->
                                                loadError = "Unable to decode video stream."
                                                true
                                            }
                                            setOnPreparedListener { mp ->
                                                mp.isLooping = false
                                                start()
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("${creation.durationSeconds}s", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                        Text(creation.aspectRatio.label, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                        Text(creation.resolution.label, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                    }
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassGradientButton(
                        onClick = { onSave(creation) },
                        variant = if (isSaved) GlassButtonVariant.Success else GlassButtonVariant.Subtle,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.BookmarkAdded, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(if (isSaved) "Saved" else "Save", maxLines = 1)
                    }
                    GlassGradientButton(
                        onClick = { onGenerateAgain(creation) },
                        variant = GlassButtonVariant.Primary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Generate Again", maxLines = 1)
                    }
                }

                // Shot Details
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Shot Details", style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(creation.prompt, style = MaterialTheme.typography.bodyMedium, color = LufashColors.InkSecondary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DetailPill("CAMERA", creation.cameraMovement.ifBlank { "Default" }, Modifier.weight(1f))
                        DetailPill("LIGHTING", creation.lightingStyle.ifBlank { "Natural" }, Modifier.weight(1f))
                    }
                }

                if (hasQc) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = LufashColors.StatusSuccess, modifier = Modifier.size(18.dp))
                            Text("Quality Control Verification", style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            creation.verifiedDurationSeconds?.let {
                                DetailPill("DURATION", "${String.format(Locale.US, "%.2f", it)}s")
                            }
                            if (creation.verifiedWidth != null && creation.verifiedHeight != null) {
                                DetailPill("DIMENSIONS", "${creation.verifiedWidth}×${creation.verifiedHeight}")
                            }
                            creation.verifiedFps?.let {
                                DetailPill("FRAME RATE", "${String.format(Locale.US, "%.1f", it)} fps")
                            }
                            creation.verifiedHasAudio?.let {
                                DetailPill("AUDIO", if (it) "Present" else "Silent")
                            }
                        }
                        creation.qualityWarnings.forEach { warning ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                warning,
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
                }
            }
        }
    }
}

@Composable
private fun DetailPill(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(LufashColors.GlassWhite.copy(alpha = 0.85f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = LufashColors.InkPrimary)
    }
}
