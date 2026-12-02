package io.github.xororz.localdream.ui.studio

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.github.xororz.localdream.utils.Http
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class PromptChip(val label: String, val tag: String)

data class StudioPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val prompt: String,
    val sdxlNegative: String = StudioPromptPresets.DEFAULT_SDXL_NEGATIVE,
    val sd15Negative: String = StudioPromptPresets.DEFAULT_SD15_NEGATIVE,
)

data class IndianLoraOption(
    val id: String,
    val title: String,
    val fileName: String,
    val repoInfo: String,
    val downloadUrl: String,
    val compatNote: String,
)

object StudioPromptPresets {
    const val DEFAULT_SDXL_NEGATIVE =
        "deformed hands, extra fingers, bad anatomy, plastic skin, blurry, watermark"
    const val DEFAULT_SD15_NEGATIVE =
        "deformed hands, extra fingers, bad anatomy, cartoon, anime, blurry, watermark"

    val PORTRAIT_PRESETS: List<StudioPreset> = listOf(
        StudioPreset(
            id = "natural_bedroom",
            title = "Natural Bedroom",
            subtitle = "Soft warm indoor DSLR",
            prompt = "candid 35mm DSLR photograph of a South Indian woman sleeping peacefully on a white pillow, long dark braided hair, maroon floral cotton dress, warm indoor bedroom light, realistic skin pores, natural fabric folds",
        ),
        StudioPreset(
            id = "south_indian_saree",
            title = "Silk Saree Glam",
            subtitle = "Golden sunlight portrait",
            prompt = "photorealistic candid portrait of a South Indian woman wearing traditional silk saree, gold jhumka earrings, small red bindi, warm morning sunlight through window, 50mm f/1.8 lens, authentic skin texture",
        ),
        StudioPreset(
            id = "morning_window",
            title = "Morning Window",
            subtitle = "RAW natural daylight",
            prompt = "RAW candid photo of an Indian woman relaxing near a sunlit bedroom window, soft natural morning light, dark hair, subtle skin pores, natural shadows, shot on 35mm DSLR",
        ),
        StudioPreset(
            id = "candid_35mm",
            title = "Candid 35mm Street",
            subtitle = "True-to-life environmental",
            prompt = "unposed 35mm DSLR photograph of a South Indian woman in soft overcast daylight, natural skin tone, fine hair strands, shallow depth of field, authentic documentary photography",
        ),
    )

    val SHOT_SIZES: List<PromptChip> = listOf(
        PromptChip("Extreme Close-Up", "extreme close-up shot"),
        PromptChip("Close-Up", "close-up shot"),
        PromptChip("Medium Close-Up", "medium close-up shot"),
        PromptChip("Medium Shot", "medium shot, waist up"),
        PromptChip("Medium Wide", "medium wide shot, knees up, three-quarter body"),
        PromptChip("Wide Full Body", "wide shot, full body from head to toe, distant framing"),
        PromptChip("Extreme Wide", "extreme wide shot, full figure in wide environment, head to feet visible"),
    )
    val SHOT_SIZE_TAGS: List<String> = SHOT_SIZES.map { it.tag }

    val CAMERA_ANGLES: List<PromptChip> = listOf(
        PromptChip("Eye-Level", "eye-level shot"),
        PromptChip("Low Angle", "low angle shot, camera looking up"),
        PromptChip("High Angle", "high angle shot, camera looking down"),
        PromptChip("Three-Quarter", "three-quarter view"),
        PromptChip("Side Profile", "side profile view"),
        PromptChip("Over-Shoulder", "over-the-shoulder shot"),
        PromptChip("35mm DSLR", "shot on 35mm DSLR lens, environmental framing"),
        PromptChip("50mm f/1.8", "shot on 50mm f/1.8 lens, natural depth of field"),
    )

