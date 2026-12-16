package com.example.player

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import java.io.File

/**
 * A subtitle file the user picked for one video. The file is copied into the app's own storage, so it keeps
 * working after the picker closes and comes back automatically the next time that video is opened.
 */
object CustomSubtitles {
    /** Track id of the sideloaded subtitle, used to select it as soon as the player lists it. */
    const val ID = "sk_custom_sub"
    private const val PREFS = "sk_custom_subs"
    private const val MAX_BYTES = 5L * 1024 * 1024

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun dir(c: Context) = File(c.filesDir, "subs").apply { mkdirs() }

    private fun mimeFor(ext: String) = when (ext) {
        "vtt" -> MimeTypes.TEXT_VTT
        "ass", "ssa" -> MimeTypes.TEXT_SSA
        "ttml", "xml", "dfxp" -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.APPLICATION_SUBRIP
    }

    private fun displayName(c: Context, uri: Uri): String? = runCatching {
        c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { q ->
            if (q.moveToFirst()) q.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

    /** Returns the subtitle's file name when saved, or null if the file could not be read or is too big. Run off the main thread. */
    fun save(context: Context, videoUri: String, picked: Uri): String? = runCatching {
        val name = displayName(context, picked)?.takeIf { it.isNotBlank() } ?: "subtitle.srt"
        val ext = name.substringAfterLast('.', "srt").lowercase().take(5)
        val file = File(dir(context), "${videoUri.hashCode().toUInt()}_${System.currentTimeMillis()}.$ext")
        context.contentResolver.openInputStream(picked)!!.use { i ->
            file.outputStream().use { o ->
                var total = 0L
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = i.read(buf); if (n < 0) break
                    total += n
                    if (total > MAX_BYTES) { file.delete(); return@runCatching null }
                    o.write(buf, 0, n)
                }
            }
        }
        if (file.length() == 0L) { file.delete(); return@runCatching null }
        clear(context, videoUri) // one custom subtitle per video: the new one replaces the old
        prefs(context).edit().putString(videoUri, file.absolutePath + "|" + name).apply()
        name
    }.getOrNull()

    /** Saves subtitle text that was downloaded (already UTF-8). Returns the name shown in the panel, or null. Run off the main thread. */
    fun saveBytes(context: Context, videoUri: String, fileName: String, bytes: ByteArray): String? = runCatching {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return@runCatching null
        val ext = fileName.substringAfterLast('.', "srt").lowercase().take(5)
        val file = File(dir(context), "${videoUri.hashCode().toUInt()}_${System.currentTimeMillis()}.$ext")
        file.writeBytes(bytes)
        clear(context, videoUri)
        prefs(context).edit().putString(videoUri, file.absolutePath + "|" + fileName).apply()
        fileName
    }.getOrNull()

    private fun entry(context: Context, videoUri: String): Pair<File, String>? {
        val raw = prefs(context).getString(videoUri, null) ?: return null
        val path = raw.substringBefore('|'); val name = raw.substringAfter('|', File(path).name)
        val f = File(path)
        return if (f.exists()) f to name else null
    }

    fun nameFor(context: Context, videoUri: String): String? = entry(context, videoUri)?.second

    fun forVideo(context: Context, videoUri: String): MediaItem.SubtitleConfiguration? {
        val (file, name) = entry(context, videoUri) ?: return null
        return MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file))
            .setId(ID)
            .setMimeType(mimeFor(file.extension.lowercase()))
            .setLabel(name)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
    }

    fun clear(context: Context, videoUri: String) {
        entry(context, videoUri)?.first?.delete()
        prefs(context).edit().remove(videoUri).apply()
    }
}
