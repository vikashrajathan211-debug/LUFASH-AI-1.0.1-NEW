package com.lufash.ai.photostudio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lufash.ai.ui.theme.LufashColors

data class PhotoGlassPalette(
    val isDark: Boolean,
    val bgTop: Color,
    val bgMid: Color,
    val bgBot: Color,
    val cardTop: Color,
    val cardBot: Color,
    val cardActiveTop: Color,
    val cardActiveBot: Color,
    val border: Color,
    val activeBorder: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentInfo: Color,
    val chipUnselectedBg: Color,
    val fieldBg: Color,
    val sheenColor: Color,
    val topBarBg: Color,
)

val DarkPhotoGlass = PhotoGlassPalette(
    isDark = true,
    bgTop = Color(0xFF130426),
    bgMid = Color(0xFF230A44),
    bgBot = Color(0xFF17062B),
    cardTop = Color(0xCC3B1568),
    cardBot = Color(0xBF250B47),
    cardActiveTop = Color(0xD9591F8A),
    cardActiveBot = Color(0xD46B1C6F),
    border = Color(0x52E9D5FF),
    activeBorder = Color(0xCCFF72C6),
    inkPrimary = Color(0xFFFFF7FD),
    inkSecondary = Color(0xFFECD9FF),
    inkMuted = Color(0xFFC9B0E6),
    accentPrimary = LufashColors.AccentViolet,
    accentSecondary = LufashColors.AccentPink,
    accentInfo = LufashColors.AccentBlueSoft,
    chipUnselectedBg = Color(0x8835135E),
    fieldBg = Color(0x88240B42),
    sheenColor = Color(0x2BFFFFFF),
    topBarBg = Color(0xD61F073B),
)

val LightPhotoGlass = PhotoGlassPalette(
    isDark = false,
    bgTop = Color(0xFFF6F1FF),
    bgMid = Color(0xFFECE4FF),
    bgBot = Color(0xFFFCEEFF),
    cardTop = Color(0xDFFFFFFF),
    cardBot = Color(0xCCF3EAFF),
    cardActiveTop = Color(0xE6EDE2FF),
    cardActiveBot = Color(0xE6FFE5F4),
    border = Color(0x88B99BE8),
    activeBorder = Color(0xCCFF4DA6),
    inkPrimary = Color(0xFF1E0A36),
    inkSecondary = Color(0xFF3E1C66),
    inkMuted = Color(0xFF664B8A),
    accentPrimary = Color(0xFF7C3AED),
    accentSecondary = Color(0xFFDB2777),
    accentInfo = Color(0xFF0284C7),
    chipUnselectedBg = Color(0xCCFFFFFF),
    fieldBg = Color(0xE6FFFFFF),
    sheenColor = Color(0x70FFFFFF),
    topBarBg = Color(0xE6F7F2FF),
)

val LocalPhotoGlass = compositionLocalOf { DarkPhotoGlass }

@Composable
fun PhotoGlassPanel(
    modifier: Modifier = Modifier,
    active: Boolean = false,
    cornerRadius: Dp = 20.dp,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPhotoGlass.current
    val shape = RoundedCornerShape(cornerRadius)
    val bg = if (active) {
        Brush.linearGradient(listOf(p.cardActiveTop, p.cardActiveBot))
    } else {
        Brush.linearGradient(listOf(p.cardTop, p.cardBot))
    }
    Box(
        modifier = modifier
            .shadow(
                elevation = if (active) 12.dp else 6.dp,
                shape = shape,
                ambientColor = if (p.isDark) Color(0x88090114) else Color(0x336D28D9),
            )
            .clip(shape)
            .background(bg, shape)
            .drawBehind {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(p.sheenColor, Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.36f,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(size.width, size.height * 0.36f),
                    cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
                )
            }
            .border(BorderStroke(if (active) 1.3.dp else 1.dp, if (active) p.activeBorder else p.border), shape)
            .padding(contentPadding),
    ) {
        Column(content = content)
    }
}

@Composable
fun PhotoGlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val p = LocalPhotoGlass.current
    val shape = RoundedCornerShape(12.dp)
    val bg = if (selected) {
        Brush.horizontalGradient(listOf(p.accentPrimary, p.accentSecondary))
    } else {
        Brush.linearGradient(listOf(p.chipUnselectedBg, p.chipUnselectedBg))
    }
    val fg = when {
        !enabled -> p.inkMuted.copy(alpha = 0.5f)
        selected -> Color.White
        else -> p.inkSecondary
    }
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(bg, shape, alpha = if (enabled) 1f else 0.5f)
                .border(1.dp, if (selected) Color.White.copy(alpha = 0.6f) else p.border, shape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = fg,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 12.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun PhotoTagBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.18f), CircleShape)
            .border(1.dp, color.copy(alpha = 0.55f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                color = color,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
