package com.example.ui.theme

import android.graphics.BitmapFactory
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.atan2
import kotlin.math.PI

/**
 * Picks one accent colour from a photo. It runs once, on a background thread, when the photo is chosen
 * (the result is saved), so nothing is analysed while the app is running and it costs no battery afterwards.
 */
object WallpaperColor {
    private const val BUCKETS = 36

    /** Same, for a background that may be a picture inside the app ("asset:..."). */
    fun extractSeed(context: android.content.Context, path: String): Int? {
        if (!path.startsWith("asset:")) return extractSeed(path)
        val tmp = java.io.File(context.cacheDir, "seed_tmp.img")
        return runCatching {
            context.assets.open(path.removePrefix("asset:")).use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            extractSeed(tmp.path)
        }.getOrNull().also { tmp.delete() }
    }

    /** The most vivid, well-lit colour of the picture as an ARGB int, or null if the file cannot be read. */
    fun extractSeed(path: String): Int? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 128 || bounds.outHeight / sample > 128) sample *= 2
        val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        bmp.recycle()

        val weight = FloatArray(BUCKETS)
        val sumX = FloatArray(BUCKETS); val sumY = FloatArray(BUCKETS)
        val sumS = FloatArray(BUCKETS); val sumV = FloatArray(BUCKETS)
        var avgR = 0L; var avgG = 0L; var avgB = 0L; var n = 0
        val hsv = FloatArray(3)
        for (c in px) {
            if ((c ushr 24) < 128) continue
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            avgR += r; avgG += g; avgB += b; n++
            android.graphics.Color.RGBToHSV(r, g, b, hsv)
            val s = hsv[1]; val v = hsv[2]
            if (s < 0.15f || v < 0.15f || v > 0.97f) continue          // greys, near-black and near-white say nothing about colour
            val wgt = s * (1f - kotlin.math.abs(v - 0.6f))               // vivid and mid-bright counts most
            val i = ((hsv[0] / 360f) * BUCKETS).toInt().coerceIn(0, BUCKETS - 1)
            val rad = hsv[0] * PI.toFloat() / 180f
            weight[i] += wgt; sumX[i] += cos(rad) * wgt; sumY[i] += sin(rad) * wgt; sumS[i] += s * wgt; sumV[i] += v * wgt
        }
        if (n == 0) return null
        var best = 0
        for (i in 1 until BUCKETS) if (weight[i] > weight[best]) best = i
        if (weight[best] <= 0.0001f) {
            // a grey or black-and-white picture: use its average, the theme will be neutral
            return android.graphics.Color.rgb((avgR / n).toInt(), (avgG / n).toInt(), (avgB / n).toInt())
        }
        var hue = atan2(sumY[best], sumX[best]) * 180f / PI.toFloat()
        if (hue < 0f) hue += 360f
        android.graphics.Color.HSVToColor(floatArrayOf(hue, sumS[best] / weight[best], (sumV[best] / weight[best]).coerceIn(0.45f, 0.9f)))
    }.getOrNull()
}
