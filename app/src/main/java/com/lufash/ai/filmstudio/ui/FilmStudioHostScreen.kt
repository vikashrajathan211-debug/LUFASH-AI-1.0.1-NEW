package com.lufash.ai.filmstudio.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lufash.ai.filmstudio.model.ConnectionWizardStep
import com.lufash.ai.filmstudio.model.FilmStudioSubRoute
import com.lufash.ai.filmstudio.viewmodel.FilmStudioViewModel
import com.lufash.ai.ui.theme.LufashColors

@Composable
fun FilmStudioHostScreen(
    onExitToMain: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLiquidGlassBrowser: (String) -> Unit = {},
    filmViewModel: FilmStudioViewModel = viewModel(),
) {
    val state by filmViewModel.uiState.collectAsStateWithLifecycle()

    // Handle system back cleanly across Film Studio sub-routes and 3-step connection wizard.
    BackHandler {
        when (state.subRoute) {
            FilmStudioSubRoute.RESULT -> filmViewModel.openSubRoute(FilmStudioSubRoute.WORKSPACE)
            FilmStudioSubRoute.LIBRARY -> filmViewModel.openSubRoute(FilmStudioSubRoute.WORKSPACE)
            FilmStudioSubRoute.CONNECTION -> when (state.connectionStep) {
                ConnectionWizardStep.SCAN_REPORT -> filmViewModel.setConnectionStep(ConnectionWizardStep.AUTH)
                ConnectionWizardStep.AUTH -> filmViewModel.setConnectionStep(ConnectionWizardStep.DETAILS)
                ConnectionWizardStep.DETAILS -> onExitToMain()
            }
            FilmStudioSubRoute.WORKSPACE -> onExitToMain()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (state.subRoute) {
            FilmStudioSubRoute.CONNECTION -> {
                FilmStudioConnectionScreen(
                    state = state,
                    viewModel = filmViewModel,
                    onBack = onExitToMain,
                    onOpenLiquidGlassBrowser = onOpenLiquidGlassBrowser,
                )
            }

            FilmStudioSubRoute.WORKSPACE -> {
                FilmStudioWorkspaceScreen(
                    state = state,
                    viewModel = filmViewModel,
                    onBack = onExitToMain,
                    onOpenSettings = onOpenSettings,
                )
            }

            FilmStudioSubRoute.RESULT -> {
                val res = state.resultJob
                val isSaved = res != null && state.projectLibrary.any { it.id == res.localId }
                FilmStudioResultScreen(
                    job = res,
                    isSaved = isSaved,
                    onBack = { filmViewModel.openSubRoute(FilmStudioSubRoute.WORKSPACE) },
                    onDownload = { filmViewModel.downloadVideo(it) },
                    onSave = { filmViewModel.saveJobToLibrary(it) },
                )
            }

            FilmStudioSubRoute.LIBRARY -> {
                FilmStudioLibraryScreen(
                    state = state,
                    viewModel = filmViewModel,
                    onBack = { filmViewModel.openSubRoute(FilmStudioSubRoute.WORKSPACE) },
                )
            }
        }

        AnimatedVisibility(
            visible = !state.statusToast.isNullOrBlank(),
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
                    .shadow(10.dp, RoundedCornerShape(999.dp))
                    .clip(RoundedCornerShape(999.dp))
                    .background(LufashColors.InkPrimary.copy(alpha = 0.94f))
                    .border(1.dp, LufashColors.GlassWhite.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                    .clickable { filmViewModel.dismissToast() }
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Text(
                    text = state.statusToast.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = LufashColors.GlassWhite,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
