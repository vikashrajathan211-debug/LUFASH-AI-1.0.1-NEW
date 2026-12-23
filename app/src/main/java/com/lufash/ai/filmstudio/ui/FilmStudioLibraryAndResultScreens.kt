package com.lufash.ai.filmstudio.ui

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lufash.ai.R
import com.lufash.ai.filmstudio.model.FilmStudioJob
import com.lufash.ai.filmstudio.model.FilmStudioUiState
import com.lufash.ai.filmstudio.viewmodel.FilmStudioViewModel
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassChipPill
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.LocalUriImage
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilmStudioResultScreen(
    job: FilmStudioJob?,
    isSaved: Boolean,
    onBack: () -> Unit,
    onDownload: (FilmStudioJob) -> Unit,
    onSave: (FilmStudioJob) -> Unit,
) {
    var playbackError by remember(job?.localId) { mutableStateOf<String?>(null) }
    var actualDurationLabel by remember(job?.localId) { mutableStateOf("") }
    var reloadNonce by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.back_content_description),
                modifier = Modifier.testTag("film_result_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Generated Result", style = MaterialTheme.typography.titleMedium, color = LufashColors.InkPrimary)
                Text(job?.modelName ?: "Film Studio", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
            }
            val isLocalImport = job?.videoUrl?.let { it.startsWith("file://") || it.startsWith("content://") } == true
            StatusBadge(
                text = if (isLocalImport) "IMPORTED VIDEO" else "VERIFIED URL",
                tone = BadgeTone.Success,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (job == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No video result selected.", style = MaterialTheme.typography.bodyMedium, color = LufashColors.InkSecondary)
                }
                return@Box
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 700.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GlassCard(contentPadding = PaddingValues(14.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(LufashColors.VideoStage),
                        contentAlignment = Alignment.Center,
                    ) {
                        val isLocalVideo = remember(job.videoUrl) {
                            job.videoUrl.startsWith("file://") || job.videoUrl.startsWith("content://")
                        }
                        val urlValidation = remember(job.videoUrl) {
                            if (isLocalVideo) {
                                com.lufash.ai.filmstudio.network.UrlValidationResult.Valid(
                                    normalizedBaseUrl = job.videoUrl,
                                    fullUrl = job.videoUrl,
                                    host = "local",
                                )
                            } else {
                                com.lufash.ai.filmstudio.network.UrlSecurityValidator.validateHttpsUrl(job.videoUrl)
                            }
                        }
                        if (playbackError != null || urlValidation is com.lufash.ai.filmstudio.network.UrlValidationResult.Invalid) {
                            val invalidReason = (urlValidation as? com.lufash.ai.filmstudio.network.UrlValidationResult.Invalid)?.reason
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(16.dp),
                            ) {
                                Text(
                                    text = playbackError ?: invalidReason ?: "No valid video URL available.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.GlassWhite,
                                    textAlign = TextAlign.Center,
                                )
                                GlassGradientButton(
                                    onClick = {
                                        playbackError = null
                                        reloadNonce++
                                    },
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Retry")
                                }
                            }
                        } else {
                            key(job.localId, reloadNonce) {
                                AndroidView(
                                    factory = { ctx ->
                                        VideoView(ctx).apply {
                                            val controller = MediaController(ctx)
                                            controller.setAnchorView(this)
                                            setMediaController(controller)
                                            setVideoURI(Uri.parse(job.videoUrl))
                                             setOnErrorListener { _, _, _ ->
                                                 playbackError = "Unable to play video. The temporary link may have expired or is unreachable — tap Retry or re-sync from Live Monitor."
                                                 true
                                             }
                                             setOnPreparedListener { mp ->
                                                 mp.isLooping = false
                                                 if (mp.duration > 0) {
                                                     actualDurationLabel = formatMediaDurationMs(mp.duration)
                                                 }
                                                 start()
                                             }
                                         }
                                     },
                                     modifier = Modifier.fillMaxSize(),
                                 )
                             }
                         }
                     }

                     Spacer(modifier = Modifier.height(6.dp))
                     Text(
                         text = buildString {
                             append("Tap video for Play / Pause controls")
                             if (actualDurationLabel.isNotBlank()) {
                                 append(" · Duration: ")
                                 append(actualDurationLabel)
                             }
                         },
                         style = MaterialTheme.typography.labelSmall,
                         color = LufashColors.InkMuted,
                     )

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassGradientButton(
                            onClick = { onDownload(job) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("film_download_video_button"),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Download Video", maxLines = 1)
                        }
                        GlassGradientButton(
                            onClick = { onSave(job) },
                            variant = if (isSaved) GlassButtonVariant.Success else GlassButtonVariant.Subtle,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("film_save_library_button"),
                        ) {
                            Icon(Icons.Filled.BookmarkAdded, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(if (isSaved) "Saved" else "Save to Library", maxLines = 1)
                        }
                    }
                }

                // Generation Details Card
                GlassCard(contentPadding = PaddingValues(16.dp)) {
                    Text("Generation Details", style = MaterialTheme.typography.titleSmall, color = LufashColors.InkPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StatusBadge(text = job.providerName, tone = BadgeTone.Info)
                        StatusBadge(text = job.modelName, tone = BadgeTone.Neutral)
                        if (actualDurationLabel.isNotBlank()) {
                            StatusBadge(text = actualDurationLabel, tone = BadgeTone.Success)
                        } else {
                            job.durationSeconds?.let { StatusBadge(text = "${it}s", tone = BadgeTone.Neutral) }
                        }
                        if (job.resolution.isNotBlank()) StatusBadge(text = job.resolution, tone = BadgeTone.Neutral)
                        if (job.aspectRatio.isNotBlank()) StatusBadge(text = job.aspectRatio, tone = BadgeTone.Neutral)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = LufashColors.SlateBorder)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("PROMPT", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(job.prompt, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Date: ${formatFilmTimestamp(job.createdAtMillis)}${if (job.remoteJobId.isNotBlank()) " · Job: ${job.remoteJobId}" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.InkMuted,
                    )
                }
            }
        }
    }
}

