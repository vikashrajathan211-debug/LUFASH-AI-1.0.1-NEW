package com.lufash.ai.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lufash.ai.R
import com.lufash.ai.ui.theme.LufashColors

enum class GlassCardVariant { Default, Active, Admin, Warning, Error }
enum class GlassButtonVariant { Primary, Admin, Success, Subtle }
enum class BadgeTone { Success, Warning, Error, Info, Neutral, Admin }

/**
 * Polished 3D Pink-Purple frosted glass card with glossy top specular reflection,
 * soft glowing pink-violet edges, and layered depth shadows.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    variant: GlassCardVariant = GlassCardVariant.Default,
    cornerRadius: Dp = 20.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val bgBrush = when (variant) {
        GlassCardVariant.Active -> Brush.linearGradient(
            listOf(
                Color(0xD9591F8A),
                Color(0xCF461471),
                Color(0xD46B1C6F),
            )
        )
        GlassCardVariant.Admin -> Brush.linearGradient(
            listOf(
                Color(0xD92B1255),
                Color(0xCF391668),
                Color(0xD4491878),
            )
        )
        GlassCardVariant.Warning -> Brush.linearGradient(
            listOf(
                Color(0xC84D2B10),
                Color(0xC83A1456),
            )
        )
        GlassCardVariant.Error -> Brush.linearGradient(
            listOf(
                Color(0xC854132C),
                Color(0xC83B1152),
            )
        )
        GlassCardVariant.Default -> Brush.linearGradient(
            listOf(
                Color(0xC23D166A),
                Color(0xBA2D0F52),
                Color(0xC24C1662),
            )
        )
    }

    val borderBrush = when (variant) {
        GlassCardVariant.Active -> Brush.linearGradient(
            listOf(
                LufashColors.GlassWhite.copy(alpha = 0.65f),
                LufashColors.AccentPink.copy(alpha = 0.85f),
                LufashColors.AccentViolet.copy(alpha = 0.8f),
                LufashColors.AccentBlueSoft.copy(alpha = 0.65f),
            )
        )
        GlassCardVariant.Admin -> Brush.linearGradient(
            listOf(LufashColors.AccentLavender.copy(alpha = 0.55f), LufashColors.AccentBlueSoft.copy(alpha = 0.45f))
        )
        GlassCardVariant.Warning -> Brush.linearGradient(
            listOf(LufashColors.StatusWarningBorder, LufashColors.StatusWarning.copy(alpha = 0.35f))
        )
        GlassCardVariant.Error -> Brush.linearGradient(
            listOf(LufashColors.StatusErrorBorder, LufashColors.AccentPink.copy(alpha = 0.45f))
        )
        GlassCardVariant.Default -> Brush.linearGradient(
            listOf(
                LufashColors.GlassWhite.copy(alpha = 0.42f),
                LufashColors.AccentPinkSoft.copy(alpha = 0.28f),
                LufashColors.AccentViolet.copy(alpha = 0.30f),
                LufashColors.AccentBlueSoft.copy(alpha = 0.24f),
            )
        )
    }

    val borderStroke = BorderStroke(if (variant == GlassCardVariant.Active) 1.5.dp else 1.1.dp, borderBrush)

    Box(
        modifier = modifier
            .shadow(
                elevation = if (variant == GlassCardVariant.Active) 16.dp else 10.dp,
                shape = shape,
                ambientColor = if (variant == GlassCardVariant.Active) LufashColors.CardGlow else LufashColors.CardShadow,
                spotColor = if (variant == GlassCardVariant.Active) LufashColors.CardGlow else LufashColors.CardGlowViolet,
            )
            .clip(shape)
            .background(bgBrush, shape)
            .drawBehind {
                // Glossy top pearl-white glass sheen simulating curved 3D liquid glass
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            LufashColors.GlassWhite.copy(alpha = 0.19f),
                            LufashColors.GlassWhite.copy(alpha = 0.04f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = size.height * 0.42f,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(size.width, size.height * 0.42f),
                    cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
                )
            }
            .border(borderStroke, shape)
            .padding(contentPadding),
    ) {
        Column(content = content)
    }
}

/**
 * Glossy 3D Pink-Purple Liquid Glass button with press spring scale & subtle bubble sound feedback.
 */
