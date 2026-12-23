package com.lufash.ai.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VideoCameraBack
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.graphics.Color
import com.google.firebase.auth.FirebaseUser
import com.lufash.ai.R
import com.lufash.ai.data.CinemaGearCatalog
import com.lufash.ai.data.CinemaMountCatalog
import com.lufash.ai.data.LocalStudioStore
import com.lufash.ai.filmstudio.model.ConnectionHealth
import com.lufash.ai.filmstudio.model.FilmStudioSubRoute
import com.lufash.ai.filmstudio.ui.ConnectionManagementModal
import com.lufash.ai.filmstudio.ui.LiveProcessingPanel
import com.lufash.ai.filmstudio.viewmodel.FilmStudioViewModel
import com.lufash.ai.ui.components.AccountCornerMenuButton
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.BubbleSoundKind
import com.lufash.ai.ui.components.CollapsibleCinemaCard
import com.lufash.ai.ui.components.ConnectionCornerMenuButton
import com.lufash.ai.ui.components.DisconnectConfirmDialog
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassLogoHalo
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.LocalBubbleFeedback
import com.lufash.ai.ui.components.LogoutConfirmDialog
import com.lufash.ai.ui.components.MainPlatformOption
import com.lufash.ai.ui.components.MainPlatformSelector
import com.lufash.ai.ui.components.OmniBubbleUploadFrame
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors
import com.lufash.ai.viewmodel.StudioViewModel

private enum class CleanStudioMode { TEXT_TO_VIDEO, OMNI_REFERENCE }

