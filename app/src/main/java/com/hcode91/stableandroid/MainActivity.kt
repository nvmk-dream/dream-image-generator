package com.hcode91.stableandroid

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.random.Random

class MainActivity : Activity() {

    private data class Choice(val label: String, val value: Int) {
        override fun toString() = label
    }

    private data class SizeChoice(val label: String, val width: Int, val height: Int) {
        override fun toString() = label
    }

    private data class PromptChip(val label: String, val tag: String)

    private data class GeneratedResult(
        val bitmap: Bitmap,
        val seed: Long,
        val width: Int,
        val height: Int,
        val steps: Int,
        val cfg: Float,
        val sampler: String,
        val scheduler: String,
        val elapsedSec: Int,
        val prompt: String,
        val negative: String,
        var savedUri: Uri? = null,
    )

    private val imgSizes = listOf(
        SizeChoice("512 × 512 (Square · Fast)", 512, 512),
        SizeChoice("512 × 768 (Portrait · Best)", 512, 768),
        SizeChoice("768 × 512 (Landscape)", 768, 512),
        SizeChoice("384 × 512 (Ultra Fast)", 384, 512),
        SizeChoice("512 × 640 (4:5 Photo)", 512, 640),
    )

    private val samplers = listOf(
        Choice("Euler a", 1),
        Choice("Euler", 0),
        Choice("DPM++ 2M", 5),
        Choice("DPM++ 2M v2", 6),
        Choice("DDIM", 10),
        Choice("LCM", 9),
    )

    private val schedulers = listOf(
        Choice("Default", -1),
        Choice("Discrete", 0),
        Choice("Karras", 1),
        Choice("Exponential", 2),
        Choice("LCM", 9),
    )

    private val computes = listOf(
        Choice("CPU", 0),
        Choice("GPU (Vulkan · Honor X9c)", 1),
        Choice("GPU + CPU VAE", 2),
        Choice("GPU UNet only", 3),
    )

    private val weightTypes = listOf(
        Choice("Q8_0 (Best for 8–12GB RAM)", 8),
        Choice("F16 (Full FP16)", 1),
        Choice("As stored in file", -1),
        Choice("Q5_0 (Less RAM)", 6),
        Choice("Q4_0 (Minimum RAM)", 2),
    )

    // Screens & navigation
    private lateinit var screenHome: View
    private lateinit var screenSettings: View
    private lateinit var frontScroll: ScrollView

    // Header & status
    private lateinit var txtModelQuick: TextView
    private lateinit var btnQuickLoad: Button
    private lateinit var btnTurbo: Button
    private lateinit var btnSettings: Button
    private lateinit var btnBackSettings: Button
    private lateinit var progress: ProgressBar
    private lateinit var txtStatus: TextView
    private lateinit var btnCancel: Button
    private lateinit var progressSettings: ProgressBar
    private lateinit var txtSettingsStatus: TextView
    private lateinit var btnSettingsCancel: Button

    // Output preview
    private lateinit var previewView: ZoomImageView
    private lateinit var emptyPreviewOverlay: View
    private lateinit var rowResultActions: View
    private lateinit var btnPrev: Button
    private lateinit var txtResultIndex: TextView
    private lateinit var btnNext: Button
    private lateinit var btnSave: Button
    private lateinit var btnShare: Button
    private lateinit var btnInfo: Button

    // Prompt & Tokens
    private lateinit var editPrompt: EditText
    private lateinit var btnClearPrompt: Button
    private lateinit var txtTokenSummary: TextView
    private lateinit var btnTokenViewer: Button
    private lateinit var progTokens: ProgressBar
    private lateinit var layoutTokenViewer: View
    private lateinit var txtTokenNegSummary: TextView
    private lateinit var rowTokenPills: LinearLayout
    private lateinit var rowPromptCategories: LinearLayout
    private lateinit var rowPromptChips: LinearLayout
    private lateinit var btnGenerate: Button

    // Settings
    private lateinit var txtModel: TextView
    private lateinit var btnDlChillout: Button
    private lateinit var btnLoadModel: Button
    private lateinit var btnPickLocalModel: Button
    private lateinit var btnDlLcm: Button
    private lateinit var btnDlTurnip: Button
    private lateinit var btnRemoveTurnip: Button
    private lateinit var txtDriverStatus: TextView
    private lateinit var chkMirror: CheckBox
    private lateinit var chkAutoLoad: CheckBox
    private lateinit var editNegative: EditText
    private lateinit var spinImgSize: Spinner
    private lateinit var editSteps: EditText
    private lateinit var editCfg: EditText
    private lateinit var editImages: EditText
    private lateinit var spinSampler: Spinner
    private lateinit var spinScheduler: Spinner
    private lateinit var editSeed: EditText
    private lateinit var editClipSkip: EditText
    private lateinit var editLoraStrength: EditText
    private lateinit var spinCompute: Spinner
    private lateinit var spinWeights: Spinner
    private lateinit var editThreads: EditText
    private lateinit var chkAutoSave: CheckBox
    private lateinit var chkFlash: CheckBox
    private lateinit var chkMmap: CheckBox
    private lateinit var chkFastVae: CheckBox
    private lateinit var chkGpuSafe: CheckBox
    private lateinit var chkGpuF32: CheckBox
    private lateinit var txtLog: TextView
    private lateinit var btnCopyLog: Button
    private lateinit var btnClearLog: Button

    private val prefs by lazy { getSharedPreferences("dream_settings", MODE_PRIVATE) }
    private val ui = Handler(Looper.getMainLooper())
    private val logFile by lazy { File(filesDir, "app.log") }

    private val results = mutableListOf<GeneratedResult>()
    private var resultIdx = -1

    private var selectedChipCategory = "All"
    private var modelFile: File? = null
    private var loraFile: File? = null
    private var loadedModelName: String? = null
    private var loadedBackend = "cpu"
    private var loadedWithTae = false

    @Volatile private var busy = false
    @Volatile private var generating = false
    @Volatile private var downloading = false
    @Volatile private var cancelled = false
    @Volatile private var downloadToken = 0L

    private var turboEnabled = false
    private var customDriverActive = false
    private var startupNotes = ""
    private var defaultThreads = 4
    private var lastStage = ""

