package com.lufash.ai

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.lufash.ai.auth.AndroidAuthWorkflowGateway
import com.lufash.ai.auth.AuthWorkflowErrorType
import com.lufash.ai.auth.AuthWorkflowStep
import com.lufash.ai.auth.FirebaseAuthManager
import com.lufash.ai.auth.GoogleAuthWorkflowEngine
import com.lufash.ai.auth.UserAccountRepository
import com.lufash.ai.auth.WorkflowGatewayResult
import com.lufash.ai.data.LocalStudioStore
import com.lufash.ai.data.VideoModels
import com.lufash.ai.filmstudio.model.FilmStudioSubRoute
import com.lufash.ai.filmstudio.notifications.VideoNotificationHelper
import com.lufash.ai.filmstudio.ui.FilmStudioHostScreen
import com.lufash.ai.filmstudio.viewmodel.FilmStudioViewModel
import com.lufash.ai.drivestorage.ui.GoogleDriveStorageScreen
import com.lufash.ai.liquidglass.ui.LiquidGlassBrowserScreen
import com.lufash.ai.photostudio.ui.PhotoStudioScreen
import com.lufash.ai.model.GenerationUiState
import com.lufash.ai.ui.components.BubbleTouchOverlay
import com.lufash.ai.ui.components.CinematicStudioBackground
import com.lufash.ai.ui.components.CinematicVideoLoadingDialog
import com.lufash.ai.ui.components.GuestMigrationDialog
import com.lufash.ai.ui.screens.CleanMainStudioScreen
import com.lufash.ai.ui.screens.CreationsScreen
import com.lufash.ai.ui.screens.DeviceCompatibilityScreen
import com.lufash.ai.ui.screens.EmailOtpLoginScreen
import com.lufash.ai.ui.screens.LocalModelsScreen
import com.lufash.ai.ui.screens.LoginScreen
import com.lufash.ai.ui.screens.OfficialSplashScreen
import com.lufash.ai.ui.screens.PhoneOtpLoginScreen
import com.lufash.ai.ui.screens.ProfileScreen
import com.lufash.ai.ui.screens.VideoPreviewScreen
import com.lufash.ai.ui.screens.WelcomeLoginScreen
import com.lufash.ai.ui.screens.WorkspaceScreen
import com.lufash.ai.ui.theme.LufashColors
import com.lufash.ai.ui.theme.LufashTheme
import com.lufash.ai.viewmodel.StudioViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
object WorkspaceRoute

@Serializable
object CreationsRoute

@Serializable
object PreviewRoute

@Serializable
object ProfileRoute

@Serializable
object LocalModelsRoute

@Serializable
object DeviceCompatibilityRoute

@Serializable
object LoginRoute

@Serializable
object EmailOtpRoute

@Serializable
data class PhoneOtpRoute(val isLinkMode: Boolean = false)

@Serializable
object FilmStudioRoute

@Serializable
object WelcomeLoginRoute

@Serializable
data class LiquidGlassBrowserRoute(val initialUrl: String = "")

@Serializable
object PhotoStudioRoute

@Serializable
object GoogleDriveStorageRoute

class MainActivity : ComponentActivity() {
    private val _oauthCallbackUri = MutableStateFlow<Uri?>(null)
    private val oauthCallbackUri: StateFlow<Uri?> = _oauthCallbackUri.asStateFlow()

