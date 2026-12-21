package com.lufash.ai.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.data.CinemaGearCatalog
import com.lufash.ai.data.CinemaMountCatalog
import com.lufash.ai.model.CinemaCameraGear
import com.lufash.ai.model.CinemaLensGear
import com.lufash.ai.ui.theme.LufashColors

/**
 * Authentic product-photo Cinema Camera & Lens selector with genuine mount compatibility (LPL / PL / EF).
 * No fake 3D spinning flat 2D images are claimed or rendered.
 */
@Composable
fun CinemaCameraAndLensCard(
    selectedCameraId: String,
    selectedLensId: String,
    onSelectCamera: (CinemaCameraGear) -> Unit,
    onSelectLens: (CinemaLensGear) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bubble = LocalBubbleFeedback.current
    val cameras = CinemaGearCatalog.CAMERAS.filter { it.drawableRes != null }
    val lenses = CinemaGearCatalog.LENSES
    val activeCamera = cameras.firstOrNull { it.id == selectedCameraId } ?: cameras.first()
    val activeLens = lenses.firstOrNull { it.id == selectedLensId } ?: lenses.first()

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "SELECT CINEMA CAMERA & LENS",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = LufashColors.InkPrimary,
            )
            StatusBadge(
                text = CinemaMountCatalog.getCameraMountLabel(activeCamera),
                tone = BadgeTone.Info,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Real product photos shown (native 3D meshes not bundled). Lenses automatically check mount compatibility and guide your video prompt.",
            style = MaterialTheme.typography.bodySmall,
            color = LufashColors.InkMuted,
        )

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "CINEMA CAMERA · ${activeCamera.brand} ${activeCamera.model}",
            style = MaterialTheme.typography.labelSmall,
            color = LufashColors.AccentPinkSoft,
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            cameras.forEach { cam ->
                val selected = cam.id == activeCamera.id
                val shape = RoundedCornerShape(18.dp)
                Column(
                    modifier = Modifier
                        .width(156.dp)
                        .shadow(
                            elevation = if (selected) 12.dp else 5.dp,
                            shape = shape,
                            ambientColor = if (selected) LufashColors.CardGlow else LufashColors.CardShadow,
                        )
                        .clip(shape)
                        .background(
                            if (selected) {
                                Brush.linearGradient(listOf(LufashColors.GlassCardActiveTint, LufashColors.GlassCardActiveRose))
                            } else {
                                Brush.linearGradient(listOf(LufashColors.GlassCool.copy(alpha = 0.88f), LufashColors.GlassCardMid.copy(alpha = 0.84f)))
                            },
                            shape,
                        )
                        .border(
                            BorderStroke(
                                if (selected) 1.6.dp else 1.dp,
                                if (selected) LufashColors.AccentPink else LufashColors.SlateBorder,
                            ),
                            shape,
                        )
                        .clickable {
                            bubble?.playSound(BubbleSoundKind.SELECT)
                            onSelectCamera(cam)
                        }
                        .padding(10.dp)
                        .testTag("clean_camera_${cam.id}"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (cam.darkPhotoBackdrop) LufashColors.VideoStage else LufashColors.GlassWhite),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (cam.drawableRes != null) {
                            Image(
                                painter = painterResource(id = cam.drawableRes),
                                contentDescription = "${cam.brand} ${cam.model}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp),
                            )
                        } else {
                            Icon(Icons.Filled.Videocam, contentDescription = null, tint = LufashColors.AccentViolet)
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Selected",
                                tint = LufashColors.AccentPink,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(18.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${cam.brand} ${cam.model}",
                        style = MaterialTheme.typography.titleSmall,
                        color = LufashColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = CinemaMountCatalog.getCameraMountLabel(cam),
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.AccentBlueSoft,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "CINEMA LENS · ${activeLens.brand} ${activeLens.model} (${CinemaMountCatalog.getLensMountLabel(activeLens)})",
            style = MaterialTheme.typography.labelSmall,
            color = LufashColors.AccentPinkSoft,
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            lenses.forEach { lens ->
                val compatible = CinemaMountCatalog.isCompatible(activeCamera, lens)
                val selected = lens.id == activeLens.id && compatible
                val shape = RoundedCornerShape(18.dp)
                Column(
                    modifier = Modifier
                        .width(148.dp)
                        .alpha(if (compatible) 1f else 0.45f)
                        .shadow(
                            elevation = if (selected) 12.dp else 4.dp,
                            shape = shape,
                            ambientColor = if (selected) LufashColors.CardGlow else LufashColors.CardShadow,
                        )
                        .clip(shape)
                        .background(
                            when {
                                selected -> Brush.linearGradient(listOf(LufashColors.GlassCardActiveRose, LufashColors.GlassCardActiveTint))
                                !compatible -> Brush.linearGradient(listOf(LufashColors.DisabledSurface, LufashColors.SlateSurface))
                                else -> Brush.linearGradient(listOf(LufashColors.GlassCool.copy(alpha = 0.88f), LufashColors.GlassCardMid.copy(alpha = 0.82f)))
                            },
                            shape,
                        )
                        .border(
                            BorderStroke(
                                if (selected) 1.6.dp else 1.dp,
                                if (selected) LufashColors.AccentPink else LufashColors.SlateBorder,
                            ),
                            shape,
                        )
                        .clickable(enabled = compatible) {
                            bubble?.playSound(BubbleSoundKind.SELECT)
                            onSelectLens(lens)
                        }
                        .padding(10.dp)
                        .testTag("clean_lens_${lens.id}"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(86.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(LufashColors.GlassWhite),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (lens.drawableRes != null) {
                            Image(
                                painter = painterResource(id = lens.drawableRes),
                                contentDescription = "${lens.brand} ${lens.model}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp),
                            )
                        } else {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = LufashColors.AccentViolet)
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Selected lens",
                                tint = LufashColors.AccentPink,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(18.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${lens.brand} ${lens.model}",
                        style = MaterialTheme.typography.titleSmall,
                        color = LufashColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (compatible) "${CinemaMountCatalog.getLensMountLabel(lens)} · ${lens.tStopLabel}" else "Mount mismatch",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (compatible) LufashColors.InkMuted else LufashColors.StatusWarning,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
