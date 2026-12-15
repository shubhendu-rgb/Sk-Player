package com.example.core.media

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.MediaStore
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.imageLoader
import coil.key.Keyer
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.request.Options
import coil.size.Dimension
import com.example.core.Background
import java.io.IOException
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Model for a video thumbnail request. Use: AsyncImage(model = VideoThumb(uri), ...)
 *
 * How a picture reaches the screen (cheapest step first, each later step runs at most once per video):
 *  1. Coil memory cache                       - instant, no work.
 *  2. [ThumbStore] (small WebP file on disk)   - one tiny file read on a background thread, no waiting.
 *  3. The system's OWN thumbnail of the video  - MediaStore.loadThumbnail. We do not cut frames out of the video ourselves.
 *     It is saved into [ThumbStore], so steps 3 and 4 never repeat for the same video.
 *  4. Frame extraction (MediaMetadataRetriever) - only for files MediaStore does not know (hidden videos, WhatsApp statuses).
 *
 * Steps 3 and 4 wait until the list stops scrolling (a card that scrolls past is cancelled and costs nothing), run on ONE
 * background thread, one picture at a time.
 */
data class VideoThumb(val uri: String, val sizePx: Int = 320)

object Thumbs {
    /** Set to true to let the app cut a frame itself when the system has no thumbnail for a MediaStore video. */
    private const val EXTRACT_FRAMES_FOR_MEDIASTORE = false

