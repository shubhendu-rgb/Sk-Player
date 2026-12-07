package com.example.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Thumbnail above the seek bar while scrubbing.
 * Nothing is generated in advance: one small frame is fetched on demand, 2-second buckets are cached
 * in a tiny in-memory LRU, and the retriever is opened on the first scrub and released on close.
 * Live streams and network videos are skipped.
 */
class ScrubPreview(private val context: Context, private val uri: String, private val scope: CoroutineScope) {
    var frame by mutableStateOf<Bitmap?>(null); private set

    private val supported = !(uri.startsWith("http") || uri.startsWith("rtsp"))
    /** False for network streams, where no preview frame can be made. */
    val available: Boolean get() = supported
    private val cache = LruCache<Long, Bitmap>(10)
    private var retriever: MediaMetadataRetriever? = null
    private var job: Job? = null

    fun request(positionMs: Long) {
        if (!supported) return
        val bucket = positionMs / 2000 * 2000
        cache[bucket]?.let { frame = it; return }
        job?.cancel()
        job = scope.launch(Dispatchers.IO) {
            delay(80) // skip frames while the finger is still moving fast
            val r = retriever ?: MediaMetadataRetriever().also {
                runCatching { it.setDataSource(context, Uri.parse(uri)) }.onFailure { _ -> return@launch }
                retriever = it
            }
            val bmp = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1)
                    r.getScaledFrameAtTime(bucket * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 270)
                else r.getFrameAtTime(bucket * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?.let { Bitmap.createScaledBitmap(it, 480, 270, true) }
            }.getOrNull() ?: return@launch
            cache.put(bucket, bmp)
            frame = bmp
        }
    }

    fun stop() { job?.cancel(); frame = null }

    fun release() {
        job?.cancel(); frame = null
        runCatching { retriever?.release() }; retriever = null
        cache.evictAll()
    }
}