    val QUICK_CATEGORIES: LinkedHashMap<String, List<PromptChip>> = linkedMapOf(
        "உடல்வாகு" to listOf(
            PromptChip("பூசினாற்போல", "plump"),
            PromptChip("சராசரி உடல்வாகு", "average body"),
            PromptChip("வளைவு நெளிவு", "curvy"),
            PromptChip("சதைப்பற்றான", "full-figured"),
            PromptChip("மெலிந்த உடல்வாகு", "lean"),
        ),
        "நிலை & முழு உடல்" to listOf(
            PromptChip("தலை முதல் கால் வரை", "head to foot"),
            PromptChip("நிற்கும் நிலை", "standing pose"),
            PromptChip("உட்கார்ந்த நிலை", "sitting pose"),
            PromptChip("தூங்கும் நிலை", "sleeping pose"),
            PromptChip("மடக்கிய முழங்கால்", "bent knees"),
        ),
        "Lighting & Skin" to listOf(
            PromptChip("இயற்கை தோல்", "photorealistic skin, subtle skin pores"),
            PromptChip("இயற்கை வெளிச்சம்", "natural indoor lighting"),
            PromptChip("Golden Hour", "warm golden hour sunlight, natural rim light"),
            PromptChip("Ultra Sharp RAW", "RAW photo, ultra detailed textures, realistic hair strands"),
        ),
        "Indian Style" to listOf(
            PromptChip("South Indian Face", "South Indian woman, warm brown skin tone, dark eyes"),
            PromptChip("Red Bindi", "small red bindi, dark braided hair"),
            PromptChip("Silk Saree", "traditional silk saree, gold jhumka earrings"),
            PromptChip("Cotton Nightdress", "maroon floral cotton dress, bedroom bedsheet"),
        ),
    )

    val SHORT_SDXL_NEGATIVE_CHIPS: List<PromptChip> = listOf(
        PromptChip("No Bad Hands", "deformed hands, extra fingers"),
        PromptChip("Fix Anatomy", "bad anatomy"),
        PromptChip("No Plastic Skin", "plastic skin"),
        PromptChip("No Blur", "blurry"),
        PromptChip("No Cartoon", "cartoon, anime"),
        PromptChip("No Watermark", "watermark, text"),
    )

    val PUBLIC_INDIAN_LORAS: List<IndianLoraOption> = listOf(
        IndianLoraOption(
            id = "sd15_indian_woman",
            title = "South-Asian / Indian Woman LoRA (SD 1.5)",
            fileName = "sd15-idnain-indian-woman.safetensors",
            repoInfo = "HF: nirbhayfaaya/Lora-Pretrained (Works with ChilloutMix Custom Converter)",
            downloadUrl = "https://huggingface.co/nirbhayfaaya/Lora-Pretrained/resolve/main/sd15-idnain-indian-woman.safetensors?download=true",
            compatNote = "Compatible with ChilloutMix / SD 1.5 .safetensors merger",
        ),
        IndianLoraOption(
            id = "sdxl_indian_woman",
            title = "Indian Woman Portrait LoRA (SDXL)",
            fileName = "SDXL-nidani-indian-woman.safetensors",
            repoInfo = "HF: nirbhayfaaya/Lora-Pretrained (RealVisXL V5.0)",
            downloadUrl = "https://huggingface.co/nirbhayfaaya/Lora-Pretrained/resolve/main/SDXL-nidani-indian-woman.safetensors?download=true",
            compatNote = "Saved for RealVisXL V5.0 & ComfyUI SDXL workflow",
        ),
    )

    fun enforceShortNegative(raw: String, maxTags: Int = 6): String =
        splitTags(raw).distinctBy { it.lowercase() }.take(maxTags).joinToString(", ")

    fun hasWideFraming(prompt: String): Boolean {
        val lower = prompt.lowercase()
        return listOf(
            "medium wide shot",
            "wide shot",
            "extreme wide shot",
            "full body",
            "head to foot",
            "head to toe",
            "head to feet",
            "distant framing",
            "distant camera",
        ).any { it in lower }
    }

    fun toggleTag(existing: String, tag: String): String {
        val targetParts = splitTags(tag)
        if (targetParts.isEmpty()) return existing
        val parts = splitTags(existing).toMutableList()
        val allPresent = targetParts.all { tp -> parts.any { it.equals(tp, ignoreCase = true) } }
        if (allPresent) {
            for (tp in targetParts) {
                parts.removeAll { it.equals(tp, ignoreCase = true) }
            }
        } else {
            for (tp in targetParts) {
                if (parts.none { it.equals(tp, ignoreCase = true) }) {
                    parts.add(tp)
                }
            }
        }
        return parts.joinToString(", ")
    }

