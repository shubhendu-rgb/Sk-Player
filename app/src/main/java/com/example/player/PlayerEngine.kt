package com.example.player

import android.app.ActivityManager
import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.example.core.PlayItem

enum class VideoQuality(val label: String, val maxHeight: Int) {
    AUTO("Auto", Int.MAX_VALUE), P1080("1080p", 1080), P720("720p", 720), P480("480p", 480), P360("360p", 360)
}

enum class VideoCodec(val label: String, val mime: String) {
    H264("H.264 (AVC)", MimeTypes.VIDEO_H264), H265("H.265 (HEVC)", MimeTypes.VIDEO_H265)
}

/**
 * Builds one ExoPlayer for the whole player screen. Buffers are smaller on low-RAM phones
 * so the player never fights the rest of the system for memory.
 */
class PlayerEngine(context: Context, preferSoftware: Boolean = false) {
    val lowRam: Boolean = (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).let {
        it.isLowRamDevice || it.memoryClass <= 128
    }

    val trackSelector = DefaultTrackSelector(context).apply {
        setParameters(buildUponParameters().setPreferredTextLanguage("en").setSelectUndeterminedTextLanguage(true))
    }

    /** One network setup for every source: browser-like headers, redirects between http and https allowed. */
    private val dataFactory: DefaultDataSource.Factory = run {
        val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/115.0.0.0 Safari/537.36"
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(ua)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(mapOf("Accept" to "*/*", "Accept-Language" to "en-US,en;q=0.9"))
        DefaultDataSource.Factory(context, http)
    }

    /** Moves the sound against the picture (Tracks > Audio sync). Shared with the audio renderers. */
    val audioSync = AudioSync()

    val player: ExoPlayer = run {
        val sources = DefaultMediaSourceFactory(dataFactory, SkExtractorsFactory(context))
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                if (lowRam) 10_000 else 20_000,   // min buffer
                if (lowRam) 20_000 else 40_000,   // max buffer
                1_500,                            // start playback after
                3_000                             // resume after a stall
            )
            .setTargetBufferBytes(if (lowRam) 16 * 1024 * 1024 else C.LENGTH_UNSET)
            .build()
        ExoPlayer.Builder(context, SkRenderersFactory(context, preferSoftware, audioSync))
            .setMediaSourceFactory(sources)
            .setTrackSelector(trackSelector)
            .setLoadControl(load)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    /** [mimeHint] forces a type for links without a file extension (for example MimeTypes.APPLICATION_M3U8). */
    fun open(item: PlayItem, startMs: Long, mimeHint: String? = null, subtitle: MediaItem.SubtitleConfiguration? = null) {
        val media = MediaItem.Builder()
            .setUri(item.uri)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).build())
            .apply { if (mimeHint != null) setMimeType(mimeHint) }
            .apply { if (subtitle != null) setSubtitleConfigurations(listOf(subtitle)) }
            .build()
        player.setMediaItem(media, if (startMs > 0) startMs else C.TIME_UNSET)
        player.prepare()
        player.playWhenReady = true
    }

    /** YouTube: a separate video stream and audio stream played together as one source. [audioUrl] null = the video already has sound. */
    fun openSeparate(videoUrl: String, audioUrl: String?, title: String, startMs: Long) {
        val meta = MediaMetadata.Builder().setTitle(title).build()
        val factory = ProgressiveMediaSource.Factory(dataFactory)
        val video = factory.createMediaSource(MediaItem.Builder().setUri(videoUrl).setMediaMetadata(meta).build())
        val source: MediaSource = if (audioUrl != null) MergingMediaSource(video, factory.createMediaSource(MediaItem.fromUri(audioUrl))) else video
        player.setMediaSource(source, if (startMs > 0) startMs else C.TIME_UNSET)
        player.prepare()
        player.playWhenReady = true
    }

    fun applyQuality(q: VideoQuality, codec: VideoCodec, subtitlesOn: Boolean) = applyMaxHeight(q.maxHeight, codec, subtitlesOn)

    /** [maxHeight] = Int.MAX_VALUE means no limit: the video plays at its own (original) quality. */
    fun applyMaxHeight(maxHeight: Int, codec: VideoCodec, subtitlesOn: Boolean) {
        trackSelector.setParameters(
            trackSelector.buildUponParameters()
                .setPreferredVideoMimeType(codec.mime)
                .setMaxVideoSize(if (maxHeight == Int.MAX_VALUE) maxHeight else maxHeight * 16 / 9, maxHeight)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesOn)
        )
    }

    /**
     * Background audio: the picture is switched off while the app is not on screen, so nothing is decoded or (for YouTube) downloaded
     * for the video part. The sound goes on. Other track settings are kept.
     */
    fun setVideoEnabled(on: Boolean) {
        trackSelector.setParameters(trackSelector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !on))
    }

    /** Keeps the CPU (and Wi-Fi for web videos) awake while playing with the screen off. Off again when the app is back on screen. */
    fun setWakeLock(on: Boolean, network: Boolean) {
        player.setWakeMode(if (!on) C.WAKE_MODE_NONE else if (network) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
    }

    fun release() = player.release()
}