    private val _notificationTargetLocalId = MutableStateFlow<String?>(null)
    private val notificationTargetLocalId: StateFlow<String?> = _notificationTargetLocalId.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VideoNotificationHelper.ensureChannel(this)
        handleIncomingOAuthIntent(intent)
        enableEdgeToEdge()
        setContent {
            LufashTheme {
                LufashRootApp(
                    oauthCallbackUri = oauthCallbackUri,
                    onConsumeOAuthCallback = { _oauthCallbackUri.value = null },
                    notificationTargetLocalId = notificationTargetLocalId,
                    onConsumeNotificationTarget = { _notificationTargetLocalId.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingOAuthIntent(intent)
    }

    private fun handleIncomingOAuthIntent(intent: Intent?) {
        val localResultId = intent?.getStringExtra(VideoNotificationHelper.EXTRA_OPEN_FILM_RESULT_LOCAL_ID)
        if (!localResultId.isNullOrBlank()) {
            _notificationTargetLocalId.value = localResultId
            return
        }
        if (intent?.getBooleanExtra(VideoNotificationHelper.EXTRA_OPEN_FILM_WORKSPACE, false) == true) {
            _notificationTargetLocalId.value = "__WORKSPACE__"
            return
        }
        val data = intent?.data ?: return
        if (data.scheme == "com.aistudio.lufashai.kxqmzp" && data.host == "oauth") {
            _oauthCallbackUri.value = data
        }
    }
}

@Composable
private fun LufashRootApp(
    oauthCallbackUri: StateFlow<Uri?>,
    onConsumeOAuthCallback: () -> Unit,
    notificationTargetLocalId: StateFlow<String?>,
    onConsumeNotificationTarget: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localStore = remember(context) { LocalStudioStore(context) }
    val authManager = remember { FirebaseAuthManager() }
    val userRepo = remember(context) { UserAccountRepository(context) }
    val workflowEngine = remember(context) {
        GoogleAuthWorkflowEngine(
            gateway = AndroidAuthWorkflowGateway(
                contextProvider = { context },
                authManager = authManager,
                userRepo = userRepo,
                localStore = localStore,
            )
        )
    }
    val workflowState by workflowEngine.state.collectAsStateWithLifecycle()

    var firebaseUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    val startRoute = remember {
        if (Firebase.auth.currentUser != null ||
            localStore.getActiveSessionType() == LocalStudioStore.SESSION_GUEST
        ) {
            WorkspaceRoute
        } else {
            WelcomeLoginRoute
        }
    }

    val studioViewModel: StudioViewModel = viewModel()
    val filmViewModel: FilmStudioViewModel = viewModel()
    val state by studioViewModel.uiState.collectAsStateWithLifecycle()
    val filmState by filmViewModel.uiState.collectAsStateWithLifecycle()
    val pendingAuthUrl by filmViewModel.pendingAuthLaunchUrl.collectAsStateWithLifecycle()
    val incomingOAuthUri by oauthCallbackUri.collectAsStateWithLifecycle()
    val incomingNotifTarget by notificationTargetLocalId.collectAsStateWithLifecycle()
    val navController = rememberNavController()

    LaunchedEffect(incomingNotifTarget) {
        val target = incomingNotifTarget ?: return@LaunchedEffect
        onConsumeNotificationTarget()
        if (target == "__WORKSPACE__") {
            filmViewModel.openSubRoute(FilmStudioSubRoute.WORKSPACE)
        } else {
            filmViewModel.openNotificationResult(target)
        }
        navController.navigate(FilmStudioRoute) {
            launchSingleTop = true
        }
    }

    LaunchedEffect(pendingAuthUrl) {
        val url = pendingAuthUrl ?: return@LaunchedEffect
        filmViewModel.consumeAuthLaunchUrl()
        val parsed = Uri.parse(url)
        val launched = runCatching {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(context, parsed)
            true
        }.getOrDefault(false)
        if (!launched) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, parsed))
            }.onFailure {
                filmViewModel.showToast("Could not open Android Custom Tabs or external browser.")
            }
        }
    }

    LaunchedEffect(incomingOAuthUri) {
        val uri = incomingOAuthUri ?: return@LaunchedEffect
        onConsumeOAuthCallback()
        filmViewModel.handleOAuthCallbackUri(uri)
    }

    // Keep session persistently synced with official Firebase Auth state across restarts
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            firebaseUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    var showOfficialSplash by remember { mutableStateOf(true) }
    var splashStatus by remember { mutableStateOf("Initializing Lufash AI…") }

    // Run workflow startup session restore & silent authorized Google check once on cold launch
    LaunchedEffect(Unit) {
        val splashStart = System.currentTimeMillis()
        splashStatus = "Verifying session…"
        val restoredStep = workflowEngine.restoreSessionOnStartup()
        when (restoredStep) {
            AuthWorkflowStep.AUTHENTICATED_DASHBOARD,
            AuthWorkflowStep.CHECK_GUEST_MIGRATION -> {
                firebaseUser = Firebase.auth.currentUser
                if (navController.currentDestination?.route?.contains("WelcomeLogin") == true) {
                    navController.navigate(WorkspaceRoute) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            AuthWorkflowStep.WELCOME_READY -> {
                val autoUser = authManager.attemptAutoSignIn(context)
                if (autoUser != null) {
                    firebaseUser = autoUser
                    val nextStep = workflowEngine.restoreSessionOnStartup()
                    if (nextStep == AuthWorkflowStep.AUTHENTICATED_DASHBOARD ||
                        nextStep == AuthWorkflowStep.CHECK_GUEST_MIGRATION
                    ) {
                        navController.navigate(WorkspaceRoute) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
            }
            AuthWorkflowStep.ERROR -> {
                firebaseUser = Firebase.auth.currentUser
                workflowState.error?.let { filmViewModel.showToast(it.userMessage) }
                navController.navigate(WelcomeLoginRoute) {
                    popUpTo(0) { inclusive = true }
                }
            }
            else -> Unit
        }
        splashStatus = "Ready"
        val elapsed = System.currentTimeMillis() - splashStart
        val remaining = (1650L - elapsed).coerceAtLeast(0L)
        if (remaining > 0L) delay(remaining)
        showOfficialSplash = false
    }

    val launchGoogleSignIn: () -> Unit = {
        if (!workflowState.isLoading) {
            scope.launch {
                val endStep = workflowEngine.executeGoogleSignInWorkflow()
                val latest = workflowEngine.state.value
                when (endStep) {
                    AuthWorkflowStep.AUTHENTICATED_DASHBOARD,
                    AuthWorkflowStep.CHECK_GUEST_MIGRATION -> {
                        firebaseUser = Firebase.auth.currentUser
                        val display = latest.account?.displayName?.takeIf { it.isNotBlank() }
                            ?: latest.account?.email
                            ?: "Google Account"
                        filmViewModel.showToast("Signed in as $display")
                        navController.navigate(WorkspaceRoute) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                    AuthWorkflowStep.ERROR -> {
                        val err = latest.error
                        if (err != null) {
                            filmViewModel.showToast(
                                if (err.type == AuthWorkflowErrorType.CANCELLED) "Google sign-in cancelled." else err.userMessage
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    BubbleTouchOverlay(store = localStore) {
        Box(modifier = Modifier.fillMaxSize()) {
            CinematicStudioBackground()

            NavHost(
                navController = navController,
                startDestination = startRoute,
                modifier = Modifier.fillMaxSize(),
            ) {
                composable<WelcomeLoginRoute> {
                    WelcomeLoginScreen(
                        isGoogleSignInLoading = workflowState.isLoading,
                        authErrorMessage = workflowState.error?.userMessage,
                        authErrorTitle = workflowState.error?.type?.title,
                        workflowStatusLabel = workflowState.step.label,
                        onContinueWithMobile = { navController.navigate(PhoneOtpRoute(isLinkMode = false)) },
                        onContinueWithGoogle = launchGoogleSignIn,
                        onContinueAsGuest = {
                            workflowEngine.continueAsGuest()
                            if (navController.previousBackStackEntry != null) {
                                navController.popBackStack()
                            } else {
                                navController.navigate(WorkspaceRoute) {
                                    popUpTo(WelcomeLoginRoute) { inclusive = true }
                                }
                            }
                        },
                    )
                }

                composable<WorkspaceRoute> {
                    CleanMainStudioScreen(
                        localStore = localStore,
                        studioViewModel = studioViewModel,
                        filmViewModel = filmViewModel,
                        firebaseUser = firebaseUser,
                        onTriggerGoogleSignIn = launchGoogleSignIn,
                        onOpenWelcomeLogin = {
                            workflowEngine.clearError()
                            navController.navigate(WelcomeLoginRoute)
                        },
                        onLogoutConfirmed = {
                            scope.launch {
                                workflowEngine.logout()
                                firebaseUser = null
                                navController.navigate(WelcomeLoginRoute) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        },
                        onOpenDeviceCompatibility = { navController.navigate(DeviceCompatibilityRoute) },
                        onOpenFilmStudioConnection = {
                            filmViewModel.openSubRoute(FilmStudioSubRoute.CONNECTION)
                            navController.navigate(FilmStudioRoute)
                        },
                        onOpenFilmStudioLibrary = {
                            filmViewModel.openSubRoute(FilmStudioSubRoute.LIBRARY)
                            navController.navigate(FilmStudioRoute)
                        },
                        onOpenFilmStudioResult = {
                            navController.navigate(FilmStudioRoute)
                        },
                        onOpenConnectedWebsite = {
                            filmViewModel.openNativeStudioOrConnection()
                            navController.navigate(FilmStudioRoute)
                        },
                        onOpenLiquidGlassBrowser = { url ->
                            navController.navigate(LiquidGlassBrowserRoute(initialUrl = url))
                        },
                        onOpenPhotoStudio = {
                            navController.navigate(PhotoStudioRoute)
                        },
                    )
                }

            composable<FilmStudioRoute> {
                FilmStudioHostScreen(
                    onExitToMain = {
                        filmViewModel.openSubRoute(FilmStudioSubRoute.WORKSPACE)
                        navController.popBackStack()
                    },
                    onOpenSettings = { navController.navigate(ProfileRoute) },
                    onOpenLiquidGlassBrowser = { url ->
                        navController.navigate(LiquidGlassBrowserRoute(initialUrl = url))
                    },
                    filmViewModel = filmViewModel,
                )
            }

            composable<LiquidGlassBrowserRoute> { entry ->
                val args = entry.toRoute<LiquidGlassBrowserRoute>()
                LiquidGlassBrowserScreen(
                    initialUrl = args.initialUrl,
                    savedWebsites = filmState.managedWebsites,
                    onBack = { navController.popBackStack() },
                    onShowToast = { filmViewModel.showToast(it) },
                )
            }

            composable<PhotoStudioRoute> {
                PhotoStudioScreen(
                    onBack = { navController.popBackStack() },
                    onOpenDriveStorage = { navController.navigate(GoogleDriveStorageRoute) },
                )
            }

            composable<GoogleDriveStorageRoute> {
                GoogleDriveStorageScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPhotoStudio = {
                        navController.navigate(PhotoStudioRoute) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable<CreationsRoute> {
                CreationsScreen(
                    creations = state.creations,
                    onBack = { navController.popBackStack() },
                    onPlay = { creation ->
                        studioViewModel.setPreviewCreation(creation.id)
                        navController.navigate(PreviewRoute)
                    },
                    onDelete = { studioViewModel.deleteCreation(it) },
                    onSignIn = { navController.navigate(LoginRoute) },
                )
            }

            composable<PreviewRoute> {
                val preview = state.previewCreation
                val isSaved = preview != null && state.creations.any { it.id == preview.id }
                VideoPreviewScreen(
                    creation = preview,
                    isSaved = isSaved,
                    onBack = { navController.popBackStack() },
                    onSave = { studioViewModel.saveCreation(it) },
                    onGenerateAgain = { creation ->
                        studioViewModel.prepareGenerateAgain(creation)
                        navController.popBackStack(WorkspaceRoute, inclusive = false)
                    },
                )
            }

            composable<ProfileRoute> {
                ProfileScreen(
                    state = state,
                    viewModel = studioViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenLocalModels = { navController.navigate(LocalModelsRoute) },
                    onOpenDeviceCompatibility = { navController.navigate(DeviceCompatibilityRoute) },
                    onOpenLogin = { navController.navigate(LoginRoute) },
                    onOpenDriveStorage = { navController.navigate(GoogleDriveStorageRoute) },
                )
            }

            composable<LocalModelsRoute> {
                LocalModelsScreen(
                    state = state,
                    viewModel = studioViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenDeviceScan = { navController.navigate(DeviceCompatibilityRoute) },
                )
            }

            composable<DeviceCompatibilityRoute> {
                DeviceCompatibilityScreen(
                    report = state.compatibilityReport,
                    scanning = state.scanningDevice,
                    onRescan = { studioViewModel.runDeviceScan() },
                    onBack = { navController.popBackStack() },
                )
            }

            composable<LoginRoute> {
                LoginScreen(
                    onBack = { navController.popBackStack() },
                    onContinueAsGuest = {
                        workflowEngine.continueAsGuest()
                        studioViewModel.showToast("Continuing in local-only guest mode.")
                        navController.popBackStack(WorkspaceRoute, inclusive = false)
                    },
                    onContinueWithGoogle = launchGoogleSignIn,
                    isGoogleSignInLoading = workflowState.isLoading,
                    onOpenEmailOtp = { navController.navigate(EmailOtpRoute) },
                    onOpenPhoneOtp = { navController.navigate(PhoneOtpRoute(isLinkMode = false)) },
                    onShowNotice = { studioViewModel.showToast(it) },
                )
            }

            composable<EmailOtpRoute> {
                EmailOtpLoginScreen(
                    onBack = { navController.popBackStack() },
                    onShowNotice = { studioViewModel.showToast(it) },
                )
            }

            composable<PhoneOtpRoute> { entry ->
                val args = entry.toRoute<PhoneOtpRoute>()
                PhoneOtpLoginScreen(
                    isLinkMode = args.isLinkMode,
                    onBack = { navController.popBackStack() },
                    onShowNotice = { studioViewModel.showToast(it) },
                )
            }
        }

        // Fullscreen 8-stage pipeline overlay when actively running and not minimized
        val genState = state.generationState
        if (genState is GenerationUiState.Generating && !state.isBackgrounded) {
            CinematicVideoLoadingDialog(
                jobId = genState.jobId,
                stage = genState.stage,
                stageId = genState.stageId,
                statusMessage = genState.statusMessage,
                engineName = VideoModels.findVideoModel(state.selectedEngineId).displayName,
                startedAtMillis = genState.startedAtMillis,
                connectionWarning = genState.connectionWarning,
                onMinimize = { studioViewModel.minimizeGeneration() },
                onCancel = { studioViewModel.cancelGeneration() },
            )
        }

        // Floating toast pill (shows active Studio or Film Studio toast cleanly)
        val toastText = filmState.statusToast?.takeIf { it.isNotBlank() } ?: state.toastMessage
        AnimatedVisibility(
            visible = !toastText.isNullOrBlank(),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .shadow(14.dp, RoundedCornerShape(999.dp), ambientColor = LufashColors.CardGlow)
                    .clip(RoundedCornerShape(999.dp))
                    .background(LufashColors.AccentRoyalDeep.copy(alpha = 0.96f))
                    .border(1.dp, LufashColors.AccentPinkSoft.copy(alpha = 0.58f), RoundedCornerShape(999.dp))
                    .clickable {
                        filmViewModel.dismissToast()
                        studioViewModel.dismissToast()
                    }
                    .padding(horizontal = 18.dp, vertical = 12.dp)
                    .testTag("toast_pill"),
            ) {
                Text(
                    text = toastText.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = LufashColors.GlassWhite,
                    textAlign = TextAlign.Center,
                )
            }
        }
        // Explicit guest history migration prompt shown once per Google account if local guest data exists
        if (workflowState.step == AuthWorkflowStep.CHECK_GUEST_MIGRATION && workflowState.pendingGuestMigrationCount > 0) {
            val accLabel = workflowState.account?.email?.takeIf { it.isNotBlank() }
                ?: workflowState.account?.displayName
                ?: "Google Account"
            GuestMigrationDialog(
                accountLabel = accLabel,
                guestCreationCount = workflowState.pendingGuestMigrationCount,
                isMigrating = workflowState.isMigratingGuestHistory,
                onConfirmMigrate = {
                    scope.launch {
                        when (val result = workflowEngine.approveGuestMigration()) {
                            is WorkflowGatewayResult.Success -> {
                                filmViewModel.showToast("Copied ${result.data} guest item${if (result.data == 1) "" else "s"} to your Google Account.")
                            }
                            is WorkflowGatewayResult.Failure -> {
                                filmViewModel.showToast(result.message)
                            }
                        }
                    }
                },
                onKeepSeparate = {
                    workflowEngine.declineGuestMigration()
                    filmViewModel.showToast("Guest history kept separate on this device.")
                },
            )
        }

        // Official cold-launch splash screen displaying untouched saved logo
        AnimatedVisibility(
            visible = showOfficialSplash,
            exit = fadeOut(animationSpec = tween(durationMillis = 420)),
            modifier = Modifier.fillMaxSize(),
        ) {
            OfficialSplashScreen(statusText = splashStatus)
        }
    }
    }
}
