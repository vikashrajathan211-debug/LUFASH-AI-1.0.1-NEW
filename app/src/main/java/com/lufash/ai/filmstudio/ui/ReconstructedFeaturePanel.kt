package com.lufash.ai.filmstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.filmstudio.model.FeatureClassification
import com.lufash.ai.filmstudio.model.FeatureRegistryEntry
import com.lufash.ai.filmstudio.model.FeatureUiType
import com.lufash.ai.filmstudio.model.UniversalWebsiteProfile
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors

/**
 * Dynamically reconstructed Lufash AI-themed Feature Registry panel.
 * Groups detected features strictly by the 5 verified classification tiers
 * and never copies external website branding or invents unsupported endpoints.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReconstructedFeaturePanel(
    profile: UniversalWebsiteProfile,
    onOpenFeature: (FeatureRegistryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Universal Scan Summary Counters (verified counts only)
        GlassCard(
            cornerRadius = 16.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Text(
                text = "Universal Recognition Report",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = LufashColors.InkPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusBadge(text = profile.platformType, tone = BadgeTone.Info)
                StatusBadge(text = profile.appCategory, tone = BadgeTone.Neutral)
                StatusBadge(text = "${profile.pagesAnalyzedCount} PAGE(S) SCANNED", tone = BadgeTone.Success)
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CountChip("Detected", profile.featureRegistry.size, BadgeTone.Neutral)
                CountChip("Fully Integrated", profile.fullyIntegratedCount, BadgeTone.Success)
                CountChip("Partial", profile.partiallySupportedCount, BadgeTone.Info)
                CountChip("Browser Only", profile.browserOnlyCount, BadgeTone.Info)
                CountChip("Auth Req.", profile.authRequiredCount, BadgeTone.Warning)
                CountChip("Unsupported", profile.unsupportedCount, BadgeTone.Error)
                if (profile.integrationErrors.isNotEmpty()) {
                    CountChip("Errors", profile.integrationErrors.size, BadgeTone.Error)
                }
            }
            if (profile.integrationErrors.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                profile.integrationErrors.take(3).forEach { err ->
                    Text(
                        text = "• $err",
                        style = MaterialTheme.typography.labelSmall,
                        color = LufashColors.StatusError,
                    )
                }
            }
        }

        // Dynamic Reconstructed UI Cards grouped by exact 5 classifications
        val orderedTiers = listOf(
            FeatureClassification.FULLY_INTEGRATABLE,
            FeatureClassification.PARTIALLY_SUPPORTED,
            FeatureClassification.BROWSER_WORKSPACE_ONLY,
            FeatureClassification.AUTHENTICATION_REQUIRED,
            FeatureClassification.UNSUPPORTED,
        )

        orderedTiers.forEach { tier ->
            val items = profile.featureRegistry.filter { it.classification == tier }
            if (items.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tier.label,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = LufashColors.InkPrimary,
                        )
                        StatusBadge(text = "${items.size}", tone = toneForClassification(tier))
                    }
                    items.forEach { entry ->
                        FeatureEntryCard(
                            entry = entry,
                            onOpenFeature = onOpenFeature,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeatureEntryCard(
    entry: FeatureRegistryEntry,
    onOpenFeature: (FeatureRegistryEntry) -> Unit,
) {
    val canOpen = entry.classification != FeatureClassification.UNSUPPORTED
    val actionLabel = when {
        entry.uiType == FeatureUiType.DOCS_VIEWER -> "View Docs"
        entry.classification == FeatureClassification.FULLY_INTEGRATABLE -> "Open in Studio"
        entry.classification == FeatureClassification.AUTHENTICATION_REQUIRED -> "Sign In to Verify"
        else -> "Open Live Workspace"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(LufashColors.GlassPearl.copy(alpha = 0.72f))
            .border(1.dp, LufashColors.SlateBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = iconForUiType(entry.uiType),
                contentDescription = null,
                tint = when (entry.classification) {
                    FeatureClassification.FULLY_INTEGRATABLE -> LufashColors.StatusSuccess
                    FeatureClassification.PARTIALLY_SUPPORTED,
                    FeatureClassification.BROWSER_WORKSPACE_ONLY -> LufashColors.AccentCyan
                    FeatureClassification.AUTHENTICATION_REQUIRED -> LufashColors.StatusWarning
                    FeatureClassification.UNSUPPORTED -> LufashColors.StatusError
                },
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LufashColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.uiType.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.AccentPinkSoft,
                )
            }
            StatusBadge(
                text = entry.integrationStatus.uppercase(),
                tone = toneForClassification(entry.classification),
            )
        }

        Text(
            text = entry.description,
            style = MaterialTheme.typography.bodySmall,
            color = LufashColors.InkSecondary,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (entry.requiredInputs.isNotEmpty()) {
                Text(
                    text = "Inputs: ${entry.requiredInputs.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                )
            }
            Text(
                text = "Output: ${entry.outputType}",
                style = MaterialTheme.typography.labelSmall,
                color = LufashColors.InkMuted,
            )
        }

        if (entry.availableOptions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                entry.availableOptions.forEach { opt ->
                    StatusBadge(text = opt, tone = BadgeTone.Neutral)
                }
            }
        }

        if (canOpen) {
            Spacer(modifier = Modifier.height(2.dp))
            GlassGradientButton(
                onClick = { onOpenFeature(entry) },
                variant = GlassButtonVariant.Subtle,
                minHeight = 48.dp,
                fullWidth = true,
                modifier = Modifier.testTag("feature_open_${entry.id}"),
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun CountChip(label: String, count: Int, tone: BadgeTone) {
    StatusBadge(text = "$label: $count", tone = tone)
}

private fun toneForClassification(classification: FeatureClassification): BadgeTone = when (classification) {
    FeatureClassification.FULLY_INTEGRATABLE -> BadgeTone.Success
    FeatureClassification.PARTIALLY_SUPPORTED,
    FeatureClassification.BROWSER_WORKSPACE_ONLY -> BadgeTone.Info
    FeatureClassification.AUTHENTICATION_REQUIRED -> BadgeTone.Warning
    FeatureClassification.UNSUPPORTED -> BadgeTone.Error
}

private fun iconForUiType(uiType: FeatureUiType) = when (uiType) {
    FeatureUiType.PROMPT_VIDEO_STUDIO -> Icons.Filled.MovieCreation
    FeatureUiType.IMAGE_GENERATOR -> Icons.Filled.Image
    FeatureUiType.MEDIA_UPLOAD_PANEL -> Icons.Filled.UploadFile
    FeatureUiType.KEYFRAME_PANEL -> Icons.Filled.AutoAwesome
    FeatureUiType.MODEL_SELECTOR,
    FeatureUiType.SETTINGS_PANEL -> Icons.Filled.Tune
    FeatureUiType.PROJECT_LIBRARY -> Icons.Filled.FolderOpen
    FeatureUiType.DOCS_VIEWER -> Icons.Filled.Description
    FeatureUiType.BROWSER_WORKSPACE -> Icons.Filled.Lock
}