@Composable
fun FilmStudioLibraryScreen(
    state: FilmStudioUiState,
    viewModel: FilmStudioViewModel,
    onBack: () -> Unit,
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Saved Projects, 1 = Job History, 2 = Downloads

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.back_content_description),
                modifier = Modifier.testTag("film_lib_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Project Library", style = MaterialTheme.typography.titleMedium, color = LufashColors.InkPrimary)
                Text("Saved videos, prompts, history & downloads", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 700.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassChipPill(
                    label = "Projects (${state.projectLibrary.size})",
                    active = activeTab == 0,
                    onClick = { activeTab = 0 },
                    modifier = Modifier.weight(1f),
                )
                GlassChipPill(
                    label = "History (${state.jobsHistory.size})",
                    active = activeTab == 1,
                    onClick = { activeTab = 1 },
                    modifier = Modifier.weight(1f),
                )
                GlassChipPill(
                    label = "Downloads (${state.downloadHistory.size})",
                    active = activeTab == 2,
                    onClick = { activeTab = 2 },
                    modifier = Modifier.weight(1f),
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 700.dp)
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (activeTab) {
                    0 -> {
                        if (state.projectLibrary.isEmpty()) {
                            item {
                                EmptyLibraryCard(
                                    icon = Icons.Filled.VideoLibrary,
                                    message = "No saved Film Studio projects yet. Generate a real video and tap Save to Library.",
                                )
                            }
                        } else {
                            items(state.projectLibrary, key = { it.id }) { proj ->
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.openProjectItemInPlayer(proj) },
                                    contentPadding = PaddingValues(14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        val firstThumb = proj.referenceImageUris.firstOrNull()
                                        if (firstThumb != null) {
                                            LocalUriImage(
                                                uriString = firstThumb,
                                                contentDescription = proj.title,
                                                modifier = Modifier
                                                    .size(54.dp)
                                                    .clip(RoundedCornerShape(12.dp)),
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(54.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(LufashColors.AccentContainer),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(Icons.Filled.PlayArrow, contentDescription = "Open video", tint = LufashColors.AccentViolet)
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = proj.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = LufashColors.InkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${proj.providerName} · ${proj.modelName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = LufashColors.InkMuted,
                                            )
                                            Text(
                                                text = formatFilmTimestamp(proj.savedAtMillis),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = LufashColors.InkMuted,
                                            )
                                        }
                                        IconButton(onClick = { viewModel.deleteProjectItem(proj.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete project", tint = LufashColors.StatusError)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = proj.prompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LufashColors.InkSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        if (state.jobsHistory.isEmpty()) {
                            item {
                                EmptyLibraryCard(
                                    icon = Icons.Filled.History,
                                    message = "No generation requests recorded yet.",
                                )
                            }
                        } else {
                            items(state.jobsHistory, key = { it.localId }) { job ->
                                GlassCard(contentPadding = PaddingValues(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(job.modelName, style = MaterialTheme.typography.labelLarge, color = LufashColors.InkPrimary)
                                        StatusBadge(text = job.status.name, tone = BadgeTone.Info)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = job.prompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LufashColors.InkSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${job.providerName} · ${formatFilmTimestamp(job.createdAtMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LufashColors.InkMuted,
                                    )
                                    if (job.errorMessage.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(job.errorMessage, style = MaterialTheme.typography.bodySmall, color = LufashColors.StatusError)
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        if (state.downloadHistory.isEmpty()) {
                            item {
                                EmptyLibraryCard(
                                    icon = Icons.Filled.Download,
                                    message = "No downloaded videos recorded yet.",
                                )
                            }
                        } else {
                            items(state.downloadHistory, key = { it.id }) { dl ->
                                GlassCard(contentPadding = PaddingValues(14.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(Icons.Filled.Download, contentDescription = null, tint = LufashColors.AccentViolet)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(dl.fileName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = LufashColors.InkPrimary)
                                            Text("${dl.modelName} · ${formatFilmTimestamp(dl.downloadedAtMillis)}", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
) {
    GlassCard(contentPadding = PaddingValues(24.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(LufashColors.AccentContainer)
                    .border(1.dp, LufashColors.AccentBorderViolet, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = LufashColors.AccentViolet, modifier = Modifier.size(26.dp))
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.InkSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun formatMediaDurationMs(durationMs: Int): String {
    val totalSeconds = (durationMs / 1000).coerceAtLeast(0)
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return if (mins > 0) "${mins}m ${secs.toString().padStart(2, '0')}s" else "${secs}s"
}
