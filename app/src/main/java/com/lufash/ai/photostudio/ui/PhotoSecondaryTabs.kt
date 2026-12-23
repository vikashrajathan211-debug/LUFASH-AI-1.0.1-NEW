package com.lufash.ai.photostudio.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lufash.ai.photostudio.model.PhotoGalleryItem
import com.lufash.ai.photostudio.model.PhotoGenerationMode
import com.lufash.ai.photostudio.model.PhotoStudioTab
import com.lufash.ai.photostudio.viewmodel.PhotoStudioUiState
import com.lufash.ai.photostudio.viewmodel.PhotoStudioViewModel
import com.lufash.ai.ui.components.LocalUriImage
import com.lufash.ai.ui.theme.LufashColors
import java.io.File
import java.util.Locale

@Composable
fun PhotoEditTab(
    state: PhotoStudioUiState,
    viewModel: PhotoStudioViewModel,
) {
    val p = LocalPhotoGlass.current
    val upscalePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.runLocalUpscaleOnImage(uri, targetScale = 2)
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 700.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Model-backed Editing Features
            PhotoGlassPanel(active = state.isSelectedModelImg2ImgReady) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Model-Backed AI Editing",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = p.inkPrimary,
                    )
                    PhotoTagBadge(
                        text = if (state.isSelectedModelImg2ImgReady) "READY" else "VAE ENCODER REQ.",
                        color = if (state.isSelectedModelImg2ImgReady) LufashColors.StatusSuccess else LufashColors.StatusWarning,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "These tools run genuine diffusion inference using the installed model's vae_encoder + UNet + vae_decoder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                val modelBacked = listOf(
                    "Image Variation" to "Generate new local variations from a reference photo",
                    "Style Transformation" to "Restyle photos via prompt + strength conditioning",
                    "Lighting & Mood Rewrite" to "Guide lighting/color shifts through real Img2Img denoising",
                )
                modelBacked.forEach { (title, desc) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.labelLarge, color = p.inkPrimary)
                            Text(desc, style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.selectMode(PhotoGenerationMode.IMAGE_TO_IMAGE)
                                viewModel.selectTab(PhotoStudioTab.CREATE)
                            },
                            enabled = state.isSelectedModelImg2ImgReady,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Open")
                        }
                    }
                }
            }

            // Real Local Image Processing (explicitly NOT fake AI!)
            PhotoGlassPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Local Image Processing",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = p.inkPrimary,
                    )
                    PhotoTagBadge(text = "NON-NEURAL CPU", color = p.accentInfo)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Genuine on-device Bicubic resize + unsharp-mask luminance sharpening (2×, capped at 2048px). Clearly separated from neural AI upscaling.",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkSecondary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        upscalePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !state.isProcessingLocalEdit,
                    colors = ButtonDefaults.buttonColors(containerColor = p.accentPrimary),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("photo_local_upscale_button"),
                ) {
                    Icon(Icons.Filled.ZoomOutMap, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (state.isProcessingLocalEdit) "Upscaling…" else "Pick Image & Upscale 2× Locally", color = Color.White)
                }
            }

            // Honest list of features needing additional specialized local models
            PhotoGlassPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Requires Additional Local Models",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = p.inkPrimary,
                    )
                    PhotoTagBadge(text = "NOT INSTALLED", color = LufashColors.StatusWarning)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Lufash AI never fakes these tools with CSS filters. Dedicated specialized ONNX weights are required:",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted,
                )
                Spacer(modifier = Modifier.height(6.dp))
                listOf(
                    "Inpainting" to "Requires a dedicated 9-channel SD Inpainting ONNX UNet",
                    "Outpainting" to "Requires a dedicated Inpainting/Outpainting mask pipeline",
                    "Background Removal" to "Requires a segmentation ONNX model (e.g., RMBG / U2Net)",
                    "Background Replacement" to "Requires segmentation mask + Inpainting ONNX model",
                    "Neural Super-Resolution" to "Requires an ESRGAN / Real-ESRGAN ONNX upscaler",
                ).forEach { (title, req) ->
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(title, style = MaterialTheme.typography.labelLarge, color = p.inkSecondary)
                        Text(req, style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun PhotoCharactersTab(
    state: PhotoStudioUiState,
    viewModel: PhotoStudioViewModel,
) {
    val p = LocalPhotoGlass.current
    var showAddDialog by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    var draftDesc by remember { mutableStateOf("") }
    var draftStrength by remember { mutableFloatStateOf(0.55f) }
    var draftUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    val multiPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        if (uris.isNotEmpty()) draftUris = uris
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = if (p.isDark) Color(0xFF280E4A) else Color.White,
            title = { Text("New Character Reference", color = p.inkPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        label = { Text("Character Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = draftDesc,
                        onValueChange = { draftDesc = it },
                        label = { Text("Visual Description (hair, outfit, face cues)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Reference Strength: ${String.format(Locale.US, "%.2f", draftStrength)}", style = MaterialTheme.typography.labelSmall, color = p.inkSecondary)
                    Slider(value = draftStrength, onValueChange = { draftStrength = it }, valueRange = 0.2f..0.9f)
                    OutlinedButton(
                        onClick = { multiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (draftUris.isEmpty()) "Select Reference Photos (up to 5)" else "${draftUris.size} photo(s) selected")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addCharacter(draftName, draftDesc, draftUris, draftStrength)
                        draftName = ""
                        draftDesc = ""
                        draftUris = emptyList()
                        showAddDialog = false
                    },
                    enabled = draftName.isNotBlank() || draftDesc.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = p.accentPrimary),
                ) {
                    Text("Save Locally", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel", color = p.inkMuted) }
            },
        )
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 700.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PhotoGlassPanel(active = true) {
                Text(
                    text = "Local Character Reference Library",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = p.inkPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Saves character portraits and descriptions strictly on-device. When selected, Lufash AI injects the character description and primary photo into Image-to-Image conditioning (when vae_encoder is installed). Identity consistency is approximate — exact lock requires a dedicated trained IP-Adapter/LoRA weight.",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.inkMuted,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = p.accentPrimary),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("photo_add_character_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Character Reference", color = Color.White)
                }
            }

            if (state.characters.isEmpty()) {
                PhotoGlassPanel {
                    Text("No saved characters yet. Add a reference portrait and description above.", style = MaterialTheme.typography.bodySmall, color = p.inkMuted)
                }
            } else {
                state.characters.forEach { ch ->
                    val selected = state.selectedCharacterId == ch.id
                    PhotoGlassPanel(active = selected) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ch.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = p.inkPrimary)
                                if (ch.description.isNotBlank()) {
                                    Text(ch.description, style = MaterialTheme.typography.bodySmall, color = p.inkSecondary)
                                }
                                Text(
                                    text = "${ch.imagePaths.size} photo(s) · strength ${String.format(Locale.US, "%.2f", ch.defaultStrength)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.inkMuted,
                                )
                            }
                            IconButton(onClick = { viewModel.deleteCharacter(ch.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete character", tint = LufashColors.StatusError)
                            }
                        }
                        if (ch.imagePaths.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ch.imagePaths.forEach { path ->
                                    LocalUriImage(
                                        uriString = Uri.fromFile(File(path)).toString(),
                                        contentDescription = ch.name,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(1.dp, p.border, RoundedCornerShape(10.dp)),
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                viewModel.selectCharacter(ch)
                                viewModel.selectTab(PhotoStudioTab.CREATE)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (selected) p.accentSecondary else p.accentPrimary),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (selected) "Selected in Create" else "Use in Create", color = Color.White)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoGalleryTab(
    state: PhotoStudioUiState,
    viewModel: PhotoStudioViewModel,
) {
    val p = LocalPhotoGlass.current
    val context = LocalContext.current
    var showFavoritesOnly by remember { mutableStateOf(false) }
    var inspectedItem by remember { mutableStateOf<PhotoGalleryItem?>(null) }
    var renameText by remember { mutableStateOf("") }

    val items = if (showFavoritesOnly) state.gallery.filter { it.isFavorite } else state.gallery

    inspectedItem?.let { current ->
        val latest = state.gallery.firstOrNull { it.id == current.id } ?: current
        val bmp = remember(latest.filePath) { runCatching { BitmapFactory.decodeFile(latest.filePath) }.getOrNull() }
        AlertDialog(
            onDismissRequest = { inspectedItem = null },
            containerColor = if (p.isDark) Color(0xFF280E4A) else Color.White,
            title = { Text(latest.title, color = p.inkPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = latest.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(latest.width.toFloat() / latest.height.coerceAtLeast(1).toFloat())
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                    Text("${latest.width}×${latest.height} · ${latest.modelName}", style = MaterialTheme.typography.labelMedium, color = p.inkSecondary)
                    Text("Seed: ${latest.seed} · Steps: ${latest.steps} · CFG: ${latest.guidanceScale}", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                    if (latest.prompt.isNotBlank()) {
                        Text(latest.prompt, style = MaterialTheme.typography.bodySmall, color = p.inkSecondary)
                    }
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        label = { Text("Rename Image") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { viewModel.renameGalleryItem(latest.id, renameText) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Rename")
                        }
                        OutlinedButton(onClick = { viewModel.exportToDeviceGallery(latest) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Export")
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.buildShareIntent(latest)?.let {
                                    context.startActivity(Intent.createChooser(it, "Share Image"))
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share")
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.setReferenceImage(Uri.fromFile(File(latest.filePath)))
                                viewModel.selectMode(PhotoGenerationMode.IMAGE_TO_IMAGE)
                                viewModel.selectTab(PhotoStudioTab.CREATE)
                                inspectedItem = null
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Use as Ref")
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.deleteGalleryItem(latest.id)
                                inspectedItem = null
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Delete", color = LufashColors.StatusError)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { inspectedItem = null }) { Text("Close") } },
        )
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 700.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhotoGlassChip(label = "All (${state.gallery.size})", selected = !showFavoritesOnly, onClick = { showFavoritesOnly = false })
                PhotoGlassChip(
                    label = "Favorites (${state.gallery.count { it.isFavorite }})",
                    selected = showFavoritesOnly,
                    onClick = { showFavoritesOnly = true },
                )
            }

            if (items.isEmpty()) {
                PhotoGlassPanel {
                    Text(
                        text = if (showFavoritesOnly) "No favorite images yet." else "Your local Photo Studio gallery is empty. Generated and locally upscaled images stay strictly on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.inkMuted,
                    )
                }
            } else {
                items.forEach { item ->
                    val bmp = remember(item.filePath) { runCatching { BitmapFactory.decodeFile(item.filePath) }.getOrNull() }
                    PhotoGlassPanel(
                        modifier = Modifier.clickable {
                            renameText = item.title
                            inspectedItem = item
                        },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(74.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, p.border, RoundedCornerShape(12.dp)),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = p.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${item.width}×${item.height} · ${item.modelName}", style = MaterialTheme.typography.labelSmall, color = p.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Seed ${item.seed}", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                            }
                            IconButton(onClick = { viewModel.toggleFavorite(item.id) }) {
                                Icon(
                                    imageVector = if (item.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = "Toggle favorite",
                                    tint = if (item.isFavorite) p.accentSecondary else p.inkMuted,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
