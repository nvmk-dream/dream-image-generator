package com.hcode91.stableandroid

import android.content.Context
import android.os.StatFs
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Resumable Hugging Face checkpoint downloader modeled after facefusion-mobile's
 * ModelDownload: streams into <name>.part with HTTP Range resume, follows CDN
 * redirects preserving Range headers, validates free storage and safetensors
 * header, and only executes when explicitly confirmed by the user.
 */
object ModelDownloader {

    data class Spec(
        val title: String,
        val subtitle: String,
        val fileName: String,
        val repoPath: String,
        val approxBytes: Long,
    )

    val catalog = listOf(
        Spec(
            title = "Realistic Vision V6.0 Inpaint (FP16)",
            subtitle = "Best photorealistic & uncensored anatomy · 1.99 GB",
            fileName = "Realistic_Vision_V6.0_NV_B1_inpainting_fp16.safetensors",
            repoPath = "SG161222/Realistic_Vision_V6.0_B1_noVAE/resolve/main/Realistic_Vision_V6.0_NV_B1_inpainting_fp16.safetensors",
            approxBytes = 2_132_000_000L,
        ),
        Spec(
            title = "Realistic Vision V5.1 Inpaint (FP16)",
            subtitle = "Natural skin & body proportions · 1.99 GB",
            fileName = "Realistic_Vision_V5.1_fp16-no-ema-inpainting.safetensors",
            repoPath = "SG161222/Realistic_Vision_V5.1_noVAE/resolve/main/Realistic_Vision_V5.1_fp16-no-ema-inpainting.safetensors",
            approxBytes = 2_132_000_000L,
        ),
        Spec(
            title = "Deliberate v6 Inpaint",
            subtitle = "Uncensored realistic & creative edits · 1.99 GB",
            fileName = "Deliberate_v6-inpainting.safetensors",
            repoPath = "XpucT/Deliberate/resolve/main/Deliberate_v6-inpainting.safetensors",
            approxBytes = 2_132_000_000L,
        ),
    )

    @Volatile
    private var cancelled = false

    fun cancel() {
        cancelled = true
    }

    fun resetCancel() {
        cancelled = false
    }

    fun download(
        ctx: Context,
        spec: Spec,
        useMirror: Boolean,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): File {
        cancelled = false
        val dir = ModelStore.dir(ctx, "models")
        val dest = File(dir, spec.fileName)
        if (dest.exists() && dest.length() > 900L * 1024 * 1024 && ModelStore.checkFile(dest) == null) {
            onProgress(dest.length(), dest.length())
            return dest
        }

        val part = File(dir, "${spec.fileName}.part")
        var existing = if (part.exists()) part.length() else 0L

        val needed = (spec.approxBytes - existing).coerceAtLeast(0L) + 250L * 1024 * 1024
        val avail = StatFs(dir.path).availableBytes
        if (avail < needed) {
            throw IllegalStateException(
                "Not enough free storage (needs ${ModelStore.gb(needed)}, ${ModelStore.gb(avail)} free)"
            )
        }

        val host = if (useMirror) "https://hf-mirror.com/" else "https://huggingface.co/"
        val urlStr = host + spec.repoPath

        val conn = openWithRedirects(urlStr, existing)
        try {
            val code = conn.responseCode
            val append: Boolean
            val total: Long

            when (code) {
                HttpURLConnection.HTTP_PARTIAL -> {
                    append = true
                    val contentRange = conn.getHeaderField("Content-Range")
                    val rangeTotal = contentRange?.substringAfterLast('/')?.toLongOrNull() ?: -1L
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
                    // Range past end; reset and download cleanly if invalid.
                    conn.disconnect()
                    part.delete()
                    return downloadFresh(urlStr, part, dest, spec.approxBytes, onProgress)
                }
                else -> throw IllegalStateException("Server returned HTTP $code")
            }

            streamToPart(conn, part, existing, total, append, onProgress)
        } finally {
            conn.disconnect()
        }

        val err = ModelStore.checkFile(part)
        if (err != null) {
            part.delete()
            throw IllegalStateException("Downloaded file check failed: $err")
        }
        if (dest.exists()) dest.delete()
        if (!part.renameTo(dest)) {
            throw IllegalStateException("Could not save downloaded model file")
        }
        return dest
    }

    private fun downloadFresh(
        urlStr: String,
        part: File,
        dest: File,
        approxBytes: Long,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): File {
        val conn = openWithRedirects(urlStr, 0L)
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("Server returned HTTP $code")
            }
            val cl = conn.contentLengthLong
            val total = if (cl > 0) cl else approxBytes
            streamToPart(conn, part, 0L, total, false, onProgress)
        } finally {
            conn.disconnect()
        }
        val err = ModelStore.checkFile(part)
        if (err != null) {
            part.delete()
            throw IllegalStateException("Downloaded file check failed: $err")
        }
        if (dest.exists()) dest.delete()
        if (!part.renameTo(dest)) throw IllegalStateException("Could not save downloaded model file")
        return dest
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
                    if (cancelled) throw InterruptedException("Download cancelled (progress kept)")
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

    private fun openWithRedirects(initialUrl: String, rangeOffset: Long): HttpURLConnection {
        var current = initialUrl
        for (hop in 0 until 8) {
            val url = URL(current)
            val c = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 25_000
                readTimeout = 45_000
                setRequestProperty("User-Agent", "InpaintSD-Android/1.0")
                if (rangeOffset > 0L) {
                    setRequestProperty("Range", "bytes=$rangeOffset-")
                }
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
