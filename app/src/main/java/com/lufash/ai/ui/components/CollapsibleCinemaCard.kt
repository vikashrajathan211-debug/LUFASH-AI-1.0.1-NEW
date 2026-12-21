package com.lufash.ai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Videocam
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.data.CinemaGearCatalog
import com.lufash.ai.model.CinemaCameraGear
import com.lufash.ai.model.CinemaLensGear
import com.lufash.ai.ui.theme.LufashColors

/**
 * Compact expandable "Cinema Camera & Lens Settings" dropdown with smooth arrow rotation
 * preserving all authentic bundled camera and lens product photos and mount compatibility.
 */
@Composable
fun CollapsibleCinemaCard(
    selectedCameraId: String,
    selectedLensId: String,
    onSelectCamera: (CinemaCameraGear) -> Unit,
    onSelectLens: (CinemaLensGear) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bubble = LocalBubbleFeedback.current
    var expanded by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "cinema_arrow_rotation",
    )

    val activeCamera = CinemaGearCatalog.CAMERAS.firstOrNull { it.id == selectedCameraId }
        ?: CinemaGearCatalog.CAMERAS.first()
    val activeLens = CinemaGearCatalog.LENSES.firstOrNull { it.id == selectedLensId }
        ?: CinemaGearCatalog.LENSES.first()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassCard(
            cornerRadius = 18.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    bubble?.playSound(BubbleSoundKind.TOGGLE)
                    expanded = !expanded
                }
                .testTag("cinema_dropdown_trigger"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(LufashColors.AccentViolet, LufashColors.AccentPink)
                            )
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = null,
                        tint = LufashColors.GlassWhite,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cinema Camera & Lens Settings",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LufashColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${activeCamera.brand} ${activeCamera.model} · ${activeLens.brand} ${activeLens.model}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse camera and lens settings" else "Expand camera and lens settings",
                    tint = LufashColors.InkSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(rotation),
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            CinemaCameraAndLensCard(
                selectedCameraId = selectedCameraId,
                selectedLensId = selectedLensId,
                onSelectCamera = onSelectCamera,
                onSelectLens = onSelectLens,
            )
        }
    }
}
