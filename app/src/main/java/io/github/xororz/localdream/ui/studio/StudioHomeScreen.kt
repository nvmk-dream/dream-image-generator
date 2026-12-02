package io.github.xororz.localdream.ui.studio

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import io.github.xororz.localdream.data.GenerationMode
import io.github.xororz.localdream.data.GenerationPreferences
import io.github.xororz.localdream.data.HistoryFilter
import io.github.xororz.localdream.data.HistoryManager
import io.github.xororz.localdream.data.Model
import io.github.xororz.localdream.data.ModelRepository
import io.github.xororz.localdream.data.PatchScanner
import io.github.xororz.localdream.navigation.Screen
import io.github.xororz.localdream.service.BackendService
import io.github.xororz.localdream.service.BackgroundGenerationService
import io.github.xororz.localdream.service.ModelDownloadService
import io.github.xororz.localdream.ui.screens.GenerationParameters
import io.github.xororz.localdream.ui.screens.checkBackendHealth
import io.github.xororz.localdream.ui.screens.computeAspectTargetSize
import io.github.xororz.localdream.ui.screens.defaultGenerationSize
import io.github.xororz.localdream.utils.saveImage
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val ASPECT_RATIOS = listOf("1:1", "3:4", "4:3", "9:16", "16:9")

private fun resolveTargetDimensions(
    model: Model,
    aspectRatio: String,
    patchResolutions: List<io.github.xororz.localdream.data.Resolution>,
): Pair<Int, Int> {
    if (model.usesFixedCanvas) {
        return Pair(1024, 1024)
    }
    if (model.supportsFreeResolution) {
        return when (aspectRatio) {
            "3:4" -> Pair(896, 1152)
            "4:3" -> Pair(1152, 896)
            "9:16" -> Pair(768, 1344)
            "16:9" -> Pair(1344, 768)
            else -> Pair(1024, 1024)
        }
    }
    if (model.runOnCpu) {
        return when (aspectRatio) {
            "3:4" -> Pair(384, 512)
            "4:3" -> Pair(512, 384)
            "9:16" -> Pair(384, 640)
            "16:9" -> Pair(640, 384)
            else -> Pair(512, 512)
        }
    }
    val base = defaultGenerationSize(false, false, false)
    val candidates = listOf(io.github.xororz.localdream.data.Resolution(base, base)) + patchResolutions
    val matched = when (aspectRatio) {
        "3:4", "9:16" -> candidates.firstOrNull { it.height > it.width }
        "4:3", "16:9" -> candidates.firstOrNull { it.width > it.height }
        else -> candidates.firstOrNull { it.width == it.height }
    } ?: candidates.first()
    return Pair(matched.width, matched.height)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioHomeScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val modelRepository = remember { ModelRepository.getInstance(context) }
    val chipStore = remember { StudioChipStore(context) }
    val genPrefs = remember { GenerationPreferences(context) }
    val historyManager = remember { HistoryManager(context) }

    val downloadState by ModelDownloadService.downloadState.collectAsState()
    val genState by BackgroundGenerationService.generationState.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var activeModelId by remember { mutableStateOf(chipStore.getSelectedModelId()) }

    var prompt by remember { mutableStateOf(StudioPromptPresets.PORTRAIT_PRESETS.first().prompt) }
    var negativePrompt by remember { mutableStateOf(StudioPromptPresets.DEFAULT_SD15_NEGATIVE) }
    var aspectRatio by remember { mutableStateOf("3:4") }
    var steps by remember { mutableFloatStateOf(25f) }
    var cfg by remember { mutableFloatStateOf(6.0f) }
    var seedText by remember { mutableStateOf("") }

    var customPromptChips by remember { mutableStateOf(chipStore.loadCustomPromptChips()) }
    var customNegativeChips by remember { mutableStateOf(chipStore.loadCustomNegativeChips()) }

    var resultBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var lastSeed by remember { mutableStateOf<Long?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var isPreparingBackend by remember { mutableStateOf(false) }
    var isRunning by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    LaunchedEffect(Unit) {
        modelRepository.ensureLoaded()
    }

    LaunchedEffect(downloadState) {
        when (val st = downloadState) {
            is ModelDownloadService.DownloadState.Success -> {
                modelRepository.refreshModelState(st.modelId)
                Toast.makeText(context, "Model ready: ${st.modelId}", Toast.LENGTH_SHORT).show()
            }
            is ModelDownloadService.DownloadState.Error -> {
                Toast.makeText(context, "Download failed: ${st.message}", Toast.LENGTH_LONG).show()
            }
            else -> Unit
        }
    }

    val models = modelRepository.models
    val activeModel = remember(models, activeModelId) {
        models.find { it.id == activeModelId }
            ?: models.find { it.id == "chilloutmix" }
            ?: models.firstOrNull()
    }

    fun selectModel(model: Model) {
        activeModelId = model.id
        chipStore.setSelectedModelId(model.id)
    }

    LaunchedEffect(activeModel?.id) {
        val m = activeModel ?: return@LaunchedEffect
        val defs = m.defaults
        val saved = genPrefs.getPreferences(m.id).first()
        val savedPrompt = if (saved.hasSaved) saved.prompt else defs.prompt
        val savedNeg = if (saved.hasSaved) saved.negativePrompt else defs.negativePrompt
        val savedSteps = if (saved.hasSaved) saved.steps else defs.steps
        val savedCfg = if (saved.hasSaved) saved.cfg else defs.cfg
        val savedRatio = if (saved.hasSaved) saved.aspectRatio else "3:4"

        prompt = savedPrompt.ifBlank { StudioPromptPresets.PORTRAIT_PRESETS.first().prompt }
        negativePrompt = when {
            m.isDistilled -> ""
            m.isSdxl -> StudioPromptPresets.enforceShortNegative(
                savedNeg.ifBlank { StudioPromptPresets.DEFAULT_SDXL_NEGATIVE },
            )
            else -> savedNeg.ifBlank { StudioPromptPresets.DEFAULT_SD15_NEGATIVE }
        }
        steps = savedSteps
        cfg = if (m.isDistilled) 1.0f else savedCfg
        aspectRatio = savedRatio

        val latest = historyManager.observeRecent(HistoryFilter(modelIds = setOf(m.id)), 1).first().firstOrNull()
        if (latest != null && resultBitmap == null) {
            resultBitmap = withContext(Dispatchers.IO) {
                BitmapFactory.decodeFile(latest.imageFile.absolutePath)
            }
            lastSeed = latest.params.seed
        }
    }

    val quickStudioModels = remember(models) {
        listOf(
            "chilloutmix",
            "chilloutmixcpu",
            "realvis_xl_v5_indian",
            "intorealism_xl_mnn",
            "pmaster_lightning_xl_mnn",
            "z_image_turbo",
            "cyber_realistic_v10_dmd2",
        ).mapNotNull { id -> models.find { it.id == id } }
    }

    fun runGeneration() {
        val model = activeModel ?: return
        if (!model.isDownloaded) {
            Toast.makeText(context, "Download ${model.name} first", Toast.LENGTH_SHORT).show()
            selectedTab = 1
            return
        }
        if (prompt.isBlank()) {
            Toast.makeText(context, "Enter a prompt first", Toast.LENGTH_SHORT).show()
            return
        }

        val finalNeg = when {
            model.isDistilled -> ""
            model.isSdxl -> StudioPromptPresets.enforceShortNegative(negativePrompt)
            else -> negativePrompt
        }
        val finalCfg = if (model.isDistilled) 1.0f else cfg
        val finalSteps = steps.roundToInt().coerceAtLeast(1)

        isRunning = true
        isPreparingBackend = true
        statusText = "Starting ${model.name} engine..."

        scope.launch {
            try {
                val patches = withContext(Dispatchers.IO) {
                    if (!model.runOnCpu && !model.usesFixedCanvas && !model.isDit) {
                        PatchScanner.scanAvailableResolutions(context, model.id)
                    } else {
                        emptyList()
                    }
                }
                val (genW, genH) = resolveTargetDimensions(model, aspectRatio, patches)
                val eff = computeAspectTargetSize(model.usesFixedCanvas, aspectRatio) ?: Pair(genW, genH)
                val effectiveW = eff.first
                val effectiveH = eff.second

                genPrefs.saveAllFields(
                    modelId = model.id,
                    prompt = prompt,
                    negativePrompt = finalNeg,
                    steps = finalSteps.toFloat(),
                    cfg = finalCfg,
                    seed = seedText,
                    width = genW,
                    height = genH,
                    denoiseStrength = model.defaults.denoiseStrength,
                    useOpenCL = false,
                    batchCounts = 1,
                    scheduler = model.defaults.scheduler,
                    aspectRatio = aspectRatio,
                )

                val backendIntent = Intent(context, BackendService::class.java).apply {
                    putExtra("modelId", model.id)
                    putExtra("backendType", model.backendType)
                    putExtra("width", genW)
                    putExtra("height", genH)
                    putExtra("use_opencl", false)
                }
                context.startForegroundService(backendIntent)

                var healthy = false
                checkBackendHealth(
                    backendState = BackendService.backendState,
                    servingModelId = BackendService.servingModelId,
                    expectedModelId = model.id,
                    onHealthy = { healthy = true },
                    onUnhealthy = { healthy = false },
                )

                isPreparingBackend = false
                if (!healthy) {
                    isRunning = false
                    statusText = "Engine failed to load on this chipset (${model.hardwareNote.ifEmpty { "Check SoC / RAM" }})."
                    return@launch
                }

                BackgroundGenerationService.resetState()
                statusText = "Generating ${effectiveW}×${effectiveH}..."
                val genIntent = Intent(context, BackgroundGenerationService::class.java).apply {
                    putExtra("prompt", prompt)
                    putExtra("negative_prompt", finalNeg)
                    putExtra("steps", finalSteps)
                    putExtra("cfg", finalCfg)
                    putExtra("is_distilled", model.isDistilled)
                    seedText.toLongOrNull()?.let { putExtra("seed", it) }
                    putExtra("width", genW)
                    putExtra("height", genH)
                    putExtra("effective_width", effectiveW)
                    putExtra("effective_height", effectiveH)
                    putExtra("denoise_strength", model.defaults.denoiseStrength)
                    putExtra("use_opencl", false)
                    putExtra("scheduler", model.defaults.scheduler)
                    putExtra("aspect_ratio", aspectRatio)
                    putExtra("batch_index", 0)
                    putExtra("backend_host", BackgroundGenerationService.LOCAL_BACKEND_HOST)
                }
                context.startForegroundService(genIntent)

                val finalState = BackgroundGenerationService.generationState.first {
                    it is BackgroundGenerationService.GenerationState.Complete ||
                        it is BackgroundGenerationService.GenerationState.Error
                }

                withTimeoutOrNull(4000L) {
                    BackgroundGenerationService.isServiceRunning.first { !it }
                }

                when (finalState) {
                    is BackgroundGenerationService.GenerationState.Complete -> {
                        resultBitmap = finalState.bitmap
                        lastSeed = finalState.seed
                        statusText = "Completed (${effectiveW}×${effectiveH})"
                        historyManager.saveGeneratedImage(
                            modelId = model.id,
                            bitmap = finalState.bitmap,
                            params = GenerationParameters(
                                steps = finalSteps,
                                cfg = finalCfg,
                                seed = finalState.seed,
                                prompt = prompt,
                                negativePrompt = finalNeg,
                                generationTime = "",
                                width = effectiveW,
                                height = effectiveH,
                                runOnCpu = model.runOnCpu,
                                scheduler = model.defaults.scheduler,
                                mode = GenerationMode.TXT2IMG,
                            ),
                            mode = GenerationMode.TXT2IMG,
                        )
                        BackgroundGenerationService.markBitmapConsumed()
                        BackgroundGenerationService.clearCompleteState()
                    }
                    is BackgroundGenerationService.GenerationState.Error -> {
                        statusText = finalState.message
                        BackgroundGenerationService.resetState()
                    }
                    else -> Unit
                }
            } finally {
                isPreparingBackend = false
                isRunning = false
            }
        }
    }

    DreamStudioTheme {
        FeatherStudioBackdrop {
            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = GlassBarBg),
                        title = {
                            Column {
                                Text("Dream Offline", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                                Text(
                                    activeModel?.name ?: "ChilloutMix",
                                    fontSize = 11.sp,
                                    color = CyanAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        actions = {
                            if (activeModel?.isDownloaded == true) {
                                IconButton(
                                    onClick = { navController.navigate(Screen.ModelRun.createRoute(activeModel.id)) },
                                    modifier = Modifier.testTag("studio_pro_mode_btn"),
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = "Pro Model Screen", tint = Color.White)
                                }
                            }
                            IconButton(
                                onClick = { navController.navigate(Screen.Upscale.route) },
                                modifier = Modifier.testTag("studio_upscale_btn"),
                            ) {
                                Icon(Icons.Default.HighQuality, contentDescription = "Upscale", tint = CyanAccent)
                            }
                            IconButton(
                                onClick = { navController.navigate(Screen.ModelList.route) },
                                modifier = Modifier.testTag("studio_classic_btn"),
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = "Classic Model Manager", tint = Color(0xFFCBD5E1))
                            }
                        },
                    )
                },
                bottomBar = {
                    NavigationBar(containerColor = GlassBarBg) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = CyanAccent,
                            selectedTextColor = CyanAccent,
                            indicatorColor = CyanAccent.copy(alpha = 0.16f),
                            unselectedIconColor = Color(0xFF94A3B8),
                            unselectedTextColor = Color(0xFF94A3B8),
                        )
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "Studio") },
                            label = { Text("Studio") },
                            colors = navColors,
                            modifier = Modifier.testTag("tab_studio"),
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = { Icon(Icons.Default.Download, contentDescription = "Models") },
                            label = { Text("Models") },
                            colors = navColors,
                            modifier = Modifier.testTag("tab_models"),
                        )
                        NavigationBarItem(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            icon = { Icon(Icons.Default.Collections, contentDescription = "Gallery") },
                            label = { Text("Gallery") },
                            colors = navColors,
                            modifier = Modifier.testTag("tab_gallery"),
                        )
                    }
                },
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    when (selectedTab) {
                        0 -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                GlassCard {
                                    Text("Quick Engine Switch (1-Tap)", style = MaterialTheme.typography.labelMedium, color = CyanAccent, fontWeight = FontWeight.Bold)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        quickStudioModels.forEach { qModel ->
                                            val isOn = qModel.id == activeModel?.id
                                            val suffix = if (qModel.isDownloaded) "✓" else "⬇"
                                            ToggleChipPill(
                                                label = "${qModel.name} $suffix",
                                                isOn = isOn,
                                                accent = if (qModel.isDownloaded) EmeraldOk else CyanAccent,
                                                onClick = { selectModel(qModel) },
                                            )
                                        }
                                    }

                                    activeModel?.let { m ->
                                        if (m.hardwareNote.isNotEmpty()) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Default.Warning, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(15.dp))
                                                Text(m.hardwareNote, fontSize = 11.sp, color = AmberWarn)
                                            }
                                        }
                                        if (!m.isDownloaded) {
                                            val isDl = (downloadState as? ModelDownloadService.DownloadState.Downloading)?.modelId == m.id
                                            if (isDl) {
                                                val dl = downloadState as ModelDownloadService.DownloadState.Downloading
                                                LinearProgressIndicator(
                                                    progress = { dl.progress.coerceIn(0f, 1f) },
                                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                                                    color = CyanAccent,
                                                )
                                                Text("Downloading ${m.name}: ${(dl.progress * 100).toInt()}%", fontSize = 11.sp, color = CyanAccent)
                                            } else {
                                                Button(
                                                    onClick = { m.startDownload(context) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color(0xFF04212B)),
                                                    modifier = Modifier.fillMaxWidth().testTag("studio_download_active_btn"),
                                                ) {
                                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Download ${m.name} (${m.approximateSize})")
                                                }
                                            }
                                        }
                                    }
                                }

                                GlassCard {
                                    val activeGenState = genState
                                    val displayBmp = (activeGenState as? BackgroundGenerationService.GenerationState.Progress)?.intermediateImage
                                        ?: resultBitmap

                                    if (displayBmp != null) {
                                        Image(
                                            bitmap = displayBmp.asImageBitmap(),
                                            contentDescription = "Generated preview",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(290.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color(0xFF060913)),
                                        )
                                    } else {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(150.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(GlassInputBg)
                                                .border(1.dp, GlassCardBorder, RoundedCornerShape(14.dp)),
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("Feather Glass Offline Studio", fontWeight = FontWeight.SemiBold, color = Color.White)
                                                Text("ChilloutMix + RealVisXL V5.0 + MNN 12GB CPU", fontSize = 11.sp, color = CyanAccent)
                                            }
                                        }
                                    }

                                    if (isRunning) {
                                        val pct = (activeGenState as? BackgroundGenerationService.GenerationState.Progress)?.progress ?: 0f
                                        LinearProgressIndicator(
                                            progress = { if (isPreparingBackend) 0.1f else pct.coerceIn(0.05f, 1f) },
                                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                                            color = VioletAccent,
                                        )
                                    }

                                    val seedNote = lastSeed?.let { " • Seed $it" } ?: ""
                                    val curStatus = statusText
                                    if (curStatus != null) {
                                        Text("$curStatus$seedNote", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                                    } else if (lastSeed != null) {
                                        Text("Last Seed: $lastSeed", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                                    }

                                    if (resultBitmap != null && !isRunning) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Button(
                                                onClick = {
                                                    val bmp = resultBitmap ?: return@Button
                                                    scope.launch {
                                                        saveImage(
                                                            context = context,
                                                            bitmap = bmp,
                                                            onSuccess = {
                                                                Toast.makeText(context, "Saved to Pictures/LocalDream", Toast.LENGTH_SHORT).show()
                                                            },
                                                            onError = { err ->
                                                                Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                                            },
                                                        )
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Save")
                                            }
                                            OutlinedButton(
                                                onClick = { navController.navigate(Screen.Upscale.route) },
                                                border = BorderStroke(1.dp, CyanAccent),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(Icons.Default.HighQuality, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Upscale", color = CyanAccent)
                                            }
                                        }
                                    }
                                }

                                StudioPromptSectionCard(
                                    model = activeModel,
                                    prompt = prompt,
                                    negativePrompt = negativePrompt,
                                    customPromptChips = customPromptChips,
                                    customNegativeChips = customNegativeChips,
                                    onPromptChange = { prompt = it },
                                    onNegativeChange = { negativePrompt = it },
                                    onApplyPreset = { preset ->
                                        prompt = preset.prompt
                                        negativePrompt = when {
                                            activeModel?.isDistilled == true -> ""
                                            activeModel?.isSdxl == true -> preset.sdxlNegative
                                            else -> preset.sd15Negative
                                        }
                                    },
                                    onAddCustomPromptChip = { label, tag ->
                                        val updated = (customPromptChips + PromptChip(label, tag)).distinctBy { it.tag.lowercase() }
                                        customPromptChips = updated
                                        chipStore.saveCustomPromptChips(updated)
                                    },
                                    onRemoveCustomPromptChip = { chip ->
                                        val updated = customPromptChips.filterNot { it.tag.equals(chip.tag, ignoreCase = true) }
                                        customPromptChips = updated
                                        chipStore.saveCustomPromptChips(updated)
                                    },
                                    onAddCustomNegativeChip = { label, tag ->
                                        val updated = (customNegativeChips + PromptChip(label, tag)).distinctBy { it.tag.lowercase() }
                                        customNegativeChips = updated
                                        chipStore.saveCustomNegativeChips(updated)
                                    },
                                    onRemoveCustomNegativeChip = { chip ->
                                        val updated = customNegativeChips.filterNot { it.tag.equals(chip.tag, ignoreCase = true) }
                                        customNegativeChips = updated
                                        chipStore.saveCustomNegativeChips(updated)
                                    },
                                )

                                GlassCard {
                                    Text("Aspect Ratio & Sampling", style = MaterialTheme.typography.labelMedium, color = CyanAccent, fontWeight = FontWeight.Bold)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        ASPECT_RATIOS.forEach { ratio ->
                                            ToggleChipPill(
                                                label = ratio,
                                                isOn = aspectRatio == ratio,
                                                accent = VioletAccent,
                                                onClick = { aspectRatio = ratio },
                                            )
                                        }
                                    }
                                    if (activeModel != null && !activeModel.runOnCpu && !activeModel.usesFixedCanvas && !activeModel.isDit) {
                                        Text(
                                            "Note: SD 1.5 NPU runs native 512×512 (use ChilloutMix CPU or SDXL-MNN 12GB for 3:4 / 9:16 portrait frames).",
                                            fontSize = 10.sp,
                                            color = Color(0xFFCBD5E1),
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text("Steps: ${steps.roundToInt()}", fontSize = 12.sp, color = Color.White)
                                        Text(
                                            if (activeModel?.isDistilled == true) "CFG: 1.0 (Distilled Locked)" else "CFG: ${String.format("%.1f", cfg)}",
                                            fontSize = 12.sp,
                                            color = if (activeModel?.isDistilled == true) EmeraldOk else CyanAccent,
                                        )
                                    }
                                    Slider(
                                        value = steps,
                                        onValueChange = { steps = it },
                                        valueRange = 4f..40f,
                                        colors = SliderDefaults.colors(thumbColor = VioletAccent, activeTrackColor = VioletAccent),
                                    )
                                    if (activeModel?.isDistilled != true) {
                                        Slider(
                                            value = cfg,
                                            onValueChange = { cfg = it },
                                            valueRange = 1f..10f,
                                            colors = SliderDefaults.colors(thumbColor = CyanAccent, activeTrackColor = CyanAccent),
                                        )
                                    }
                                    OutlinedTextField(
                                        value = seedText,
                                        onValueChange = { seedText = it.filter { ch -> ch.isDigit() } },
                                        label = { Text("Seed (blank = random)") },
                                        singleLine = true,
                                        colors = glassTextFieldColors(),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                Button(
                                    onClick = {
                                        if (isRunning) {
                                            BackgroundGenerationService.stop(context)
                                            isRunning = false
                                            statusText = "Stopped"
                                        } else {
                                            runGeneration()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isRunning) RoseError else VioletAccent,
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(vertical = 14.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("studio_generate_btn"),
                                ) {
                                    Icon(
                                        imageVector = if (isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                        contentDescription = null,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        if (isRunning) "Stop Generation" else "Generate Offline (${activeModel?.name ?: "ChilloutMix"})",
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }

                        1 -> StudioModelsTab(
                            models = models,
                            activeModelId = activeModel?.id ?: activeModelId,
                            downloadState = downloadState,
                            modelRepository = modelRepository,
                            onSelectModel = { model ->
                                selectModel(model)
                                if (model.isDownloaded) selectedTab = 0
                            },
                            onOpenClassicManager = { navController.navigate(Screen.ModelList.route) },
                        )

                        2 -> StudioGalleryTab(
                            historyManager = historyManager,
                            onReusePrompt = { item ->
                                val targetModel = models.find { it.id == item.modelId }
                                if (targetModel != null) selectModel(targetModel)
                                prompt = item.params.prompt
                                negativePrompt = if (targetModel?.isDistilled == true) "" else item.params.negativePrompt
                                selectedTab = 0
                            },
                            onOpenFullHistory = { navController.navigate(Screen.History.route) },
                        )
                    }
                }
            }
        }
    }
}