    fun toggleExclusiveGroupTag(
        existing: String,
        groupFullTags: List<String>,
        selectedFullTag: String,
    ): String {
        val alreadyActive = isChipActive(existing, selectedFullTag)
        val groupSubTokens = groupFullTags.flatMap { splitTags(it) }.map { it.lowercase() }.toSet()
        val parts = splitTags(existing).filterNot { it.lowercase() in groupSubTokens }.toMutableList()
        if (!alreadyActive) {
            for (tp in splitTags(selectedFullTag)) {
                if (parts.none { it.equals(tp, ignoreCase = true) }) {
                    parts.add(tp)
                }
            }
        }
        return parts.joinToString(", ")
    }

    fun isChipActive(text: String, tag: String): Boolean {
        val targetParts = splitTags(tag)
        if (targetParts.isEmpty()) return false
        val activeSet = splitTags(text).map { it.lowercase() }.toSet()
        return targetParts.all { it.lowercase() in activeSet }
    }

    fun splitTags(text: String): List<String> =
        text.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    private val tokenRegex =
        Regex("""[A-Za-z0-9']+|[.,!?;:\-()/\[\]]|[^\sA-Za-z0-9.,!?;:\-()/\[\]']+""")

    fun estimateClipTokens(text: String): Int {
        val clean = text.trim()
        if (clean.isEmpty()) return 0
        var total = 0
        for (m in tokenRegex.findAll(clean)) {
            val w = m.value
            val t = when {
                w.length == 1 && !w[0].isLetterOrDigit() -> 1
                w.all { it.code < 128 } -> if (w.length <= 7) 1 else ((w.length + 4) / 5)
                else -> maxOf(1, (w.toByteArray().size + 1) / 2)
            }
            total += t
        }
        return total
    }
}

class StudioChipStore(context: Context) {
    private val prefs = context.getSharedPreferences("dream_studio_chips", Context.MODE_PRIVATE)

    fun loadCustomPromptChips(): List<PromptChip> = decodeChips(prefs.getString("prompt_chips", null))
    fun saveCustomPromptChips(list: List<PromptChip>) =
        prefs.edit().putString("prompt_chips", encodeChips(list)).apply()

    fun loadCustomNegativeChips(): List<PromptChip> = decodeChips(prefs.getString("neg_chips", null))
    fun saveCustomNegativeChips(list: List<PromptChip>) =
        prefs.edit().putString("neg_chips", encodeChips(list)).apply()

    fun getSelectedModelId(): String = prefs.getString("active_model_id", "chilloutmix") ?: "chilloutmix"
    fun setSelectedModelId(modelId: String) = prefs.edit().putString("active_model_id", modelId).apply()

    private fun encodeChips(list: List<PromptChip>): String {
        val arr = JSONArray()
        list.forEach { chip ->
            arr.put(JSONObject().put("label", chip.label).put("tag", chip.tag))
        }
        return arr.toString()
    }

    private fun decodeChips(raw: String?): List<PromptChip> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val l = obj.optString("label").trim()
                val t = obj.optString("tag").trim()
                if (l.isNotEmpty() && t.isNotEmpty()) PromptChip(l, t) else null
            }
        }.getOrDefault(emptyList())
    }
}

object IndianLoraDownloader {
    fun getLoraDir(context: Context): File = File(context.filesDir, "loras").apply {
        if (!exists()) mkdirs()
    }

    fun isDownloaded(context: Context, fileName: String): Boolean {
        val f = File(getLoraDir(context), fileName)
        return f.isFile && f.length() > 1024L
    }

    suspend fun downloadLora(
        context: Context,
        option: IndianLoraOption,
        onProgress: (Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val outDir = getLoraDir(context)
            val tmpFile = File(outDir, "${option.fileName}.part")
            val finalFile = File(outDir, option.fileName)
            val req = Request.Builder().url(option.downloadUrl).build()
            Http.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Empty response body")
                val total = body.contentLength()
                var readTotal = 0L
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            readTotal += n
                            if (total > 0L) {
                                withContext(Dispatchers.Main) {
                                    onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
            }
            if (finalFile.exists()) finalFile.delete()
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }
            exportToPublicDownloads(context, finalFile, option.fileName)
            finalFile
        }
    }

    private fun exportToPublicDownloads(context: Context, source: File, fileName: String) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/DreamOffline_LoRA")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        source.inputStream().use { it.copyTo(out) }
                    }
                }
            } else {
                val dl = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "DreamOffline_LoRA",
                ).apply { if (!exists()) mkdirs() }
                source.copyTo(File(dl, fileName), overwrite = true)
            }
        }
    }
}
