package com.example.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.TreeMap
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield

/**
 * Picture above the seek bar while scrubbing. Built to appear at once, even if the picture is a little rough:
 *
 *  - The moment a finger touches the seek bar the file is opened and a small set of pictures spread over the whole
 *    video is made in the background (16 of them, one after another). Until then nothing runs, so videos that are never scrubbed cost nothing.
 *  - While dragging, the nearest picture we already have is shown immediately; the exact one replaces it as soon as it is decoded.
 *  - Pictures are small (256 x 144) and taken at the nearest key frame, which is the fastest thing a phone can decode.
 *  - A tiny in-memory set, released when the player closes. Live streams and network videos are skipped.
 */
class ScrubPreview(private val context: Context, private val uri: String, private val scope: CoroutineScope) {
    var frame by mutableStateOf<Bitmap?>(null); private set

    private val supported = !(uri.startsWith("http") || uri.startsWith("rtsp"))
    /** False for network streams, where no preview frame can be made. */
    val available: Boolean get() = supported

    private val frames = TreeMap<Long, Bitmap>()     // position in ms -> picture
    private val coarse = HashSet<Long>()             // the spread-out set, never trimmed
    private val framesLock = Any()
    private val decodeLock = Mutex()                 // MediaMetadataRetriever is not thread safe
    private var retriever: MediaMetadataRetriever? = null
    private var job: Job? = null
    private var prefetchJob: Job? = null

    /** The finger touched the seek bar: open the file and make the coarse set, once. */
    fun begin(durationMs: Long) {
        if (!supported || durationMs <= 0 || prefetchJob != null) return
        prefetchJob = scope.launch(Dispatchers.IO) {
            for (i in 0 until COARSE_COUNT) {
                val t = durationMs * (2 * i + 1) / (2 * COARSE_COUNT)
                val bmp = decode(t) ?: continue
                synchronized(framesLock) { frames[t] = bmp; coarse.add(t) }
                yield() // lets a picture the user is waiting for go first
            }
        }
    }

    fun request(positionMs: Long) {
        if (!supported) return
        // 1. something on screen right away: the closest picture we have
        nearest(positionMs)?.let { frame = it }
        // 2. the exact one, unless it is already there
        val bucket = positionMs / BUCKET_MS * BUCKET_MS
        synchronized(framesLock) { frames[bucket] }?.let { frame = it; return }
        job?.cancel()
        job = scope.launch(Dispatchers.IO) {
            delay(20) // skip pictures while the finger is racing along the bar
            val bmp = decode(bucket) ?: return@launch
            synchronized(framesLock) {
                frames[bucket] = bmp
                trim(positionMs)
            }
            frame = bmp
        }
    }

    private fun nearest(ms: Long): Bitmap? = synchronized(framesLock) {
        val lo = frames.floorEntry(ms); val hi = frames.ceilingEntry(ms)
        when {
            lo == null -> hi?.value
            hi == null -> lo.value
            abs(ms - lo.key) <= abs(hi.key - ms) -> lo.value
            else -> hi.value
        }
    }

    /** Keeps the set small: drops the pictures farthest from where the finger is (the coarse set stays). */
    private fun trim(around: Long) {
        while (frames.size > MAX_FRAMES) {
            val victim = frames.keys.filter { it !in coarse }.maxByOrNull { abs(it - around) } ?: return
            frames.remove(victim)
        }
    }

    private suspend fun decode(ms: Long): Bitmap? = decodeLock.withLock {
        val r = retriever ?: MediaMetadataRetriever().also {
            if (runCatching { it.setDataSource(context, Uri.parse(uri)) }.isFailure) { runCatching { it.release() }; return null }
            retriever = it
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1)
                r.getScaledFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, W, H)
            else r.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { Bitmap.createScaledBitmap(it, W, H, true) }
        }.getOrNull()
    }

    fun stop() { job?.cancel(); frame = null }

    fun release() {
        job?.cancel(); prefetchJob?.cancel(); frame = null
        // the retriever may be busy on another thread: release it only once that decode has finished
        scope.launch(Dispatchers.IO) {
            decodeLock.withLock { runCatching { retriever?.release() }; retriever = null }
            synchronized(framesLock) { frames.clear(); coarse.clear() }
        }
    }

    private companion object {
        const val W = 256
        const val H = 144
        const val BUCKET_MS = 1500L
        const val COARSE_COUNT = 16
        const val MAX_FRAMES = 56
    }
}
