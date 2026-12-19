package com.example.player

import android.content.Context
import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.MediaClock
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.VideoRendererEventListener
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegAudioRenderer
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegVideoRenderer

/**
 * Hardware decoders first, with FFmpeg software decoders added behind them (what MX Player calls HW+).
 * A video or sound the phone's chip cannot decode (AC3 / EAC3 / DTS / TrueHD sound, HEVC or VP9 on a weak phone) then plays with
 * the software decoder instead of staying black or silent. With [preferSoftware] the FFmpeg decoders are tried first (MX Player's "SW").
 */
@OptIn(UnstableApi::class)
class SkRenderersFactory(context: Context, preferSoftware: Boolean, private val audioSync: AudioSync? = null) : DefaultRenderersFactory(context) {
    init {
        setExtensionRendererMode(if (preferSoftware) EXTENSION_RENDERER_MODE_PREFER else EXTENSION_RENDERER_MODE_ON)
        setEnableDecoderFallback(true)   // when the first hardware decoder fails to start, the next one is tried
    }

    override fun buildAudioRenderers(
        context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean,
        audioSink: AudioSink, eventHandler: Handler, eventListener: AudioRendererEventListener, out: ArrayList<Renderer>,
    ) {
        super.buildAudioRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, audioSink, eventHandler, eventListener, out)
        if (extensionRendererMode == EXTENSION_RENDERER_MODE_OFF) return
        var at = out.size
        if (extensionRendererMode == EXTENSION_RENDERER_MODE_PREFER) at--
        runCatching { out.add(at.coerceAtLeast(0), FfmpegAudioRenderer(eventHandler, eventListener, audioSink)) }
        // every audio renderer (hardware or software) gets the audio sync offset
        audioSync?.let { sync -> for (i in out.indices) if (out[i].trackType == C.TRACK_TYPE_AUDIO) out[i] = AudioSyncRenderer(out[i], sync) }
    }

    override fun buildVideoRenderers(
        context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean,
        eventHandler: Handler, eventListener: VideoRendererEventListener, allowedVideoJoiningTimeMs: Long, out: ArrayList<Renderer>,
    ) {
        super.buildVideoRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, allowedVideoJoiningTimeMs, out)
        if (extensionRendererMode == EXTENSION_RENDERER_MODE_OFF) return
        var at = out.size
        if (extensionRendererMode == EXTENSION_RENDERER_MODE_PREFER) at--
        runCatching { out.add(at.coerceAtLeast(0), FfmpegVideoRenderer(allowedVideoJoiningTimeMs, eventHandler, eventListener, MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY)) }
    }
}

/** The audio sync of the playing video, in microseconds. Read by the player thread, set from the screen. */
class AudioSync { @Volatile var offsetUs: Long = 0L }

/**
 * "Audio sync" (a video whose sound is early or late). Media3 plays the picture to the clock of the sound, so the way to move the
 * sound against the picture is to move that clock: the clock of the audio renderer is the sound's position plus [AudioSync.offsetUs].
 * A positive offset makes the picture run ahead of the sound, which is the same as playing the sound later.
 */
@OptIn(UnstableApi::class)
class AudioSyncRenderer(renderer: androidx.media3.exoplayer.Renderer, private val sync: AudioSync) : ForwardingRenderer(renderer) {
    private val shifted: MediaClock? = renderer.mediaClock?.let { inner ->
        object : MediaClock {
            override fun getPositionUs(): Long = inner.positionUs + sync.offsetUs
            override fun hasSkippedSilenceSinceLastCall(): Boolean = inner.hasSkippedSilenceSinceLastCall()
            override fun setPlaybackParameters(playbackParameters: PlaybackParameters) = inner.setPlaybackParameters(playbackParameters)
            override fun getPlaybackParameters(): PlaybackParameters = inner.playbackParameters
        }
    }

    override fun getMediaClock(): MediaClock? = shifted
}
