package com.example.core.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.example.core.db.VideoEntity
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

object VideoScanner {

    /** The private folder hidden videos are moved into. */
    fun hiddenDir(): File = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), ".sk")

    /**
     * Reads every video row from MediaStore (the system's own index; no video file is opened).
     * Returns null when the query could not run (for example no storage permission), so the caller
     * keeps the saved index instead of wiping it.
     */
    suspend fun readAll(context: Context): List<VideoEntity>? = withContext(Dispatchers.IO) { readAllBlocking(context) }

    /** Same as [readAll] but runs on the calling thread, so the caller decides which thread (and priority) pays for it. */
    fun readAllBlocking(context: Context): List<VideoEntity>? {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_MODIFIED,
        )
        val hiddenMarker = "/.sk/"
        return runCatching {
            val out = ArrayList<VideoEntity>(256)
            val cursor = context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, projection,
                "${MediaStore.Video.Media.SIZE} > 0", null, null
            ) ?: return@runCatching null
            cursor.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val iName = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val iData = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val iSize = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val iMime = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val iDate = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val iMod = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                while (c.moveToNext()) {
                    val path = c.getString(iData) ?: continue
                    if (path.contains(hiddenMarker)) continue
                    val id = c.getLong(iId)
                    out += VideoEntity(
                        mediaId = id,
                        uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id).toString(),
                        path = path,
                        name = c.getString(iName) ?: "Video $id",
                        durationMs = c.getLong(iDur),
                        sizeBytes = c.getLong(iSize),
                        mime = c.getString(iMime) ?: "video/mp4",
                        addedMs = c.getLong(iDate) * 1000L,
                        modifiedSec = c.getLong(iMod),
                    )
                }
            }
            out
        }.getOrNull()
    }

    /**
     * Emits whenever MediaStore videos change. The observer is registered only while
     * someone collects the flow, so an inactive section costs nothing.
     */
    fun changes(context: Context): Flow<Unit> = callbackFlow {
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        context.contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }
}