    private val progressPoll = object : Runnable {
        override fun run() {
            if (!busy) return
            val s = SdNative.drainLog()
            if (s.isNotEmpty()) appendLog(s)
            if (generating) {
                val p = SdNative.progress()
                val stage = SdNative.stage()
                if (stage.isNotEmpty() && stage != lastStage) {
                    lastStage = stage
                    appendLog("Stage: $stage")
                }
                val cur = p.getOrNull(0) ?: 0
                val total = p.getOrNull(1) ?: 0
                val imgCur = (p.getOrNull(2) ?: 0).coerceAtLeast(1)
                val imgTotal = (p.getOrNull(3) ?: 1).coerceAtLeast(1)
                val stepSec = SdNative.lastStepTime()
                if (total > 0 && cur > 0) {
                    progress.isIndeterminate = false
                    progressSettings.isIndeterminate = false
                    progress.max = total
                    progressSettings.max = total
                    progress.progress = cur.coerceAtMost(total)
                    progressSettings.progress = cur.coerceAtMost(total)
                    val rem = (total - cur).coerceAtLeast(0)
                    val eta = if (stepSec > 0.05f) " · ~${(rem * stepSec).toInt()}s" else ""
                    val prefix = if (imgTotal > 1) "Image $imgCur/$imgTotal · " else ""
                    val msg = "${prefix}Step $cur/$total$eta"
                    txtStatus.text = msg
                    txtSettingsStatus.text = msg
                    WorkService.update(this@MainActivity, msg, cur, total)
                } else {
                    val msg = if (stage.isNotEmpty()) stage else "Generating image…"
                    txtStatus.text = msg
                    txtSettingsStatus.text = msg
                }
            }
            ui.postDelayed(this, 350L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyGpuEnv()
        super.onCreate(savedInstanceState)
        installCrashLogger()
        setContentView(R.layout.activity_main)
        applyEdgeToEdge()
        bindViews()
        setupSpinners()
        loadPrefs()
        discoverLocalModels()
        setupListeners()
        setupPromptChips()
        checkGpuCrashMarker()
        notePreviousExit()

        ui.post {
            val hw = try { SdNative.systemInfo() } catch (_: Throwable) { "" }
            val ramMb = ActivityManager.MemoryInfo().let {
                getSystemService(ActivityManager::class.java).getMemoryInfo(it)
                (it.totalMem / (1024 * 1024)).toInt()
            }
            defaultThreads = try {
                SdNative.physicalCores().coerceIn(2, 6)
            } catch (_: Throwable) { 4 }
            if (!prefs.contains("threads")) editThreads.setText(defaultThreads.toString())
            appendLog("Dream Image started · RAM: ${ramMb} MB · $hw")
            if (startupNotes.isNotEmpty()) appendLog(startupNotes.trimEnd())
            updateUi()
            if (chkAutoLoad.isChecked && modelFile != null && !SdNative.isLoaded()) {
                loadSelectedModel(autoTriggered = true)
            }
        }
    }

    override fun onDestroy() {
        ui.removeCallbacks(progressPoll)
        if (isFinishing) savePrefs()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (screenSettings.visibility == View.VISIBLE) {
            showSettings(false)
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data ?: return
        if (requestCode == REQ_PICK_MODEL) {
            importLocalModel(uri)
        }
    }

    private fun bindViews() {
        screenHome = findViewById(R.id.screenHome)
        screenSettings = findViewById(R.id.screenSettings)
        frontScroll = findViewById(R.id.frontScroll)

        txtModelQuick = findViewById(R.id.txtModelQuick)
        btnQuickLoad = findViewById(R.id.btnQuickLoad)
        btnTurbo = findViewById(R.id.btnTurbo)
        btnSettings = findViewById(R.id.btnSettings)
        btnBackSettings = findViewById(R.id.btnBackSettings)
        progress = findViewById(R.id.progress)
        txtStatus = findViewById(R.id.txtStatus)
        btnCancel = findViewById(R.id.btnCancel)
        progressSettings = findViewById(R.id.progressSettings)
        txtSettingsStatus = findViewById(R.id.txtSettingsStatus)
        btnSettingsCancel = findViewById(R.id.btnSettingsCancel)

        previewView = findViewById(R.id.previewView)
        emptyPreviewOverlay = findViewById(R.id.emptyPreviewOverlay)
        rowResultActions = findViewById(R.id.rowResultActions)
        btnPrev = findViewById(R.id.btnPrev)
        txtResultIndex = findViewById(R.id.txtResultIndex)
        btnNext = findViewById(R.id.btnNext)
        btnSave = findViewById(R.id.btnSave)
        btnShare = findViewById(R.id.btnShare)
        btnInfo = findViewById(R.id.btnInfo)

        editPrompt = findViewById(R.id.editPrompt)
        btnClearPrompt = findViewById(R.id.btnClearPrompt)
        txtTokenSummary = findViewById(R.id.txtTokenSummary)
        btnTokenViewer = findViewById(R.id.btnTokenViewer)
        progTokens = findViewById(R.id.progTokens)
        layoutTokenViewer = findViewById(R.id.layoutTokenViewer)
        txtTokenNegSummary = findViewById(R.id.txtTokenNegSummary)
        rowTokenPills = findViewById(R.id.rowTokenPills)
        rowPromptCategories = findViewById(R.id.rowPromptCategories)
        rowPromptChips = findViewById(R.id.rowPromptChips)
        btnGenerate = findViewById(R.id.btnGenerate)

        txtModel = findViewById(R.id.txtModel)
        btnDlChillout = findViewById(R.id.btnDlChillout)
        btnLoadModel = findViewById(R.id.btnLoadModel)
        btnPickLocalModel = findViewById(R.id.btnPickLocalModel)
        btnDlLcm = findViewById(R.id.btnDlLcm)
        btnDlTurnip = findViewById(R.id.btnDlTurnip)
        btnRemoveTurnip = findViewById(R.id.btnRemoveTurnip)
        txtDriverStatus = findViewById(R.id.txtDriverStatus)
        chkMirror = findViewById(R.id.chkMirror)
        chkAutoLoad = findViewById(R.id.chkAutoLoad)
        editNegative = findViewById(R.id.editNegative)
        spinImgSize = findViewById(R.id.spinImgSize)
        editSteps = findViewById(R.id.editSteps)
        editCfg = findViewById(R.id.editCfg)
        editImages = findViewById(R.id.editImages)
        spinSampler = findViewById(R.id.spinSampler)
        spinScheduler = findViewById(R.id.spinScheduler)
        editSeed = findViewById(R.id.editSeed)
        editClipSkip = findViewById(R.id.editClipSkip)
        editLoraStrength = findViewById(R.id.editLoraStrength)
        spinCompute = findViewById(R.id.spinCompute)
        spinWeights = findViewById(R.id.spinWeights)
        editThreads = findViewById(R.id.editThreads)
        chkAutoSave = findViewById(R.id.chkAutoSave)
        chkFlash = findViewById(R.id.chkFlash)
        chkMmap = findViewById(R.id.chkMmap)
        chkFastVae = findViewById(R.id.chkFastVae)
        chkGpuSafe = findViewById(R.id.chkGpuSafe)
        chkGpuF32 = findViewById(R.id.chkGpuF32)
        txtLog = findViewById(R.id.txtLog)
        btnCopyLog = findViewById(R.id.btnCopyLog)
        btnClearLog = findViewById(R.id.btnClearLog)
    }

    private fun <T> spinnerAdapter(items: List<T>) =
        ArrayAdapter(this, android.R.layout.simple_spinner_item, items).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

    private fun setupSpinners() {
        spinImgSize.adapter = spinnerAdapter(imgSizes)
        spinSampler.adapter = spinnerAdapter(samplers)
        spinScheduler.adapter = spinnerAdapter(schedulers)
        spinCompute.adapter = spinnerAdapter(computes)
        spinWeights.adapter = spinnerAdapter(weightTypes)
    }

    private fun loadPrefs() {
        editPrompt.setText(prefs.getString("prompt", ""))
        editNegative.setText(prefs.getString("negative", DEFAULT_NEGATIVE))
        spinImgSize.setSelection(prefs.getInt("imgSizeIdx", 1).coerceIn(0, imgSizes.lastIndex))
        editSteps.setText(prefs.getString("steps", "20"))
        editCfg.setText(prefs.getString("cfg", "7.0"))
        editImages.setText(prefs.getString("images", "1"))
        spinSampler.setSelection(prefs.getInt("sampler", 2).coerceIn(0, samplers.lastIndex))
        spinScheduler.setSelection(prefs.getInt("scheduler", 2).coerceIn(0, schedulers.lastIndex))
        editSeed.setText(prefs.getString("seed", "-1"))
        editClipSkip.setText(prefs.getString("clipSkip", "2"))
        editLoraStrength.setText(prefs.getString("loraStrength", "0.9"))
        spinCompute.setSelection(prefs.getInt("compute", 1).coerceIn(0, computes.lastIndex))
        spinWeights.setSelection(prefs.getInt("weights", 0).coerceIn(0, weightTypes.lastIndex))
        editThreads.setText(prefs.getString("threads", "4"))

        chkMirror.isChecked = prefs.getBoolean("mirror", false)
        chkAutoLoad.isChecked = prefs.getBoolean("autoLoad", true)
        chkAutoSave.isChecked = prefs.getBoolean("autoSave", true)
        chkFlash.isChecked = prefs.getBoolean("flash", true)
        chkMmap.isChecked = prefs.getBoolean("mmap", true)
        chkFastVae.isChecked = prefs.getBoolean("fastVae", false)
        chkGpuSafe.isChecked = prefs.getBoolean("gpuSafe", true)
        chkGpuF32.isChecked = prefs.getBoolean("gpuF32", false)
        turboEnabled = prefs.getBoolean("turbo", false)
    }

    private fun savePrefs() {
        prefs.edit()
            .putString("prompt", editPrompt.text.toString())
            .putString("negative", editNegative.text.toString())
            .putInt("imgSizeIdx", spinImgSize.selectedItemPosition)
            .putString("steps", editSteps.text.toString())
            .putString("cfg", editCfg.text.toString())
            .putString("images", editImages.text.toString())
            .putInt("sampler", spinSampler.selectedItemPosition)
            .putInt("scheduler", spinScheduler.selectedItemPosition)
            .putString("seed", editSeed.text.toString())
            .putString("clipSkip", editClipSkip.text.toString())
            .putString("loraStrength", editLoraStrength.text.toString())
            .putInt("compute", spinCompute.selectedItemPosition)
            .putInt("weights", spinWeights.selectedItemPosition)
            .putString("threads", editThreads.text.toString())
            .putBoolean("mirror", chkMirror.isChecked)
            .putBoolean("autoLoad", chkAutoLoad.isChecked)
            .putBoolean("autoSave", chkAutoSave.isChecked)
            .putBoolean("flash", chkFlash.isChecked)
            .putBoolean("mmap", chkMmap.isChecked)
            .putBoolean("fastVae", chkFastVae.isChecked)
            .putBoolean("gpuSafe", chkGpuSafe.isChecked)
            .putBoolean("gpuF32", chkGpuF32.isChecked)
            .putBoolean("turbo", turboEnabled)
            .apply()
    }

    private fun discoverLocalModels() {
        val lib = ModelStore.library(this)
        val chill = lib.firstOrNull { it.name.equals(ModelDownloader.chilloutMix.fileName, true) }
        modelFile = chill ?: lib.firstOrNull()
        val lcm = File(ModelStore.dir(this, "loras"), ModelDownloader.lcmLora.fileName)
        loraFile = if (lcm.exists() && ModelStore.checkFile(lcm) == null) lcm else null
        if (loraFile == null && turboEnabled) {
            turboEnabled = false
        }
    }

    private fun setupListeners() {
        btnSettings.setOnClickListener { showSettings(true) }
        btnBackSettings.setOnClickListener { showSettings(false) }

        btnQuickLoad.setOnClickListener {
            if (busy) return@setOnClickListener
            discoverLocalModels()
            if (modelFile == null) {
                confirmDownloadSpec(ModelDownloader.chilloutMix)
            } else {
                loadSelectedModel(autoTriggered = false)
            }
        }

        btnTurbo.setOnClickListener { toggleTurbo() }
        btnGenerate.setOnClickListener { startGeneration() }

        btnCancel.setOnClickListener { cancelActiveWork() }
        btnSettingsCancel.setOnClickListener { cancelActiveWork() }

        btnClearPrompt.setOnClickListener {
            editPrompt.setText("")
            renderPromptChips()
            updateTokenViewer()
        }

        btnTokenViewer.setOnClickListener {
            val open = layoutTokenViewer.visibility != View.VISIBLE
            layoutTokenViewer.visibility = if (open) View.VISIBLE else View.GONE
            btnTokenViewer.text = if (open) "Tokens ▴" else "Tokens ▾"
            if (open) updateTokenViewer()
        }

        val tokenWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateTokenViewer()
                renderPromptChips()
            }
        }
        editPrompt.addTextChangedListener(tokenWatcher)
        editNegative.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { updateTokenViewer() }
        })

