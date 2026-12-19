package com.example.player.vlc

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.core.PlayItem
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * The second player engine: libVLC, the engine of VLC. It plays what the normal engine (Media3) cannot: WMV, RealMedia, old
 * AVI / MPEG files, odd codecs, and most things VLC itself plays. It has its own screen ([VlcPlayerScreen]); the normal player
 * screen is not touched. All state is Compose state, so the screen simply reads it.
 */
class VlcEngine(private val context: Context) {
    class Track(val id: Int, val name: String)

    private val libVlc = LibVLC(context, arrayListOf("--network-caching=2500", "--file-caching=1500"))
    private val player = MediaPlayer(libVlc)
    private var fd: ParcelFileDescriptor? = null
    private var released = false

    var isPlaying by mutableStateOf(false); private set
    var buffering by mutableStateOf(true); private set
    var ended by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var positionMs by mutableLongStateOf(0L); private set
    var durationMs by mutableLongStateOf(0L); private set
    var seekable by mutableStateOf(true); private set
    var audioTracks by mutableStateOf<List<Track>>(emptyList()); private set
    var subtitleTracks by mutableStateOf<List<Track>>(emptyList()); private set
    var audioId by mutableIntStateOf(-1); private set
    var subtitleId by mutableIntStateOf(-1); private set
    private var _speed by mutableFloatStateOf(1f)
    val speed get() = _speed
    var audioDelayMs by mutableIntStateOf(0); private set
    private var _scale by mutableStateOf(MediaPlayer.ScaleType.SURFACE_BEST_FIT)
    val scale get() = _scale

    /** Called when the video reached its end. */
    var onEnded: (() -> Unit)? = null

    init {
        player.setEventListener { e ->
            when (e.type) {
                MediaPlayer.Event.Playing -> { isPlaying = true; buffering = false; ended = false; refreshTracks() }
                MediaPlayer.Event.Paused -> isPlaying = false
                MediaPlayer.Event.Stopped -> isPlaying = false
                MediaPlayer.Event.EndReached -> { isPlaying = false; ended = true; onEnded?.invoke() }
                MediaPlayer.Event.EncounteredError -> { isPlaying = false; buffering = false; error = "VLC could not play this video." }
                MediaPlayer.Event.TimeChanged -> positionMs = e.timeChanged
                MediaPlayer.Event.LengthChanged -> durationMs = e.lengthChanged
                MediaPlayer.Event.Buffering -> buffering = e.buffering < 100f
                MediaPlayer.Event.SeekableChanged -> seekable = e.seekable
                MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESDeleted -> refreshTracks()
            }
        }
    }

    /** Connects the picture to the layout of the screen. */
    fun attach(layout: VLCVideoLayout) { if (!released) player.attachViews(layout, null, true, false) }

    fun detach() { if (!released) runCatching { player.detachViews() } }

    /** Opens a video. A file on the phone is read through its file descriptor, which works for every content:// address too. */
    fun open(item: PlayItem, startMs: Long) {
        if (released) return
        runCatching { player.stop() }
        closeFd()
        error = null; ended = false; buffering = true; positionMs = startMs; durationMs = item.durationMs
        audioTracks = emptyList(); subtitleTracks = emptyList()
        _speed = 1f; audioDelayMs = 0
        runCatching {
            val media = when {
                item.uri.startsWith("content:") -> {
                    val p = context.contentResolver.openFileDescriptor(Uri.parse(item.uri), "r") ?: throw IllegalStateException("cannot open")
                    fd = p
                    Media(libVlc, p.fileDescriptor)
                }
                item.uri.startsWith("/") -> Media(libVlc, item.uri)
                else -> Media(libVlc, Uri.parse(item.uri))
            }
            if (startMs > 2_000) media.addOption(":start-time=${startMs / 1000.0}")
            media.setHWDecoderEnabled(true, false)   // hardware decoding when the phone can, software (VLC's own decoders) when not
            player.setMedia(media)
            media.release()   // the player keeps its own reference
            player.play()
        }.onFailure { error = "VLC could not open this video."; buffering = false }
    }

    fun play() { if (!released) player.play() }
    fun pause() { if (!released) player.pause() }
    fun toggle() { if (isPlaying) pause() else play() }

    fun seekTo(ms: Long) {
        if (released) return
        val target = ms.coerceIn(0L, if (durationMs > 0) durationMs else Long.MAX_VALUE)
        player.setTime(target)
        positionMs = target
    }

    fun seekBy(deltaMs: Long) = seekTo(player.getTime() + deltaMs)

    fun currentPositionMs(): Long = if (released) positionMs else player.getTime().coerceAtLeast(0L)

    fun setSpeed(value: Float) { if (!released) { player.setRate(value); _speed = value } }

    fun selectAudio(id: Int) { if (!released) { player.setAudioTrack(id); audioId = id } }

    fun selectSubtitle(id: Int) { if (!released) { player.setSpuTrack(id); subtitleId = id } }

    /** Audio sync: positive = the sound plays later. libVLC counts in microseconds. */
    fun setAudioDelay(ms: Int) {
        if (released) return
        audioDelayMs = ms.coerceIn(-5_000, 5_000)
        player.setAudioDelay(audioDelayMs * 1000L)
    }

    fun setScale(type: MediaPlayer.ScaleType) { if (!released) { player.setVideoScale(type); _scale = type } }

    private fun refreshTracks() {
        if (released) return
        runCatching {
            audioTracks = player.getAudioTracks()?.map { Track(it.id, it.name.orEmpty()) }.orEmpty()
            subtitleTracks = player.getSpuTracks()?.map { Track(it.id, it.name.orEmpty()) }.orEmpty()
            audioId = player.getAudioTrack()
            subtitleId = player.getSpuTrack()
        }
    }

    private fun closeFd() { runCatching { fd?.close() }; fd = null }

    /** Stops everything. Releasing libVLC can take a moment, so it runs off the main thread. */
    fun release() {
        if (released) return
        released = true
        runCatching { player.setEventListener(null) }
        val p = player; val v = libVlc
        closeFd()
        Thread {
            runCatching { p.stop() }
            runCatching { p.detachViews() }
            runCatching { p.release() }
            runCatching { v.release() }
        }.start()
    }
}
