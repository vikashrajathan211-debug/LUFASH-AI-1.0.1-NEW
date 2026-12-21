package com.lufash.ai.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.R
import com.lufash.ai.data.CinemaGearCatalog
import com.lufash.ai.data.LufashDirector
import com.lufash.ai.data.VideoModels
import com.lufash.ai.model.GenerationModeId
import com.lufash.ai.model.GenerationUiState
import com.lufash.ai.model.VideoAspectRatio
import com.lufash.ai.model.VideoResolution
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.CinemaModeSection
import com.lufash.ai.ui.components.EngineDropdown
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassChipPill
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassLogoHalo
import com.lufash.ai.ui.components.GlassModal
import com.lufash.ai.filmstudio.ui.FilmStudioLaunchCard
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.LiquidGenerationCard
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors
import com.lufash.ai.viewmodel.StudioUiState
import com.lufash.ai.viewmodel.StudioViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    onOpenCreations: () -> Unit,
    onOpenLocalModels: () -> Unit,
    onOpenDeviceCompatibility: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenFilmStudio: () -> Unit = {},
) {
    var showDirectorPlan by remember { mutableStateOf(false) }
    var showPreflightModal by remember { mutableStateOf(false) }

    val pickFirstFrame = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setFirstFrame(uri)
    }
    val pickLastFrame = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setLastFrame(uri)
    }
    val pickRefImages = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(VideoModels.MAX_REFERENCE_IMAGES)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addReferenceImages(uris)
    }
    val pickVideoForVerify = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.verifyLocalVideo(uri)
    }

    val localModel = VideoModels.findLocalModel(state.activeLocalModelId)
    val modeMeta = VideoModels.getModeMeta(state.activeMode)
    val draft = state.activeDraft
    val isGenerating = state.generationState is GenerationUiState.Generating
    val selectedLens = CinemaGearCatalog.findLens(state.cinemaConfig.lensId)
    val selectedCam = CinemaGearCatalog.findCamera(state.cinemaConfig.cameraId)
    val visibleModes = remember(localModel.supportedModes) {
        VideoModels.GENERATION_MODES.filter { it.id in localModel.supportedModes }
    }
    val activeProfileSpec = VideoModels.PERFORMANCE_PROFILES.firstOrNull { it.id == state.performanceProfile }
        ?: VideoModels.PERFORMANCE_PROFILES[1]

    val directorPlan = remember(
        draft.prompt,
        draft.negativePrompt,
        draft.referenceImages,
        state.activeMode,
        state.durationSeconds,
        state.aspectRatio,
        state.resolution,
        state.cinemaConfig.enabled,
        state.cinemaConfig.focalMm,
        selectedCam,
    ) {
        LufashDirector.buildPlan(
            prompt = draft.prompt,
            mode = state.activeMode,
            durationSeconds = state.durationSeconds,
            aspectRatio = state.aspectRatio,
            resolution = state.resolution,
            cinemaMode = state.cinemaConfig.enabled,
            lensMm = state.cinemaConfig.focalMm,
            cameraLabel = "${selectedCam.brand} ${selectedCam.model}",
            referenceImages = draft.referenceImages,
            negativePrompt = draft.negativePrompt,
        )
    }

    val canGenerate = !isGenerating &&
        !(state.activeMode == GenerationModeId.TEXT_TO_VIDEO && draft.prompt.trim().length < 3) &&
        !(modeMeta.requiresFirstFrame && draft.firstFrameUri == null) &&
        !(modeMeta.requiresLastFrame && draft.lastFrameUri == null) &&
        !(modeMeta.requiresReferenceImages && draft.referenceImages.isEmpty())

    Column(modifier = Modifier.fillMaxSize()) {
        // Sticky Frosted Top Bar
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassLogoHalo(size = 36.dp, spin = isGenerating)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.studio_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LufashColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${viewModel.formatShortGuestId(state.guestId)} · ${stringResource(R.string.zero_server_subtitle)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                GlassIconChipButton(
                    onClick = onOpenCreations,
                    contentDescription = stringResource(R.string.my_creations),
                    tint = LufashColors.AccentViolet,
                    modifier = Modifier.testTag("nav_creations_button"),
                ) {
                    Icon(Icons.Filled.Collections, contentDescription = null, modifier = Modifier.size(19.dp))
                }
                if (state.creations.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 4.dp)
                            .clip(CircleShape)
                            .background(LufashColors.AccentViolet)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = state.creations.size.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = LufashColors.GlassWhite,
                        )
                    }
                }
            }
            GlassIconChipButton(
                onClick = onOpenLocalModels,
                contentDescription = stringResource(R.string.local_model_manager),
                tint = LufashColors.AccentBlue,
                modifier = Modifier.testTag("nav_models_button"),
            ) {
                Icon(Icons.Filled.Storage, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            GlassIconChipButton(
                onClick = onOpenProfile,
                contentDescription = stringResource(R.string.mobile_engine_settings),
                tint = LufashColors.InkSecondary,
                modifier = Modifier.testTag("nav_settings_button"),
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            GlassIconChipButton(
                onClick = onOpenLogin,
                contentDescription = "Account Options",
                tint = LufashColors.AccentViolet,
                modifier = Modifier.testTag("nav_login_button"),
            ) {
                Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(19.dp))
            }
        }

        // Main Scrollable Workspace
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Background Running Stage Card
                val genState = state.generationState
                if (genState is GenerationUiState.Generating && state.isBackgrounded) {
                    LiquidGenerationCard(
                        statusLabel = genState.statusMessage,
                        stage = genState.stage,
                        jobId = genState.jobId,
                        startedAtMillis = genState.startedAtMillis,
                        connectionWarning = genState.connectionWarning,
                        onExpand = { viewModel.expandGeneration() },
                        onCancel = { viewModel.cancelGeneration() },
                    )
                }

                // Saved Checkpoint Recovery Banner
                val cp = state.lastCheckpoint
                if (cp != null && !isGenerating) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    StatusBadge(text = "SAVED TASK", tone = BadgeTone.Info)
                                    Text(
                                        text = "Previous ${if (cp.mode == GenerationModeId.IMAGE_TO_VIDEO) "I2V" else "T2V"} settings saved",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = LufashColors.InkPrimary,
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = cp.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.InkSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            GlassIconChipButton(
                                onClick = { viewModel.dismissCheckpoint() },
                                contentDescription = "Dismiss saved task",
                                tint = LufashColors.InkMuted,
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        GlassGradientButton(
                            onClick = { viewModel.restoreCheckpoint(cp) },
                            variant = GlassButtonVariant.Subtle,
                            modifier = Modifier.testTag("restore_checkpoint_button"),
                        ) {
                            Text("Restore Saved Settings")
                        }
                    }
                }

                // Locked Mobile-Only Engine Dropdown
                EngineDropdown(
                    selectedModelId = state.selectedEngineId,
                    compatibilityBadgeLabel = if (state.compatibilityReport?.vulkanSupported == true) "RUNTIME MISSING" else "NO LOCAL RUNTIME",
                    onSelectModel = {},
                    onDisabledServerTapped = {
                        viewModel.showToast("Server Engine is disabled during the Mobile-Only phase.")
                    },
                )

                // New Full-Screen Film Studio Entry Card (below existing versions)
                FilmStudioLaunchCard(onClick = onOpenFilmStudio)

                // Hardware, Battery/Thermal & Performance Profile Card
                val report = state.compatibilityReport
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(LufashColors.StatusWarningBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Memory, contentDescription = null, tint = LufashColors.StatusWarning, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = report?.verdictLabel ?: "Scanning local hardware…",
                                style = MaterialTheme.typography.titleSmall,
                                color = LufashColors.InkPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Target model: ${localModel.displayName} · ${localModel.format}. Server Engine is disabled in this phase.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassGradientButton(
                            onClick = onOpenDeviceCompatibility,
                            variant = GlassButtonVariant.Subtle,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_compatibility_button"),
                        ) {
                            Text("Compatibility")
                        }
                        GlassGradientButton(
                            onClick = onOpenLocalModels,
                            variant = GlassButtonVariant.Subtle,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_model_manager_button"),
                        ) {
                            Text("Model Manager", color = LufashColors.AccentViolet)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = LufashColors.IndigoHairline)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Hardware Metrics Grid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HardwareStatTile(
                            label = "CPU CORES",
                            value = report?.cpuCores?.let { "$it logical" } ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                        HardwareStatTile(
                            label = "PHYSICAL RAM",
                            value = VideoModels.formatBytes(report?.totalRamBytes),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HardwareStatTile(
                            label = "BATTERY",
                            value = report?.thermalBattery?.let { tb ->
                                if (tb.batteryApiSupported && tb.batteryLevelPercent != null) {
                                    "${tb.batteryLevelPercent}%${if (tb.isCharging == true) " ⚡" else ""}"
                                } else {
                                    "N/A"
                                }
                            } ?: "—",
                            icon = Icons.Filled.BatteryChargingFull,
                            modifier = Modifier.weight(1f),
                        )
                        HardwareStatTile(
                            label = "THERMAL",
                            value = report?.thermalBattery?.thermalStateLabel?.substringBefore(" ") ?: "—",
                            icon = Icons.Filled.Thermostat,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    val batWarn = report?.thermalBattery?.warning
                    if (!batWarn.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = batWarn,
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.StatusWarning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(LufashColors.StatusWarningBg)
                                .padding(10.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = LufashColors.IndigoHairline)
                    Spacer(modifier = Modifier.height(10.dp))

                    Text("PERFORMANCE PROFILE", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoModels.PERFORMANCE_PROFILES.forEach { p ->
                            GlassChipPill(
                                label = p.label,
                                active = state.performanceProfile == p.id,
                                onClick = { viewModel.changeProfile(p.id) },
                                modifier = Modifier.testTag("profile_chip_${p.id.name.lowercase()}"),
                            )
                        }
                    }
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
                            modifier = Modifier.testTag("long_gen_checkbox"),
                        )
                        Text(
                            text = "Long Generation Mode (60–90 min safe)",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LufashColors.InkPrimary,
                        )
                    }
                    Text(
                        text = activeProfileSpec.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkMuted,
                    )
                }

                // Active Generation Mode Card
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusBadge(text = modeMeta.badge, tone = BadgeTone.Info)
                        Text(
                            text = modeMeta.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = LufashColors.InkPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = modeMeta.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LufashColors.InkSecondary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MiniSpecTag("24 FPS")
                        MiniSpecTag("${state.durationSeconds}s")
                        MiniSpecTag(state.aspectRatio.label)
                        MiniSpecTag(state.resolution.label)
                    }

                    if (modeMeta.supportsFirstFrame || modeMeta.supportsLastFrame || modeMeta.supportsReferenceImages) {
                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = LufashColors.IndigoHairline)
                        Spacer(modifier = Modifier.height(14.dp))
                        ReferenceMediaSlots(
                            modeMeta = modeMeta,
                            draft = draft,
                            onPickFirstFrame = {
                                pickFirstFrame.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onClearFirstFrame = { viewModel.clearFirstFrame() },
                            onPickLastFrame = {
                                pickLastFrame.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onClearLastFrame = { viewModel.clearLastFrame() },
                            onPickReferenceImages = {
                                pickRefImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onRemoveReferenceImage = { viewModel.removeReferenceImage(it) },
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = LufashColors.AccentViolet, modifier = Modifier.size(16.dp))
                            Text(
                                text = if (state.activeMode == GenerationModeId.IMAGE_TO_VIDEO) "Motion & Scene Prompt" else "Scene Prompt",
                                style = MaterialTheme.typography.titleSmall,
                                color = LufashColors.InkPrimary,
                            )
                        }
                        Text(
                            text = "${draft.prompt.length} / 2000",
                            style = MaterialTheme.typography.labelSmall,
                            color = LufashColors.InkMuted,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = draft.prompt,
                        onValueChange = { next ->
                            if (next.length <= 2000) viewModel.updateDraft { it.copy(prompt = next) }
                        },
                        placeholder = {
                            Text(
                                "Describe environment, subject appearance, clothing, expressions, movements, camera angle, and lighting…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LufashColors.InkMuted,
                            )
                        },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = LufashColors.GlassWhite,
                            unfocusedContainerColor = LufashColors.GlassWhite.copy(alpha = 0.85f),
                            focusedBorderColor = LufashColors.AccentViolet,
                            unfocusedBorderColor = LufashColors.AccentBorderIndigo,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_prompt_input"),
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "NEGATIVE PROMPT / CONTINUITY GUARDRAILS (OPTIONAL)",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.InkMuted,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = draft.negativePrompt,
                        onValueChange = { next ->
                            if (next.length <= 500) viewModel.updateDraft { it.copy(negativePrompt = next) }
                        },
                        placeholder = {
                            Text(
                                "e.g., extra characters, deformed hands, flickering clothes",
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkMuted,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = LufashColors.GlassWhite,
                            unfocusedContainerColor = LufashColors.GlassWhite.copy(alpha = 0.85f),
                            focusedBorderColor = LufashColors.AccentViolet,
                            unfocusedBorderColor = LufashColors.AccentBorderIndigo,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_negative_input"),
                    )

                    if (draft.prompt.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        DirectorPlanCard(
                            plan = directorPlan,
                            expanded = showDirectorPlan,
                            onToggle = { showDirectorPlan = !showDirectorPlan },
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = LufashColors.IndigoHairline)
                    Spacer(modifier = Modifier.height(12.dp))

                    // Output Settings: Duration / Aspect Ratio / Resolution
                    SettingChipRow(
                        label = "DURATION",
                        icon = Icons.Filled.Schedule,
                    ) {
                        VideoModels.ALL_DURATION_CHOICES.forEach { sec ->
                            val supported = sec in localModel.supportedDurations
                            GlassChipPill(
                                label = "${sec}s",
                                active = state.durationSeconds == sec,
                                enabled = supported,
                                onClick = { viewModel.changeDuration(sec) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingChipRow(
                        label = "ASPECT RATIO",
                        icon = Icons.Filled.AspectRatio,
                    ) {
                        VideoAspectRatio.entries.forEach { ratio ->
                            GlassChipPill(
                                label = ratio.label,
                                active = state.aspectRatio == ratio,
                                onClick = { viewModel.changeAspectRatio(ratio) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingChipRow(
                        label = "RESOLUTION",
                        icon = Icons.Filled.Movie,
                    ) {
                        listOf(VideoResolution.RES_480P, VideoResolution.RES_720P, VideoResolution.RES_1080P).forEach { res ->
                            val supported = res in localModel.supportedResolutions
                            GlassChipPill(
                                label = res.label,
                                active = state.resolution == res,
                                enabled = supported,
                                onClick = { viewModel.changeResolution(res) },
                            )
                        }
                    }
                }

                // Cinema Mode Section
                CinemaModeSection(
                    config = state.cinemaConfig,
                    onChange = { viewModel.updateCinemaConfig(it) },
                )

                // Local MP4 Export Verifier
                LocalMp4VerifierCard(
                    durationSeconds = state.durationSeconds,
                    verifying = state.verifyingMp4,
                    result = state.mp4VerificationResult,
                    onPickVideo = {
                        pickVideoForVerify.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                )

                // Honest Runtime Blocker Banner
                if (genState is GenerationUiState.ConfigRequired) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        variant = GlassCardVariant.Warning,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(Icons.Filled.Security, contentDescription = null, tint = LufashColors.StatusWarning)
                                Column {
                                    Text(genState.title, style = MaterialTheme.typography.titleSmall, color = LufashColors.StatusWarning)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(genState.guidance, style = MaterialTheme.typography.bodySmall, color = LufashColors.InkPrimary)
                                }
                            }
                            GlassIconChipButton(
                                onClick = { viewModel.dismissGenerationState() },
                                contentDescription = "Dismiss notice",
                                tint = LufashColors.InkSecondary,
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlassGradientButton(
                                onClick = onOpenLocalModels,
                                variant = GlassButtonVariant.Subtle,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Model Manager", maxLines = 1)
                            }
                            GlassGradientButton(
                                onClick = onOpenDeviceCompatibility,
                                variant = GlassButtonVariant.Subtle,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Full Device Scan", maxLines = 1)
                            }
                        }
                    }
                } else if (genState is GenerationUiState.Error) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        variant = GlassCardVariant.Error,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                genState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.StatusError,
                                modifier = Modifier.weight(1f),
                            )
                            GlassIconChipButton(
                                onClick = { viewModel.dismissGenerationState() },
                                contentDescription = "Dismiss error",
                                tint = LufashColors.InkSecondary,
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Primary Action Button
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GlassGradientButton(
                        onClick = { showPreflightModal = true },
                        variant = GlassButtonVariant.Admin,
                        enabled = canGenerate,
                        fullWidth = true,
                        minHeight = 54.dp,
                        cornerRadius = 16.dp,
                        modifier = Modifier.testTag("generate_button"),
                    ) {
                        if (isGenerating) {
                            Text("Running local device pipeline…")
                        } else {
                            Icon(Icons.Filled.Memory, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.run_local_check))
                        }
                    }
                    val rigPrefix = if (state.cinemaConfig.enabled) {
                        "${selectedCam.brand} ${selectedCam.model} + ${selectedLens.brand} ${selectedLens.model} (${state.cinemaConfig.focalMm}mm) · "
                    } else {
                        ""
                    }
                    Text(
                        text = "${rigPrefix}Mobile-Only · Zero server fallback · Zero fake slideshow output",
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkMuted,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        // Bottom Mode Bar — Shows ONLY Modes Supported by Active Local Model
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = LufashColors.GlassWhite.copy(alpha = 0.92f),
            shadowElevation = 6.dp,
        ) {
            Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
                HorizontalDivider(color = LufashColors.IndigoHairline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    visibleModes.forEach { mode ->
                        val active = state.activeMode == mode.id
                        val shape = RoundedCornerShape(14.dp)
                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(shape)
                                .background(if (active) LufashColors.AccentContainer else LufashColors.GlassWhite)
                                .border(
                                    if (active) 1.25.dp else 1.dp,
                                    if (active) LufashColors.AccentViolet.copy(alpha = 0.55f) else LufashColors.SlateBorder,
                                    shape,
                                )
                                .clickable { viewModel.selectMode(mode.id) }
                                .testTag("mode_tab_${mode.id.name.lowercase()}")
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = modeIcon(mode.id),
                                contentDescription = null,
                                tint = if (active) LufashColors.AccentViolet else LufashColors.InkSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = mode.shortTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) LufashColors.AccentViolet else LufashColors.InkPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPreflightModal) {
        GlassModal(
            title = "On-Device Runtime Preflight",
            subtitle = "LUFASH 1.0.0 — MOBILE DEVICE (NO SERVER)",
            onDismiss = { showPreflightModal = false },
        ) {
            Text(
                text = "Running the real 8-stage local pipeline will verify your device, battery, ${localModel.displayName} weight file, and local neural inference runtime.",
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.StatusWarning,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(LufashColors.StatusWarningBg)
                    .padding(12.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "No fake zoom animations, still-image slideshows, or server fallbacks will ever be substituted. If the required neural runtime or verified model weights are missing, the pipeline will halt honestly at Stage 4 and save your task settings locally.",
                style = MaterialTheme.typography.bodySmall,
                color = LufashColors.InkSecondary,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassGradientButton(
                    onClick = { showPreflightModal = false },
                    variant = GlassButtonVariant.Subtle,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel")
                }
                GlassGradientButton(
                    onClick = {
                        showPreflightModal = false
                        viewModel.startLocalPreflightPipeline()
                    },
                    variant = GlassButtonVariant.Admin,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_preflight_button"),
                ) {
                    Text("Start Preflight")
                }
            }
        }
    }
}

@Composable
private fun HardwareStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(LufashColors.GlassWhite.copy(alpha = 0.85f))
            .border(1.dp, LufashColors.SlateBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = LufashColors.InkMuted, modifier = Modifier.size(12.dp))
            }
            Text(label, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted, maxLines = 1)
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = LufashColors.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiniSpecTag(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = LufashColors.InkMuted,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(LufashColors.GlassWhite.copy(alpha = 0.9f))
            .border(1.dp, LufashColors.SlateBorder.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingChipRow(
    label: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = LufashColors.InkMuted, modifier = Modifier.size(13.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            content()
        }
    }
}

private fun modeIcon(mode: GenerationModeId): ImageVector = when (mode) {
    GenerationModeId.TEXT_TO_VIDEO -> Icons.Filled.TextFields
    GenerationModeId.IMAGE_TO_VIDEO -> Icons.Filled.Image
    GenerationModeId.REFERENCE_TO_VIDEO -> Icons.Filled.Layers
    GenerationModeId.FIRST_LAST_FRAME -> Icons.Filled.AspectRatio
    GenerationModeId.CHARACTER_REFERENCE -> Icons.Filled.Group
}
