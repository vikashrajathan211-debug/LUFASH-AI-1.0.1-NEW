package com.lufash.ai.photostudio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lufash.ai.liquidglass.model.LiquidGlassTheme
import com.lufash.ai.liquidglass.ui.BubbleRingOverlay
import com.lufash.ai.photostudio.model.PhotoStudioTab
import com.lufash.ai.photostudio.viewmodel.PhotoStudioViewModel
import kotlinx.coroutines.delay

@Composable
fun PhotoStudioScreen(
    onBack: () -> Unit,
    onOpenDriveStorage: () -> Unit = {},
    photoViewModel: PhotoStudioViewModel = viewModel(),
) {
    val state by photoViewModel.uiState.collectAsStateWithLifecycle()
    val palette = if (state.isDarkGlass) DarkPhotoGlass else LightPhotoGlass

    BackHandler(onBack = onBack)

    LaunchedEffect(state.statusNotice) {
        if (!state.statusNotice.isNullOrBlank()) {
            delay(3600L)
            photoViewModel.dismissNotice()
        }
    }

    CompositionLocalProvider(LocalPhotoGlass provides palette) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(palette.bgTop, palette.bgMid, palette.bgBot))),
        ) {
            BubbleRingOverlay(
                theme = if (state.isDarkGlass) LiquidGlassTheme.AURORA_GLASS else LiquidGlassTheme.CRYSTAL_GLASS,
                enabled = state.bubblesEnabled,
                lowPower = false,
            ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Slim translucent Liquid Glass Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.topBarBg)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("photo_studio_back"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Lufash AI",
                            tint = palette.inkPrimary,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lufash Photo Studio",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (state.isSelectedModelInstalled) {
                                "100% Local Offline · ${state.selectedModel?.entry?.shortTag.orEmpty()}"
                            } else {
                                "Local ONNX Engine · Install a model to generate"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { photoViewModel.toggleBubbles() },
                        modifier = Modifier.testTag("photo_toggle_bubbles"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BlurOn,
                            contentDescription = "Toggle bubble ring effects",
                            tint = if (state.bubblesEnabled) palette.accentSecondary else palette.inkMuted,
                        )
                    }
                    IconButton(
                        onClick = { photoViewModel.toggleDarkGlassTheme() },
                        modifier = Modifier.testTag("photo_toggle_theme"),
                    ) {
                        Icon(
                            imageVector = if (state.isDarkGlass) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = "Switch light or dark glass theme",
                            tint = palette.inkPrimary,
                        )
                    }
                }

                // Compact scrollable tab rail
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PhotoStudioTab.entries.forEach { tab ->
                        val selected = state.activeTab == tab
                        val icon = when (tab) {
                            PhotoStudioTab.CREATE -> Icons.Filled.AutoAwesome
                            PhotoStudioTab.MODELS -> Icons.Filled.Download
                            PhotoStudioTab.EDIT -> Icons.Filled.Edit
                            PhotoStudioTab.CHARACTERS -> Icons.Filled.Face
                            PhotoStudioTab.GALLERY -> Icons.Filled.Collections
                        }
                        val shape = RoundedCornerShape(14.dp)
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(shape)
                                .background(
                                    if (selected) {
                                        Brush.horizontalGradient(listOf(palette.accentPrimary, palette.accentSecondary))
                                    } else {
                                        Brush.linearGradient(listOf(palette.chipUnselectedBg, palette.chipUnselectedBg))
                                    },
                                    shape,
                                )
                                .border(1.dp, if (selected) Color.White.copy(alpha = 0.6f) else palette.border, shape)
                                .clickable { photoViewModel.selectTab(tab) }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("photo_tab_${tab.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) Color.White else palette.inkSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selected) Color.White else palette.inkSecondary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                            )
                        }
                    }
                }

                // Active Tab Content
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    when (state.activeTab) {
                        PhotoStudioTab.CREATE -> PhotoCreateTab(state = state, viewModel = photoViewModel)
                        PhotoStudioTab.MODELS -> PhotoModelsTab(
                            state = state,
                            viewModel = photoViewModel,
                            onOpenDriveStorage = onOpenDriveStorage,
                        )
                        PhotoStudioTab.EDIT -> PhotoEditTab(state = state, viewModel = photoViewModel)
                        PhotoStudioTab.CHARACTERS -> PhotoCharactersTab(state = state, viewModel = photoViewModel)
                        PhotoStudioTab.GALLERY -> PhotoGalleryTab(state = state, viewModel = photoViewModel)
                    }
                }
            }
            }

            // Local notice pill
            AnimatedVisibility(
                visible = !state.statusNotice.isNullOrBlank(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.accentPrimary.copy(alpha = 0.94f))
                        .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                        .clickable { photoViewModel.dismissNotice() }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = state.statusNotice.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                    )
                }
            }
        }
    }
}
