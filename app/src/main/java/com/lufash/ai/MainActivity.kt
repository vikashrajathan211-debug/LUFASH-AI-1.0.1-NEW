package com.lufash.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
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
import com.lufash.ai.auth.CloudSyncResult
import com.lufash.ai.auth.FirebaseAuthManager
import com.lufash.ai.auth.GoogleSignInResult
import com.lufash.ai.auth.UserAccountRepository
import com.lufash.ai.data.LocalStudioStore
import com.lufash.ai.data.VideoModels
import com.lufash.ai.filmstudio.model.FilmStudioSubRoute
import com.lufash.ai.filmstudio.ui.FilmStudioHostScreen
import com.lufash.ai.filmstudio.viewmodel.FilmStudioViewModel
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
import com.lufash.ai.ui.screens.PhoneOtpLoginScreen
import com.lufash.ai.ui.screens.ProfileScreen
import com.lufash.ai.ui.screens.VideoPreviewScreen
import com.lufash.ai.ui.screens.WelcomeLoginScreen
import com.lufash.ai.ui.screens.WorkspaceScreen
import com.lufash.ai.ui.theme.LufashColors
import com.lufash.ai.ui.theme.LufashTheme
import com.lufash.ai.viewmodel.StudioViewModel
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LufashTheme {
                LufashRootApp()
            }
        }
    }
}

@Composable
private fun LufashRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localStore = remember(context) { LocalStudioStore(context) }
    val authManager = remember { FirebaseAuthManager() }
    val userRepo = remember(context) { UserAccountRepository(context) }

    var firebaseUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
    var isGoogleSignInLoading by remember { mutableStateOf(false) }
    var authErrorMessage by remember { mutableStateOf<String?>(null) }
    var pendingMigrationUser by remember { mutableStateOf<FirebaseUser?>(null) }
    var isMigratingGuestHistory by remember { mutableStateOf(false) }

    val startRoute = remember {
        if (Firebase.auth.currentUser != null || localStore.hasEnteredAsGuest()) {
            WorkspaceRoute
        } else {
            WelcomeLoginRoute
        }
    }

    val studioViewModel: StudioViewModel = viewModel()
    val filmViewModel: FilmStudioViewModel = viewModel()
    val state by studioViewModel.uiState.collectAsStateWithLifecycle()
    val filmState by filmViewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()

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

    // Attempt silent Google sign-in once at cold start if no session is active yet
    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null && !localStore.hasEnteredAsGuest()) {
            val autoUser = authManager.attemptAutoSignIn(context)
            if (autoUser != null) {
                firebaseUser = autoUser
                localStore.setActiveSessionGoogle()
                userRepo.upsertProfile(autoUser)
                navController.navigate(WorkspaceRoute) {
                    popUpTo(0) { inclusive = true }
                }
            }
        }
    }

    val launchGoogleSignIn: () -> Unit = {
        if (!isGoogleSignInLoading) {
            isGoogleSignInLoading = true
            authErrorMessage = null
            scope.launch {
                when (val result = authManager.signInWithGoogle(context)) {
                    is GoogleSignInResult.Success -> {
                        val user = result.user
                        firebaseUser = user
                        localStore.setActiveSessionGoogle()
                        isGoogleSignInLoading = false
                        val profileSync = userRepo.upsertProfile(user)
                        if (profileSync is CloudSyncResult.Error) {
                            filmViewModel.showToast("Signed in with Google. Profile sync pending.")
                        } else {
                            filmViewModel.showToast("Signed in as ${user.displayName ?: user.email ?: "Google Account"}")
                        }

                        // Prompt explicitly if local guest history exists for migration
                        val guestCreations = localStore.loadCreations()
                        if (guestCreations.isNotEmpty() && !localStore.hasHandledGuestMigration(user.uid)) {
                            pendingMigrationUser = user
                        }

                        navController.navigate(WorkspaceRoute) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                    is GoogleSignInResult.Cancelled -> {
                        isGoogleSignInLoading = false
                        filmViewModel.showToast("Google sign-in cancelled.")
                    }
                    is GoogleSignInResult.Error -> {
                        isGoogleSignInLoading = false
                        authErrorMessage = result.message
                        filmViewModel.showToast(result.message)
                    }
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
                        isGoogleSignInLoading = isGoogleSignInLoading,
                        authErrorMessage = authErrorMessage,
                        onContinueWithMobile = { navController.navigate(PhoneOtpRoute(isLinkMode = false)) },
                        onContinueWithGoogle = launchGoogleSignIn,
                        onContinueAsGuest = {
                            authErrorMessage = null
                            localStore.setHasEnteredAsGuest(true)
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
                            authErrorMessage = null
                            navController.navigate(WelcomeLoginRoute)
                        },
                        onLogoutConfirmed = {
                            scope.launch {
                                if (Firebase.auth.currentUser != null) {
                                    authManager.signOutWithCredentialClear(context)
                                }
                                firebaseUser = null
                                pendingMigrationUser = null
                                localStore.logoutSession()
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
                    )
                }

            composable<FilmStudioRoute> {
                FilmStudioHostScreen(
                    onExitToMain = {
                        filmViewModel.openSubRoute(FilmStudioSubRoute.WORKSPACE)
                        navController.popBackStack()
                    },
                    onOpenSettings = { navController.navigate(ProfileRoute) },
                    filmViewModel = filmViewModel,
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
                        localStore.setHasEnteredAsGuest(true)
                        studioViewModel.showToast("Continuing in local-only guest mode.")
                        navController.popBackStack(WorkspaceRoute, inclusive = false)
                    },
                    onContinueWithGoogle = launchGoogleSignIn,
                    isGoogleSignInLoading = isGoogleSignInLoading,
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
        val migUser = pendingMigrationUser
        if (migUser != null) {
            val guestCreations = remember(migUser.uid) { localStore.loadCreations() }
            if (guestCreations.isNotEmpty()) {
                GuestMigrationDialog(
                    accountLabel = migUser.email?.takeIf { it.isNotBlank() } ?: migUser.displayName ?: "Google Account",
                    guestCreationCount = guestCreations.size,
                    isMigrating = isMigratingGuestHistory,
                    onConfirmMigrate = {
                        if (!isMigratingGuestHistory) {
                            isMigratingGuestHistory = true
                            scope.launch {
                                userRepo.upsertProfile(migUser)
                                val result = userRepo.migrateGuestHistoryToAccount(
                                    uid = migUser.uid,
                                    guestId = localStore.getOrCreateGuestId(),
                                    localCreations = guestCreations,
                                )
                                isMigratingGuestHistory = false
                                when (result) {
                                    is CloudSyncResult.Success -> {
                                        localStore.markGuestMigrationHandled(migUser.uid)
                                        pendingMigrationUser = null
                                        filmViewModel.showToast("Copied ${result.data} guest item${if (result.data == 1) "" else "s"} to your Google Account.")
                                    }
                                    is CloudSyncResult.Error -> {
                                        filmViewModel.showToast(result.message)
                                    }
                                }
                            }
                        }
                    },
                    onKeepSeparate = {
                        localStore.markGuestMigrationHandled(migUser.uid)
                        pendingMigrationUser = null
                        filmViewModel.showToast("Guest history kept separate on this device.")
                    },
                )
            } else {
                LaunchedEffect(migUser.uid) { pendingMigrationUser = null }
            }
        }
    }
    }
}
