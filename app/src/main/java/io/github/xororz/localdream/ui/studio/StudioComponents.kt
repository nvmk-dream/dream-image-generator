package io.github.xororz.localdream.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.xororz.localdream.data.Model
import io.github.xororz.localdream.service.ModelDownloadService

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = GlassCardBorder,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ToggleChipPill(
    label: String,
    isOn: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val bg = if (isOn) accent.copy(alpha = 0.24f) else GlassInputBg
    val border = if (isOn) accent else GlassCardBorder
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(50))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isOn) Color.White else Color(0xFFE2E8F0),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun StudioPromptSectionCard(
    model: Model?,
    prompt: String,
    negativePrompt: String,
    customPromptChips: List<PromptChip>,
    customNegativeChips: List<PromptChip>,
    onPromptChange: (String) -> Unit,
    onNegativeChange: (String) -> Unit,
    onApplyPreset: (StudioPreset) -> Unit,
    onAddCustomPromptChip: (String, String) -> Unit,
    onRemoveCustomPromptChip: (PromptChip) -> Unit,
    onAddCustomNegativeChip: (String, String) -> Unit,
    onRemoveCustomNegativeChip: (PromptChip) -> Unit,
) {
    var selectedCategory by remember { mutableStateOf("All") }
    var showAddPromptDialog by remember { mutableStateOf(false) }
    var showAddNegativeDialog by remember { mutableStateOf(false) }
    var pendingDeletePromptChip by remember { mutableStateOf<PromptChip?>(null) }
    var pendingDeleteNegChip by remember { mutableStateOf<PromptChip?>(null) }

    val isDistilled = model?.isDistilled == true
    val isSdxl = model?.isSdxl == true
    val wideActive = remember(prompt) { StudioPromptPresets.hasWideFraming(prompt) }
    val posTokens = remember(prompt) { StudioPromptPresets.estimateClipTokens(prompt) }
    val posLimit = if (posTokens <= 75) 75 else ((posTokens - 1) / 75 + 1) * 75
    val posChunkNum = ((maxOf(1, posTokens) - 1) / 75) + 1
    val posBalance = posLimit - posTokens

    val categories = remember {
        listOf("All") + StudioPromptPresets.QUICK_CATEGORIES.keys.toList() + listOf("Custom")
    }
    val activeCategoryChips = remember(selectedCategory, customPromptChips) {
        val raw = when (selectedCategory) {
            "All" -> customPromptChips + StudioPromptPresets.QUICK_CATEGORIES.values.flatten()
            "Custom" -> customPromptChips
            else -> StudioPromptPresets.QUICK_CATEGORIES[selectedCategory].orEmpty()
        }
        raw.distinctBy { it.tag.lowercase() }
    }

    val negChips = remember(customNegativeChips) {
        (customNegativeChips + StudioPromptPresets.SHORT_SDXL_NEGATIVE_CHIPS)
            .distinctBy { it.tag.lowercase() }
    }

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Photorealistic Portrait Presets",
                style = MaterialTheme.typography.labelMedium,
                color = VioletAccent,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "1-Tap Preset",
                fontSize = 11.sp,
                color = Color(0xFFCBD5E1),
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StudioPromptPresets.PORTRAIT_PRESETS.forEach { preset ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(VioletAccent.copy(alpha = 0.16f))
                        .border(1.dp, VioletAccent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable { onApplyPreset(preset) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Column {
                        Text(preset.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        Text(preset.subtitle, fontSize = 10.sp, color = Color(0xFFCBD5E1))
                    }
                }
            }
        }

        HorizontalDivider(color = GlassCardBorder.copy(alpha = 0.35f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Shot Size (Framing)",
                style = MaterialTheme.typography.labelMedium,
                color = CyanAccent,
                fontWeight = FontWeight.Bold,
            )
            if (wideActive) {
                Text(
                    "Wide Guard ON",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EmeraldOk,
                    modifier = Modifier
                        .background(EmeraldOk.copy(alpha = 0.16f), RoundedCornerShape(50))
                        .border(1.dp, EmeraldOk.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StudioPromptPresets.SHOT_SIZES.forEach { chip ->
                val isOn = StudioPromptPresets.isChipActive(prompt, chip.tag)
                ToggleChipPill(
                    label = chip.label,
                    isOn = isOn,
                    accent = CyanAccent,
                    onClick = {
                        onPromptChange(
                            StudioPromptPresets.toggleExclusiveGroupTag(
                                prompt,
                                StudioPromptPresets.SHOT_SIZE_TAGS,
                                chip.tag,
                            ),
                        )
                    },
                )
            }
        }

        Text(
            "Camera Angle & Lens",
            style = MaterialTheme.typography.labelMedium,
            color = CyanAccent,
            fontWeight = FontWeight.Bold,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StudioPromptPresets.CAMERA_ANGLES.forEach { chip ->
                val isOn = StudioPromptPresets.isChipActive(prompt, chip.tag)
                ToggleChipPill(
                    label = chip.label,
                    isOn = isOn,
                    accent = VioletAccent,
                    onClick = { onPromptChange(StudioPromptPresets.toggleTag(prompt, chip.tag)) },
                )
            }
        }

        HorizontalDivider(color = GlassCardBorder.copy(alpha = 0.35f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Quick & Custom Tags",
                style = MaterialTheme.typography.labelMedium,
                color = CyanAccent,
                fontWeight = FontWeight.Bold,
            )
            TextButton(
                onClick = { showAddPromptDialog = true },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add custom prompt chip", modifier = Modifier.size(16.dp), tint = CyanAccent)
                Spacer(Modifier.width(4.dp))
                Text("Add Chip", fontSize = 12.sp, color = CyanAccent)
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            categories.forEach { cat ->
                ToggleChipPill(
                    label = cat,
                    isOn = selectedCategory == cat,
                    accent = VioletAccent,
                    onClick = { selectedCategory = cat },
                )
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            activeCategoryChips.forEach { chip ->
                val isCustom = customPromptChips.any { it.tag.equals(chip.tag, ignoreCase = true) }
                val isOn = StudioPromptPresets.isChipActive(prompt, chip.tag)
                ToggleChipPill(
                    label = if (isCustom) "${chip.label} *" else chip.label,
                    isOn = isOn,
                    accent = EmeraldOk,
                    onClick = { onPromptChange(StudioPromptPresets.toggleTag(prompt, chip.tag)) },
                    onLongClick = if (isCustom) ({ pendingDeletePromptChip = chip }) else null,
                )
            }
        }

        OutlinedTextField(
            value = prompt,
            onValueChange = onPromptChange,
            label = { Text("Positive Prompt") },
            minLines = 3,
            maxLines = 5,
            colors = glassTextFieldColors(),
            trailingIcon = {
                if (prompt.isNotEmpty()) {
                    IconButton(onClick = { onPromptChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear prompt", tint = Color(0xFFCBD5E1))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("studio_prompt_input"),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "$posTokens / $posLimit CLIP tokens (Chunk $posChunkNum • $posBalance left)",
                fontSize = 11.sp,
                color = if (posTokens > 75) AmberWarn else Color(0xFFCBD5E1),
            )
        }

        HorizontalDivider(color = GlassCardBorder.copy(alpha = 0.35f))

        if (isDistilled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(EmeraldOk.copy(alpha = 0.14f))
                    .border(1.dp, EmeraldOk.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.Lock, contentDescription = "Negative disabled", tint = EmeraldOk, modifier = Modifier.size(18.dp))
                Column {
                    Text(
                        "Distilled Model: Negative Prompt Disabled",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldOk,
                    )
                    Text(
                        "CFG is locked to 1.0 and negative prompt is disabled to prevent inverted / burnt negative-image artifacts.",
                        fontSize = 11.sp,
                        color = Color(0xFFE2E8F0),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (isSdxl) "SDXL Short Negative (Max 6 Tags)" else "Clean Negative Tags",
                    style = MaterialTheme.typography.labelMedium,
                    color = RoseError,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(
                    onClick = { showAddNegativeDialog = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add negative chip", modifier = Modifier.size(16.dp), tint = RoseError)
                    Spacer(Modifier.width(4.dp))
                    Text("Add Neg", fontSize = 12.sp, color = RoseError)
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                negChips.forEach { chip ->
                    val isCustom = customNegativeChips.any { it.tag.equals(chip.tag, ignoreCase = true) }
                    val isOn = StudioPromptPresets.isChipActive(negativePrompt, chip.tag)
                    ToggleChipPill(
                        label = if (isCustom) "${chip.label} *" else chip.label,
                        isOn = isOn,
                        accent = RoseError,
                        onClick = {
                            val next = StudioPromptPresets.toggleTag(negativePrompt, chip.tag)
                            onNegativeChange(
                                if (isSdxl) StudioPromptPresets.enforceShortNegative(next) else next,
                            )
                        },
                        onLongClick = if (isCustom) ({ pendingDeleteNegChip = chip }) else null,
                    )
                }
            }
            OutlinedTextField(
                value = negativePrompt,
                onValueChange = { raw ->
                    onNegativeChange(if (isSdxl) StudioPromptPresets.enforceShortNegative(raw) else raw)
                },
                label = { Text(if (isSdxl) "Negative Prompt (Auto-capped 6 tags)" else "Negative Prompt") },
                minLines = 2,
                maxLines = 3,
                colors = glassTextFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("studio_negative_input"),
            )
        }
    }

    if (showAddPromptDialog) {
        AddCustomChipDialog(
            title = "Add Custom Prompt Chip",
            onDismiss = { showAddPromptDialog = false },
            onSave = { label, tag ->
                onAddCustomPromptChip(label, tag)
                showAddPromptDialog = false
            },
        )
    }
    if (showAddNegativeDialog) {
        AddCustomChipDialog(
            title = "Add Custom Negative Chip",
            onDismiss = { showAddNegativeDialog = false },
            onSave = { label, tag ->
                onAddCustomNegativeChip(label, tag)
                showAddNegativeDialog = false
            },
        )
    }
    pendingDeletePromptChip?.let { chip ->
        AlertDialog(
            onDismissRequest = { pendingDeletePromptChip = null },
            title = { Text("Delete Chip?") },
            text = { Text("Remove custom chip '${chip.label}'?") },
            confirmButton = {
                TextButton(onClick = {
                    onRemoveCustomPromptChip(chip)
                    pendingDeletePromptChip = null
                }) { Text("Delete", color = RoseError) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePromptChip = null }) { Text("Cancel") }
            },
        )
    }
    pendingDeleteNegChip?.let { chip ->
        AlertDialog(
            onDismissRequest = { pendingDeleteNegChip = null },
            title = { Text("Delete Negative Chip?") },
            text = { Text("Remove custom negative chip '${chip.label}'?") },
            confirmButton = {
                TextButton(onClick = {
                    onRemoveCustomNegativeChip(chip)
                    pendingDeleteNegChip = null
                }) { Text("Delete", color = RoseError) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteNegChip = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AddCustomChipDialog(
    title: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var label by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Button Label") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text("Prompt Tag(s)") },
                    singleLine = false,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = label.isNotBlank() && tag.isNotBlank(),
                onClick = { onSave(label.trim(), tag.trim()) },
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun ModelEngineCard(
    model: Model,
    isActive: Boolean,
    downloadState: ModelDownloadService.DownloadState,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val isThisDownloading =
        (downloadState as? ModelDownloadService.DownloadState.Downloading)?.modelId == model.id
    val isThisExtracting =
        (downloadState as? ModelDownloadService.DownloadState.Extracting)?.modelId == model.id
    val isAnyBusy = downloadState is ModelDownloadService.DownloadState.Downloading ||
        downloadState is ModelDownloadService.DownloadState.Extracting

    GlassCard(borderColor = if (isActive) CyanAccent else GlassCardBorder) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    model.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Text(
                    model.description,
                    fontSize = 12.sp,
                    color = Color(0xFFCBD5E1),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isActive) {
                Text(
                    "ACTIVE",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = CyanAccent,
                    modifier = Modifier
                        .background(CyanAccent.copy(alpha = 0.16f), RoundedCornerShape(50))
                        .border(1.dp, CyanAccent, RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val engineTag = when {
                model.isDit -> "DiT NPU"
                model.isSdxl && model.runOnCpu -> "SDXL CPU"
                model.isSdxl -> "SDXL NPU"
                model.runOnCpu -> "SD 1.5 CPU"
                else -> "SD 1.5 NPU"
            }
            BadgePill(engineTag, VioletAccent)
            BadgePill(model.approximateSize, CyanAccent)
            if (model.isDistilled) {
                BadgePill("Distilled CFG 1.0 • No Neg", EmeraldOk)
            } else if (model.isSdxl) {
                BadgePill("Short Neg (<=6)", AmberWarn)
            }
        }

        if (model.hardwareNote.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val isCompat = model.hardwareNote.contains("Compatible", ignoreCase = true) ||
                    model.hardwareNote.contains("Works on", ignoreCase = true)
                Icon(
                    imageVector = if (isCompat) Icons.Default.AutoAwesome else Icons.Default.Warning,
                    contentDescription = "Hardware info",
                    tint = if (isCompat) EmeraldOk else AmberWarn,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    model.hardwareNote,
                    fontSize = 11.sp,
                    color = if (isCompat) EmeraldOk else AmberWarn,
                )
            }
        }

        if (isThisDownloading) {
            val dl = downloadState as ModelDownloadService.DownloadState.Downloading
            val mbDone = dl.downloadedBytes / (1024 * 1024)
            val mbTotal = dl.totalBytes / (1024 * 1024)
            LinearProgressIndicator(
                progress = { dl.progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                color = CyanAccent,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${(dl.progress * 100).toInt()}% • ${mbDone}MB / ${mbTotal}MB", fontSize = 11.sp, color = CyanAccent)
                TextButton(onClick = onCancelDownload) {
                    Text("Cancel", color = RoseError)
                }
            }
        } else if (isThisExtracting) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(6.dp), color = EmeraldOk)
            Text("Extracting model files...", fontSize = 11.sp, color = EmeraldOk)
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (model.isDownloaded) {
                    Button(
                        onClick = onSelect,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isActive) EmeraldOk else VioletAccent,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isActive) "Selected in Studio" else "Use in Studio")
                    }
                    if (!model.isCustom) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete model", tint = RoseError)
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onDownload,
                        enabled = !isAnyBusy && !model.isCustom,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, CyanAccent),
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download (${model.approximateSize})", color = CyanAccent)
                    }
                }
            }
        }
    }
}

@Composable
fun BadgePill(text: String, accent: Color) {
    Text(
        text = text,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        color = accent,
        modifier = Modifier
            .background(accent.copy(alpha = 0.14f), RoundedCornerShape(50))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