        btnPrev.setOnClickListener {
            if (resultIdx > 0) {
                resultIdx--
                showCurrentResult()
            }
        }
        btnNext.setOnClickListener {
            if (resultIdx in 0 until results.lastIndex) {
                resultIdx++
                showCurrentResult()
            }
        }
        btnSave.setOnClickListener { saveCurrentResultManual() }
        btnShare.setOnClickListener { shareCurrentResult() }
        btnInfo.setOnClickListener { showCurrentResultInfo() }

        btnDlChillout.setOnClickListener { confirmDownloadSpec(ModelDownloader.chilloutMix) }
        btnLoadModel.setOnClickListener { loadSelectedModel(autoTriggered = false) }
        btnPickLocalModel.setOnClickListener {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            startActivityForResult(i, REQ_PICK_MODEL)
        }
        btnDlLcm.setOnClickListener { confirmDownloadSpec(ModelDownloader.lcmLora) }
        btnDlTurnip.setOnClickListener { confirmDownloadSpec(ModelDownloader.turnipDriver) }
        btnRemoveTurnip.setOnClickListener {
            GpuDriver.remove(this)
            prefs.edit().putBoolean("driverEnabled", true).apply()
            customDriverActive = false
            appendLog("Removed custom Turnip driver. Restart app to use system Vulkan driver.")
            toast("Turnip driver removed")
            updateUi()
        }

        val envCheckChange: (View) -> Unit = {
            savePrefs()
            toast("Restart the app for GPU environment setting changes to take effect")
        }
        chkGpuSafe.setOnClickListener(envCheckChange)
        chkGpuF32.setOnClickListener(envCheckChange)

        btnCopyLog.setOnClickListener {
            getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Dream Image Log", txtLog.text))
            toast("Logs copied")
        }
        btnClearLog.setOnClickListener {
            txtLog.text = ""
            try { logFile.writeText("") } catch (_: Throwable) { }
        }

