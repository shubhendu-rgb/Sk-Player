package com.example.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import java.io.File

/**
 * The app's own memory of video thumbnails.
 *
 * A picture is made ONCE (the system's own thumbnail for the video), saved as a small WebP file, and from then on every
 * list, every app start and every scroll just reads that small file. Nothing is scanned or decoded from the video again.
 *
 *  - key       : one file per video (see [nameFor]); a changed file on disk gets a new key automatically.
 *  - ".none"   : "this video has no thumbnail". Remembered, so a broken video is not retried on every scroll.
 *  - size cap  : least recently used files are removed when the folder grows past [MAX_BYTES].
 *  - "Clear Cache" in settings removes this folder too (it lives in the cache directory), and it simply fills again.
 */
object ThumbStore {
    /** Long side of every stored picture. Big enough for a 1-column list, small enough to decode in a few ms. */
    const val STORE_SIDE = 384

    private const val MAX_BYTES = 96L * 1024 * 1024
    private const val RETRY_MISSING_AFTER_MS = 24L * 60 * 60 * 1000
    private const val TOUCH_AFTER_MS = 12L * 60 * 60 * 1000

    @Volatile private var root: File? = null
    @Volatile private var trimmed = false

    /** The folder always exists when this returns, even after "Clear Cache" removed it while the app was running. */
    private fun dir(context: Context): File {
        val d = root ?: File(context.applicationContext.cacheDir, "vthumbs").also { root = it }
        if (!d.exists()) d.mkdirs()
        return d
    }

    /** Stable file name for a video. Local file videos include size and time, so an edited file gets a fresh picture. */
    fun nameFor(uri: android.net.Uri): String {
        val raw = when (uri.scheme) {
            "file" -> {
                val f = uri.path?.let { File(it) }
                "${uri}|${f?.length() ?: 0}|${f?.lastModified() ?: 0}"
            }
            else -> uri.toString()
        }
        return java.lang.Long.toHexString(fnv64(raw))
    }

    private fun fnv64(s: String): Long {
        var h = -3750763034362895579L // FNV offset basis
        for (c in s) { h = h xor c.code.toLong(); h *= 1099511628211L }
        return h
    }

    fun has(context: Context, name: String): Boolean = File(dir(context), "$name.w").exists()

    /** True when this video was tried before and has no thumbnail (and the note is not stale). */
    fun isMissing(context: Context, name: String): Boolean {
        val f = File(dir(context), "$name.none")
        if (!f.exists()) return false
        if (System.currentTimeMillis() - f.lastModified() > RETRY_MISSING_AFTER_MS) { f.delete(); return false }
        return true
    }

    fun markMissing(context: Context, name: String) {
        runCatching { File(dir(context), "$name.none").writeBytes(ByteArray(0)) }
    }

    /**
     * Reads the saved picture. [wantSide] is the size the screen needs; small cards read the file at half size,
     * which is faster and uses less memory. Returns null when there is no saved picture.
     */
    fun read(context: Context, name: String, wantSide: Int, hardware: Boolean): Bitmap? {
        val f = File(dir(context), "$name.w")
        if (!f.exists()) return null
        val sample = if (wantSide in 1..(STORE_SIDE / 2 + 8)) 2 else 1
        // Decoding straight into graphics memory saves the extra copy (and the extra memory) of toHardware().
        if (hardware && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val direct = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.HARDWARE }
            val hw = runCatching { BitmapFactory.decodeFile(f.path, direct) }.getOrNull()
            if (hw != null) {
                if (System.currentTimeMillis() - f.lastModified() > TOUCH_AFTER_MS) f.setLastModified(System.currentTimeMillis())
                return hw
            }
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = runCatching { BitmapFactory.decodeFile(f.path, opts) }.getOrNull()
        if (bmp == null) { f.delete(); return null } // damaged file: forget it, it will be made again
        if (System.currentTimeMillis() - f.lastModified() > TOUCH_AFTER_MS) f.setLastModified(System.currentTimeMillis()) // keeps "recently used" true
        return if (hardware) toHardware(bmp) else bmp
    }

    fun write(context: Context, name: String, bmp: Bitmap) {
        runCatching {
            val d = dir(context)
            val tmp = File(d, "$name.tmp")
            tmp.outputStream().use { out ->
                val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
                else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
                bmp.compress(fmt, 80, out)
            }
            val dest = File(d, "$name.w")
            if (!tmp.renameTo(dest)) tmp.delete()
            File(d, "$name.none").delete()
        }
    }

    /**
     * Moves the picture into graphics memory on the calling (background) thread. Otherwise the render thread has to upload
     * it the first time it is drawn, and that upload is a classic cause of a small hitch when a new row scrolls in.
     */
    fun toHardware(bmp: Bitmap): Bitmap {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return bmp
        val hw = runCatching { bmp.copy(Bitmap.Config.HARDWARE, false) }.getOrNull() ?: return bmp
        if (hw !== bmp) runCatching { bmp.recycle() }
        return hw
    }

    /** Keeps the folder under the size cap by removing the least recently used pictures. Runs at most once per app start. */
    fun trimOnce(context: Context) {
        if (trimmed) return
        trimmed = true
        runCatching {
            val files = dir(context).listFiles() ?: return
            var total = files.sumOf { it.length() }
            if (total <= MAX_BYTES) return
            val target = MAX_BYTES * 8 / 10
            for (f in files.sortedBy { it.lastModified() }) {
                if (total <= target) break
                total -= f.length()
                f.delete()
            }
        }
    }
}
