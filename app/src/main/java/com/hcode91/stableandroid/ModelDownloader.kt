package com.hcode91.stableandroid

import android.content.Context
import android.os.StatFs
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Resumable Range downloader for Dream Image Generator:
 *  - ChilloutMix (SD 1.5 Pruned FP16, ~2.0 GB) with automatic HuggingFace backup mirror
 *  - LCM Speed LoRA SD 1.5 (~128 MB) for 8-step Turbo generation
 *  - Mesa Turnip Adreno GPU Driver (~3.3 MB) for Adreno 6xx/7xx (Honor X9c Adreno 710)
 */
object ModelDownloader {

    data class Spec(
        val id: String,
        val title: String,
        val subtitle: String,
        val fileName: String,
        val repoPath: String,
        val approxBytes: Long,
        val folder: String = "models",
        val isSafetensors: Boolean = true,
        val directUrl: String? = null,
        val fallbackRepoPath: String? = null,
    )

    val chilloutMix = Spec(
        id = "chilloutmix_sd15",
        title = "ChilloutMix (SD 1.5 · Photorealistic)",
        subtitle = "Pruned FP16 · 100% Uncensored · ~2.0 GB",
        fileName = "chilloutmix_NiPrunedFp16Fix.safetensors",
        repoPath = "digiplay/chilloutmix_NiPrunedFp16Fix/resolve/main/chilloutmix_NiPrunedFp16Fix.safetensors",
        fallbackRepoPath = "philz1337x/chilloutmix/resolve/main/chilloutmix_NiPrunedFp16Fix.safetensors",
        approxBytes = 2_132_626_071L,
    )

    val lcmLora = Spec(
        id = "lcm_lora",
        title = "LCM LoRA SD 1.5 (Turbo 8-Step)",
        subtitle = "3x–5x faster image generation · 128 MB",
        fileName = "lcm-lora-sdv1-5.safetensors",
        repoPath = "latent-consistency/lcm-lora-sdv1-5/resolve/main/pytorch_lora_weights.safetensors",
        approxBytes = 134_621_556L,
        folder = "loras",
    )

    val turnipDriver = Spec(
        id = "turnip_r8",
        title = "Mesa Turnip Adreno GPU Driver (v26 R8)",
        subtitle = "Vulkan GPU boost for Adreno 710 / 6xx / 7xx · 3.3 MB",
        fileName = "Turnip_v26.0.0_R8.zip",
        repoPath = "",
        approxBytes = 3_478_359L,
        isSafetensors = false,
        directUrl = "https://github.com/K11MCH1/AdrenoToolsDrivers/releases/download/v26.0.0-rc08/Turnip_v26.0.0_R8.zip",
    )

    @Volatile
    var cancelled = false

    fun cancel() {
        cancelled = true
    }

    fun isDownloaded(ctx: Context, spec: Spec, dir: File = ModelStore.dir(ctx, spec.folder)): Boolean {
        val f = File(dir, spec.fileName)
        if (!f.exists()) return false
        return if (spec.isSafetensors) ModelStore.checkFile(f) == null else f.length() > 100_000L
    }

    fun partBytes(ctx: Context, spec: Spec, dir: File = ModelStore.dir(ctx, spec.folder)): Long {
        val p = File(dir, "${spec.fileName}.part")
        return if (p.exists()) p.length() else 0L
    }

    fun downloadSpec(
        ctx: Context,
        spec: Spec,
        useMirror: Boolean,
        targetDir: File? = null,
        clearOtherInDir: Boolean = false,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): File {
        cancelled = false
        val dir = targetDir ?: ModelStore.dir(ctx, spec.folder)
        dir.mkdirs()
        val dest = File(dir, spec.fileName)
        if (isDownloaded(ctx, spec, dir)) {
            onProgress(dest.length(), dest.length())
            return dest
        }
        val part = File(dir, "${spec.fileName}.part")
        val initialExisting = if (part.exists()) part.length() else 0L
        val needed = (spec.approxBytes - initialExisting).coerceAtLeast(0L) + 200L * 1024 * 1024
        val avail = StatFs(dir.path).availableBytes
        if (avail < needed) {
            throw IllegalStateException(
                "Not enough free storage (needs ${ModelStore.gb(needed)}, ${ModelStore.gb(avail)} free)"
            )
        }

        val host = if (useMirror) "https://hf-mirror.com/" else "https://huggingface.co/"
        val candidateUrls = buildList {
            if (spec.directUrl != null) {
                add(spec.directUrl)
            } else {
                add(host + spec.repoPath)
                spec.fallbackRepoPath?.let { add(host + it) }
                if (!useMirror) {
                    add("https://hf-mirror.com/" + spec.repoPath)
                }
            }
        }

        onProgress(initialExisting, spec.approxBytes)
        var lastErr: Throwable? = null
        for (urlStr in candidateUrls) {
            for (attempt in 1..2) {
                if (cancelled) throw InterruptedException("Download cancelled (progress saved)")
                try {
                    downloadAttempt(
                        urlStr, part, dest, spec, clearOtherInDir, dir,
                        forceClose = attempt > 1, onProgress = onProgress
                    )
                    return dest
                } catch (e: InterruptedException) {
                    throw e
                } catch (e: Throwable) {
                    lastErr = e
                    if (attempt < 2 && e is IOException) {
                        try { Thread.sleep(1200L) } catch (_: InterruptedException) {
                            throw InterruptedException("Download cancelled (progress saved)")
                        }
                    }
                }
            }
        }
        throw IllegalStateException("Download failed: ${lastErr?.message ?: "Connection error"}", lastErr)
    }

