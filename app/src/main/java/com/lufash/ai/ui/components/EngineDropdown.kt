package com.lufash.ai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Smartphone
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.data.VideoModels
import com.lufash.ai.ui.theme.LufashColors

@Composable
fun EngineDropdown(
    selectedModelId: String,
    compatibilityBadgeLabel: String,
    onSelectModel: (String) -> Unit,
    onDisabledServerTapped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val active = VideoModels.findVideoModel(selectedModelId)

    Column(modifier = modifier.fillMaxWidth()) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("engine_dropdown_trigger")
                .clip(RoundedCornerShape(18.dp))
                .clickable { expanded = !expanded },
            cornerRadius = 18.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                            .background(LufashColors.AccentContainer)
                            .border(1.dp, LufashColors.AccentBorderViolet, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Smartphone,
                            contentDescription = null,
                            tint = LufashColors.AccentViolet,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "LUFASH 1.0.0 — MOBILE-ONLY ENGINE",
                            style = MaterialTheme.typography.labelSmall,
                            color = LufashColors.InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = active.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = LufashColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse engines" else "Expand engines",
                    tint = LufashColors.InkSecondary,
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(10.dp),
            ) {
                VideoModels.ENGINE_SPECS.forEachIndexed { idx, spec ->
                    val isDisabled = VideoModels.MOBILE_ONLY_PHASE && spec.id == VideoModels.ENGINE_SERVER_ID
                    val isSelected = spec.id == active.id
                    if (idx > 0) Spacer(modifier = Modifier.height(8.dp))

                    val rowShape = RoundedCornerShape(14.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (isDisabled) 0.65f else 1f)
                            .clip(rowShape)
                            .background(
                                when {
                                    isDisabled -> LufashColors.DisabledSurface
                                    isSelected -> LufashColors.GlassCardActiveTint
                                    else -> LufashColors.GlassWhite.copy(alpha = 0.7f)
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = when {
                                    isDisabled -> LufashColors.SlateBorder
                                    isSelected -> LufashColors.AccentViolet.copy(alpha = 0.45f)
                                    else -> LufashColors.SlateBorder.copy(alpha = 0.6f)
                                },
                                shape = rowShape,
                            )
                            .clickable {
                                if (isDisabled) {
                                    onDisabledServerTapped()
                                } else {
                                    onSelectModel(spec.id)
                                    expanded = false
                                }
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isDisabled) LufashColors.SlateSurface else LufashColors.AccentContainer
                                )
                                .border(
                                    1.dp,
                                    if (isDisabled) LufashColors.SlateBorder else LufashColors.AccentBorderViolet,
                                    RoundedCornerShape(10.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isDisabled) Icons.Filled.Dns else Icons.Filled.Smartphone,
                                contentDescription = null,
                                tint = if (isDisabled) LufashColors.InkMuted else LufashColors.AccentViolet,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = spec.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = LufashColors.InkPrimary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            if (isDisabled) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = LufashColors.InkMuted,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    StatusBadge(text = "DISABLED IN THIS PHASE", tone = BadgeTone.Neutral)
                                }
                            } else {
                                StatusBadge(
                                    text = compatibilityBadgeLabel,
                                    tone = BadgeTone.Warning,
                                    showDot = true,
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = spec.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = LufashColors.InkSecondary,
                            )
                        }
                        if (!isDisabled) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) LufashColors.AccentViolet else LufashColors.GlassWhite)
                                    .border(
                                        1.dp,
                                        if (isSelected) LufashColors.AccentViolet else LufashColors.SlateTrack,
                                        CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = LufashColors.GlassWhite,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
