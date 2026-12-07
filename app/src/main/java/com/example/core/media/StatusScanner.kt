package com.example.core.media

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.documentfile.provider.DocumentFile
import com.example.core.IMAGE_EXTENSIONS
import com.example.core.Status
import com.example.core.VIDEO_EXTENSIONS
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object StatusScanner {

    private val relativeDirs = listOf(
        "Android/media/com.whatsapp/WhatsApp/Media/.Statuses",
        "WhatsApp/Media/.Statuses",
        "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses",
        "WhatsApp Business/Media/.Statuses",
        "Android/media/com.gbwhatsapp/GBWhatsApp/Media/.Statuses",
        "GBWhatsApp/Media/.Statuses",
    )

    fun savedDir(isVideo: Boolean): File = File(
        Environment.getExternalStoragePublicDirectory(if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES),
        "SkPlayer"
    )

    suspend fun scan(context: Context, safFolderUri: String?): List<Status> = withContext(Dispatchers.IO) {
        val seen = HashSet<String>()
        val out = ArrayList<Status>()

        fun add(name: String, uri: String, size: Long, modified: Long) {
            if (name.startsWith(".")) return
            val ext = name.substringAfterLast('.', "").lowercase()
            val isVideo = ext in VIDEO_EXTENSIONS
            if (!isVideo && ext !in IMAGE_EXTENSIONS) return
            if (!seen.add(name)) return // same file reachable through SAF and the direct path
            out += Status(uri, name, isVideo, size, modified, File(savedDir(isVideo), name).exists())
        }

        if (!safFolderUri.isNullOrEmpty()) {
            runCatching {
                DocumentFile.fromTreeUri(context, Uri.parse(safFolderUri))?.listFiles()?.forEach { d ->
                    if (d.isFile) d.name?.let { add(it, d.uri.toString(), d.length(), d.lastModified()) }
                }
            }
        }
        val root = Environment.getExternalStorageDirectory()
        for (rel in relativeDirs) {
            File(root, rel).listFiles()?.forEach { f ->
                if (f.isFile) add(f.name, Uri.fromFile(f).toString(), f.length(), f.lastModified())
            }
        }
        out.sortByDescending { it.modifiedMs }
        out
    }
}