    private fun downloadAttempt(
        urlStr: String,
        part: File,
        dest: File,
        spec: Spec,
        clearOtherInDir: Boolean,
        dir: File,
        forceClose: Boolean,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ) {
        var existing = if (part.exists()) part.length() else 0L
        val conn = openWithRedirects(urlStr, existing, forceClose)
        try {
            val code = conn.responseCode
            val append: Boolean
            val total: Long
            when (code) {
                HttpURLConnection.HTTP_PARTIAL -> {
                    append = true
                    val cr = conn.getHeaderField("Content-Range")
                    val rangeTotal = cr?.substringAfterLast('/')?.toLongOrNull() ?: -1L
                    val cl = conn.contentLengthLong
                    total = when {
                        rangeTotal > 0 -> rangeTotal
                        cl > 0 -> existing + cl
                        else -> spec.approxBytes
                    }
                }
                HttpURLConnection.HTTP_OK -> {
                    append = false
                    existing = 0L
                    val cl = conn.contentLengthLong
                    total = if (cl > 0) cl else spec.approxBytes
                }
                416 -> {
                    conn.disconnect()
                    part.delete()
                    downloadFresh(urlStr, part, dest, spec, clearOtherInDir, dir, onProgress)
                    return
                }
                else -> throw IllegalStateException("HTTP $code")
            }
            streamToPart(conn, part, existing, total, append, onProgress)
        } finally {
            conn.disconnect()
        }
        finalizeFile(part, dest, spec, clearOtherInDir, dir)
    }

    private fun downloadFresh(
        urlStr: String,
        part: File,
        dest: File,
        spec: Spec,
        clearOtherInDir: Boolean,
        dir: File,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): File {
        val conn = openWithRedirects(urlStr, 0L, forceClose = true)
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IllegalStateException("HTTP $code")
            val cl = conn.contentLengthLong
            val total = if (cl > 0) cl else spec.approxBytes
            streamToPart(conn, part, 0L, total, false, onProgress)
        } finally {
            conn.disconnect()
        }
        finalizeFile(part, dest, spec, clearOtherInDir, dir)
        return dest
    }

    private fun finalizeFile(part: File, dest: File, spec: Spec, clearOtherInDir: Boolean, dir: File) {
        if (spec.isSafetensors) {
            val err = ModelStore.checkFile(part)
            if (err != null) {
                part.delete()
                throw IllegalStateException("Downloaded file check failed: $err")
            }
        } else if (part.length() < 100_000L) {
            part.delete()
            throw IllegalStateException("Downloaded file is too small (${part.length()} bytes)")
        }
        if (clearOtherInDir) {
            dir.listFiles()?.forEach { if (it != dest && it != part) it.delete() }
        }
        if (dest.exists()) dest.delete()
        if (!part.renameTo(dest)) {
            throw IllegalStateException("Could not save ${spec.fileName}")
        }
    }

    private fun streamToPart(
        conn: HttpURLConnection,
        part: File,
        startOffset: Long,
        total: Long,
        append: Boolean,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ) {
        var downloaded = startOffset
        var lastReport = 0L
        onProgress(downloaded, total)
        conn.inputStream.use { input ->
            FileOutputStream(part, append).use { out ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    if (cancelled) throw InterruptedException("Download cancelled (progress saved)")
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    downloaded += n
                    val now = System.currentTimeMillis()
                    if (now - lastReport >= 350L) {
                        lastReport = now
                        onProgress(downloaded, total)
                    }
                }
                out.flush()
            }
        }
        onProgress(downloaded, total)
    }

    private fun openWithRedirects(initialUrl: String, rangeOffset: Long, forceClose: Boolean = false): HttpURLConnection {
        var current = initialUrl
        for (hop in 0 until 8) {
            val url = URL(current)
            val c = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "DreamImage-Android/1.0")
                if (forceClose) setRequestProperty("Connection", "close")
                if (rangeOffset > 0L) setRequestProperty("Range", "bytes=$rangeOffset-")
            }
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location")
                c.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Redirect missing Location")
                current = URL(url, loc).toString()
                continue
            }
            return c
        }
        throw IllegalStateException("Too many redirects")
    }
}
