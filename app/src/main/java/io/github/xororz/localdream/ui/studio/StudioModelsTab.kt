package io.github.xororz.localdream.ui.studio

import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.xororz.localdream.data.Model
import io.github.xororz.localdream.data.ModelRepository
import io.github.xororz.localdream.service.ModelDownloadService
import kotlinx.coroutines.launch

private val ONE_TAP_QUICK_IDS = listOf(
    "chilloutmix",
    "intorealism_xl_mnn",
    "pmaster_lightning_xl_mnn",
    "z_image_turbo",
    "cyber_realistic_v10_dmd2",
    "realvis_xl_v5_indian",
)

@Composable
fun StudioModelsTab(
    models: List<Model>,
    activeModelId: String,
    downloadState: ModelDownloadService.DownloadState,
    modelRepository: ModelRepository,
    onSelectModel: (Model) -> Unit,
    onOpenClassicManager: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("All") }
    var pendingDeleteModel by remember { mutableStateOf<Model?>(null) }

    var activeLoraId by remember { mutableStateOf<String?>(null) }
    var loraProgress by remember { mutableFloatStateOf(0f) }
    val loraDownloadedMap = remember {
        mutableStateMapOf<String, Boolean>().apply {
            StudioPromptPresets.PUBLIC_INDIAN_LORAS.forEach { opt ->
                put(opt.id, IndianLoraDownloader.isDownloaded(context, opt.fileName))
            }
        }
    }

    val deviceSoc = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else "ARM CPU"
    }

    val quickModels = remember(models) {
        ONE_TAP_QUICK_IDS.mapNotNull { id -> models.find { it.id == id } }
    }

    val filteredModels = remember(models, filter) {
        when (filter) {
            "Downloaded" -> models.filter { it.isDownloaded }
            "Photorealistic" -> models.filter {
                it.id.contains("chillout") || it.id.contains("realvis") ||
                    it.id.contains("intorealism") || it.id.contains("pmaster") ||
                    it.id.contains("cyber") || it.id.contains("absolute") ||
                    it.id == "z_image_turbo"
            }
            "CPU 12GB" -> models.filter { it.runOnCpu }
            "Distilled" -> models.filter { it.isDistilled }
            else -> models
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            GlassCard(borderColor = CyanAccent.copy(alpha = 0.6f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.Memory, contentDescription = "Chipset", tint = CyanAccent)
                    Column {
                        Text("1-Tap Setup • Honor X9c / Snapdragon", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text("Detected SoC: $deviceSoc • ChilloutMix NPU & SDXL-MNN 12GB CPU ready", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    quickModels.forEach { qModel ->
                        val isSelected = qModel.id == activeModelId
                        Button(
                            onClick = {
                                if (qModel.isDownloaded) {
                                    onSelectModel(qModel)
                                } else {
                                    onSelectModel(qModel)
                                    qModel.startDownload(context)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = when {
                                    isSelected -> EmeraldOk
                                    qModel.isDownloaded -> VioletAccent
                                    else -> Color(0xFF1E293B)
                                },
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = if (qModel.isDownloaded) Icons.Default.CheckCircle else Icons.Default.Download,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${qModel.name} (${qModel.approximateSize})",
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        item {
            GlassCard(borderColor = VioletAccent.copy(alpha = 0.55f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "Indian LoRA", tint = VioletAccent, modifier = Modifier.size(18.dp))
                        Text("HuggingFace Indian Portrait LoRAs", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                }
                Text(
                    "Auto-downloads public South-Asian/Indian portrait LoRA .safetensors to Downloads/DreamOffline_LoRA.",
                    fontSize = 11.sp,
                    color = Color(0xFFCBD5E1),
                )

                StudioPromptPresets.PUBLIC_INDIAN_LORAS.forEach { opt ->
                    val isDone = loraDownloadedMap[opt.id] == true
                    val isDownloadingThis = activeLoraId == opt.id
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(opt.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                Text(opt.compatNote, fontSize = 10.sp, color = Color(0xFFCBD5E1))
                            }
                            if (isDone) {
                                BadgePill("Ready", EmeraldOk)
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        if (activeLoraId == null) {
                                            activeLoraId = opt.id
                                            loraProgress = 0f
                                            scope.launch {
                                                val res = IndianLoraDownloader.downloadLora(context, opt) { p ->
                                                    loraProgress = p
                                                }
                                                activeLoraId = null
                                                res.onSuccess {
                                                    loraDownloadedMap[opt.id] = true
                                                    Toast.makeText(context, "LoRA saved: Downloads/DreamOffline_LoRA/${opt.fileName}", Toast.LENGTH_LONG).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, "LoRA download failed: ${err.message}", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        }
                                    },
                                    enabled = activeLoraId == null,
                                    border = BorderStroke(1.dp, VioletAccent),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("1-Tap Get", fontSize = 11.sp, color = VioletAccent)
                                }
                            }
                        }
                        if (isDownloadingThis) {
                            LinearProgressIndicator(
                                progress = { loraProgress },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                                color = VioletAccent,
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onOpenClassicManager,
                    border = BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Build, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open LoRA + Safetensors Merger / Classic Manager", color = CyanAccent, fontSize = 12.sp)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("All", "Photorealistic", "CPU 12GB", "Distilled", "Downloaded").forEach { f ->
                    ToggleChipPill(
                        label = f,
                        isOn = filter == f,
                        accent = CyanAccent,
                        onClick = { filter = f },
                    )
                }
            }
        }

        items(filteredModels, key = { it.id }) { model ->
            ModelEngineCard(
                model = model,
                isActive = model.id == activeModelId,
                downloadState = downloadState,
                onSelect = { onSelectModel(model) },
                onDownload = { model.startDownload(context) },
                onCancelDownload = { cancelModelDownload(context) },
                onDelete = { pendingDeleteModel = model },
            )
        }
    }

    pendingDeleteModel?.let { model ->
        AlertDialog(
            onDismissRequest = { pendingDeleteModel = null },
            title = { Text("Delete ${model.name}?") },
            text = { Text("Removes downloaded model files from device storage (keeps your generated images).") },
            confirmButton = {
                TextButton(onClick = {
                    val m = model
                    pendingDeleteModel = null
                    scope.launch {
                        m.deleteModel(context, keepHistory = true)
                        modelRepository.refreshModelState(m.id)
                    }
                }) { Text("Delete", color = RoseError) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteModel = null }) { Text("Cancel") }
            },
        )
    }
}

fun cancelModelDownload(context: Context) {
    context.startService(
        Intent(context, ModelDownloadService::class.java).apply {
            action = ModelDownloadService.ACTION_CANCEL_DOWNLOAD
        },
    )
}
