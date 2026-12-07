package com.example.core

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "00:00"
    val t = ms / 1000
    val h = t / 3600; val m = (t % 3600) / 60; val sec = t % 60
    val sb = StringBuilder(8)
    if (h > 0) sb.append(h).append(':')
    if (m < 10) sb.append('0')
    sb.append(m).append(':')
    if (sec < 10) sb.append('0')
    return sb.append(sec).toString()
}

private fun decimals(v: Double, places: Int): String {
    val scale = if (places == 2) 100 else 10
    val r = Math.round(v * scale)
    val frac = (r % scale).toInt()
    val fracText = if (places == 2 && frac < 10) "0$frac" else frac.toString()
    return "${r / scale}.$fracText"
}

fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "N/A"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1 -> decimals(gb, 2) + " GB"
        mb >= 1 -> decimals(mb, 1) + " MB"
        else -> Math.round(kb).toString() + " KB"
    }
}

/** Short format badge such as MP4 / MKV, taken from the file name or mime type. */
fun formatTag(nameOrUri: String, mime: String = ""): String {
    val s = nameOrUri.lowercase()
    return when {
        s.endsWith(".mkv") || mime.contains("matroska") -> "MKV"
        s.endsWith(".webm") || mime.contains("webm") -> "WEBM"
        s.endsWith(".m3u8") || mime.contains("mpegurl") -> "HLS"
        s.endsWith(".mov") || mime.contains("quicktime") -> "MOV"
        s.endsWith(".avi") || mime.contains("avi") || mime.contains("x-msvideo") -> "AVI"
        s.endsWith(".3gp") || mime.contains("3gpp") -> "3GP"
        else -> "MP4"
    }
}

val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v")
val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp")