        val saveSpin = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { savePrefs() }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        spinImgSize.onItemSelectedListener = saveSpin
        spinSampler.onItemSelectedListener = saveSpin
        spinScheduler.onItemSelectedListener = saveSpin
        spinCompute.onItemSelectedListener = saveSpin
        spinWeights.onItemSelectedListener = saveSpin
    }

    private fun showSettings(show: Boolean) {
        screenSettings.visibility = if (show) View.VISIBLE else View.GONE
        screenHome.visibility = if (show) View.GONE else View.VISIBLE
        if (!show) savePrefs()
        updateUi()
    }

    // --------------------------------------------------------- Model Load & Download

    private fun confirmDownloadSpec(spec: ModelDownloader.Spec) {
        if (busy) return
        val useMirror = chkMirror.isChecked
        val dir = if (spec.id.startsWith("turnip_")) File(filesDir, "tmp_dl") else ModelStore.dir(this, spec.folder)
        val part = File(dir, "${spec.fileName}.part")
        val resume = if (part.exists() && part.length() > 1024 * 1024) {
            "\n• Resuming from ${ModelStore.gb(part.length())}"
        } else ""
        val sizeStr = if (spec.approxBytes >= 1_000_000_000L) {
            ModelStore.gb(spec.approxBytes)
        } else {
            "${spec.approxBytes / (1024 * 1024)} MB"
        }
        AlertDialog.Builder(this)
            .setTitle("Download ${spec.title}")
            .setMessage(
                "Download ${spec.title} (~$sizeStr)?\n\n" +
                "• ${spec.subtitle}\n" +
                "• Runs 100% offline on device after download$resume"
            )
            .setPositiveButton("Download") { _, _ -> startSpecDownload(spec, useMirror) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun startSpecDownload(spec: ModelDownloader.Spec, useMirror: Boolean) {
        if (busy) return
        val token = ++downloadToken
        downloading = true
        setBusy(true, "Connecting: ${spec.title}…")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WorkService.start(this, "Downloading ${spec.title}…")
        appendLog("Downloading ${spec.fileName}…")
        thread(name = "dream-dl") {
            try {
                val targetDir = if (spec.id.startsWith("turnip_")) File(filesDir, "tmp_dl") else null
                val clearOther = spec.folder == "loras" || spec.folder == "models"
                val file = ModelDownloader.downloadSpec(this, spec, useMirror, targetDir, clearOther) { done, total ->
                    ui.post { updateDownloadProgressUi(token, spec.title, done, total) }
                }
                if (spec.id.startsWith("turnip_")) {
                    val info = GpuDriver.install(this, Uri.fromFile(file))
                    file.delete()
                    ui.post {
                        downloadToken++
                        downloading = false
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        prefs.edit().putBoolean("driverEnabled", true).apply()
                        WorkService.finish(this, "Turnip GPU driver ready", false)
                        setBusy(false, "Turnip GPU driver installed: ${info.name}")
                        appendLog("Turnip driver installed: ${info.name}. Restart app to activate.")
                        toast("Driver installed! Restart app to activate.")
                    }
                    return@thread
                }
                ui.post {
                    downloadToken++
                    downloading = false
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    WorkService.finish(this, "${spec.title} downloaded", true)
                    discoverLocalModels()
                    if (spec.folder == "loras") {
                        enableTurboSettings()
                        setBusy(false, "LCM LoRA ready · Turbo ON (8 steps)")
                        appendLog("LCM LoRA ready: ${file.name}")
                        toast("LCM LoRA downloaded! Turbo ON (8 steps)")
                    } else {
                        savePrefs()
                        setBusy(false, "ChilloutMix downloaded · Loading…")
                        appendLog("ChilloutMix ready: ${file.name} (${ModelStore.gb(file.length())})")
                        loadSelectedModel(autoTriggered = true)
                    }
                }
            } catch (t: Throwable) {
                ui.post {
                    downloadToken++
                    downloading = false
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    WorkService.finish(this, "Download stopped", false)
                    val msg = t.message ?: "Download failed"
                    setBusy(false, msg)
                    appendLog("Download error (${spec.fileName}): $msg")
                    if (t is InterruptedException) {
                        toast(msg)
                    } else if (!isFinishing && !isDestroyed) {
                        AlertDialog.Builder(this)
                            .setTitle("Download Failed")
                            .setMessage("$msg\n\nPartial progress is saved (.part), so Retry will resume.")
                            .setPositiveButton("Retry") { _, _ -> startSpecDownload(spec, useMirror) }
                            .setNegativeButton("Close", null)
                            .show()
                    }
                }
            }
        }
    }

    private fun updateDownloadProgressUi(token: Long, label: String, done: Long, total: Long) {
        if (token != downloadToken || !downloading) return
        val pct = if (total > 0) ((done * 1000L) / total).toInt().coerceIn(0, 1000) else 0
        progress.isIndeterminate = total <= 0
        progressSettings.isIndeterminate = total <= 0
        if (total > 0) {
            progress.max = 1000
            progress.progress = pct
            progressSettings.max = 1000
            progressSettings.progress = pct
        }
        val sizeStr = if (total >= 500L * 1024 * 1024) {
            "${ModelStore.gb(done)} / ${ModelStore.gb(total)}"
        } else {
            "${done / (1024 * 1024)} MB / ${maxOf(1L, total / (1024 * 1024))} MB"
        }
        val msg = if (done <= 0L) "Connecting: $label…" else "$label: $sizeStr"
        txtStatus.text = msg
        txtSettingsStatus.text = msg
        WorkService.update(this, msg, pct, 1000)
    }

    private fun importLocalModel(uri: Uri) {
        if (busy) return
        setBusy(true, "Copying local .safetensors model…")
        thread(name = "dream-import") {
            try {
                val f = ModelStore.import(this, uri, folder = "models", keepOthers = false) { done, total ->
                    ui.post {
                        val msg = if (total > 0) "Copying: ${ModelStore.gb(done)} / ${ModelStore.gb(total)}" else "Copying model…"
                        txtStatus.text = msg
                        txtSettingsStatus.text = msg
                    }
                }
                ModelStore.checkFile(f)?.let { throw IllegalStateException(it) }
                ui.post {
                    modelFile = f
                    setBusy(false, "Imported ${f.name} · Loading…")
                    appendLog("Imported local model: ${f.name} (${ModelStore.gb(f.length())})")
                    loadSelectedModel(autoTriggered = true)
                }
            } catch (t: Throwable) {
                ui.post {
                    setBusy(false, t.message ?: "Import failed")
                    appendLog("Import error: ${t.message}")
                    toast(t.message ?: "Import failed")
                }
            }
        }
    }

    private fun loadSelectedModel(autoTriggered: Boolean, thenGenerate: Boolean = false) {
        val file = modelFile ?: run {
            if (!autoTriggered) confirmDownloadSpec(ModelDownloader.chilloutMix)
            return
        }
        if (busy) return
        savePrefs()
        val threads = editThreads.text.toString().toIntOrNull()?.coerceIn(1, 8) ?: defaultThreads
        val wtype = (spinWeights.selectedItem as Choice).value
        val flash = chkFlash.isChecked
        val mmap = chkMmap.isChecked
        val computeMode = (spinCompute.selectedItem as Choice).value
        val fastVae = chkFastVae.isChecked
        val wantGpu = computeMode != 0
        if (customDriverActive || wantGpu) markGpuInFlight(true)

        val name = file.name
        setBusy(true, if (wantGpu) "Loading ChilloutMix on GPU…" else "Loading ChilloutMix on CPU…")
        WorkService.start(this, "Loading ChilloutMix…")
        val started = System.currentTimeMillis()
        thread(name = "dream-load") {
            try {
                ModelStore.checkFile(file)?.let { throw IllegalStateException(it) }
                SdNative.freeModel()
                var backend = "cpu"
                var gpuName = ""
                if (wantGpu) {
                    val devices = SdNative.listDevices().lines().filter { it.isNotBlank() }
                    ui.post { appendLog("Devices:\n" + devices.joinToString("\n") { "  " + it.replace('\t', ' ') }) }
                    val vk = devices.firstOrNull { it.startsWith("vulkan", ignoreCase = true) }
                    if (vk != null) {
                        val dev = vk.substringBefore('\t').lowercase()
                        backend = when (computeMode) {
                            2 -> "all=$dev,vae=cpu"
                            3 -> "all=cpu,diffusion=$dev"
                            else -> dev
                        }
                        gpuName = vk.substringAfter('\t', "")
                    } else {
                        ui.post { appendLog("No Vulkan GPU found. Falling back to CPU.") }
                    }
                }
                val taesd = if (fastVae) taesdFile()?.absolutePath else null
                val version = SdNative.loadModel(file.absolutePath, null, threads, wtype, flash, mmap, backend, taesd, null)
                markGpuInFlight(false)
                loadedBackend = backend
                loadedWithTae = taesd != null
                val secs = ((System.currentTimeMillis() - started) / 1000L).toInt()
                ui.post {
                    loadedModelName = name
                    WorkService.finish(this, "ChilloutMix loaded", false)
                    val where = if (backend == "cpu") "CPU" else "GPU ${gpuName.ifEmpty { backend }}"
                    setBusy(false, "ChilloutMix Ready ($where · ${secs}s)")
                    appendLog("Loaded $version ($name) on $where in ${secs}s" + if (loadedWithTae) " · Fast VAE" else "")
                    if (thenGenerate) startGeneration()
                }
            } catch (t: Throwable) {
                markGpuInFlight(false)
                ui.post {
                    loadedModelName = null
                    WorkService.finish(this, "Model load failed", false)
                    val err = t.message ?: "Load failed"
                    setBusy(false, err)
                    appendLog("Load error: $err")
                    if (loadedBackend != "cpu") gpuFailureHint()
                    toast(err)
                }
            }
        }
    }

    // --------------------------------------------------------- Turbo Mode (LCM LoRA)

    private fun toggleTurbo() {
        if (busy) return
        discoverLocalModels()
        if (!turboEnabled) {
            if (loraFile == null) {
                confirmDownloadSpec(ModelDownloader.lcmLora)
                return
            }
            enableTurboSettings()
            toast("Turbo ON (8 steps · LCM)")
        } else {
            turboEnabled = false
            spinSampler.setSelection(prefs.getInt("preTurboSampler", 2).coerceIn(0, samplers.lastIndex))
            spinScheduler.setSelection(prefs.getInt("preTurboScheduler", 2).coerceIn(0, schedulers.lastIndex))
            editSteps.setText(prefs.getString("preTurboSteps", "20"))
            editCfg.setText(prefs.getString("preTurboCfg", "7.0"))
            savePrefs()
            updateUi()
            toast("Turbo OFF (Quality mode restored)")
        }
    }

    private fun enableTurboSettings() {
        if (!turboEnabled) {
            prefs.edit()
                .putInt("preTurboSampler", spinSampler.selectedItemPosition)
                .putInt("preTurboScheduler", spinScheduler.selectedItemPosition)
                .putString("preTurboSteps", editSteps.text.toString())
                .putString("preTurboCfg", editCfg.text.toString())
                .apply()
        }
        turboEnabled = true
        val lcmIdx = samplers.indexOfFirst { it.label == "LCM" }
        val lcmSched = schedulers.indexOfFirst { it.label == "LCM" }
        if (lcmIdx >= 0) spinSampler.setSelection(lcmIdx)
        if (lcmSched >= 0) spinScheduler.setSelection(lcmSched)
        editSteps.setText("8")
        editCfg.setText("1.6")
        savePrefs()
        updateUi()
    }

    // --------------------------------------------------------- Image Generation (Text -> Image ONLY)

    private fun startGeneration() {
        if (busy) return
        hideKeyboard()
        discoverLocalModels()
        if (modelFile == null) {
            confirmDownloadSpec(ModelDownloader.chilloutMix)
            return
        }
        if (!SdNative.isLoaded()) {
            loadSelectedModel(autoTriggered = false, thenGenerate = true)
            return
        }

        val prompt = editPrompt.text.toString().trim()
        if (prompt.isEmpty()) {
            toast("Prompt எழுதுங்கள் அல்லது மேலே உள்ள தமிழ் chips-ஐத் தட்டவும்")
            editPrompt.requestFocus()
            return
        }

        savePrefs()
        requestNotificationPermissionIfNeeded()

        val negative = editNegative.text.toString().trim()
        val sz = spinImgSize.selectedItem as SizeChoice
        val steps = (editSteps.text.toString().toIntOrNull() ?: 20).coerceIn(1, 80)
        val cfg = (editCfg.text.toString().toFloatOrNull() ?: 7.0f).coerceIn(1.0f, 20.0f)
        val batch = (editImages.text.toString().toIntOrNull() ?: 1).coerceIn(1, 8)
        val rawSeed = editSeed.text.toString().trim().toLongOrNull() ?: -1L
        val baseSeed = if (rawSeed < 0) Random.nextLong(1L, Int.MAX_VALUE.toLong()) else rawSeed
        val sampler = spinSampler.selectedItem as Choice
        val scheduler = spinScheduler.selectedItem as Choice
        val clipSkip = (editClipSkip.text.toString().toIntOrNull() ?: 2).coerceIn(-1, 12)
        val lora = if (turboEnabled) loraFile?.absolutePath else null
        val loraStr = (editLoraStrength.text.toString().toFloatOrNull() ?: 0.9f).coerceIn(0f, 2f)
        val autoSave = chkAutoSave.isChecked

        generating = true
        cancelled = false
        lastStage = ""
        if (loadedBackend != "cpu") markGpuInFlight(true)
        setBusy(true, "Generating ${sz.width}×${sz.height} (${steps} steps)…")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WorkService.start(this, "Generating ChilloutMix image…")
        val started = System.currentTimeMillis()
        appendLog("Generate ${sz.width}×${sz.height} · ${steps} steps · CFG $cfg · ${sampler.label} · seed $baseSeed")

        thread(name = "dream-gen") {
            try {
                val rgbAll = SdNative.inpaint(
                    null, null,
                    sz.width, sz.height,
                    prompt, negative,
                    steps, cfg, 1.0f,
                    baseSeed,
                    sampler.value, scheduler.value,
                    clipSkip, false, batch,
                    lora, loraStr
                )
                markGpuInFlight(false)
                val frameBytes = sz.width * sz.height * 3
                val count = if (frameBytes > 0) rgbAll.size / frameBytes else 0
                if (count <= 0) throw IllegalStateException("No image bytes returned")

                val secs = ((System.currentTimeMillis() - started) / 1000L).toInt().coerceAtLeast(1)
                val generated = ArrayList<GeneratedResult>(count)
                for (k in 0 until count) {
                    val bmp = rgbToBitmap(rgbAll, k * frameBytes, sz.width, sz.height)
                    val seedK = baseSeed + k
                    val uri = if (autoSave) saveBitmapToGallery(bmp, "Dream_${seedK}_${System.currentTimeMillis()}.png") else null
                    generated += GeneratedResult(
                        bitmap = bmp,
                        seed = seedK,
                        width = sz.width,
                        height = sz.height,
                        steps = steps,
                        cfg = cfg,
                        sampler = sampler.label,
                        scheduler = scheduler.label,
                        elapsedSec = secs,
                        prompt = prompt,
                        negative = negative,
                        savedUri = uri,
                    )
                }

                ui.post {
                    generating = false
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    val firstNewIdx = results.size
                    results.addAll(generated)
                    resultIdx = firstNewIdx
                    showCurrentResult()
                    frontScroll.post { frontScroll.smoothScrollTo(0, 0) }
                    val saveNote = if (autoSave) " · Saved to Gallery" else ""
                    val msg = "Done in ${secs}s · ${sz.width}×${sz.height} · Seed $baseSeed$saveNote"
                    WorkService.finish(this, "Image ready (${secs}s)", true)
                    setBusy(false, msg)
                    appendLog(msg)
                }
            } catch (t: Throwable) {
                markGpuInFlight(false)
                ui.post {
                    generating = false
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    WorkService.finish(this, "Generation stopped", false)
                    val err = t.message ?: "Generation failed"
                    setBusy(false, err)
                    appendLog("Generation error: $err")
                    if (!cancelled && loadedBackend != "cpu") gpuFailureHint()
                    toast(err)
                }
            }
        }
    }

    private fun cancelActiveWork() {
        cancelled = true
        if (downloading) {
            ModelDownloader.cancel()
            txtStatus.text = "Cancelling download…"
            txtSettingsStatus.text = "Cancelling download…"
        } else if (generating) {
            SdNative.cancel(false)
            txtStatus.text = "Stopping generation…"
            txtSettingsStatus.text = "Stopping generation…"
        }
    }

    private fun setBusy(on: Boolean, status: String) {
        busy = on
        txtStatus.text = status
        txtSettingsStatus.text = status
        val vis = if (on) View.VISIBLE else View.GONE
        progress.visibility = vis
        btnCancel.visibility = vis
        progressSettings.visibility = vis
        btnSettingsCancel.visibility = vis
        if (on) {
            progress.isIndeterminate = true
            progressSettings.isIndeterminate = true
            ui.removeCallbacks(progressPoll)
            ui.postDelayed(progressPoll, 350L)
        } else {
            ui.removeCallbacks(progressPoll)
        }
        updateUi()
    }

    private fun updateUi() {
        discoverLocalModels()
        val hasModel = modelFile != null
        val isLoaded = try { SdNative.isLoaded() } catch (_: Throwable) { false }

        txtModelQuick.text = when {
            isLoaded && loadedModelName != null ->
                "✓ ChilloutMix · ${if (loadedBackend == "cpu") "CPU" else "GPU Vulkan"} · Ready"
            hasModel ->
                "ChilloutMix Ready (${ModelStore.gb(modelFile!!.length())}) · Tap Load"
            else ->
                "ChilloutMix SD 1.5 · Not Downloaded (2.0 GB)"
        }
        btnQuickLoad.text = when {
            isLoaded -> "Reload"
            hasModel -> "Load"
            else -> "Get"
        }

        btnTurbo.text = if (turboEnabled) "⚡ Turbo: ON (8s)" else "⚡ Turbo: OFF"
        btnTurbo.setBackgroundResource(if (turboEnabled) R.drawable.bg_mage_chip_active else R.drawable.bg_mage_chip)
        btnTurbo.setTextColor(Color.parseColor(if (turboEnabled) "#F7A8C8" else "#D8C6DF"))

        txtModel.text = when {
            isLoaded && loadedModelName != null ->
                "Loaded: $loadedModelName (${if (loadedBackend == "cpu") "CPU" else "GPU Vulkan"})"
            hasModel ->
                "On device: ${modelFile!!.name} (${ModelStore.gb(modelFile!!.length())}) · Tap Load Model"
            else ->
                "ChilloutMix not downloaded yet · Tap Download (~2.0 GB) or Pick Local .safetensors"
        }

        btnDlChillout.text = if (hasModel) "ChilloutMix Downloaded ✓" else "Download ChilloutMix (2.0 GB)"
        btnDlChillout.isEnabled = !busy && !hasModel
        btnDlLcm.text = if (loraFile != null) "LCM LoRA Ready ✓" else "Get LCM LoRA (128 MB)"
        btnDlLcm.isEnabled = !busy && loraFile == null

        val driver = GpuDriver.installed(this)
        txtDriverStatus.text = when {
            customDriverActive && driver != null -> "GPU driver: ${driver.name} (active)"
            driver != null -> "GPU driver: ${driver.name} (restart app to activate)"
            else -> "GPU driver: system Vulkan default (tap Get Turnip for Honor X9c)"
        }
        btnRemoveTurnip.isEnabled = !busy && driver != null
        btnDlTurnip.isEnabled = !busy

        btnQuickLoad.isEnabled = !busy
        btnTurbo.isEnabled = !busy
        btnLoadModel.isEnabled = !busy && hasModel
        btnPickLocalModel.isEnabled = !busy
        btnGenerate.isEnabled = !busy
        btnGenerate.text = when {
            busy && generating -> "Generating…"
            busy && downloading -> "Downloading…"
            busy -> "Loading…"
            else -> "✨ Generate Image"
        }
    }

    // --------------------------------------------------------- Preview, Save, Share, Info

    private fun showCurrentResult() {
        val cur = results.getOrNull(resultIdx)
        if (cur == null) {
            previewView.bitmap = null
            emptyPreviewOverlay.visibility = View.VISIBLE
            rowResultActions.visibility = View.GONE
            return
        }
        previewView.bitmap = cur.bitmap
        emptyPreviewOverlay.visibility = View.GONE
        rowResultActions.visibility = View.VISIBLE
        txtResultIndex.text = "${resultIdx + 1} / ${results.size}"
        btnPrev.isEnabled = resultIdx > 0
        btnNext.isEnabled = resultIdx < results.lastIndex
        btnSave.text = if (cur.savedUri != null) "Saved ✓" else "Save"
    }

    private fun saveCurrentResultManual() {
        val cur = results.getOrNull(resultIdx) ?: return
        if (cur.savedUri != null) {
            toast("Already saved to Pictures/DreamImage")
            return
        }
        val uri = saveBitmapToGallery(cur.bitmap, "Dream_${cur.seed}_${System.currentTimeMillis()}.png")
        if (uri != null) {
            cur.savedUri = uri
            showCurrentResult()
            toast("Saved to Pictures/DreamImage")
        } else {
            toast("Could not save image")
        }
    }

    private fun shareCurrentResult() {
        val cur = results.getOrNull(resultIdx) ?: return
        val uri = cur.savedUri ?: saveBitmapToGallery(cur.bitmap, "Dream_${cur.seed}_${System.currentTimeMillis()}.png")
            ?.also {
                cur.savedUri = it
                showCurrentResult()
            }
        if (uri == null) {
            toast("Could not prepare image for sharing")
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "Share Dream Image"))
    }

    private fun showCurrentResultInfo() {
        val cur = results.getOrNull(resultIdx) ?: return
        val msg = "Seed: ${cur.seed}\n" +
            "Size: ${cur.width} × ${cur.height}\n" +
            "Steps: ${cur.steps} · CFG: ${cur.cfg}\n" +
            "Sampler: ${cur.sampler} · Scheduler: ${cur.scheduler}\n" +
            "Time: ${cur.elapsedSec}s\n\n" +
            "Prompt:\n${cur.prompt}\n\n" +
            "Negative:\n${cur.negative}"
        AlertDialog.Builder(this)
            .setTitle("Image Details")
            .setMessage(msg)
            .setPositiveButton("Use Seed") { _, _ ->
                editSeed.setText(cur.seed.toString())
                savePrefs()
                toast("Seed ${cur.seed} set")
            }
            .setNeutralButton("Copy Prompt") { _, _ ->
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Prompt", cur.prompt))
                toast("Prompt copied")
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun rgbToBitmap(rgb: ByteArray, offset: Int, width: Int, height: Int): Bitmap {
        val npx = width * height
        val px = IntArray(npx)
        var i = 0
        var p = offset
        while (i < npx) {
            val r = rgb[p].toInt() and 0xFF
            val g = rgb[p + 1].toInt() and 0xFF
            val b = rgb[p + 2].toInt() and 0xFF
            px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            i++
            p += 3
        }
        return Bitmap.createBitmap(px, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun saveBitmapToGallery(bmp: Bitmap, displayName: String): Uri? {
        return try {
            val cv = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DreamImage")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
            contentResolver.openOutputStream(uri)?.use { out ->
                if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("PNG compress failed")
                }
            }
            cv.clear()
            cv.put(MediaStore.Images.Media.IS_PENDING, 0)
            contentResolver.update(uri, cv, null, null)
            uri
        } catch (t: Throwable) {
            appendLog("Gallery save error: ${t.message}")
            null
        }
    }

    // --------------------------------------------------------- Live CLIP Tokenization & Tamil Chips

    private fun setupPromptChips() {
        renderCategoryTabs()
        renderPromptChips()
        updateTokenViewer()
    }

    private fun estimateClipTokens(text: String): Pair<Int, List<Pair<String, Int>>> {
        val clean = text.trim()
        if (clean.isEmpty()) return 0 to emptyList()
        val matcher = Regex("""[A-Za-z0-9_'-]+|[^\sA-Za-z0-9_'-]""")
        val pieces = mutableListOf<Pair<String, Int>>()
        var total = 0
        for (m in matcher.findAll(clean)) {
            val w = m.value
            val t = when {
                w.length == 1 && !w[0].isLetterOrDigit() -> 1
                w.all { it.code < 128 } -> if (w.length <= 7) 1 else ((w.length + 4) / 5)
                else -> maxOf(1, (w.toByteArray().size + 1) / 2)
            }
            pieces += w to t
            total += t
        }
        return total to pieces
    }

    private fun updateTokenViewer() {
        val promptText = editPrompt.text.toString()
        val (posTokens, pieces) = estimateClipTokens(promptText)
        val hasNonAscii = promptText.any { it.code >= 128 }
        val chunkLimit = if (posTokens <= 75) 75 else ((posTokens - 1) / 75 + 1) * 75
        val chunkNum = ((maxOf(1, posTokens) - 1) / 75) + 1
        val balance = chunkLimit - posTokens
        val summaryColor = when {
            hasNonAscii -> Color.parseColor("#FFD580")
            posTokens > 75 -> Color.parseColor("#F7A8C8")
            posTokens >= 60 -> Color.parseColor("#FFE082")
            else -> Color.parseColor("#E6D4C8")
        }
        val chunkTag = if (posTokens > 75) " (Chunk $chunkNum)" else ""
        val warnTag = if (hasNonAscii) " · ⚠ English tags சிறந்தது" else ""
        txtTokenSummary.text = "Tokens: $posTokens / $chunkLimit$chunkTag · மீதி (Balance): $balance$warnTag"
        txtTokenSummary.setTextColor(summaryColor)
        progTokens.max = chunkLimit
        progTokens.progress = posTokens.coerceAtMost(chunkLimit)
        progTokens.progressTintList = ColorStateList.valueOf(summaryColor)

        if (layoutTokenViewer.visibility == View.VISIBLE) {
            val (negTokens, _) = estimateClipTokens(editNegative.text.toString())
            val negLimit = if (negTokens <= 75) 75 else ((negTokens - 1) / 75 + 1) * 75
            txtTokenNegSummary.text = "Negative Prompt: $negTokens / $negLimit · மீதி (Balance): ${negLimit - negTokens}"
            rowTokenPills.removeAllViews()
            val d = resources.displayMetrics.density
            var running = 0
            for ((word, tCount) in pieces) {
                running += tCount
                val inChunk1 = running <= 75
                val pill = TextView(this).apply {
                    text = if (tCount > 1) "$word (${tCount}t)" else word
                    textSize = 10.5f
                    setPadding((7 * d).toInt(), (3 * d).toInt(), (7 * d).toInt(), (3 * d).toInt())
                    setBackgroundResource(if (inChunk1) R.drawable.bg_mage_chip else R.drawable.bg_mage_chip_active)
                    setTextColor(Color.parseColor(if (inChunk1) "#F5E8F0" else "#F7A8C8"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = (4 * d).toInt() }
                }
                rowTokenPills.addView(pill)
            }
            if (pieces.isEmpty()) {
                rowTokenPills.addView(TextView(this).apply {
                    text = "Prompt box காலியாக உள்ளது — மேலே தமிழ் chips-ஐத் தட்டவும்"
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#A48CA8"))
                })
            }
        }
    }

    private fun chipCategories(): LinkedHashMap<String, List<PromptChip>> = linkedMapOf(
        "உடல்வாகு" to listOf(
            PromptChip("பூசினாற்போல", "plump"),
            PromptChip("குள்ளமான / சிறிய உடல்வாகு", "petite"),
            PromptChip("இறுக்கமான மெலிந்த உடல்வாகு", "lean"),
            PromptChip("தசைப்பிடிப்பான உடல்வாகு", "muscular"),
            PromptChip("சராசரி உடல்வாகு", "average body"),
            PromptChip("வளைவு நெளிவான உடல்வாகு", "curvy"),
            PromptChip("கொழுகொழுப்பான உடல்வாகு", "chubby"),
            PromptChip("சதைப்பற்றான உடல்வாகு", "heavy-set"),
            PromptChip("பெரிய / பருமனான உடல்வாகு", "plus-size"),
            PromptChip("எடுப்பான உடல்வாகு", "full-figured"),
        ),
        "வயிறு & தொடை" to listOf(
            PromptChip("தட்டையான வயிறு", "flat belly"),
            PromptChip("இடுப்பு மடிப்பு", "muffin top"),
            PromptChip("அடிவயிற்றுத் தொப்பை", "lower belly"),
            PromptChip("பருமனான தொடை", "thick thighs"),
            PromptChip("கனமான தொடை", "heavy thighs"),
            PromptChip("அகன்ற இடுப்பு", "wide hips"),
            PromptChip("பெரிய பின்பகுதி", "big butt"),
            PromptChip("மெலிந்த இடுப்பு", "slimmer waist"),
            PromptChip("மெலிந்த தொடை", "slender thighs"),
        ),
        "நிலை & முழு உடல்" to listOf(
            PromptChip("தலை முதல் கால் வரை", "head to foot"),
            PromptChip("முழு உடல்", "full body portrait"),
            PromptChip("நிற்கும் நிலை", "standing pose"),
            PromptChip("உட்கார்ந்த நிலை", "sitting pose"),
            PromptChip("கால் விரித்து உட்கார்ந்து", "sitting legs apart"),
            PromptChip("மடக்கிய முழங்கால்", "bent knees"),
            PromptChip("படுக்கையில் படுத்து", "lying on bed"),
            PromptChip("தூங்கும் நிலை", "sleeping pose"),
            PromptChip("கால் விரித்த நிலை", "legs spread wide"),
            PromptChip("திறந்த கால்கள்", "open legs"),
            PromptChip("மண்டியிட்ட நிலை", "kneeling pose"),
            PromptChip("வெறும் பாதம்", "bare feet"),
        ),
        "மார்பகம்" to listOf(
            PromptChip("பெரிய மார்பகம்", "large breasts"),
            PromptChip("மிகப் பெரிய மார்பகம்", "huge breasts"),
            PromptChip("நடுத்தர மார்பகம்", "medium breasts"),
            PromptChip("சிறிய மார்பகம்", "small breasts"),
            PromptChip("உறுதியான மார்பகம்", "perky breasts"),
            PromptChip("இயற்கை தொங்கும் மார்பகம்", "natural sagging breasts"),
            PromptChip("கனமான மார்பகம்", "heavy breasts"),
            PromptChip("உப்பிய காம்பு", "puffy nipples"),
            PromptChip("விறைத்த காம்பு", "erect nipples"),
            PromptChip("சிறிய காம்பு", "small nipples"),
            PromptChip("பெரிய கருவளையம்", "large areola"),
            PromptChip("கருமையான கருவளையம்", "dark areola"),
            PromptChip("இளஞ்சிவப்பு காம்பு", "pink nipples"),
            PromptChip("உள்ளடங்கிய காம்பு", "inverted nipples"),
        ),
        "NSFW" to listOf(
            PromptChip("உடை இல்லாமல்", "nude"),
            PromptChip("நிர்வாணம்", "naked"),
            PromptChip("தணிக்கை இல்லை", "uncensored"),
            PromptChip("இயற்கை தோல்", "photorealistic skin"),
            PromptChip("இயற்கை வெளிச்சம்", "natural lighting"),
            PromptChip("துல்லிய உடல் அமைப்பு", "anatomically detailed"),
        ),
        "உடை & ஒளி" to listOf(
            PromptChip("புடவை", "wearing saree"),
            PromptChip("மழையில் நனைந்த", "wet clothes"),
            PromptChip("குறைந்த வெளிச்சம்", "moody dim lighting"),
            PromptChip("மென்மையான வெளிச்சம்", "soft warm lighting"),
            PromptChip("ஸ்டுடியோ ஒளி", "studio lighting"),
            PromptChip("இயற்கை புகைப்படம்", "candid raw photo, 8k uhd"),
        ),
        "ஆண்" to listOf(
            PromptChip("தசைப்பிடிப்பான ஆண்", "muscular man"),
            PromptChip("பெரிய ஆணுறுப்பு", "big cock"),
            PromptChip("தடித்த தண்டு", "thick shaft"),
            PromptChip("விறைத்த நிலை", "erect penis"),
            PromptChip("நரம்பு தெரியும்", "veiny"),
            PromptChip("அகன்ற தோள்பட்டை", "broad shoulders"),
        ),
        "முடி" to listOf(
            PromptChip("இயற்கை அந்தரங்க முடி", "natural pubic hair"),
            PromptChip("அடர்த்தியான அந்தரங்க முடி", "thick pubic hair"),
            PromptChip("சீரமைக்கப்பட்ட முடி", "trimmed pubic hair"),
            PromptChip("முடி நிறைந்த பிறப்புறுப்பு", "hairy pussy"),
            PromptChip("இயற்கை உடல் முடி", "natural body hair"),
            PromptChip("அக்குள் முடி", "armpit hair"),
            PromptChip("மார்பு முடி", "chest hair"),
        ),
    )

    private fun renderCategoryTabs() {
        rowPromptCategories.removeAllViews()
        val cats = listOf("All") + chipCategories().keys.toList() + listOf("Custom")
        val d = resources.displayMetrics.density
        for (cat in cats) {
            val active = cat == selectedChipCategory
            val btn = Button(this).apply {
                text = cat
                isAllCaps = false
                textSize = 11f
                setPadding((11 * d).toInt(), 0, (11 * d).toInt(), 0)
                setBackgroundResource(if (active) R.drawable.bg_mage_pill_active else R.drawable.bg_mage_pill_inactive)
                setTextColor(Color.parseColor(if (active) "#160B18" else "#C2ADC9"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (30 * d).toInt()
                ).apply { marginEnd = (6 * d).toInt() }
                setOnClickListener {
                    selectedChipCategory = cat
                    renderCategoryTabs()
                    renderPromptChips()
                }
            }
            rowPromptCategories.addView(btn)
        }
    }

    private fun renderPromptChips() {
        rowPromptChips.removeAllViews()
        val d = resources.displayMetrics.density
        val custom = loadCustomChips().map { PromptChip(it, it) }
        val groups = chipCategories()
        val chips: List<PromptChip> = when (selectedChipCategory) {
            "All" -> custom + groups.values.flatten()
            "Custom" -> custom
            else -> groups[selectedChipCategory].orEmpty()
        }
        val activeTokens = editPrompt.text.toString()
            .split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()

        val addBtn = Button(this).apply {
            text = "+ Custom"
            isAllCaps = false
            textSize = 12f
            setPadding((12 * d).toInt(), 0, (12 * d).toInt(), 0)
            setBackgroundResource(R.drawable.bg_mage_chip_active)
            setTextColor(Color.parseColor("#F7A8C8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (34 * d).toInt()
            ).apply { marginEnd = (6 * d).toInt() }
            setOnClickListener { askAddCustomChip() }
        }
        rowPromptChips.addView(addBtn)

        val customSet = custom.map { it.tag.lowercase() }.toSet()
        for (item in chips.distinctBy { it.tag.lowercase() }) {
            val isOn = activeTokens.contains(item.tag.lowercase())
            val isCustom = customSet.contains(item.tag.lowercase())
            val chip = Button(this).apply {
                text = if (isOn) "✓ ${item.label}" else "+ ${item.label}"
                isAllCaps = false
                textSize = 12f
                setPadding((12 * d).toInt(), 0, (12 * d).toInt(), 0)
                setBackgroundResource(if (isOn) R.drawable.bg_mage_chip_active else R.drawable.bg_mage_chip)
                setTextColor(Color.parseColor(if (isOn) "#F7A8C8" else "#F2E6EE"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (34 * d).toInt()
                ).apply { marginEnd = (6 * d).toInt() }
                setOnClickListener { togglePromptTag(item.tag) }
                if (isCustom) {
                    setOnLongClickListener {
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("Remove custom chip?")
                            .setMessage("Delete '${item.label}'?")
                            .setPositiveButton("Delete") { _, _ ->
                                saveCustomChips(loadCustomChips().filterNot { it.equals(item.tag, ignoreCase = true) })
                                renderPromptChips()
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                        true
                    }
                }
            }
            rowPromptChips.addView(chip)
        }
    }

    private fun togglePromptTag(tag: String) {
        val parts = editPrompt.text.toString()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableList()
        val idx = parts.indexOfFirst { it.equals(tag, ignoreCase = true) }
        if (idx >= 0) parts.removeAt(idx) else parts.add(tag)
        val updated = parts.joinToString(", ")
        editPrompt.setText(updated)
        editPrompt.setSelection(updated.length)
    }

    private fun loadCustomChips(): MutableList<String> {
        val raw = prefs.getString("custom_prompt_chips", "[]") ?: "[]"
        val list = mutableListOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotEmpty()) list += s
            }
        } catch (_: Throwable) { }
        return list
    }

    private fun saveCustomChips(list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString("custom_prompt_chips", arr.toString()).apply()
    }

    private fun askAddCustomChip() {
        val input = EditText(this).apply {
            hint = "Enter prompt tag, e.g. curvy, smiling"
            setSingleLine()
        }
        AlertDialog.Builder(this)
            .setTitle("Add custom prompt chip")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val tag = input.text.toString().trim()
                if (tag.isEmpty()) return@setPositiveButton
                val list = loadCustomChips()
                if (list.none { it.equals(tag, ignoreCase = true) }) {
                    list.add(0, tag)
                    saveCustomChips(list)
                }
                renderPromptChips()
                toast("Added '$tag'")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // --------------------------------------------------------- GPU Env, Logging & Utilities

    private fun applyGpuDriver() {
        val p = prefs
        val info = GpuDriver.installed(this) ?: return
        if (!p.getBoolean("driverEnabled", true)) return
        if (p.getBoolean("gpuInFlight", false)) {
            p.edit().putBoolean("driverEnabled", false).apply()
            startupNotes += "Turnip GPU driver disabled after previous crash. Re-install or remove in Settings.\n"
            return
        }
        customDriverActive = try {
            SdNative.setGpuDriver(applicationInfo.nativeLibraryDir, info.dir.absolutePath, info.library, cacheDir.absolutePath)
        } catch (_: Throwable) { false }
        startupNotes += if (customDriverActive) {
            "GPU driver: ${info.name} (custom Turnip active)\n"
        } else {
            "Custom GPU driver ${info.name} could not be loaded; using system Vulkan driver.\n"
        }
    }

    private fun applyGpuEnv() {
        try { cacheDir.listFiles()?.forEach { it.deleteRecursively() } } catch (_: Throwable) { }
        try { android.system.Os.setenv("ORT_DISABLE_TELEMETRY", "1", true) } catch (_: Throwable) { }
        applyGpuDriver()
        val safe = prefs.getBoolean("gpuSafe", true)
        val f32 = prefs.getBoolean("gpuF32", false)
        val flags = listOf(
            "GGML_VK_DISABLE_COOPMAT",
            "GGML_VK_DISABLE_COOPMAT2",
            "GGML_VK_DISABLE_INTEGER_DOT_PRODUCT",
            "GGML_VK_DISABLE_BFLOAT16",
            "GGML_VK_DISABLE_FUSION",
            "GGML_VK_DISABLE_MULTI_ADD",
            "GGML_VK_DISABLE_GRAPH_OPTIMIZE",
        )
        try {
            if (f32) android.system.Os.setenv("GGML_VK_DISABLE_F16", "1", true)
            else android.system.Os.unsetenv("GGML_VK_DISABLE_F16")
            for (f in flags) {
                if (safe) android.system.Os.setenv(f, "1", true) else android.system.Os.unsetenv(f)
            }
        } catch (_: Throwable) { }
    }

    private fun markGpuInFlight(on: Boolean) {
        prefs.edit().putBoolean("gpuInFlight", on).commit()
    }

    private fun checkGpuCrashMarker() {
        if (!prefs.getBoolean("gpuInFlight", false)) return
        markGpuInFlight(false)
        spinCompute.setSelection(0)
        prefs.edit().putInt("compute", 0).apply()
        appendLog("App closed while GPU was running last time; switched Compute to CPU for safety.")
    }

    private fun gpuFailureHint() {
        appendLog("Tip: If Vulkan fails on your GPU, enable 'GPU Safe Mode' in Settings or switch Compute to 'GPU + CPU VAE' or 'CPU'.")
    }

    private fun taesdFile(): File? {
        val out = File(filesDir, "taesd.safetensors")
        return try {
            assets.open("taesd.safetensors").use { input ->
                if (!out.exists() || out.length() != input.available().toLong()) {
                    out.outputStream().use { input.copyTo(it) }
                }
            }
            out
        } catch (_: Throwable) { null }
    }

    private fun installCrashLogger() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, err ->
            try {
                logFile.appendText("E CRASH on ${t.name}: ${err.stackTraceToString()}\n")
            } catch (_: Throwable) { }
            prev?.uncaughtException(t, err)
        }
    }

    private fun notePreviousExit() {
        if (Build.VERSION.SDK_INT < 30) return
        try {
            val am = getSystemService(ActivityManager::class.java)
            val exits = am.getHistoricalProcessExitReasons(packageName, 0, 2)
            val last = exits.firstOrNull() ?: return
            if (last.reason == ApplicationExitInfo.REASON_LOW_MEMORY) {
                appendLog("Note: Previous session stopped by Android low-memory killer. Try Q8_0 weights or 512×512.")
            }
        } catch (_: Throwable) { }
    }

    private fun appendLog(msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val line = "[$ts] ${msg.trimEnd()}\n"
        txtLog.append(line)
        try { logFile.appendText(line) } catch (_: Throwable) { }
    }

    private fun applyEdgeToEdge() {
        val root = findViewById<View>(R.id.rootContainer)
        root.setOnApplyWindowInsetsListener { v, insets ->
            val sb = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
            v.setPadding(sb.left, sb.top, sb.right, sb.bottom)
            insets
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(InputMethodManager::class.java)
        currentFocus?.let { imm?.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    companion object {
        private const val REQ_PICK_MODEL = 101
        private const val REQ_NOTIF = 102
        private const val DEFAULT_NEGATIVE =
            "worst quality, low quality, normal quality, bad anatomy, deformed hands, extra fingers, blurry, watermark, text, signature, cartoon, 3d render, anime"
    }
}