@Composable
fun GlassGradientButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: GlassButtonVariant = GlassButtonVariant.Primary,
    enabled: Boolean = true,
    fullWidth: Boolean = false,
    minHeight: Dp = 48.dp,
    cornerRadius: Dp = 15.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val bubble = LocalBubbleFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "glass_btn_scale",
    )

    val shape = RoundedCornerShape(cornerRadius)
    val bgBrush = when (variant) {
        GlassButtonVariant.Primary -> Brush.horizontalGradient(
            listOf(LufashColors.AccentRoyalPurple, LufashColors.AccentViolet, LufashColors.AccentPink)
        )
        GlassButtonVariant.Admin -> Brush.horizontalGradient(
            listOf(LufashColors.AccentIndigoDeep, LufashColors.AccentIndigoAdmin, LufashColors.AccentBlue)
        )
        GlassButtonVariant.Success -> Brush.horizontalGradient(
            listOf(Color(0xFF059669), LufashColors.AccentBlue, LufashColors.AccentViolet)
        )
        GlassButtonVariant.Subtle -> Brush.linearGradient(
            listOf(
                Color(0xB84A1E7D),
                Color(0xB0371261),
            )
        )
    }
    val contentColor = LufashColors.GlassWhite
    val borderBrush = when (variant) {
        GlassButtonVariant.Subtle -> Brush.linearGradient(
            listOf(LufashColors.GlassWhite.copy(alpha = 0.44f), LufashColors.AccentPinkSoft.copy(alpha = 0.35f))
        )
        else -> Brush.linearGradient(
            listOf(LufashColors.GlassWhite.copy(alpha = 0.7f), LufashColors.AccentPinkSoft.copy(alpha = 0.45f))
        )
    }

    val widthMod = if (fullWidth) modifier.fillMaxWidth() else modifier
    Box(
        modifier = widthMod
            .scale(scale)
            .heightIn(min = minHeight)
            .shadow(
                elevation = if (enabled && variant != GlassButtonVariant.Subtle) 12.dp else 4.dp,
                shape = shape,
                ambientColor = if (variant == GlassButtonVariant.Primary) LufashColors.CardGlow else LufashColors.CardShadow,
                spotColor = if (variant == GlassButtonVariant.Primary) LufashColors.AccentPink.copy(alpha = 0.5f) else LufashColors.CardGlowViolet,
            )
            .clip(shape)
            .background(
                brush = bgBrush,
                shape = shape,
                alpha = if (enabled) 1f else 0.45f,
            )
            .drawBehind {
                // Glossy liquid top highlight
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            LufashColors.GlassWhite.copy(alpha = 0.28f),
                            LufashColors.GlassWhite.copy(alpha = 0.05f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = size.height * 0.52f,
                    ),
                    size = Size(size.width, size.height * 0.52f),
                    cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
                )
            }
            .border(BorderStroke(1.1.dp, borderBrush), shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = LufashColors.GlassWhite.copy(alpha = 0.28f)),
                onClick = {
                    bubble?.playSound(
                        if (variant == GlassButtonVariant.Primary) BubbleSoundKind.PRIMARY else BubbleSoundKind.TAP
                    )
                    onClick()
                },
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides contentColor.copy(alpha = if (enabled) 1f else 0.72f),
            androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(
                color = contentColor.copy(alpha = if (enabled) 1f else 0.72f)
            ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                content = content,
            )
        }
    }
}

