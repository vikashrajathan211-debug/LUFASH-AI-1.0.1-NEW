package com.lufash.ai.filmstudio.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lufash.ai.R
import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.filmstudio.model.FilmStudioImageItem
import com.lufash.ai.filmstudio.model.FilmStudioSubRoute
import com.lufash.ai.filmstudio.model.FilmStudioUiState
import com.lufash.ai.filmstudio.notifications.VideoNotificationHelper
import com.lufash.ai.filmstudio.viewmodel.FilmStudioViewModel
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.DisconnectConfirmDialog
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassChipPill
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.LocalUriImage
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilmStudioWorkspaceScreen(
    state: FilmStudioUiState,
    viewModel: FilmStudioViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val selectedModel = state.selectedModel
    val maxRefs = selectedModel?.maxReferenceImages ?: 0
    val liveTickMillis by viewModel.liveTickMillis.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var notifGranted by remember { mutableStateOf(VideoNotificationHelper.hasNotificationPermission(context)) }
    val requestNotifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notifGranted = granted
        viewModel.showToast(
            if (granted) "Completion notifications enabled."
            else "Notifications denied — you can enable them in Android Settings.",
        )
    }

    val pickFirstFrame = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setFirstFrame(uri)
    }
    val pickLastFrame = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setLastFrame(uri)
    }
    val pickMultipleRefs = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = maxRefs.coerceIn(2, 10))
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addReferenceImages(uris)
    }
    val pickSingleRef = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.addReferenceImages(listOf(uri))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Bar with Back, Project Library, Settings, and permanent Connection Icon
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.back_content_description),
                modifier = Modifier.testTag("film_ws_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.film_studio_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LufashColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.connection?.providerName ?: "No Provider",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            GlassIconChipButton(
                onClick = { viewModel.openSubRoute(FilmStudioSubRoute.LIBRARY) },
                contentDescription = "Film Studio Project Library",
                tint = LufashColors.AccentBlue,
                modifier = Modifier.testTag("film_open_library_button"),
            ) {
                Icon(Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            GlassIconChipButton(
                onClick = onOpenSettings,
                contentDescription = stringResource(R.string.mobile_engine_settings),
                tint = LufashColors.InkSecondary,
                modifier = Modifier.testTag("film_open_settings_button"),
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            ConnectionStatusIconButton(
                health = state.connection?.health ?: ConnectionHealth.DISCONNECTED,
                onClick = { viewModel.toggleConnectionSheet(true) },
            )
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
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Live Multi-Job Processing Monitor (real-time timers, progress, cancel & retry)
                LiveProcessingPanel(
                    jobs = state.liveJobs,
                    liveTickMillis = liveTickMillis,
                    onCancelJob = { viewModel.cancelLiveJob(it) },
                    onResumePolling = { viewModel.resumeJobPolling(it) },
                    onOpenCompleted = { viewModel.openCompletedLiveJob(it) },
                    onDismissJob = { viewModel.dismissLiveJob(it) },
                )

                // Show active connected execution badge if present (no API/MCP warning cards)
                if (state.websiteRecord != null) {
                    val session = state.authorizedSession
                    if (state.hasAuthorizedExecutionSession && session != null) {
                        val creditsText = session.remainingCredits?.let { " · $it credits" }.orEmpty()
                        val resText = if (session.resolutionLimit.isNotBlank()) " · max ${session.resolutionLimit}" else ""
                        GlassCard(variant = GlassCardVariant.Active, contentPadding = PaddingValues(14.dp)) {
                            Text(
                                text = "Connected to ${state.websiteRecord.websiteName} (${session.planName}$creditsText$resText).",
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.StatusSuccess,
                            )
                        }
                    }
                }

                if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    GlassCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = LufashColors.AccentCyan, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Get notified when videos finish or fail in background.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            GlassGradientButton(
                                onClick = { requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                variant = GlassButtonVariant.Subtle,
                                minHeight = 48.dp,
                                modifier = Modifier.testTag("enable_notifications_button"),
                            ) {
                                Text("Enable")
                            }
                        }
                    }
                }

                // 6. DISCOVERED AI VIDEO MODELS + Rescan Models action
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        SectionHeader(
                            title = "DISCOVERED AI VIDEO MODELS",
                            subtitle = if (state.hasAuthorizedExecutionSession) "${state.models.size} authorized" else "${state.models.size} from public spec",
                        )
                    }
                    GlassGradientButton(
                        onClick = { viewModel.rescanModels() },
                        enabled = !state.isScanning && !state.isAuthorizingSession,
                        variant = GlassButtonVariant.Subtle,
                        minHeight = 48.dp,
                        modifier = Modifier.testTag("workspace_rescan_models_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text("Rescan", maxLines = 1)
                    }
                }
                if (state.models.isEmpty()) {
                    GlassCard(variant = GlassCardVariant.Warning) {
                        Text(
                            text = "No public video model specifications were exposed during the scan. Recreated interface modules are listed on the Website Scanner report screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.StatusWarning,
                        )
                    }
                } else {
                    if (state.modelCategories.size > 2) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            state.modelCategories.forEach { category ->
                                GlassChipPill(
                                    label = category,
                                    active = state.selectedModelCategory == category,
                                    onClick = { viewModel.selectModelCategory(category) },
                                    modifier = Modifier.testTag("model_cat_$category"),
                                )
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.filteredModels.forEach { model ->
                            FilmStudioModelCard(
                                model = model,
                                selected = model.id == selectedModel?.id,
                                onSelect = { viewModel.selectModel(model.id) },
                            )
                        }
                    }
                }

                if (selectedModel != null) {
                    if (!selectedModel.featureInfoAvailable) {
                        GlassCard(
                            variant = GlassCardVariant.Warning,
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.testTag("workspace_feature_unavailable_card"),
                        ) {
                            Text(
                                text = "Feature information unavailable",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.StatusWarning,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = selectedModel.inspectionLimitation.ifBlank {
                                    "Public scanning could not verify duration, resolution, aspect ratio, or image upload settings for ${selectedModel.name}."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                            )
                        }
                    }

                    // 7. UPLOAD REFERENCE IMAGES (dynamically gated by selectedModel capabilities)
                    if (selectedModel.maxReferenceImages > 0 || selectedModel.supportsFirstFrame || selectedModel.supportsLastFrame) {
                        SectionHeader(
                            title = "UPLOAD REFERENCE IMAGES",
                            subtitle = if (selectedModel.maxReferenceImages > 0) "Max ${selectedModel.maxReferenceImages} for ${selectedModel.name}" else "Keyframes only",
                        )
                        GlassCard(contentPadding = PaddingValues(16.dp)) {
                            if (selectedModel.supportsFirstFrame || selectedModel.supportsLastFrame) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (selectedModel.supportsFirstFrame) {
                                        FrameUploadSlot(
                                            label = "First Frame",
                                            item = state.firstFrame,
                                            onPick = { pickFirstFrame.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                            onClear = { viewModel.clearFirstFrame() },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("film_first_frame_slot"),
                                        )
                                    }
                                    if (selectedModel.supportsLastFrame) {
                                        FrameUploadSlot(
                                            label = "Last Frame",
                                            item = state.lastFrame,
                                            onPick = { pickLastFrame.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                            onClear = { viewModel.clearLastFrame() },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("film_last_frame_slot"),
                                        )
                                    }
                                }
                            }

                            if (selectedModel.maxReferenceImages > 0) {
                                if (selectedModel.supportsFirstFrame || selectedModel.supportsLastFrame) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Reference Images (${state.referenceImages.size}/${selectedModel.maxReferenceImages})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = LufashColors.InkPrimary,
                                    )
                                    GlassGradientButton(
                                        onClick = {
                                            val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            if (selectedModel.maxReferenceImages > 1) pickMultipleRefs.launch(req) else pickSingleRef.launch(req)
                                        },
                                        enabled = state.referenceImages.size < selectedModel.maxReferenceImages,
                                        variant = GlassButtonVariant.Subtle,
                                        modifier = Modifier.testTag("film_add_ref_button"),
                                    ) {
                                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("Add")
                                    }
                                }

                                if (state.referenceImages.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        state.referenceImages.forEachIndexed { idx, img ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(LufashColors.GlassCool)
                                                    .border(1.dp, LufashColors.SlateBorder, RoundedCornerShape(12.dp))
                                                    .padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                LocalUriImage(
                                                    uriString = img.uriString,
                                                    contentDescription = img.displayName,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(RoundedCornerShape(10.dp)),
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "#${idx + 1} · ${img.displayName}",
                                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                                        color = LufashColors.InkPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { viewModel.moveReferenceImage(idx, -1) },
                                                    enabled = idx > 0,
                                                ) {
                                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Move earlier")
                                                }
                                                IconButton(
                                                    onClick = { viewModel.moveReferenceImage(idx, 1) },
                                                    enabled = idx < state.referenceImages.lastIndex,
                                                ) {
                                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Move later")
                                                }
                                                IconButton(onClick = { viewModel.removeReferenceImage(img.id) }) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "Remove image", tint = LufashColors.StatusError)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 8. PROMPT WRITING SECTION
                    SectionHeader("DESCRIBE YOUR VIDEO", "Cinematic Prompt")
                    GlassCard(contentPadding = PaddingValues(16.dp)) {
                        OutlinedTextField(
                            value = state.mainPrompt,
                            onValueChange = { viewModel.updatePrompt(it) },
                            label = { Text("Main Prompt") },
                            placeholder = { Text("Describe the shot, lighting, subject, mood, and story...") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("film_prompt_input"),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = state.sceneDescription,
                            onValueChange = { viewModel.updateSceneDescription(it) },
                            label = { Text("Character / Scene Description (optional)") },
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = state.cameraMovement,
                            onValueChange = { viewModel.updateCameraMovement(it) },
                            label = { Text("Camera Movement (optional)") },
                            placeholder = { Text("Slow dolly push-in, handheld tracking, crane reveal") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = state.actionDescription,
                            onValueChange = { viewModel.updateActionDescription(it) },
                            label = { Text("Action & Motion Description (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (selectedModel.supportsNegativePrompt) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = state.negativePrompt,
                                onValueChange = { viewModel.updateNegativePrompt(it) },
                                label = { Text("Negative Prompt") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("film_negative_prompt_input"),
                            )
                        }
                        if (selectedModel.supportsSeed) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = state.seedInput,
                                onValueChange = { viewModel.updateSeed(it) },
                                label = { Text("Seed (optional)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("film_seed_input"),
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        GlassGradientButton(
                            onClick = { viewModel.clearPrompt() },
                            variant = GlassButtonVariant.Subtle,
                            modifier = Modifier.testTag("film_clear_prompt_button"),
                        ) {
                            Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Clear Prompt Fields")
                        }
                    }

                    // 9. VIDEO DURATION / TIMELINE (strictly model-reported options)
                    if (selectedModel.supportedDurationsSeconds.isNotEmpty()) {
                        SectionHeader("VIDEO DURATION / TIMELINE", "Reported by ${selectedModel.name}")
                        GlassCard(contentPadding = PaddingValues(14.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                selectedModel.supportedDurationsSeconds.forEach { sec ->
                                    GlassChipPill(
                                        label = "$sec Seconds",
                                        active = state.selectedDuration == sec,
                                        onClick = { viewModel.selectDuration(sec) },
                                        modifier = Modifier.testTag("film_duration_$sec"),
                                    )
                                }
                            }
                        }
                    }

                    // 10. VIDEO QUALITY & SETTINGS (strictly model-reported options)
                    val hasAnyQualitySetting = selectedModel.supportedResolutions.isNotEmpty() ||
                        selectedModel.supportedAspectRatios.isNotEmpty() ||
                        selectedModel.supportedFps.isNotEmpty() ||
                        selectedModel.supportedOutputFormats.isNotEmpty() ||
                        (selectedModel.supportsTextToVideo && selectedModel.supportsImageToVideo)

                    if (hasAnyQualitySetting) {
                        SectionHeader("VIDEO QUALITY", "Dynamic model schema")
                        GlassCard(contentPadding = PaddingValues(14.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (selectedModel.supportsTextToVideo && selectedModel.supportsImageToVideo) {
                                    Text("GENERATION MODE", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GlassChipPill(
                                            label = "Text to Video",
                                            active = state.generationMode == "TEXT_TO_VIDEO",
                                            onClick = { viewModel.setGenerationMode("TEXT_TO_VIDEO") },
                                        )
                                        GlassChipPill(
                                            label = "Image to Video",
                                            active = state.generationMode == "IMAGE_TO_VIDEO",
                                            onClick = { viewModel.setGenerationMode("IMAGE_TO_VIDEO") },
                                        )
                                    }
                                }
                                if (selectedModel.supportedResolutions.isNotEmpty()) {
                                    Text("RESOLUTION", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        selectedModel.supportedResolutions.forEach { res ->
                                            GlassChipPill(
                                                label = res,
                                                active = state.selectedResolution == res,
                                                onClick = { viewModel.selectResolution(res) },
                                            )
                                        }
                                    }
                                }
                                if (selectedModel.supportedAspectRatios.isNotEmpty()) {
                                    Text("ASPECT RATIO", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        selectedModel.supportedAspectRatios.forEach { ratio ->
                                            GlassChipPill(
                                                label = ratio,
                                                active = state.selectedAspectRatio == ratio,
                                                onClick = { viewModel.selectAspectRatio(ratio) },
                                            )
                                        }
                                    }
                                }
                                if (selectedModel.supportedFps.isNotEmpty()) {
                                    Text("FPS", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        selectedModel.supportedFps.forEach { fps ->
                                            GlassChipPill(
                                                label = "$fps FPS",
                                                active = state.selectedFps == fps,
                                                onClick = { viewModel.selectFps(fps) },
                                            )
                                        }
                                    }
                                }
                                if (selectedModel.supportedOutputFormats.isNotEmpty()) {
                                    Text("OUTPUT FORMAT", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        selectedModel.supportedOutputFormats.forEach { fmt ->
                                            GlassChipPill(
                                                label = fmt.uppercase(),
                                                active = state.selectedOutputFormat == fmt,
                                                onClick = { viewModel.selectOutputFormat(fmt) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!state.generationError.isNullOrBlank()) {
                        GlassCard(variant = GlassCardVariant.Error, contentPadding = PaddingValues(14.dp)) {
                            Text(
                                text = state.generationError,
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.StatusError,
                            )
                        }
                    }

                    // 11. GENERATE CINEMATIC VIDEO BUTTON
                    GlassGradientButton(
                        onClick = { viewModel.generateCinematicVideo() },
                        enabled = true,
                        fullWidth = true,
                        minHeight = 54.dp,
                        cornerRadius = 16.dp,
                        modifier = Modifier.testTag("film_generate_button"),
                    ) {
                        Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text(
                            text = "GENERATE CINEMATIC VIDEO",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }

    var showDisconnectConfirm by remember { mutableStateOf(false) }

    if (state.showConnectionSheet) {
        ConnectionManagementModal(
            connection = state.connection,
            connectedUsername = state.websiteRecord?.username.orEmpty(),
            integrationMode = state.websiteRecord?.integrationMethod?.label.orEmpty(),
            onDismiss = { viewModel.toggleConnectionSheet(false) },
            onReconnect = { viewModel.rescanWebsite() },
            onOpenWebsite = if (state.websiteRecord != null) {
                { viewModel.openNativeStudioOrConnection() }
            } else null,
            onChangeWebsite = { viewModel.openChangeWebsite() },
            onDisconnect = {
                viewModel.toggleConnectionSheet(false)
                showDisconnectConfirm = true
            },
        )
    }

    if (showDisconnectConfirm) {
        val provider = state.connection?.providerName ?: "Provider"
        DisconnectConfirmDialog(
            targetName = provider,
            detailText = "Disconnecting will remove the saved website scan profile for $provider. Your saved projects, downloads, and reference images stay safe.",
            onConfirm = {
                showDisconnectConfirm = false
                viewModel.disconnect()
            },
            onDismiss = { showDisconnectConfirm = false },
        )
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = LufashColors.InkPrimary,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = LufashColors.InkMuted,
        )
    }
}

@Composable
private fun FrameUploadSlot(
    label: String,
    item: FilmStudioImageItem?,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(LufashColors.GlassCool)
            .border(1.dp, LufashColors.AccentBorderIndigo, RoundedCornerShape(14.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkPrimary)
        if (item != null) {
            LocalUriImage(
                uriString = item.uriString,
                contentDescription = label,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
            GlassGradientButton(onClick = onClear, variant = GlassButtonVariant.Subtle, fullWidth = true) {
                Text("Remove")
            }
        } else {
            GlassGradientButton(onClick = onPick, variant = GlassButtonVariant.Subtle, fullWidth = true) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("Upload")
            }
        }
    }
}