/**
 * Restored 10-Step Lufash AI Main Generation Screen with balanced normal-sized controls:
 * 1. Lufash AI Header
 * 2. Model Selector (arrow dropdown: Server, Mobile, Connect Website)
 * 3. Generation Mode (Text to Video / Omni Reference)
 * 4. Select Video Ratio
 * 5. Select Video Duration / Timer (5s / 8s / 10s)
 * 6. Select Video Quality
 * 7. Cinema Camera & Lens Settings (arrow dropdown preserving real product photos & mount checks)
 * 8. Omni Reference Image Upload (only in Omni Reference mode)
 * 9. Write Your Prompt (multiline + Clear Prompt only)
 * 10. Generate Video
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CleanMainStudioScreen(
    localStore: LocalStudioStore,
    studioViewModel: StudioViewModel,
    filmViewModel: FilmStudioViewModel,
    firebaseUser: FirebaseUser?,
    onTriggerGoogleSignIn: () -> Unit,
    onOpenWelcomeLogin: () -> Unit,
    onLogoutConfirmed: () -> Unit,
    onOpenDeviceCompatibility: () -> Unit,
    onOpenFilmStudioConnection: () -> Unit,
    onOpenFilmStudioLibrary: () -> Unit,
    onOpenFilmStudioResult: () -> Unit,
    onOpenConnectedWebsite: () -> Unit = onOpenFilmStudioConnection,
) {
    val bubble = LocalBubbleFeedback.current
    val filmState by filmViewModel.uiState.collectAsStateWithLifecycle()
    val studioState by studioViewModel.uiState.collectAsStateWithLifecycle()
    val onlineState by filmViewModel.onlineConnectionState.collectAsStateWithLifecycle()
    val connectivity by filmViewModel.connectivitySnapshot.collectAsStateWithLifecycle()
    val liveTickMillis by filmViewModel.liveTickMillis.collectAsStateWithLifecycle()

    val connected = filmState.connection != null && filmState.connection?.health == ConnectionHealth.CONNECTED
    val selectedModel = filmState.selectedModel

    // Restore persistent selected platform across restarts — never resets or disconnects automatically.
    var selectedPlatform by remember {
        val savedName = localStore.getSelectedPlatformName()
        val restored = MainPlatformOption.entries.firstOrNull { it.name == savedName }
        mutableStateOf(
            restored ?: if (connected) MainPlatformOption.CONNECT_WEBSITE else MainPlatformOption.MOBILE
        )
    }
    var mode by remember { mutableStateOf(CleanStudioMode.TEXT_TO_VIDEO) }
    var selectedCameraId by remember { mutableStateOf("arri_alexa_35") }
    var selectedLensId by remember { mutableStateOf("arri_signature_prime") }
    var previewRatio by remember { mutableStateOf("16:9") }
    var previewDuration by remember { mutableStateOf(5) }
    var previewQuality by remember { mutableStateOf("720p") }
    var showDisconnectConfirm by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showOpenWebsiteDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // Open Result player automatically when a real connected provider job completes.
    LaunchedEffect(filmState.subRoute) {
        if (filmState.subRoute == FilmStudioSubRoute.RESULT && filmState.resultJob != null) {
            onOpenFilmStudioResult()
        }
    }

    val isUsingConnectedProvider = selectedPlatform == MainPlatformOption.CONNECT_WEBSITE && connected
    val supportedRatios = remember(isUsingConnectedProvider, selectedModel) {
        if (isUsingConnectedProvider && !selectedModel?.supportedAspectRatios.isNullOrEmpty()) {
            selectedModel!!.supportedAspectRatios
        } else {
            listOf("16:9", "9:16", "1:1")
        }
    }
    val supportedQualities = remember(isUsingConnectedProvider, selectedModel) {
        if (isUsingConnectedProvider && !selectedModel?.supportedResolutions.isNullOrEmpty()) {
            selectedModel!!.supportedResolutions
        } else {
            listOf("480p", "720p", "1080p")
        }
    }
    val durationChoices = listOf(5, 8, 10)
    val modelDurations = if (isUsingConnectedProvider && !selectedModel?.supportedDurationsSeconds.isNullOrEmpty()) {
        selectedModel!!.supportedDurationsSeconds
    } else {
        durationChoices
    }
    val showT2vMode = !isUsingConnectedProvider || selectedModel == null || selectedModel.supportsTextToVideo
    val showOmniMode = !isUsingConnectedProvider || selectedModel == null ||
        selectedModel.supportsImageToVideo || selectedModel.maxReferenceImages > 0 ||
        selectedModel.supportsFirstFrame || selectedModel.supportsLastFrame

    LaunchedEffect(showT2vMode, showOmniMode) {
        if (mode == CleanStudioMode.TEXT_TO_VIDEO && !showT2vMode && showOmniMode) {
            mode = CleanStudioMode.OMNI_REFERENCE
            filmViewModel.setGenerationMode("IMAGE_TO_VIDEO")
        } else if (mode == CleanStudioMode.OMNI_REFERENCE && !showOmniMode && showT2vMode) {
            mode = CleanStudioMode.TEXT_TO_VIDEO
            filmViewModel.setGenerationMode("TEXT_TO_VIDEO")
        }
    }

    val activeRatio = if (isUsingConnectedProvider) filmState.selectedAspectRatio.ifBlank { supportedRatios.first() } else previewRatio
    val activeDuration = if (isUsingConnectedProvider) filmState.selectedDuration ?: modelDurations.first() else previewDuration
    val activeQuality = if (isUsingConnectedProvider) filmState.selectedResolution.ifBlank { supportedQualities.first() } else previewQuality

    val activeCamera = CinemaGearCatalog.CAMERAS.firstOrNull { it.id == selectedCameraId } ?: CinemaGearCatalog.CAMERAS.first()
    val activeLens = CinemaGearCatalog.LENSES.firstOrNull { it.id == selectedLensId } ?: CinemaGearCatalog.LENSES.first()

    val maxRefImages = if (isUsingConnectedProvider) selectedModel?.maxReferenceImages?.takeIf { it > 0 } else null
    var pendingReplaceImageId by remember { mutableStateOf<String?>(null) }

    val pickMultiRef = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = maxRefImages?.coerceIn(2, 10) ?: 10)
    ) { uris ->
        if (uris.isNotEmpty()) filmViewModel.addReferenceImages(uris)
    }
    val pickSingleRef = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val replaceId = pendingReplaceImageId
            pendingReplaceImageId = null
            if (replaceId != null) {
                filmViewModel.replaceReferenceImage(replaceId, uri)
            } else {
                filmViewModel.addReferenceImages(listOf(uri))
            }
        } else {
            pendingReplaceImageId = null
        }
    }
    val pickMultipleFiles = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) filmViewModel.addReferenceImages(uris)
    }
    val pickFirstFrame = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) filmViewModel.setFirstFrame(uri)
    }
    val pickLastFrame = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) filmViewModel.setLastFrame(uri)
    }
    val pickResultVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            filmViewModel.importGeneratedVideo(
                uri = uri,
                durationSeconds = activeDuration,
                resolution = activeQuality,
                aspectRatio = activeRatio,
                prompt = filmState.mainPrompt,
                onImported = { onOpenFilmStudioResult() },
            )
        }
    }

    val isGenerating = filmState.activeJob != null

    Column(modifier = Modifier.fillMaxSize()) {
        // 1. LUFASH AI HEADER
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassLogoHalo(size = 36.dp, spin = isGenerating)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.studio_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = LufashColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val isGoogle = firebaseUser != null
            val accountTitle = if (isGoogle) {
                firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: "Google Account"
            } else {
                "Guest Session"
            }
            val accountSubtitle = if (isGoogle) {
                firebaseUser.email?.takeIf { it.isNotBlank() } ?: "Signed in with Google"
            } else {
                "ID: ${localStore.formatShortGuestId(localStore.getOrCreateGuestId())}"
            }
            AccountCornerMenuButton(
                loginTypeLabel = accountTitle,
                sessionSubtitle = accountSubtitle,
                isGoogleAccount = isGoogle,
                photoUrl = firebaseUser?.photoUrl?.toString(),
                onTriggerGoogleSignIn = onTriggerGoogleSignIn,
                onOpenAccountSettings = onOpenWelcomeLogin,
                onOpenDeviceCompatibility = onOpenDeviceCompatibility,
                onRequestLogout = { showLogoutConfirm = true },
            )
            GlassIconChipButton(
                onClick = onOpenFilmStudioLibrary,
                contentDescription = "Library",
                tint = LufashColors.AccentLavender,
                modifier = Modifier.testTag("main_library_button"),
            ) {
                Icon(Icons.Filled.Collections, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            val connHealth = when {
                !connectivity.hasInternet -> ConnectionHealth.DISCONNECTED
                selectedPlatform == MainPlatformOption.CONNECT_WEBSITE -> when {
                    filmState.isAccountVerified -> ConnectionHealth.CONNECTED
                    filmState.websiteRecord != null -> ConnectionHealth.ISSUE
                    else -> ConnectionHealth.DISCONNECTED
                }
                selectedPlatform == MainPlatformOption.SERVER -> ConnectionHealth.ISSUE
                else -> ConnectionHealth.CONNECTED
            }
            val connProviderName = when (selectedPlatform) {
                MainPlatformOption.CONNECT_WEBSITE -> filmState.websiteRecord?.websiteName ?: "Website Connection Required"
                MainPlatformOption.SERVER -> localStore.getServerConfigLabel()
                MainPlatformOption.MOBILE -> "Mobile Check (${connectivity.transportLabel})"
            }
            val connStatusLabel = onlineState.label
            ConnectionCornerMenuButton(
                health = connHealth,
                providerName = connProviderName,
                statusLabel = connStatusLabel,
                canRefresh = filmState.websiteRecord != null,
                canDisconnect = (selectedPlatform == MainPlatformOption.CONNECT_WEBSITE && filmState.websiteRecord != null) ||
                    (selectedPlatform == MainPlatformOption.SERVER && !localStore.isServerDisconnectedByUser()),
                onManageConnection = {
                    if (filmState.websiteRecord == null) {
                        selectedPlatform = MainPlatformOption.CONNECT_WEBSITE
                        localStore.setSelectedPlatformName(MainPlatformOption.CONNECT_WEBSITE.name)
                        onOpenFilmStudioConnection()
                    } else {
                        filmViewModel.toggleConnectionSheet(true)
                    }
                },
                onRefreshModels = { filmViewModel.rescanWebsite() },
                onRequestDisconnect = { showDisconnectConfirm = true },
            )
        }

        // Balanced Scrollable 10-Step Studio Content
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 2. MODEL SELECTOR (expandable arrow dropdown: Server, Mobile, Connect Website)
                MainPlatformSelector(
                    selectedPlatform = selectedPlatform,
                    onSelectPlatform = { next ->
                        selectedPlatform = next
                        localStore.setSelectedPlatformName(next.name)
                    },
                    deviceReport = studioState.compatibilityReport,
                    filmState = filmState,
                    filmViewModel = filmViewModel,
                    onOpenDeviceCompatibility = onOpenDeviceCompatibility,
                    onOpenManageConnection = { filmViewModel.toggleConnectionSheet(true) },
                    onRequestDisconnect = { showDisconnectConfirm = true },
                    onOpenWebsiteConnectionScreen = onOpenFilmStudioConnection,
                    onOpenConnectedWebsite = onOpenConnectedWebsite,
                )

                // 3. GENERATION MODE (dynamically hides unsupported mode for selected native model)
                if (showT2vMode || showOmniMode) {
                    GlassCard(
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(5.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (showT2vMode) {
                                ModePill(
                                    label = "Text to Video",
                                    selected = mode == CleanStudioMode.TEXT_TO_VIDEO,
                                    onClick = {
                                        mode = CleanStudioMode.TEXT_TO_VIDEO
                                        filmViewModel.setGenerationMode("TEXT_TO_VIDEO")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("clean_mode_t2v"),
                                )
                            }
                            if (showOmniMode) {
                                ModePill(
                                    label = "Omni Reference",
                                    selected = mode == CleanStudioMode.OMNI_REFERENCE,
                                    onClick = {
                                        mode = CleanStudioMode.OMNI_REFERENCE
                                        filmViewModel.setGenerationMode("IMAGE_TO_VIDEO")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("clean_mode_omni"),
                                )
                            }
                        }
                    }
                }

                // 4. SELECT VIDEO RATIO
                GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.AspectRatio, contentDescription = null, tint = LufashColors.AccentBlueSoft, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Select Video Ratio",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LufashColors.InkPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        supportedRatios.forEach { ratio ->
                            CompactOptionChip(
                                title = ratio,
                                selected = activeRatio == ratio,
                                enabled = true,
                                onClick = {
                                    previewRatio = ratio
                                    filmViewModel.selectAspectRatio(ratio)
                                },
                                modifier = Modifier.testTag("clean_ratio_$ratio"),
                            )
                        }
                    }
                }

                // 5. SELECT VIDEO DURATION / TIMER (5s / 8s / 10s — compact balanced buttons)
                GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = LufashColors.AccentViolet, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Select Video Duration",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LufashColors.InkPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        modelDurations.forEach { sec ->
                            CompactOptionChip(
                                title = "$sec seconds",
                                selected = activeDuration == sec,
                                enabled = true,
                                onClick = {
                                    previewDuration = sec
                                    filmViewModel.selectDuration(sec)
                                },
                                modifier = Modifier.testTag("clean_duration_$sec"),
                            )
                        }
                    }
                }

                // 6. SELECT VIDEO QUALITY
                GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.Hd, contentDescription = null, tint = LufashColors.AccentPink, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Select Video Quality",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LufashColors.InkPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        supportedQualities.forEach { quality ->
                            CompactOptionChip(
                                title = quality,
                                selected = activeQuality == quality,
                                enabled = true,
                                onClick = {
                                    previewQuality = quality
                                    filmViewModel.selectResolution(quality)
                                },
                                modifier = Modifier.testTag("clean_quality_$quality"),
                            )
                        }
                    }
                }

                // 7. CINEMA CAMERA & LENS SETTINGS (expandable arrow dropdown preserving all 22 real photos)
                CollapsibleCinemaCard(
                    selectedCameraId = selectedCameraId,
                    selectedLensId = selectedLensId,
                    onSelectCamera = { cam ->
                        selectedCameraId = cam.id
                        val curLens = CinemaGearCatalog.LENSES.firstOrNull { it.id == selectedLensId }
                        if (curLens == null || !CinemaMountCatalog.isCompatible(cam, curLens)) {
                            CinemaMountCatalog.firstCompatibleLens(cam, CinemaGearCatalog.LENSES)?.let {
                                selectedLensId = it.id
                            }
                        }
                    },
                    onSelectLens = { lens ->
                        selectedLensId = lens.id
                    },
                )

                // 8. OMNI REFERENCE IMAGE UPLOAD — ONLY when Omni Reference is selected
                AnimatedVisibility(
                    visible = mode == CleanStudioMode.OMNI_REFERENCE,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    val showFirstSlot = !isUsingConnectedProvider || selectedModel?.supportsFirstFrame != false
                    val showLastSlot = !isUsingConnectedProvider || selectedModel?.supportsLastFrame != false
                    OmniBubbleUploadFrame(
                        images = filmState.referenceImages,
                        maxImages = maxRefImages,
                        isModelConnected = filmState.websiteRecord != null,
                        onPickImages = {
                            val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            if (maxRefImages == 1) pickSingleRef.launch(req) else pickMultiRef.launch(req)
                        },
                        onPickFiles = {
                            pickMultipleFiles.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
                        },
                        onReplaceImage = { targetId ->
                            pendingReplaceImageId = targetId
                            pickSingleRef.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onMoveImage = { idx, delta -> filmViewModel.moveReferenceImage(idx, delta) },
                        onRemoveImage = { filmViewModel.removeReferenceImage(it) },
                        firstFrame = filmState.firstFrame,
                        lastFrame = filmState.lastFrame,
                        showFirstFrameSlot = showFirstSlot,
                        showLastFrameSlot = showLastSlot,
                        onPickFirstFrame = {
                            pickFirstFrame.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onClearFirstFrame = { filmViewModel.clearFirstFrame() },
                        onPickLastFrame = {
                            pickLastFrame.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onClearLastFrame = { filmViewModel.clearLastFrame() },
                        isImporting = filmState.isImportingImages,
                        importProgress = filmState.imageImportProgress,
                        importError = filmState.imageImportError,
                        onDismissError = { filmViewModel.dismissImageImportError() },
                    )
                }

                // 9. WRITE YOUR PROMPT (balanced multiline input + Clear Prompt only)
                GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Write Your Prompt",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LufashColors.InkPrimary,
                        )
                        if (filmState.mainPrompt.isNotEmpty()) {
                            GlassGradientButton(
                                onClick = { filmViewModel.clearPrompt() },
                                variant = GlassButtonVariant.Subtle,
                                minHeight = 48.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("clean_clear_prompt_button"),
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text("Clear Prompt", fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = filmState.mainPrompt,
                        onValueChange = { filmViewModel.updatePrompt(it) },
                        placeholder = {
                            Text(
                                text = "Describe your cinematic scene, lighting, subject, movement, and mood...",
                                color = LufashColors.InkMuted,
                            )
                        },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = LufashColors.InkPrimary,
                            unfocusedTextColor = LufashColors.InkPrimary,
                            focusedPlaceholderColor = LufashColors.InkMuted,
                            unfocusedPlaceholderColor = LufashColors.InkMuted,
                            cursorColor = LufashColors.AccentPink,
                            focusedBorderColor = LufashColors.AccentPink,
                            unfocusedBorderColor = LufashColors.AccentBorderIndigo,
                            focusedContainerColor = LufashColors.GlassCool.copy(alpha = 0.72f),
                            unfocusedContainerColor = LufashColors.GlassPearl.copy(alpha = 0.62f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clean_prompt_input"),
                    )
                    if (isUsingConnectedProvider && selectedModel?.supportsNegativePrompt == true) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = filmState.negativePrompt,
                            onValueChange = { filmViewModel.updateNegativePrompt(it) },
                            label = { Text("Negative Prompt (optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LufashColors.InkPrimary,
                                unfocusedTextColor = LufashColors.InkPrimary,
                                focusedLabelColor = LufashColors.AccentPinkSoft,
                                unfocusedLabelColor = LufashColors.InkMuted,
                                cursorColor = LufashColors.AccentPink,
                                focusedBorderColor = LufashColors.AccentPink,
                                unfocusedBorderColor = LufashColors.AccentBorderIndigo,
                                focusedContainerColor = LufashColors.GlassCool.copy(alpha = 0.72f),
                                unfocusedContainerColor = LufashColors.GlassPearl.copy(alpha = 0.62f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clean_negative_prompt_input"),
                        )
                    }
                    if (isUsingConnectedProvider && selectedModel?.supportsSeed == true) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = filmState.seedInput,
                            onValueChange = { filmViewModel.updateSeed(it) },
                            label = { Text("Seed (optional)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LufashColors.InkPrimary,
                                unfocusedTextColor = LufashColors.InkPrimary,
                                focusedLabelColor = LufashColors.AccentPinkSoft,
                                unfocusedLabelColor = LufashColors.InkMuted,
                                cursorColor = LufashColors.AccentPink,
                                focusedBorderColor = LufashColors.AccentPink,
                                unfocusedBorderColor = LufashColors.AccentBorderIndigo,
                                focusedContainerColor = LufashColors.GlassCool.copy(alpha = 0.72f),
                                unfocusedContainerColor = LufashColors.GlassPearl.copy(alpha = 0.62f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clean_seed_input"),
                        )
                    }
                }

                val safeValidationError = filmState.generationError?.takeIf { msg ->
                    msg.isNotBlank() &&
                        !msg.contains("OAuth", ignoreCase = true) &&
                        !msg.contains("MCP", ignoreCase = true) &&
                        !msg.contains("session-cookie", ignoreCase = true) &&
                        !msg.contains("browser automation", ignoreCase = true) &&
                        !msg.contains("public API", ignoreCase = true)
                }
                if (safeValidationError != null) {
                    GlassCard(variant = GlassCardVariant.Error, contentPadding = PaddingValues(12.dp)) {
                        Text(
                            text = safeValidationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.StatusError,
                        )
                    }
                }

                // 10. GENERATE VIDEO (balanced glossy 3D Liquid Glass button)
                val genInteraction = remember { MutableInteractionSource() }
                val genPressed by genInteraction.collectIsPressedAsState()
                val genScale by animateFloatAsState(
                    targetValue = if (genPressed) 0.985f else 1f,
                    animationSpec = spring(stiffness = 460f),
                    label = "generate_btn_scale",
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .scale(genScale)
                        .shadow(
                            elevation = 10.dp,
                            shape = RoundedCornerShape(16.dp),
                            ambientColor = LufashColors.CardGlow,
                            spotColor = LufashColors.AccentViolet.copy(alpha = 0.4f),
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    LufashColors.AccentRoyalPurple,
                                    LufashColors.AccentViolet,
                                    LufashColors.AccentPink,
                                )
                            )
                        )
                        .border(1.3.dp, LufashColors.GlassWhite.copy(alpha = 0.68f), RoundedCornerShape(16.dp))
                        .clickable(
                            enabled = selectedPlatform == MainPlatformOption.CONNECT_WEBSITE || !isGenerating,
                            interactionSource = genInteraction,
                            indication = ripple(color = LufashColors.GlassWhite.copy(alpha = 0.30f)),
                            onClick = {
                                bubble?.playSound(BubbleSoundKind.PRIMARY)
                                when (selectedPlatform) {
                                    MainPlatformOption.SERVER -> {
                                        filmViewModel.showToast(
                                            if (connectivity.hasInternet) "Server unavailable. Select Connect Website to use your existing online AI account."
                                            else "Internet unavailable. Turn on Wi-Fi or mobile data (4G/5G)."
                                        )
                                    }
                                    MainPlatformOption.MOBILE -> {
                                        studioViewModel.startLocalPreflightPipeline()
                                    }
                                    MainPlatformOption.CONNECT_WEBSITE -> {
                                        if (filmState.mainPrompt.isBlank()) {
                                            filmViewModel.showToast("Please write a prompt before generating your video.")
                                            return@clickable
                                        }
                                        if (activeDuration <= 0) {
                                            filmViewModel.showToast("Please select a valid video duration.")
                                            return@clickable
                                        }
                                        if (activeQuality.isBlank()) {
                                            filmViewModel.showToast("Please select a video quality.")
                                            return@clickable
                                        }
                                        filmViewModel.updateCameraMovement(
                                            "Shot direction: ${activeCamera.brand} ${activeCamera.model} with ${activeLens.brand} ${activeLens.model} lens look"
                                        )
                                        if (filmState.hasAuthorizedExecutionSession) {
                                            filmViewModel.generateCinematicVideo()
                                        } else {
                                            showOpenWebsiteDialog = true
                                        }
                                    }
                                }
                            },
                        )
                        .padding(vertical = 13.dp)
                        .testTag("clean_generate_video_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isGenerating && selectedPlatform != MainPlatformOption.CONNECT_WEBSITE) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = LufashColors.GlassWhite,
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = "Generating Video…",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.GlassWhite,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.VideoCameraBack,
                                contentDescription = null,
                                tint = LufashColors.GlassWhite,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Generate Video",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.3.sp,
                                ),
                                color = LufashColors.GlassWhite,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                LiveProcessingPanel(
                    jobs = filmState.liveJobs,
                    liveTickMillis = liveTickMillis,
                    onCancelJob = { filmViewModel.cancelLiveJob(it) },
                    onResumePolling = { filmViewModel.resumeJobPolling(it) },
                    onOpenCompleted = {
                        filmViewModel.openCompletedLiveJob(it)
                        onOpenFilmStudioResult()
                    },
                    onDismissJob = { filmViewModel.dismissLiveJob(it) },
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (filmState.showConnectionSheet) {
        ConnectionManagementModal(
            connection = filmState.connection,
            connectedUsername = filmState.websiteRecord?.username.orEmpty(),
            integrationMode = filmState.websiteRecord?.integrationMethod?.label.orEmpty(),
            onDismiss = { filmViewModel.toggleConnectionSheet(false) },
            onReconnect = {
                filmViewModel.rescanWebsite()
                onOpenFilmStudioConnection()
            },
            onOpenWebsite = if (filmState.websiteRecord != null) {
                {
                    filmViewModel.openNativeStudioOrConnection()
                    onOpenConnectedWebsite()
                }
            } else null,
            onChangeWebsite = {
                filmViewModel.openChangeWebsite()
                onOpenFilmStudioConnection()
            },
            onDisconnect = {
                filmViewModel.toggleConnectionSheet(false)
                showDisconnectConfirm = true
            },
        )
    }

    if (showDisconnectConfirm) {
        val isServerTarget = selectedPlatform == MainPlatformOption.SERVER && filmState.websiteRecord == null
        val targetName = if (isServerTarget) "Lufash Server Version" else (filmState.websiteRecord?.websiteName ?: "Connected Website")
        val detail = if (isServerTarget) {
            "This marks the saved Lufash Server configuration as disconnected on this device until you reconnect."
        } else {
            "Disconnecting will remove the saved website scan profile for $targetName. Your saved projects, downloads, and reference images stay safe."
        }
        DisconnectConfirmDialog(
            targetName = targetName,
            detailText = detail,
            onConfirm = {
                showDisconnectConfirm = false
                if (isServerTarget) {
                    localStore.setServerDisconnectedByUser(true)
                    filmViewModel.showToast("Lufash Server marked disconnected.")
                } else {
                    filmViewModel.disconnect()
                }
            },
            onDismiss = { showDisconnectConfirm = false },
        )
    }

    if (showLogoutConfirm) {
        val logoutLabel = if (firebaseUser != null) {
            "Google Account · ${firebaseUser.email?.takeIf { it.isNotBlank() } ?: firebaseUser.displayName.orEmpty()}"
        } else {
            "Guest Session · ${localStore.formatShortGuestId(localStore.getOrCreateGuestId())}"
        }
        LogoutConfirmDialog(
            sessionLabel = logoutLabel,
            onConfirm = {
                showLogoutConfirm = false
                onLogoutConfirmed()
            },
            onDismiss = { showLogoutConfirm = false },
        )
    }

    if (showOpenWebsiteDialog) {
        val siteName = filmState.websiteRecord?.websiteName
            ?: filmState.websiteNameInput.ifBlank { "External Website" }
        val hasWebsiteUrl = !filmState.websiteRecord?.resolvedUrl.isNullOrBlank() ||
            filmState.websiteUrlInput.isNotBlank()
        AlertDialog(
            onDismissRequest = { showOpenWebsiteDialog = false },
            containerColor = LufashColors.SlateSurface,
            titleContentColor = LufashColors.InkPrimary,
            textContentColor = LufashColors.InkSecondary,
            icon = {
                Icon(
                    imageVector = Icons.Filled.Language,
                    contentDescription = null,
                    tint = LufashColors.AccentPink,
                )
            },
            title = {
                Text(
                    text = if (hasWebsiteUrl) "Open $siteName" else "Choose Website",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (hasWebsiteUrl) {
                            "Direct generation isn't available for $siteName inside Lufash AI. Open the official website in your browser to sign in and generate your video, then return here to import it."
                        } else {
                            "Add a website in Website Manager first, open it in your browser to generate your video, then return here to import it."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkSecondary,
                    )
                    GlassCard(cornerRadius = 12.dp, contentPadding = PaddingValues(10.dp)) {
                        Text(
                            text = "${activeDuration}s · $activeQuality · $activeRatio",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LufashColors.AccentPinkSoft,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = filmState.mainPrompt.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.InkPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (hasWebsiteUrl) {
                        GlassGradientButton(
                            onClick = {
                                showOpenWebsiteDialog = false
                                filmViewModel.openWebsiteInExternalBrowser(context)
                            },
                            fullWidth = true,
                            minHeight = 48.dp,
                            modifier = Modifier.testTag("dialog_open_website_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Open Website")
                        }
                    }
                    GlassGradientButton(
                        onClick = {
                            showOpenWebsiteDialog = false
                            pickResultVideo.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        variant = GlassButtonVariant.Subtle,
                        fullWidth = true,
                        minHeight = 48.dp,
                        modifier = Modifier.testTag("dialog_import_video_button"),
                    ) {
                        Icon(Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Import Generated Video")
                    }
                    GlassGradientButton(
                        onClick = {
                            showOpenWebsiteDialog = false
                            onOpenFilmStudioConnection()
                        },
                        variant = GlassButtonVariant.Subtle,
                        fullWidth = true,
                        minHeight = 48.dp,
                        modifier = Modifier.testTag("dialog_open_website_manager_button"),
                    ) {
                        Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Website Manager")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { showOpenWebsiteDialog = false },
                    modifier = Modifier.testTag("dialog_close_website_button"),
                ) {
                    Text("Close", color = LufashColors.InkMuted)
                }
            },
        )
    }
}

@Composable
private fun ModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bubble = LocalBubbleFeedback.current
    val bgBrush = if (selected) {
        Brush.horizontalGradient(
            listOf(LufashColors.AccentRoyalPurple, LufashColors.AccentViolet, LufashColors.AccentPink)
        )
    } else {
        Brush.linearGradient(
            listOf(Color(0xA63C1668), Color(0x9E2B0F4F))
        )
    }
    val textColor by animateColorAsState(
        targetValue = if (selected) LufashColors.GlassWhite else LufashColors.InkSecondary,
        label = "mode_pill_text",
    )
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(bgBrush)
            .border(
                1.2.dp,
                if (selected) LufashColors.GlassWhite.copy(alpha = 0.65f) else LufashColors.SlateBorder,
                RoundedCornerShape(13.dp),
            )
            .clickable {
                bubble?.playSound(BubbleSoundKind.SELECT)
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CompactOptionChip(
    title: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bubble = LocalBubbleFeedback.current
    val shape = RoundedCornerShape(12.dp)
    val bg = when {
        !enabled -> Brush.linearGradient(listOf(LufashColors.DisabledSurface, LufashColors.SlateSurface))
        selected -> Brush.horizontalGradient(
            listOf(LufashColors.AccentRoyalPurple, LufashColors.AccentViolet, LufashColors.AccentPink)
        )
        else -> Brush.linearGradient(
            listOf(Color(0xB33F186C), Color(0xA62D0F52))
        )
    }
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .shadow(
                elevation = if (selected) 8.dp else 2.dp,
                shape = shape,
                ambientColor = if (selected) LufashColors.CardGlow else LufashColors.CardShadow,
            )
            .clip(shape)
            .background(bg, shape)
            .border(
                BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    brush = if (selected) {
                        Brush.linearGradient(listOf(LufashColors.GlassWhite.copy(alpha = 0.72f), LufashColors.AccentPinkSoft))
                    } else {
                        Brush.linearGradient(listOf(LufashColors.SlateBorder, LufashColors.SlateBorder))
                    },
                ),
                shape,
            )
            .clickable(enabled = enabled) {
                bubble?.playSound(BubbleSoundKind.SELECT)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
            color = if (selected) LufashColors.GlassWhite else LufashColors.InkPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