@Composable
fun GlassChipPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val bubble = LocalBubbleFeedback.current
    val shape = RoundedCornerShape(13.dp)
    val bgBrush = if (active) {
        Brush.horizontalGradient(listOf(LufashColors.AccentViolet, LufashColors.AccentPink))
    } else {
        Brush.linearGradient(
            listOf(
                Color(0xA83D1769),
                Color(0x9E2A0E4D),
            )
        )
    }
    val borderColor = if (active) LufashColors.GlassWhite.copy(alpha = 0.65f) else LufashColors.SlateBorder
    val textColor = when {
        !enabled -> LufashColors.InkMuted.copy(alpha = 0.55f)
        active -> LufashColors.GlassWhite
        else -> LufashColors.InkSecondary
    }

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = LufashColors.AccentPinkSoft.copy(alpha = 0.25f)),
                onClick = {
                    bubble?.playSound(BubbleSoundKind.SELECT)
                    onClick()
                },
            )
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(bgBrush, shape, alpha = if (enabled) 1f else 0.45f)
                .border(if (active) 1.3.dp else 1.dp, borderColor, shape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.sp,
                    color = textColor,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun GlassIconChipButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    tint: Color = LufashColors.InkPrimary,
    activeGlow: Boolean = false,
    content: @Composable () -> Unit,
) {
    val bubble = LocalBubbleFeedback.current
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = LufashColors.AccentPinkSoft.copy(alpha = 0.28f)),
                onClick = {
                    bubble?.playSound(BubbleSoundKind.TAP)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .shadow(
                    elevation = if (activeGlow) 8.dp else 2.dp,
                    shape = shape,
                    ambientColor = if (activeGlow) LufashColors.CardGlow else LufashColors.CardShadow,
                )
                .clip(shape)
                .background(
                    if (activeGlow) {
                        Brush.linearGradient(listOf(LufashColors.AccentViolet.copy(alpha = 0.6f), LufashColors.AccentPink.copy(alpha = 0.5f)))
                    } else {
                        Brush.linearGradient(listOf(Color(0xC2441A73), Color(0xB82D0E52)))
                    },
                    shape,
                )
                .border(
                    1.dp,
                    if (activeGlow) LufashColors.AccentPinkSoft.copy(alpha = 0.72f) else LufashColors.AccentBorderIndigo.copy(alpha = 0.55f),
                    shape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides tint,
                content = content,
            )
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    tone: BadgeTone,
    modifier: Modifier = Modifier,
    showDot: Boolean = false,
) {
    val (bg, fg, border) = when (tone) {
        BadgeTone.Success -> Triple(LufashColors.StatusSuccessBg, LufashColors.StatusSuccess, LufashColors.StatusSuccessBorder)
        BadgeTone.Warning -> Triple(LufashColors.StatusWarningBg, LufashColors.StatusWarning, LufashColors.StatusWarningBorder)
        BadgeTone.Error -> Triple(LufashColors.StatusErrorBg, LufashColors.StatusError, LufashColors.StatusErrorBorder)
        BadgeTone.Admin -> Triple(LufashColors.GlassSky.copy(alpha = 0.78f), LufashColors.AccentBlueSoft, LufashColors.AccentBorderIndigo)
        BadgeTone.Info -> Triple(LufashColors.StatusInfoBg, LufashColors.AccentPinkSoft, LufashColors.StatusInfoBorder)
        BadgeTone.Neutral -> Triple(Color(0x663A1766), LufashColors.InkSecondary, LufashColors.SlateBorder)
    }

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg, CircleShape)
            .border(1.dp, border, CircleShape)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fg),
            )
        }
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                color = fg,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun GlassLogoHalo(
    size: Dp = 36.dp,
    spin: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "logo_halo")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "halo_spin",
    )

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        if (spin) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .rotate(angle),
            ) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            LufashColors.AccentPink,
                            LufashColors.AccentViolet,
                            LufashColors.AccentBlueSoft,
                            LufashColors.AccentPinkSoft,
                            LufashColors.AccentPink,
                        )
                    ),
                    style = Stroke(width = 3.dp.toPx()),
                )
            }
        }
        val innerSize = size - if (spin) 6.dp else 0.dp
        val innerShape = RoundedCornerShape((innerSize.value * 0.24f).dp)
        Surface(
            modifier = Modifier
                .size(innerSize)
                .border(1.dp, LufashColors.GlassRimHighlight.copy(alpha = 0.55f), innerShape),
            shape = innerShape,
            color = LufashColors.SplashObsidian,
            shadowElevation = 6.dp,
        ) {
            Image(
                painter = painterResource(id = R.drawable.lufash_official_logo),
                contentDescription = stringResource(R.string.official_logo_content_description),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(innerShape),
            )
        }
    }
}

@Composable
fun GlassModal(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LufashColors.BackdropDim)
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                variant = GlassCardVariant.Active,
                cornerRadius = 26.dp,
                contentPadding = PaddingValues(20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = LufashColors.InkPrimary,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("modal_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close dialog",
                            tint = LufashColors.InkSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                content()
            }
        }
    }
}

@Composable
fun GlassTopBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xD8220840),
                        Color(0xD435105E),
                        Color(0xD847125B),
                    )
                )
            ),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                LufashColors.AccentViolet.copy(alpha = 0.2f),
                                LufashColors.AccentPinkSoft.copy(alpha = 0.55f),
                                LufashColors.AccentBlueSoft.copy(alpha = 0.45f),
                                LufashColors.AccentViolet.copy(alpha = 0.2f),
                            )
                        )
                    ),
            )
        }
    }
}
