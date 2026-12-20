package com.example.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** The UPI payment address of the developer, the same as in the QR code that was handed over. */
private const val UPI_URI = "upi://pay?pa=8984743271-2@ibl&pn=SHUBHENDU%20KUMAR%20SAHOO&mc=0000&mode=02&purpose=00&x_meta=lFG8EG8EQnb8iMH459U4eg"

/** Settings > Support the developer: a UPI QR code in the colours of the app, and a place for other ways to give later. */
@Composable
fun SupportPage() {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    Text(
        "Sk Player is free, with no ads. If you like it and want to help me keep making it better, you can support the development. Thank you very much!",
        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp),
    )

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Favorite, null, tint = MaterialTheme.colorScheme.primary)
            Text("Support with UPI", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        Text(
            "Using UPI? Scan this QR code with any UPI app (PhonePe, Google Pay, Paytm, BHIM and others) and choose any amount you like.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ThemedQr(UPI_URI, Modifier.size(230.dp)) }

        // Paying from this same phone: UPI apps refuse a payment that another app starts for a personal account
        // ("declined for security reasons"), so there is no "open the app" button. The UPI ID and the saved picture do the job.
        val upiId = remember { Uri.parse(UPI_URI).getQueryParameter("pa").orEmpty() }
        if (upiId.isNotBlank()) {
            Text(
                "UPI ID", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            )
            Text(upiId, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            FilledTonalButton({
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("UPI ID", upiId))
                Toast.makeText(context, "UPI ID copied", Toast.LENGTH_SHORT).show()
            }, enabled = upiId.isNotBlank()) {
                Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                Text("Copy UPI ID", Modifier.padding(start = 6.dp))
            }
            FilledTonalButton({
                val bmp = qrBitmap(UPI_URI, readableOnLight(primary).toArgb())
                val ok = bmp != null && saveToGallery(context, bmp)
                Toast.makeText(context, if (ok) "QR image saved in Pictures / Sk Player" else "Could not save the image", Toast.LENGTH_LONG).show()
            }) {
                Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                Text("Save QR", Modifier.padding(start = 6.dp))
            }
        }
        Text(
            "Paying from this phone? Open your UPI app and pay to the UPI ID above (paste it), or choose \"scan from gallery\" in the app and pick the saved QR image.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        )
    }

    Box(Modifier.size(12.dp))

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(Icons.Rounded.Block, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.error)
            Column {
                Text("Not using UPI?", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text("\uD83D\uDEAB  Not available yet", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** A frosted card in the look of the app: tinted glass with a thin light edge and the theme's corner shape. */
@Composable
private fun GlassCard(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(scheme.surface.copy(alpha = 0.55f))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent)))
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .padding(16.dp),
    ) { content() }
}

/**
 * A QR code drawn in the colours of the app. The modules are the theme colour, made dark enough to read well against the light panel
 * (QR scanners need dark dots on a light ground, so the panel stays light, as frosted glass), with rounded corners.
 */
@Composable
fun ThemedQr(content: String, modifier: Modifier = Modifier) {
    val matrix = remember(content) { encodeQr(content) }
    val primary = MaterialTheme.colorScheme.primary
    val dark = remember(primary) { readableOnLight(primary) }
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier.clip(shape).background(Color.White.copy(alpha = 0.95f))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(primary.copy(alpha = 0.10f), Color.Transparent)))
            .border(1.dp, primary.copy(alpha = 0.35f), shape).padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (matrix == null) Text("QR code unavailable", color = Color.Black)
        else Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) { drawQr(matrix, dark) }
    }
}

private fun encodeQr(content: String): BitMatrix? = runCatching {
    QRCodeWriter().encode(
        content, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.Q, EncodeHintType.MARGIN to 0, EncodeHintType.CHARACTER_SET to "UTF-8"),
    )
}.getOrNull()

/** The same QR as a picture (white ground, quiet border, rounded dark dots) to keep in the gallery and scan with a UPI app's "scan from gallery". */
private fun qrBitmap(content: String, color: Int, sizePx: Int = 1080): Bitmap? {
    val m = encodeQr(content) ?: return null
    val n = m.width
    val quiet = 4
    val cell = sizePx.toFloat() / (n + 2 * quiet)
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(android.graphics.Color.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.WHITE }
    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float, p: Paint) = c.drawRoundRect(RectF(x, y, x + w, y + h), r, r, p)
    fun finder(x: Int, y: Int) = (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)
    val off = quiet * cell
    for (y in 0 until n) for (x in 0 until n) {
        if (!m.get(x, y) || finder(x, y)) continue
        rect(off + x * cell - 0.25f, off + y * cell - 0.25f, cell + 0.5f, cell + 0.5f, cell * 0.32f, paint)
    }
    for ((fx, fy) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
        val ox = off + fx * cell; val oy = off + fy * cell
        rect(ox, oy, 7 * cell, 7 * cell, cell * 2.0f, paint)
        rect(ox + cell, oy + cell, 5 * cell, 5 * cell, cell * 1.4f, white)
        rect(ox + 2 * cell, oy + 2 * cell, 3 * cell, 3 * cell, cell * 1.0f, paint)
    }
    return bmp
}

/** Saves a picture in Pictures / Sk Player. Android 10 and newer need no permission for this. */
private fun saveToGallery(context: Context, bmp: Bitmap): Boolean = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "sk-player-support-qr.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Sk Player")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
        context.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: return@runCatching false
        true
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.insertImage(context.contentResolver, bmp, "Sk Player support QR", null) != null
    }
}.getOrDefault(false)

/** The theme colour darkened until black-ish enough to scan on white (contrast of at least 7:1). */
private fun readableOnLight(c: Color): Color {
    var argb = c.toArgb()
    var t = 0f
    while (t <= 1f && ColorUtils.calculateContrast(ColorUtils.setAlphaComponent(argb, 255), android.graphics.Color.WHITE) < 7.0) {
        t += 0.05f
        argb = ColorUtils.blendARGB(c.toArgb(), android.graphics.Color.BLACK, t)
    }
    return Color(argb)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawQr(m: BitMatrix, color: Color) {
    val n = m.width
    val cell = size.width / n
    fun finder(x: Int, y: Int) = (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)
    val r = CornerRadius(cell * 0.32f)
    for (y in 0 until n) for (x in 0 until n) {
        if (!m.get(x, y) || finder(x, y)) continue
        // a hair larger than the cell, so neighbours join into one shape
        drawRoundRect(color, Offset(x * cell - 0.25f, y * cell - 0.25f), Size(cell + 0.5f, cell + 0.5f), r)
    }
    // the three corner squares, redrawn as rounded rings with a rounded centre
    for ((fx, fy) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
        val ox = fx * cell; val oy = fy * cell
        drawRoundRect(color, Offset(ox, oy), Size(7 * cell, 7 * cell), CornerRadius(cell * 2.0f))
        drawRoundRect(Color.White, Offset(ox + cell, oy + cell), Size(5 * cell, 5 * cell), CornerRadius(cell * 1.4f))
        drawRoundRect(color, Offset(ox + 2 * cell, oy + 2 * cell), Size(3 * cell, 3 * cell), CornerRadius(cell * 1.0f))
    }
}
