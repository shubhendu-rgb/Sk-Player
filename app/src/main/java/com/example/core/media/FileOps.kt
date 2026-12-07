package com.example.core.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.core.Status
import com.example.core.Video
import com.example.core.db.HiddenVideo
import com.example.core.db.Label
import com.example.core.db.LibraryDao
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** All file-system changes live here. Each call does one job and reports success as a Boolean. */
class FileOps(private val context: Context, private val dao: LibraryDao) {

    private fun rescan(vararg paths: String) =
        MediaScannerConnection.scanFile(context, paths, null, null)

    // ---------- local videos ----------

    suspend fun rename(video: Video, newName: String): Boolean = withContext(Dispatchers.IO) {
        val clean = newName.trim().replace('/', '_')
        if (clean.isEmpty()) return@withContext false
        val file = File(video.path)
        val ext = file.extension
        val target = File(file.parentFile, if (ext.isEmpty() || clean.endsWith(".$ext", true)) clean else "$clean.$ext")
        if (target.exists()) return@withContext false
        if (file.exists() && file.renameTo(target)) {
            dao.dropLabel(video.uri)
            dao.renameVideo(video.id, target.absolutePath, target.name)
            rescan(file.absolutePath, target.absolutePath)
            return@withContext true
        }
        // Could not touch the file: keep a display-name override so the user still sees the new name.
        dao.putLabel(Label(video.uri, clean))
        true
    }

    suspend fun delete(video: Video): Boolean = withContext(Dispatchers.IO) {
        val file = File(video.path)
        val gone = (!file.exists() || file.delete())
        runCatching { context.contentResolver.delete(Uri.parse(video.uri), null, null) }
        if (gone) { dao.dropLabel(video.uri); dao.dropRecent(video.uri); dao.dropVideo(video.id) }
        gone
    }

    suspend fun hide(video: Video): Boolean = withContext(Dispatchers.IO) {
        val src = File(video.path)
        if (!src.exists()) return@withContext false
        val dir = VideoScanner.hiddenDir()
        if (!dir.exists()) { dir.mkdirs(); runCatching { File(dir, ".nomedia").createNewFile() } }
        val dest = uniqueFile(dir, src.name)
        if (!src.renameTo(dest)) return@withContext false
        dao.putHidden(HiddenVideo(dest.absolutePath, src.absolutePath, video.title, video.durationMs, video.sizeBytes, video.addedMs))
        dao.dropVideo(video.id)
        rescan(src.absolutePath)
        true
    }

    suspend fun unhide(h: HiddenVideo): Boolean = withContext(Dispatchers.IO) {
        val src = File(h.hiddenPath)
        if (!src.exists()) { dao.dropHidden(h.hiddenPath); return@withContext false }
        val movies = moviesDir()
        val dest = h.originalPath?.let { File(it) } ?: File(movies, src.name)
        dest.parentFile?.mkdirs()
        val target = if (dest.exists()) uniqueFile(dest.parentFile ?: movies, dest.name) else dest
        if (!src.renameTo(target)) return@withContext false
        dao.dropHidden(h.hiddenPath)
        rescan(target.absolutePath)
        true
    }

    /** Hidden list = tracked rows + any stray files in .sk (for example after a reinstall). */
    suspend fun hiddenVideos(): List<HiddenVideo> = withContext(Dispatchers.IO) {
        val tracked = dao.hidden().filter { File(it.hiddenPath).exists() }
        val known = tracked.map { it.hiddenPath }.toHashSet()
        val strays = VideoScanner.hiddenDir().listFiles()?.filter { it.isFile && !it.name.startsWith(".") && it.absolutePath !in known }
            .orEmpty().map { f ->
                val h = HiddenVideo(f.absolutePath, null, f.name, durationOf(f), f.length(), f.lastModified())
                dao.putHidden(h); h
            }
        tracked + strays
    }

    private fun durationOf(f: File): Long = runCatching {
        val r = MediaMetadataRetriever()
        try { r.setDataSource(f.absolutePath); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L }
        finally { r.release() }
    }.getOrDefault(0L)

    // ---------- statuses ----------

    suspend fun renameStatus(s: Status, newName: String): Boolean = withContext(Dispatchers.IO) {
        val ext = s.name.substringAfterLast('.', "")
        val clean = newName.trim().replace('/', '_')
        if (clean.isEmpty()) return@withContext false
        val full = if (ext.isEmpty() || clean.endsWith(".$ext", true)) clean else "$clean.$ext"
        val uri = Uri.parse(s.uri)
        if (uri.scheme == "file") {
            val f = File(uri.path ?: return@withContext false)
            f.exists() && !File(f.parentFile, full).exists() && f.renameTo(File(f.parentFile, full))
        } else runCatching { DocumentFile.fromSingleUri(context, uri)?.renameTo(full) == true }.getOrDefault(false)
    }

    suspend fun deleteStatus(s: Status): Boolean = withContext(Dispatchers.IO) {
        val uri = Uri.parse(s.uri)
        if (uri.scheme == "file") uri.path?.let { File(it).delete() } ?: false
        else runCatching { DocumentFile.fromSingleUri(context, uri)?.delete() == true }.getOrDefault(false)
    }

    /** Copies a status into Movies/SkPlayer or Pictures/SkPlayer so it shows in the gallery. */
    suspend fun saveStatus(s: Status): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val mime = if (s.isVideo) "video/mp4" else "image/jpeg"
            val input = if (Uri.parse(s.uri).scheme == "file") File(Uri.parse(s.uri).path!!).inputStream()
            else context.contentResolver.openInputStream(Uri.parse(s.uri))!!
            val dir = StatusScanner.savedDir(s.isVideo)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, s.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${if (s.isVideo) "Movies" else "Pictures"}/SkPlayer")
                }
                val collection = if (s.isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val out = context.contentResolver.insert(collection, values) ?: return@runCatching false
                input.use { i -> context.contentResolver.openOutputStream(out)!!.use { o -> i.copyTo(o) } }
            } else {
                dir.mkdirs()
                val dest = File(dir, s.name)
                input.use { i -> dest.outputStream().use { o -> i.copyTo(o) } }
                rescan(dest.absolutePath)
            }
            true
        }.getOrDefault(false)
    }

    private fun uniqueFile(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val base = name.substringBeforeLast('.'); val ext = name.substringAfterLast('.', "")
        var i = 1
        while (f.exists()) { f = File(dir, if (ext.isEmpty()) "$base ($i)" else "$base ($i).$ext"); i++ }
        return f
    }

    
    private fun moviesDir(): File =
        android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES)
}
