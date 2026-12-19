package com.example.core.youtube

import android.net.Uri
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType

/**
 * Turns a YouTube page link into direct stream addresses the player can open.
 * It uses the NewPipe Extractor library, which follows YouTube's changes. When YouTube changes something and
 * links stop working, raise the library version in app/build.gradle.kts (see YOUTUBE_README.md).
 * For personal use: the video is only streamed, never saved.
 */
object YoutubeResolver {

    class YtStream(val url: String, val height: Int, val mime: String, val videoOnly: Boolean, val bitrate: Int)

    /** One video of a playlist or of the "related videos" list. [url] is always a plain https://www.youtube.com/watch?v=ID link. */
    class YtItem(val url: String, val title: String, val durationMs: Long, val uploader: String)

    /** A playlist / mix opened from a link. [startIndex] is the video to play first (the first one, or the one named in the link). */
    class PlaylistResult(val title: String, val items: List<YtItem>, val startIndex: Int, val nextPage: Page?)

    class Resolved(
        val title: String,
        val durationMs: Long,
        val isLive: Boolean,
        val hlsUrl: String?,
        val video: List<YtStream>,   // best first
        val audio: List<YtStream>,   // best first
        val related: List<YtItem> = emptyList(),   // YouTube's "up next" suggestions for this video
    ) {
        /**
         * Picks the stream(s) to play for a maximum height.
         * adaptive = true: separate video + audio (higher quality, merged by the player).
         * adaptive = false: one combined stream (lower quality but simpler; used as a fallback).
         */
        fun pick(maxHeight: Int, adaptive: Boolean): Pair<YtStream, YtStream?>? {
            val bestAudio = audio.firstOrNull()
            if (adaptive && bestAudio != null) {
                video.firstOrNull { it.videoOnly && it.height in 1..maxHeight }?.let { return it to bestAudio }
            }
            val muxed = video.filter { !it.videoOnly }
            (muxed.firstOrNull { it.height in 1..maxHeight } ?: muxed.lastOrNull())?.let { return it to null }
            // no combined stream exists: use the smallest separate video with the audio
            val smallest = video.lastOrNull { it.videoOnly }
            if (smallest != null && bestAudio != null) return smallest to bestAudio
            return null
        }
    }

    private val hosts = setOf(
        "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be", "www.youtu.be",
        "youtube-nocookie.com", "www.youtube-nocookie.com",
    )
    private val idRegex = Regex("""(?:[?&]v=|youtu\.be/|/shorts/|/live/|/embed/)([A-Za-z0-9_-]{11})""")

    private val listRegex = Regex("""[?&]list=([A-Za-z0-9_-]{10,})""")

    /** The 11-character video id inside a YouTube link, or null. */
    fun videoId(url: String): String? = idRegex.find(url)?.groupValues?.get(1)

    /** A YouTube link that names a playlist or mix (playlist?list=..., or watch?v=..&list=..). */
    fun isPlaylistLink(url: String): Boolean = isYoutubeUrl(url) && listRegex.containsMatchIn(url)

    fun watchUrl(id: String) = "https://www.youtube.com/watch?v=$id"

    /**
     * One address per video: youtu.be/ID?si=..., m.youtube.com/watch?v=ID&t=30s and the plain watch link are the same video,
     * so history, resume position and favourites must find it under the same key. Anything else is returned unchanged.
     */
    fun canonical(uri: String): String =
        if (isYoutubeUrl(uri) && !uri.contains("/playlist")) videoId(uri)?.let(::watchUrl) ?: uri else uri

    fun isYoutubeUrl(url: String): Boolean {
        val host = runCatching { Uri.parse(url.trim()).host?.lowercase() }.getOrNull() ?: return false
        return host in hosts
    }

    /** Small picture for lists and history, straight from YouTube's image server. */
    fun thumbnailUrl(url: String): String? {
        if (!isYoutubeUrl(url)) return null
        val id = idRegex.find(url)?.groupValues?.get(1) ?: return null
        return "https://i.ytimg.com/vi/$id/mqdefault.jpg"
    }

    @Volatile private var started = false

    @Synchronized
    private fun ensureStarted() {
        if (started) return
        val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
        NewPipe.init(SkDownloader(client))
        started = true
    }