    /**
     * Cheap work: reading small saved pictures. Three threads at a normal-ish priority.
     * THREAD_PRIORITY_BACKGROUND (10) puts a thread in the system's "background" CPU group, which can give it only a
     * few percent of the CPU while the screen is busy, so pictures arrived late (blank cards) during a scroll.
     * Priority 4 keeps the threads out of that group but still below the UI thread.
     */
    private val readers = Executors.newFixedThreadPool(3) { task ->
        Thread({ Process.setThreadPriority(READ_PRIORITY); task.run() }, "sk-thumb-read").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private const val READ_PRIORITY = 4

    /** Expensive work: asking the system for a thumbnail or cutting a frame. ONE thread, so they happen one by one. */
    private val makers = Executors.newSingleThreadExecutor { task ->
        Thread({ Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); task.run() }, "sk-thumb-make").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    /**
     * Starts loading the picture of [uri] into Coil's memory cache before the card is on screen, so it appears
     * instantly when the list reaches it. Cheap: a saved picture is one small file read on a reader thread.
     */
    fun prefetch(context: Context, uri: String, sizePx: Int) {
        if (uri.startsWith("http") || uri.startsWith("rtsp")) return
        val app = context.applicationContext
        app.imageLoader.enqueue(
            ImageRequest.Builder(app).data(VideoThumb(uri)).size(sizePx, sizePx).build()
        )
    }

    fun imageLoader(context: Context): ImageLoader {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val lowRam = am.isLowRamDevice || am.memoryClass <= 128
        return ImageLoader.Builder(context)
            .components { add(Keyer<VideoThumb> { d, _ -> "vt:${d.uri}:${d.sizePx}" }); add(Factory) }
            .memoryCache { MemoryCache.Builder(context).maxSizePercent(if (lowRam) 0.15 else 0.25).build() }
            .diskCache { DiskCache.Builder().directory(context.cacheDir.resolve("logos")).maxSizeBytes(10L * 1024 * 1024).build() } // channel logos only
            .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            .allowRgb565(true)
            .crossfade(false)
            .build()
    }

    private object Factory : Fetcher.Factory<VideoThumb> {
        override fun create(data: VideoThumb, options: Options, imageLoader: ImageLoader): Fetcher =
            Fetcher {
                val uri = Uri.parse(data.uri)
                // never open a network link just to make a picture (it would download data for every list row)
                if (uri.scheme == "http" || uri.scheme == "https" || uri.scheme == "rtsp") return@Fetcher null

                val ctx = options.context
                val w = (options.size.width as? Dimension.Pixels)?.px ?: 0
                val h = (options.size.height as? Dimension.Pixels)?.px ?: 0
                val want = maxOf(w, h).takeIf { it > 0 } ?: data.sizePx
                val hardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && options.config == Bitmap.Config.HARDWARE
                val name = withContext(readers) { ThumbStore.nameFor(uri) }

                // 2. saved picture: no waiting, this is what makes a second scroll through the list free
                val saved = withContext(readers) { ThumbStore.read(ctx, name, want, hardware) }
                if (saved != null) return@Fetcher result(ctx, saved)
                if (withContext(readers) { ThumbStore.isMissing(ctx, name) }) return@Fetcher null

                // 3 / 4. a picture has to be made. Wait: a card scrolled past within 70 ms is cancelled here and costs nothing,
                // and heavy work starts only when scrolling pauses (or after a short wait while the user drags slowly).
                delay(70)
                Background.awaitCalm(quietMs = 120, maxWaitMs = 700)
                val made = withContext(makers) { make(ctx, uri, name) }
                if (!made) return@Fetcher null
                val bmp = withContext(readers) { ThumbStore.read(ctx, name, want, hardware) } ?: return@Fetcher null
                result(ctx, bmp)
            }

        private fun result(ctx: Context, bmp: Bitmap): FetchResult =
            DrawableResult(BitmapDrawable(ctx.resources, bmp), false, DataSource.DISK)
    }

    /**
     * Makes the thumbnail of [uri] and saves it. Returns true when a saved picture now exists.
     * Blocking: call it from a background thread only.
     */
    private fun make(context: Context, uri: Uri, name: String): Boolean {
        if (ThumbStore.has(context, name)) return true
        val isMediaStore = uri.scheme == "content" && uri.authority == MediaStore.AUTHORITY
        var retryLater = false
        var bmp: Bitmap? = null
        if (isMediaStore) {
            try { bmp = systemThumbnail(context, uri) }
            catch (e: SecurityException) { retryLater = true } // no storage permission yet: do not remember this as "no thumbnail"
            catch (e: Exception) { /* the system has no thumbnail for this video */ }
        }
        if (bmp == null && (!isMediaStore || EXTRACT_FRAMES_FOR_MEDIASTORE)) bmp = frame(context, uri)
        val made = bmp
        if (made == null) {
            if (!retryLater) ThumbStore.markMissing(context, name)
            return false
        }
        ThumbStore.write(context, name, made)
        runCatching { made.recycle() }
        return true
    }

    /** The picture Android itself keeps for this video. No frame is cut by this app. */
    @Throws(IOException::class)
    private fun systemThumbnail(context: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return context.contentResolver.loadThumbnail(uri, Size(ThumbStore.STORE_SIDE, ThumbStore.STORE_SIDE), null)
        }
        val id = uri.lastPathSegment?.toLongOrNull() ?: return null
        @Suppress("DEPRECATION")
        return MediaStore.Video.Thumbnails.getThumbnail(context.contentResolver, id, MediaStore.Video.Thumbnails.MINI_KIND, null)
    }

    /** For files the system does not index (hidden videos, statuses). One frame, scaled down while it is cut. */
    private fun frame(context: Context, uri: Uri): Bitmap? {
        val r = MediaMetadataRetriever()
        val side = ThumbStore.STORE_SIDE
        return try {
            when (uri.scheme) {
                "file" -> r.setDataSource(uri.path)
                null -> r.setDataSource(uri.toString())
                else -> r.setDataSource(context, uri)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1)
                r.getScaledFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, side, side)
            else r.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (e: Exception) { null } finally { runCatching { r.release() } }
    }

    /**
     * Fills the saved-picture store ahead of time for [uris], ONE video at a time, only while the list is calm.
     * Cancelling the calling coroutine stops it. Videos that already have a saved picture cost one file check.
     */
    suspend fun warmUp(context: Context, uris: List<String>, gapMs: Long = 120L) {
        val app = context.applicationContext
        for (u in uris) {
            val uri = Uri.parse(u)
            val skip = withContext(readers) {
                val name = ThumbStore.nameFor(uri)
                ThumbStore.has(app, name) || ThumbStore.isMissing(app, name)
            }
            if (skip) continue
            Background.heavy { make(app, uri, ThumbStore.nameFor(uri)) }
            delay(gapMs) // breathing room between two pictures
        }
        Background.heavy { ThumbStore.trimOnce(app) }
    }
}
