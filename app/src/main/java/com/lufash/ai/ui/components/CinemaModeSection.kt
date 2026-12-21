package com.lufash.ai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterTiltShift
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lufash.ai.data.CinemaGearCatalog
import com.lufash.ai.data.VideoModels
import com.lufash.ai.model.CinemaModeConfig
import com.lufash.ai.ui.theme.LufashColors
import kotlin.math.PI
import kotlin.math.sin

@Composable
private fun GearPhotoBox(
    drawableRes: Int?,
    altLabel: String,
    darkBackdrop: Boolean,
    placeholderLabel: String,
) {
    val shape = RoundedCornerShape(12.dp)
    if (drawableRes == null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(LufashColors.GlassCool, LufashColors.GlassWhite, LufashColors.GlassLavender)
                    )
                )
                .border(1.dp, LufashColors.AccentBorderIndigo, shape)
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Movie,
                contentDescription = null,
                tint = LufashColors.AccentViolet.copy(alpha = 0.7f),
                modifier = Modifier.size(26.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = placeholderLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = LufashColors.InkSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(shape)
                .background(if (darkBackdrop) LufashColors.VideoStage else LufashColors.GlassWhite)
                .border(
                    1.dp,
                    if (darkBackdrop) LufashColors.InkPrimary else LufashColors.SlateBorder,
                    shape,
                )
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = drawableRes),
                contentDescription = altLabel,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun FovCone(fovDegrees: Int, active: Boolean) {
    val strokeColor = if (active) LufashColors.AccentViolet else LufashColors.InkMuted
    val fillColor = strokeColor.copy(alpha = if (active) 0.16f else 0.08f)
    Canvas(modifier = Modifier.size(width = 46.dp, height = 26.dp)) {
        val clamped = fovDegrees.coerceIn(12, 120)
        val halfRad = ((clamped / 2.0) * PI / 180.0)
        val spread = (sin(halfRad) * size.height * 0.72f).toFloat()
        val cy = size.height / 2f
        val startX = 4.dp.toPx()
        val endX = size.width - 4.dp.toPx()

        val path = Path().apply {
            moveTo(startX, cy)
            lineTo(endX, cy - spread)
            lineTo(endX, cy + spread)
            close()
        }
        drawPath(path = path, color = fillColor)
        drawPath(path = path, color = strokeColor, style = Stroke(width = 1.25.dp.toPx()))
        drawCircle(color = strokeColor, radius = 2.4.dp.toPx(), center = Offset(startX, cy))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CinemaModeSection(
    config: CinemaModeConfig,
    onChange: (CinemaModeConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLens = CinemaGearCatalog.findLens(config.lensId)
    val selectedCam = CinemaGearCatalog.findCamera(config.cameraId)
    val closestPreset = CinemaGearCatalog.closestPreset(config.focalMm.toIntOrNull() ?: 35)

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        variant = if (config.enabled) GlassCardVariant.Active else GlassCardVariant.Default,
        contentPadding = PaddingValues(0.dp),
    ) {
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (config.enabled) LufashColors.AccentContainer else LufashColors.GlassWhite)
                        .border(
                            1.dp,
                            if (config.enabled) LufashColors.AccentBorderViolet else LufashColors.SlateBorder,
                            RoundedCornerShape(12.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.FilterTiltShift,
                        contentDescription = null,
                        tint = if (config.enabled) LufashColors.AccentViolet else LufashColors.InkSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Cinema Mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = LufashColors.InkPrimary,
                        )
                        StatusBadge(
                            text = if (config.enabled) "ACTIVE" else "OPTIONAL",
                            tone = if (config.enabled) BadgeTone.Info else BadgeTone.Neutral,
                        )
                    }
                    Text(
                        text = "${selectedCam.brand} ${selectedCam.model} · ${selectedLens.brand} ${selectedLens.model} · ${config.focalMm}mm",
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = config.enabled,
                    onCheckedChange = { next ->
                        onChange(config.copy(enabled = next))
                        if (next) expanded = true
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LufashColors.GlassWhite,
                        checkedTrackColor = LufashColors.AccentViolet,
                    ),
                    modifier = Modifier.testTag("cinema_mode_switch"),
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse Cinema Mode" else "Expand Cinema Mode",
                    tint = LufashColors.InkSecondary,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                HorizontalDivider(color = LufashColors.IndigoHairline)

                // Rig summary strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LufashColors.GlassWhite.copy(alpha = 0.85f))
                        .border(1.dp, LufashColors.AccentBorderIndigo.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "RIG  ${selectedCam.brand} ${selectedCam.model} + ${selectedLens.brand} ${selectedLens.model} (${config.focalMm}mm)",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LufashColors.InkPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${closestPreset.fovDegrees}° FOV",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.AccentViolet,
                    )
                }

                // Lenses Carousel (12 real lenses)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.Camera, contentDescription = null, tint = LufashColors.AccentViolet, modifier = Modifier.size(16.dp))
                        Text(
                            text = "CAMERA LENSES (${CinemaGearCatalog.LENSES.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = LufashColors.InkPrimary,
                        )
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(CinemaGearCatalog.LENSES, key = { it.id }) { lens ->
                            val isSelected = lens.id == config.lensId
                            val cardShape = RoundedCornerShape(16.dp)
                            Column(
                                modifier = Modifier
                                    .width(210.dp)
                                    .clip(cardShape)
                                    .background(
                                        if (isSelected) {
                                            Brush.linearGradient(
                                                listOf(LufashColors.GlassWhite, LufashColors.GlassLavender, LufashColors.GlassRose)
                                            )
                                        } else {
                                            Brush.linearGradient(
                                                listOf(LufashColors.GlassWhite.copy(alpha = 0.85f), LufashColors.GlassPearl)
                                            )
                                        }
                                    )
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) LufashColors.AccentViolet.copy(alpha = 0.6f) else LufashColors.SlateBorder,
                                        shape = cardShape,
                                    )
                                    .clickable {
                                        onChange(
                                            config.copy(
                                                enabled = true,
                                                lensId = lens.id,
                                                focalMm = lens.primaryFocalMm.toString(),
                                            )
                                        )
                                    }
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                GearPhotoBox(
                                    drawableRes = lens.drawableRes,
                                    altLabel = "${lens.brand} ${lens.model}",
                                    darkBackdrop = lens.darkPhotoBackdrop,
                                    placeholderLabel = "${lens.brand} ${lens.model}",
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(lens.brand.uppercase(), style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                                        Text(
                                            lens.model,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = LufashColors.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = lens.tStopLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LufashColors.AccentBlue,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(LufashColors.GlassCool)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Text(
                                    text = "${lens.photographedLabel} · ${lens.formatLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    lens.availableFocalLengthsMm.take(7).forEach { mm ->
                                        val focalActive = isSelected && config.focalMm.toIntOrNull() == mm
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (focalActive) LufashColors.AccentViolet else LufashColors.GlassWhite)
                                                .border(
                                                    1.dp,
                                                    if (focalActive) LufashColors.AccentViolet else LufashColors.SlateBorder,
                                                    RoundedCornerShape(6.dp),
                                                )
                                                .clickable {
                                                    onChange(
                                                        config.copy(
                                                            enabled = true,
                                                            lensId = lens.id,
                                                            focalMm = mm.toString(),
                                                        )
                                                    )
                                                }
                                                .padding(horizontal = 8.dp, vertical = 5.dp),
                                        ) {
                                            Text(
                                                text = "$mm",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (focalActive) LufashColors.GlassWhite else LufashColors.InkSecondary,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = lens.sourceAttribution,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = LufashColors.InkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // Cinema Cameras Carousel (11 cameras)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = LufashColors.AccentBlue, modifier = Modifier.size(16.dp))
                        Text(
                            text = "CINEMA CAMERAS (${CinemaGearCatalog.CAMERAS.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = LufashColors.InkPrimary,
                        )
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(CinemaGearCatalog.CAMERAS, key = { it.id }) { cam ->
                            val isSelected = cam.id == config.cameraId
                            val cardShape = RoundedCornerShape(16.dp)
                            Column(
                                modifier = Modifier
                                    .width(210.dp)
                                    .clip(cardShape)
                                    .background(
                                        if (isSelected) {
                                            Brush.linearGradient(
                                                listOf(LufashColors.GlassWhite, LufashColors.GlassSky, LufashColors.GlassLavender)
                                            )
                                        } else {
                                            Brush.linearGradient(
                                                listOf(LufashColors.GlassWhite.copy(alpha = 0.85f), LufashColors.GlassPearl)
                                            )
                                        }
                                    )
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) LufashColors.AccentBlue.copy(alpha = 0.65f) else LufashColors.SlateBorder,
                                        shape = cardShape,
                                    )
                                    .clickable {
                                        onChange(config.copy(enabled = true, cameraId = cam.id))
                                    }
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                GearPhotoBox(
                                    drawableRes = cam.drawableRes,
                                    altLabel = "${cam.brand} ${cam.model}",
                                    darkBackdrop = cam.darkPhotoBackdrop,
                                    placeholderLabel = "Prompt-Emulated Framing Preset",
                                )
                                Text(cam.brand.uppercase(), style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                                Text(
                                    cam.model,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = LufashColors.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = cam.sensorSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LufashColors.InkSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = cam.sourceAttribution,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = LufashColors.InkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // Quick Focal Length & FOV Grid
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "QUICK FOCAL LENGTH & FOV",
                        style = MaterialTheme.typography.labelMedium,
                        color = LufashColors.InkPrimary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CinemaGearCatalog.LENS_PRESETS.forEach { preset ->
                            val active = config.focalMm == preset.mm
                            val shape = RoundedCornerShape(12.dp)
                            Column(
                                modifier = Modifier
                                    .width(100.dp)
                                    .clip(shape)
                                    .background(if (active) LufashColors.AccentContainer else LufashColors.GlassWhite)
                                    .border(
                                        if (active) 1.25.dp else 1.dp,
                                        if (active) LufashColors.AccentViolet.copy(alpha = 0.6f) else LufashColors.SlateBorder,
                                        shape,
                                    )
                                    .clickable {
                                        onChange(config.copy(enabled = true, focalMm = preset.mm))
                                    }
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        preset.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) LufashColors.AccentViolet else LufashColors.InkPrimary,
                                    )
                                    Text(
                                        "${preset.fovDegrees}°",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LufashColors.InkMuted,
                                    )
                                }
                                FovCone(fovDegrees = preset.fovDegrees, active = active)
                            }
                        }
                    }
                    Text(
                        text = closestPreset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkSecondary,
                    )
                }

                // Aperture Look
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Filled.FilterTiltShift, contentDescription = null, tint = LufashColors.InkMuted, modifier = Modifier.size(13.dp))
                        Text("APERTURE LOOK", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoModels.APERTURE_LOOKS.forEach { opt ->
                            GlassChipPill(
                                label = opt.substringBefore(" "),
                                active = config.apertureLook == opt,
                                onClick = { onChange(config.copy(enabled = true, apertureLook = opt)) },
                            )
                        }
                    }
                }

                // Focus Behavior
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Filled.CenterFocusStrong, contentDescription = null, tint = LufashColors.InkMuted, modifier = Modifier.size(13.dp))
                        Text("FOCUS BEHAVIOR", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoModels.FOCUS_BEHAVIORS.forEach { opt ->
                            GlassChipPill(
                                label = opt.removePrefix("Smooth ").removePrefix("Continuous "),
                                active = config.focusBehavior == opt,
                                onClick = { onChange(config.copy(enabled = true, focusBehavior = opt)) },
                            )
                        }
                    }
                }

                // Framing & Composition
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Filled.CropFree, contentDescription = null, tint = LufashColors.InkMuted, modifier = Modifier.size(13.dp))
                        Text("FRAMING & COMPOSITION", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoModels.FRAMING_PRESETS.forEach { opt ->
                            GlassChipPill(
                                label = opt,
                                active = config.framingPreset == opt,
                                onClick = { onChange(config.copy(enabled = true, framingPreset = opt)) },
                            )
                        }
                    }
                }
            }
        }
    }
}