    suspend fun resolve(url: String): Result<Resolved> = withContext(Dispatchers.IO) {
        runCatching {
            ensureStarted()
            val info = StreamInfo.getInfo(url.trim())
            val live = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM

            fun heightOf(resolution: String?) = resolution?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0

            // YouTube now hands out most qualities as separate video-only streams (info.videoOnlyStreams). The old code only read
            // info.videoStreams (video + sound together), which YouTube has mostly stopped offering: that caused
            // "No playable stream was found". Both lists are read now.
            val video = (info.videoStreams.orEmpty() + info.videoOnlyStreams.orEmpty())
                .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && !it.content.isNullOrEmpty() }
                .map { YtStream(it.content, heightOf(it.resolution), it.format?.mimeType.orEmpty(), it.isVideoOnly, 0) }
                // tallest first; at the same height prefer MP4 (H.264), which most phones decode in hardware
                .sortedWith(compareByDescending<YtStream> { it.height }.thenByDescending { it.mime.contains("mp4") })

            val audio = info.audioStreams
                .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && !it.content.isNullOrEmpty() }
                .map { YtStream(it.content, 0, it.format?.mimeType.orEmpty(), false, it.averageBitrate) }
                .sortedWith(compareByDescending<YtStream> { it.mime.contains("mp4") }.thenByDescending { it.bitrate })

            val hls = info.hlsUrl?.takeIf { it.isNotEmpty() }
            if (live && hls == null) error("This live stream has no playable address")
            // no direct streams at all: the HLS playlist (when YouTube gives one) is the last way to play it
            if (!live && video.isEmpty() && hls == null) error("No playable stream was found for this video")

            Resolved(info.name.orEmpty(), info.duration * 1000L, live, hls, video, audio, toItems(info.relatedItems).take(MAX_RELATED))
        }
    }

    private const val MAX_RELATED = 25

    /** Only real videos with a usable link; the same video is never listed twice. */
    private fun toItems(list: List<InfoItem>?): List<YtItem> =
        list.orEmpty().asSequence()
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { i ->
                val id = videoId(i.url.orEmpty()) ?: return@mapNotNull null
                YtItem(watchUrl(id), i.name.orEmpty().ifBlank { "YouTube video" }, if (i.duration > 0) i.duration * 1000L else 0L, i.uploaderName.orEmpty())
            }
            .distinctBy { it.url }
            .toList()

    /**
     * Opens a playlist or mix link. Plays from the video named in the link when there is one (watch?v=ID&list=...),
     * otherwise from the first video of the list. Only the first page is read here; [morePlaylistItems] reads the next ones.
     */
    suspend fun resolvePlaylist(url: String): Result<PlaylistResult> = withContext(Dispatchers.IO) {
        runCatching {
            ensureStarted()
            val info = PlaylistInfo.getInfo(url.trim())
            var items = toItems(info.relatedItems)
            if (items.isEmpty()) error("This playlist has no playable videos")
            var start = 0
            val wanted = videoId(url)
            if (wanted != null) {
                val at = items.indexOfFirst { videoId(it.url) == wanted }
                if (at >= 0) start = at else items = listOf(YtItem(watchUrl(wanted), "YouTube video", 0L, "")) + items
            }
            PlaylistResult(info.name.orEmpty(), items, start, if (info.hasNextPage()) info.nextPage else null)
        }
    }

    /** The next page of a playlist: its videos and the page after it (null at the end). */
    suspend fun morePlaylistItems(url: String, page: Page): Result<Pair<List<YtItem>, Page?>> = withContext(Dispatchers.IO) {
        runCatching {
            ensureStarted()
            val p = PlaylistInfo.getMoreItems(ServiceList.YouTube, url.trim(), page)
            toItems(p.items) to (if (p.hasNextPage()) p.nextPage else null)
        }
    }

    /** A plain-language reason for the error screen. */
    fun explain(t: Throwable): String {
        val name = t.javaClass.simpleName
        val msg = t.message.orEmpty()
        return when {
            msg.contains("Sign in", true) || name.contains("SignIn", true) || msg.contains("not a bot", true) ->
                "YouTube is asking to confirm you are not a bot, so it blocked this request. Try again later or on another network."
            msg.startsWith("No playable stream", true) ->
                "YouTube did not give this app a playable stream for this video. Tap Retry. Some videos (made for kids, or protected by YouTube) cannot be read."
            name.contains("AgeRestricted", true) -> "This video is age-restricted. YouTube only shows it to signed-in accounts."
            name.contains("Private", true) -> "This video is private."
            name.contains("Geographic", true) -> "This video is not available in your country."
            name.contains("ReCaptcha", true) -> "YouTube is limiting requests from this network (captcha). Wait a few minutes and try again."
            name.contains("NotAvailable", true) || msg.contains("unavailable", true) -> "This video is unavailable."
            t is IOException -> "Could not reach YouTube. Check your internet connection."
            else -> "Could not read this YouTube link ($name${if (msg.isNotEmpty()) ": " + msg.take(120) else ""}). YouTube may have changed; updating the extractor library usually fixes it."
        }
    }
}
