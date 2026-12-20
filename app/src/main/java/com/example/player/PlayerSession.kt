package com.example.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioDeviceCallback
import android.media.AudioManager
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.HttpDataSource
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.text.CueGroup
import androidx.media3.common.VideoSize
import androidx.media3.ui.AspectRatioFrameLayout
import com.example.BackgroundAudioService
import com.example.core.PlayItem
import com.example.core.settings.SettingsStore
import com.example.core.youtube.YoutubeResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Panel { NONE, MORE, SPEED, EFFECTS, TRACKS, SUBTITLES, FILTERS, QUALITY, QUEUE, SLEEP }

/** Repeat modes, saved in the settings as 0, 1, 2. (2 used to be "repeat all"; it is now shuffle.) */
object RepeatMode { const val OFF = 0; const val ONE = 1; const val SHUFFLE = 2 }

class TrackOption(val type: Int, val groupIndex: Int, val trackIndex: Int, val label: String, val detail: String, val selected: Boolean)

/** Short text bubble shown in the middle of the screen (brightness, volume, speed, seek). */
class Hud(val text: String, val id: Long = System.nanoTime())

/**
 * Everything about one open player: ExoPlayer, audio effects, scrub preview and all UI state.
 * Created when the player opens and fully released when it closes, so nothing runs in the background.
 */
@Stable
class PlayerSession(
    val activity: Activity,
    val settings: SettingsStore,
    scope: CoroutineScope,
) {
    private val appContext: Context = activity.applicationContext
    val engine = PlayerEngine(appContext, settings.current.softwareDecoding)
    val player get() = engine.player
    val fx = AudioFx()
    private val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val main = Handler(Looper.getMainLooper())

    // ---- state read by the UI ----
    var item by mutableStateOf<PlayItem?>(null); private set
    var isPlaying by mutableStateOf(false); private set
    var isBuffering by mutableStateOf(false); private set
    var ended by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var positionMs by mutableLongStateOf(0L); private set
    var durationMs by mutableLongStateOf(0L); private set
    var bufferedMs by mutableLongStateOf(0L); private set
    var videoWidth by mutableIntStateOf(0); private set
    var videoHeight by mutableIntStateOf(0); private set

    var controlsVisible by mutableStateOf(true)
    var locked by mutableStateOf(false)
    var panel by mutableStateOf(Panel.NONE)
    var hud by mutableStateOf<Hud?>(null); private set
    var inPip by mutableStateOf(false)

    // background audio (see enterBackgroundAudio)
    var inBackgroundAudio by mutableStateOf(false); private set
    /** Which video the queue is on (and where to start it). Set by the player screen; read only while the app is off screen. */
    var currentFlow: Flow<Pair<PlayItem, Long>?>? = null
    private var bgJob: Job? = null
    private var backgroundLoadedId: String? = null

    private var _speed by mutableFloatStateOf(1f)
    val speed get() = _speed
    private var _resizeMode by mutableIntStateOf(settings.current.resizeMode)
    val resizeMode get() = _resizeMode
    var brightness by mutableFloatStateOf(-1f); private set     // -1 = system default
    var volume by mutableFloatStateOf(0f); private set         // 0f..2f, above 1f is boosted
    var holdSpeedActive by mutableStateOf(false); private set

    // the quality that online videos start with (Settings > Player > Default online quality); the Quality panel changes it for this video
    private var _quality by mutableStateOf(runCatching { VideoQuality.valueOf(settings.current.onlineQuality) }.getOrDefault(VideoQuality.AUTO))
    val quality get() = _quality
    private var _codec by mutableStateOf(VideoCodec.H264)
    val codec get() = _codec

    var audioTracks by mutableStateOf<List<TrackOption>>(emptyList()); private set
    var textTracks by mutableStateOf<List<TrackOption>>(emptyList()); private set
    var videoTracks by mutableStateOf<List<TrackOption>>(emptyList()); private set

    // subtitles: only a later delay is possible because cues arrive live at their presentation time
    var subtitleDelayMs by mutableLongStateOf(0L); private set
    /** Audio sync of this video in milliseconds: positive = the sound plays later, negative = earlier. Starts at 0 for every video. */
    var audioDelayMs by mutableIntStateOf(0); private set
    var subtitleOffsetPx by mutableFloatStateOf(0f); private set
    var cues by mutableStateOf<CueGroup?>(null); private set
    /** File name of the subtitle the user added to this video, or null. */
    var customSubName by mutableStateOf<String?>(null); private set
    private var pendingCustomSubSelect = false

    // online subtitle search (only used while the person searches)
    var subResults by mutableStateOf<List<OnlineSubtitles.Result>>(emptyList()); private set
    var subSearching by mutableStateOf(false); private set
    var subDownloading by mutableStateOf<String?>(null); private set
    var subStatus by mutableStateOf<String?>(null); private set
    /** The episode the last search was for (null for a movie). The panel highlights the results that fit it. */
    var subTarget by mutableStateOf<EpisodeInfo?>(null); private set
    /** Searches left today with the built-in free key (only matters while the person has no key of their own). */
    var subFreeLeft by mutableIntStateOf(OnlineSubtitles.freeLeft(appContext)); private set
    fun refreshSubQuota() { subFreeLeft = OnlineSubtitles.freeLeft(appContext) }

    /** The picture quality the file really has (local videos). Null until the player has read it. */
    var videoInfo by mutableStateOf<VideoInfo?>(null); private set
    /** True for a file on this phone, false for a web link, YouTube video or channel. */
    val isLocalVideo: Boolean get() = isLocalItem(item)

    // sleep timer: 0 = no timer. sleepAtEnd = pause when this video finishes.
    var sleepEndAtMs by mutableLongStateOf(0L); private set
    var sleepAtEnd by mutableStateOf(false); private set
    private var sleepJob: Job? = null

    // audio output: -1 = automatic (the phone decides)
    var outputs by mutableStateOf<List<AudioOutput>>(emptyList()); private set
    var outputId by mutableIntStateOf(-1); private set
    private var watchingOutputs = false
    private val outputCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>?) { refreshOutputs() }
        override fun onAudioDevicesRemoved(removed: Array<out android.media.AudioDeviceInfo>?) { refreshOutputs() }
    }

    // scrubbing
    var scrubbing by mutableStateOf(false); private set
    var scrubPositionMs by mutableLongStateOf(0L); private set
    var scrubPreview: ScrubPreview? = null; private set

    private var orientationAppliedFor: String? = null
    private var wasPlayingBeforeScrub = false
    private var speedBeforeHold = 1f
    private val originalOrientation = activity.requestedOrientation
    var onEndedCallback: (() -> Boolean)? = null
    // queue list, favourite heart (filled by the player screen)
    var queue by mutableStateOf<List<PlayItem>>(emptyList())
    var queueIndex by mutableIntStateOf(-1)
    var onPlayAtCallback: ((Int) -> Unit)? = null
    var isFavorite by mutableStateOf(false)
    /** Called with the video as the player knows it (real title and length for a YouTube video) so a favourite can keep its name. */
    /** Asks the app to play the current video in the VLC engine from the given position. */
    var onUseVlcCallback: ((Long) -> Unit)? = null
    /** The VLC engine can try this video: a file on the phone or a web video (not YouTube, which has its own reader). */
    val canUseVlc: Boolean get() = com.example.player.vlc.VlcSupport.AVAILABLE && item?.let { it.uri.isNotBlank() && yt == null && !YoutubeResolver.isYoutubeUrl(it.uri) && !it.isLive } == true && onUseVlcCallback != null
    fun switchToVlc() { onUseVlcCallback?.invoke(player.currentPosition.coerceAtLeast(0L)) }

    var onToggleFavoriteCallback: ((PlayItem, Long) -> Unit)? = null
    /** True once the current video really played. A link that never started (or failed) is not put in history. */
    private var playedOnce = false
    var onPreviousCallback: (() -> Unit)? = null
    var onNextCallback: (() -> Unit)? = null
    // YouTube: related videos for a single video, and playlists / mixes opened from a link (filled by the player screen)
    var onYoutubeRelatedCallback: ((String, List<YoutubeResolver.YtItem>) -> Unit)? = null
    var onYoutubePlaylistCallback: ((String, List<YoutubeResolver.YtItem>, Int) -> Unit)? = null
    var onQueueAppendCallback: ((String, List<YoutubeResolver.YtItem>) -> Unit)? = null
    /** True when the queue is YouTube's related videos (the Queue panel says so). */
    var queueIsRelated by mutableStateOf(false)
    private var playlistJob: Job? = null
    var hasPrevious by mutableStateOf(false)
    var hasNext by mutableStateOf(false)
    private val coroutineScope = scope

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing; if (playing) playedOnce = true; PlayerNotifications.update(this@PlayerSession); PipHelper.update(this@PlayerSession); syncBackgroundService() }
        override fun onPlaybackStateChanged(state: Int) {
            isBuffering = state == Player.STATE_BUFFERING
            if (state == Player.STATE_READY) durationMs = player.duration.coerceAtLeast(0L)
            if (state == Player.STATE_ENDED) {
                ended = true
                when {
                    sleepAtEnd -> { cancelSleep(); controlsVisible = true; showHud("Sleep timer: video finished") }
                    shuffleNext() -> Unit   // shuffle on: a random video from the list plays next
                    else -> {
                        val moved = onEndedCallback?.invoke() ?: false
                        if (!moved) { controlsVisible = true }
                    }
                }
            }
        }
        override fun onVideoSizeChanged(size: VideoSize) {
            videoWidth = size.width; videoHeight = size.height
            // match the video's shape once per video, so a manual rotate is not undone later
            if (orientationAppliedFor != item?.id) { orientationAppliedFor = item?.id; applyOrientation() }
            PipHelper.update(this@PlayerSession)
        }
        override fun onTracksChanged(tracks: Tracks) { readTracks(tracks) }
        override fun onPlayerError(e: PlaybackException) { handleError(e) }
        override fun onAudioSessionIdChanged(audioSessionId: Int) { fx.attach(audioSessionId, settings.current) }
        override fun onCues(cueGroup: CueGroup) {
            val delay = subtitleDelayMs
            if (delay <= 0L) cues = cueGroup else main.postDelayed({ cues = cueGroup }, delay)
        }
    }

    init {
        player.addListener(listener)
        volume = currentSystemVolume()
        engine.applyQuality(quality, codec, settings.current.subtitlesOn)
        applyRepeat()
        fx.attach(player.audioSessionId, settings.current)
        PlayerHost.session = this
        PlayerNotifications.start(this)
    }

    fun load(newItem: PlayItem, startMs: Long) {
        if (sleepAtEnd && item?.id != newItem.id) cancelSleep()   // "end of this video" only belongs to that video
        item = newItem
        playedOnce = false
        scrubPreview?.release()
        scrubPreview = ScrubPreview(appContext, newItem.uri, coroutineScope)
        orientationAppliedFor = null
        ended = false; error = null; positionMs = startMs; durationMs = newItem.durationMs
        cues = null
        ytJob?.cancel(); yt = null; ytStage = 0; formatRetry = 0
        videoInfo = null
        audioDelayMs = 0; engine.audioSync.offsetUs = 0L   // audio sync is for one video
        val isYt = YoutubeResolver.isYoutubeUrl(newItem.uri)
        // a file on this phone always plays at its own (original) quality: no height limit is carried over from a stream
        if (isLocalItem(newItem)) { _quality = VideoQuality.AUTO; engine.applyQuality(VideoQuality.AUTO, _codec, settings.current.subtitlesOn) }
        else engine.applyQuality(_quality, _codec, settings.current.subtitlesOn)   // web streams (HLS / DASH) start at the default quality too
        customSubName = if (isYt) null else CustomSubtitles.nameFor(appContext, newItem.uri)
        pendingCustomSubSelect = customSubName != null
        if (isYt && YoutubeResolver.isPlaylistLink(newItem.uri)) resolveYoutubePlaylist(newItem, startMs)
        else if (isYt) resolveYoutube(newItem, startMs)
        else engine.open(newItem, startMs, subtitle = CustomSubtitles.forVideo(appContext, newItem.uri))
        if (startMs > 5_000) showHud("Resumed from ${com.example.core.formatDuration(startMs)}")
        if (speed != 1f) player.setPlaybackSpeed(speed)
        PlayerNotifications.update(this)
    }

    /**
     * The player screen asks for a video when its item changes. When the video was already started by the background-audio
     * loop (the app was off screen while the playlist moved on), the screen must not start it a second time.
     */
    fun loadFromScreen(newItem: PlayItem, startMs: Long) {
        if (newItem.id == backgroundLoadedId) { backgroundLoadedId = null; return }
        backgroundLoadedId = null
        load(newItem, startMs)
    }

    fun retry() { item?.let { load(it, positionMs) } }

    // ---- YouTube links (personal use): resolve the page link to stream addresses, then play them ----
    private var yt: YoutubeResolver.Resolved? = null
    private var ytJob: Job? = null
    private var ytStage = 0       // 0 = separate video + audio, 1 = one combined stream (fallback)
    private var formatRetry = 0   // plain links without an extension: retry as HLS, then DASH

    private fun resolveYoutube(page: PlayItem, startMs: Long) {
        player.stop()
        isBuffering = true
        ytJob = coroutineScope.launch {
            YoutubeResolver.resolve(page.uri)
                .onSuccess { r ->
                    yt = r
                    item = page.copy(title = r.title.ifBlank { page.title }, durationMs = r.durationMs, isLive = r.isLive)
                    durationMs = r.durationMs
                    PlayerNotifications.update(this@PlayerSession)
                    playYoutube(startMs)
                    // YouTube's "up next" videos go into the queue (only when this video was opened on its own)
                    if (r.related.isNotEmpty()) onYoutubeRelatedCallback?.invoke(page.id, r.related)
                }
                .onFailure { isBuffering = false; error = YoutubeResolver.explain(it) }
        }
    }

    /** More playlist pages are read in the background after the first video has started, never more than this. */
    private val extraPlaylistPages = 2

    /**
     * A playlist or mix link: the list becomes the queue and its first video (or the one named in the link) plays.
     * The queue is filled by the view model; the player screen then loads the video like any other.
     */
    private fun resolveYoutubePlaylist(page: PlayItem, startMs: Long) {
        player.stop()
        isBuffering = true
        ytJob = coroutineScope.launch {
            YoutubeResolver.resolvePlaylist(page.uri)
                .onSuccess { r ->
                    val first = r.items[r.startIndex]
                    onYoutubePlaylistCallback?.invoke(page.id, r.items, r.startIndex)
                    val anchor = "y" + (YoutubeResolver.videoId(first.url) ?: first.url)
                    playlistJob?.cancel()
                    playlistJob = coroutineScope.launch {
                        var next = r.nextPage
                        var pages = 0
                        while (next != null && pages < extraPlaylistPages) {
                            val more = YoutubeResolver.morePlaylistItems(page.uri, next).getOrNull() ?: break
                            onQueueAppendCallback?.invoke(anchor, more.first)
                            next = more.second; pages++
                        }
                    }
                }
                .onFailure {
                    // a list that cannot be read (private, "watch later"): a link with a video in it still plays that video
                    val id = YoutubeResolver.videoId(page.uri)
                    if (id != null) resolveYoutube(page.copy(uri = YoutubeResolver.watchUrl(id)), startMs)
                    else { isBuffering = false; error = YoutubeResolver.explain(it) }
                }
        }
    }

    private fun youtubeHeightCap(): Int = when (_quality) {
        VideoQuality.AUTO -> if (engine.lowRam) 720 else 1080   // easier on slow phones
        else -> _quality.maxHeight
    }

    private fun playYoutube(startMs: Long) {
        val r = yt ?: return
        val current = item ?: return
        error = null
        if (r.isLive) {
            val hls = r.hlsUrl ?: run { error = "This live stream has no playable address"; return }
            engine.open(current.copy(uri = hls), 0, MimeTypes.APPLICATION_M3U8)
            return
        }
        val cap = youtubeHeightCap()
        engine.applyMaxHeight(cap, _codec, settings.current.subtitlesOn)   // also limits the HLS playlist (last fallback below)
        // stage 0: separate video + audio, stage 1: one combined stream, stage 2: YouTube's HLS playlist
        val pick = if (ytStage < 2) r.pick(cap, adaptive = ytStage == 0) else null
        if (pick != null) { engine.openSeparate(pick.first.url, pick.second?.url, r.title, startMs); return }
        val hls = r.hlsUrl
        if (hls == null) { isBuffering = false; error = "No playable stream was found for this video"; return }
        ytStage = 2
        engine.open(current.copy(uri = hls), startMs, MimeTypes.APPLICATION_M3U8)
    }

    /** Clear reasons instead of ExoPlayer's generic "Source error", plus two automatic second tries. */
    private fun handleError(e: PlaybackException) {
        val httpError = generateSequence<Throwable>(e) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        // YouTube: if the separate video+audio pair is refused, try one combined stream, then the HLS playlist
        val ytNow = yt
        if (ytNow != null && !ytNow.isLive && ytStage < 2) {
            val next = ytStage + 1
            if (next == 1 || ytNow.hlsUrl != null) {
                ytStage = next
                playYoutube(player.currentPosition.coerceAtLeast(0L))
                return
            }
        }
        val local = isLocalItem(item)
        // a video this engine cannot read or decode: the VLC engine plays most of them (the setting "VLC engine as backup", on by default)
        val cannotPlay = when (e.errorCode) {
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED, PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> true
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED, PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> local
            else -> false
        }
        if (cannotPlay && canUseVlc && settings.current.vlcFallback) { switchToVlc(); return }
        // a link without a file extension may be a live-stream playlist: try HLS, then DASH (never for files on the phone)
        val notRecognised = e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
        if (!local && yt == null && notRecognised && formatRetry < 2) {
            val hint = if (formatRetry == 0) MimeTypes.APPLICATION_M3U8 else MimeTypes.APPLICATION_MPD
            formatRetry++
            item?.let { engine.open(it, player.currentPosition.coerceAtLeast(0L), hint); return }
        }
        error = if (local) localErrorText(e) else when {
            httpError != null -> "The server refused the video (HTTP ${httpError.responseCode}). " + when (httpError.responseCode) {
                403 -> "The link may have expired or needs a login."
                404 -> "The link no longer exists."
                else -> ""
            }
            e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Could not connect. Check your internet connection."
            notRecognised || e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
                "This link is not a direct video file (it may be a web page), so it cannot be played."
            e.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "The file was not found."
            else -> "${e.message ?: "Playback error"} (${e.errorCodeName})"
        }
    }

    /** A file on this phone (not a web link). Its errors must never talk about internet or links. */
    private fun isLocalItem(i: PlayItem?): Boolean {
        val u = i?.uri ?: return false
        return u.startsWith("content:") || u.startsWith("file:") || u.startsWith("/")
    }

    private fun localErrorText(e: PlaybackException): String = when (e.errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            "This video file was not found. It may have been moved, renamed or deleted."
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
            "Sk Player is not allowed to read this file. Allow storage access for the app and try again."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
            "This video file is damaged or its format is not supported."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
            "This phone cannot decode this video (its codec or resolution is not supported)." +
                if (settings.current.softwareDecoding) "" else " Try Settings > Player > Software decoding."
        else -> "This video could not be played (${e.errorCodeName})."
    }

    /** Called by the screen's tick loop. Cheap: reads three numbers from the player. */
    fun tick() {
        if (scrubbing) return
        positionMs = player.currentPosition.coerceAtLeast(0L)
        bufferedMs = player.bufferedPosition
        val d = player.duration
        if (d != C.TIME_UNSET && d > 0) durationMs = d
    }

    // ---- transport ----
    fun togglePlay() {
        if (ended) { player.seekTo(0); ended = false; player.play(); return }
        if (player.isPlaying) player.pause() else player.play()
    }
    fun play() = player.play()
    fun pause() = player.pause()
    fun seekTo(ms: Long) { player.seekTo(ms.coerceIn(0L, durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE)); positionMs = player.currentPosition; ended = false }
    fun seekBy(deltaMs: Long) { seekTo(player.currentPosition + deltaMs); showHud((if (deltaMs > 0) "+" else "") + "${deltaMs / 1000}s") }

    fun setSpeed(value: Float) {
        _speed = value.coerceIn(0.25f, 4f)
        player.setPlaybackSpeed(_speed)
    }

    fun holdSpeedStart() {
        if (!settings.current.holdToSpeed || item?.isLive == true) return
        speedBeforeHold = speed; holdSpeedActive = true
        player.setPlaybackSpeed(settings.current.holdSpeed)
        showHud("${settings.current.holdSpeed}x")
    }
    fun holdSpeedEnd() {
        if (!holdSpeedActive) return
        holdSpeedActive = false
        player.setPlaybackSpeed(speedBeforeHold)
    }

    // ---- scrubbing ----
    fun scrubStart() {
        if (durationMs <= 0 || item?.isLive == true) return
        scrubbing = true; scrubPositionMs = player.currentPosition
        scrubPreview?.begin(durationMs)   // opens the file and makes the spread-out pictures while the finger moves
        wasPlayingBeforeScrub = player.isPlaying; player.pause()
    }
    fun scrubTo(ms: Long) {
        if (!scrubbing) return
        scrubPositionMs = ms.coerceIn(0L, durationMs)
        scrubPreview?.request(scrubPositionMs)
    }
    fun scrubBy(deltaMs: Long) = scrubTo(scrubPositionMs + deltaMs)
    fun scrubEnd() {
        if (!scrubbing) return
        scrubbing = false
        seekTo(scrubPositionMs); positionMs = scrubPositionMs
        scrubPreview?.stop()
        if (wasPlayingBeforeScrub) player.play()
    }

    // ---- brightness and volume ----
    private var brightnessPull = 0f          // extra downward swipe collected while already at the lowest level
    private var brightnessAutoLatch = false  // the swipe that switched to auto must not push the brightness down again

    /**
     * Swipe up/down on the left side. Goes down to the lowest level (0%). Keep swiping down from 0% and the video
     * switches to automatic brightness (the phone's own level / adaptive brightness), like the YouTube app does.
     */
    fun adjustBrightness(delta: Float) {
        if (brightnessAutoLatch) { if (delta <= 0f) return else brightnessAutoLatch = false }
        val atLowest = brightness in 0f..(MIN_BRIGHTNESS + 0.001f)
        if (atLowest && delta < 0f) {
            brightnessPull += delta
            if (brightnessPull < -AUTO_PULL) setAutoBrightness() else showHud("Brightness 0%")
            return
        }
        brightnessPull = 0f
        val base = if (brightness < 0) systemBrightness() else brightness
        brightness = (base + delta).coerceIn(MIN_BRIGHTNESS, 1f)
        activity.window.attributes = activity.window.attributes.apply { screenBrightness = brightness }
        val percent = (((brightness - MIN_BRIGHTNESS) / (1f - MIN_BRIGHTNESS)) * 100f).toInt()
        showHud("Brightness $percent%")
    }

    private fun setAutoBrightness() {
        brightness = -1f
        brightnessPull = 0f
        brightnessAutoLatch = true
        activity.window.attributes = activity.window.attributes.apply { screenBrightness = -1f } // -1 = follow the system
        showHud("Auto brightness")
    }

    /** The finger left the screen after a vertical swipe. */
    fun brightnessGestureEnd() { brightnessPull = 0f; brightnessAutoLatch = false }

    private fun systemBrightness(): Float = runCatching {
        android.provider.Settings.System.getInt(activity.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f
    }.getOrDefault(0.5f)

    private fun currentSystemVolume(): Float =
        audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

    /** [delta] in fractions of the full range. Passing 100% boosts loudness with LoudnessEnhancer up to 200%. */
    fun adjustVolume(delta: Float) {
        volume = (volume + delta).coerceIn(0f, if (fx.boostSupported) 2f else 1f)
        val system = volume.coerceAtMost(1f)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (system * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).toInt(), 0)
        fx.setBoost((volume - 1f).coerceAtLeast(0f))
        showHud("Volume ${(volume * 100).toInt()}%")
    }

    // ---- view options ----
    fun cycleResize() {
        _resizeMode = when (_resizeMode) {
            AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        settings.update { it.copy(resizeMode = _resizeMode) }
        showHud(when (_resizeMode) {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom (Crop to Fill)"
            AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch (Fullscreen)"
            else -> "Fit to Screen"
        })
    }

    fun setResizeMode(mode: Int) { if (_resizeMode != mode) { _resizeMode = mode; settings.update { it.copy(resizeMode = mode) } } }

    fun toggleLock() { locked = !locked; controlsVisible = !locked; showHud(if (locked) "Screen locked" else "Screen unlocked") }

    /** The rotate button: flips between landscape and portrait right now. */
    fun rotateNow() {
        val landscape = activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        activity.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        showHud(if (landscape) "Portrait" else "Landscape")
    }

    fun toggleAutoPlay() {
        settings.update { it.copy(autoPlayNext = !it.autoPlayNext) }
        showHud(if (settings.current.autoPlayNext) "Auto play next: On" else "Auto play next: Off")
    }

    // ---- repeat ----
    fun setRepeat(mode: Int) {
        settings.update { it.copy(repeatMode = mode) }
        applyRepeat()
        if (mode == RepeatMode.SHUFFLE) { shufflePlayed.clear(); shuffleBack.clear() }
        showHud(when (mode) { RepeatMode.ONE -> "Repeat: this video"; RepeatMode.SHUFFLE -> "Shuffle: on"; else -> "Repeat / shuffle: off" })
    }

    /** "Repeat this video" is done by the player itself (no gap). The sleep timer's "end of video" must be able to stop it. */
    fun applyRepeat() {
        player.repeatMode = if (!sleepAtEnd && settings.current.repeatMode == RepeatMode.ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    // ---- shuffle ----
    private val shufflePlayed = HashSet<String>()   // videos already played in this shuffle round
    private val shuffleBack = ArrayList<Int>()      // where Previous goes back to while shuffling

    val shuffleOn: Boolean get() = settings.current.repeatMode == RepeatMode.SHUFFLE && queue.size > 1
    val canShufflePrevious: Boolean get() = shuffleOn && shuffleBack.isNotEmpty()

    /**
     * Random next video. Every video in the list is played once before any comes round again, and the video that just
     * played is never picked twice in a row. Returns false when shuffle is off or there is nothing to choose from.
     */
    fun shuffleNext(): Boolean {
        if (!shuffleOn) return false
        val cur = queueIndex
        item?.id?.let { shufflePlayed.add(it) }
        var pool = queue.indices.filter { it != cur && queue[it].id !in shufflePlayed }
        if (pool.isEmpty()) {                       // round finished: start a new one
            shufflePlayed.clear(); item?.id?.let { shufflePlayed.add(it) }
            pool = queue.indices.filter { it != cur }
        }
        val pick = pool.random()
        if (cur >= 0) { shuffleBack.add(cur); if (shuffleBack.size > 50) shuffleBack.removeAt(0) }
        onPlayAtCallback?.invoke(pick)
        return true
    }

    /** Previous while shuffling goes back to the video that played before, not to the one above it in the list. */
    fun shufflePrevious(): Boolean {
        if (!canShufflePrevious) return false
        val back = shuffleBack.removeAt(shuffleBack.lastIndex)
        if (back !in queue.indices) return false
        onPlayAtCallback?.invoke(back)
        return true
    }

    // ---- sleep timer ----
    fun startSleepTimer(minutes: Int) {
        cancelSleep()
        sleepEndAtMs = SystemClock.elapsedRealtime() + minutes * 60_000L
        // sleeps until the end time, then checks the clock again (the phone's deep sleep can stretch a delay). No ticking.
        sleepJob = coroutineScope.launch {
            while (true) {
                val left = sleepEndAtMs - SystemClock.elapsedRealtime()
                if (left <= 0L) break
                delay(left)
            }
            sleepEndAtMs = 0L; sleepJob = null
            player.pause()
            controlsVisible = true
            showHud("Sleep timer: paused")
        }
        showHud("Sleep timer: $minutes min")
    }

    fun addSleepMinutes(minutes: Int) {
        if (sleepEndAtMs > 0L) { sleepEndAtMs += minutes * 60_000L; showHud("Sleep timer +$minutes min") }
    }

    fun sleepAtEndOfVideo() {
        cancelSleep()
        sleepAtEnd = true
        applyRepeat()
        showHud("Sleep timer: end of video")
    }

    fun cancelSleep() {
        sleepJob?.cancel(); sleepJob = null
        sleepEndAtMs = 0L
        if (sleepAtEnd) { sleepAtEnd = false; applyRepeat() }
    }

    // ---- audio output (phone speaker / wired / Bluetooth) ----
    fun refreshOutputs() {
        val list = AudioOutputs.list(appContext)
        outputs = list
        if (outputId != -1 && list.none { it.id == outputId }) { outputId = -1; player.setPreferredAudioDevice(null) } // that device was unplugged
    }

    fun selectOutput(o: AudioOutput?) {
        outputId = o?.id ?: -1
        player.setPreferredAudioDevice(o?.info)
        showHud(if (o == null) "Audio: automatic" else "Audio: ${o.label}")
    }

    /** The phone only tells us about plugged / unplugged devices while the Tracks panel is open. */
    fun watchOutputs(on: Boolean) {
        if (on == watchingOutputs) return
        watchingOutputs = on
        if (on) { audio.registerAudioDeviceCallback(outputCallback, main); refreshOutputs() }
        else audio.unregisterAudioDeviceCallback(outputCallback)
    }

    fun toggleAutoRotate() {
        settings.update { it.copy(autoRotate = !it.autoRotate) }
        applyOrientation()
        showHud(if (settings.current.autoRotate) "Rotate to fit video: On" else "Rotate to fit video: Off")
    }

    fun applyOrientation() {
        if (videoWidth == 0) return
        activity.requestedOrientation = if (settings.current.autoRotate) {
            if (videoWidth >= videoHeight) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else ActivityInfo.SCREEN_ORIENTATION_LOCKED
    }

    fun setFilter(key: String) = settings.update { it.copy(videoFilter = key) }
    fun setEnhance(level: Int) = settings.update { it.copy(videoEnhance = level.coerceIn(0, 3)) }

    // ---- quality and tracks ----
    fun setQuality(q: VideoQuality) {
        if (isLocalItem(item)) return   // a file on this phone has one quality: its own (shown in the Quality panel)
        _quality = q
        if (yt != null && yt?.isLive == false) { ytStage = 0; playYoutube(player.currentPosition.coerceAtLeast(0L)) } // YouTube: rebuild at the new height
        else engine.applyQuality(q, _codec, settings.current.subtitlesOn)
    }
    fun setCodec(c: VideoCodec) { _codec = c; engine.applyQuality(_quality, c, settings.current.subtitlesOn) }

    fun setSubtitlesEnabled(on: Boolean) {
        settings.update { it.copy(subtitlesOn = on) }
        engine.applyQuality(quality, codec, on)
        if (!on) cues = null
    }

    fun selectTrack(option: TrackOption) {
        val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        engine.trackSelector.setParameters(
            engine.trackSelector.buildUponParameters()
                .setTrackTypeDisabled(option.type, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        )
    }

    /** Adds a subtitle file (.srt, .vtt, .ass, .ssa, .ttml) to the open video and keeps it for next time. */
    fun addCustomSubtitle(picked: android.net.Uri) {
        val cur = item ?: return
        if (yt != null || cur.isLive) { showHud("Custom subtitles work for videos, not live streams or YouTube"); return }
        coroutineScope.launch {
            val name = withContext(Dispatchers.IO) { CustomSubtitles.save(appContext, cur.uri, picked) }
            if (name == null) { showHud("Could not read this subtitle file (max 5 MB)"); return@launch }
            applySavedSubtitle(name)
        }
    }

    private fun applySavedSubtitle(name: String) {
        customSubName = name
        if (!settings.current.subtitlesOn) setSubtitlesEnabled(true)
        reopenWithSubtitle()
        showHud("Subtitle added")
    }

    // ---- find subtitles online ----
    fun searchSubtitlesOnline(query: String, lang: String) {
        val own = settings.current.subdlKey.trim()
        if (query.isBlank()) { subStatus = "Type the movie or show name."; return }
        if (subSearching) return
        if (own.isBlank() && OnlineSubtitles.freeLeft(appContext) <= 0) {
            subStatus = "The free limit (${OnlineSubtitles.FREE_PER_DAY} searches a day) is used up. It resets tomorrow, or add your own free SubDL key below for unlimited searches."
            return
        }
        subSearching = true; subStatus = "Searching…"; subResults = emptyList()
        // the typed name has no episode but the video's file name does (Show - 05.mkv): the video's episode is used
        val typed = EpisodeParser.parse(query)
        val fromVideo = if (!typed.isEpisode) EpisodeParser.parse(item?.title.orEmpty()).takeIf { it.isEpisode } else null
        val effective = if (fromVideo != null) query.trim() + " " + fromVideo.tag else query
        val target = EpisodeParser.parse(effective).takeIf { it.isEpisode }
        subTarget = target
        settings.update { it.copy(subtitleSearchLang = lang) }
        coroutineScope.launch {
            OnlineSubtitles.search(appContext, own, effective, lang)
                .onSuccess { list ->
                    subResults = list
                    val exact = list.count { it.match == OnlineSubtitles.Match.EXACT }
                    val pack = list.count { it.match == OnlineSubtitles.Match.PACK }
                    subStatus = when {
                        target == null -> "${list.size} found. Tap one to use it."
                        exact > 0 -> "Episode ${target.episode} found ($exact). It is highlighted below. Tap it to use it."
                        pack > 0 -> "No single file for episode ${target.episode}, but a season pack has it (highlighted). Its episode is picked for you."
                        else -> "${list.size} found, none marked as episode ${target.episode}. Check the list, or search the web (hold the search button)."
                    }
                }
                .onFailure { subStatus = it.message ?: "Search failed." }
            refreshSubQuota()
            subSearching = false
        }
    }

    fun downloadOnlineSubtitle(result: OnlineSubtitles.Result, lang: String) {
        val cur = item ?: return
        if (yt != null || cur.isLive) { showHud("Online subtitles work for videos, not live streams or YouTube"); return }
        if (subDownloading != null) return
        subDownloading = result.downloadUrl; subStatus = "Downloading…"
        coroutineScope.launch {
            OnlineSubtitles.download(result, lang, subTarget)
                .onSuccess { (fileName, bytes) ->
                    val saved = withContext(Dispatchers.IO) { CustomSubtitles.saveBytes(appContext, cur.uri, fileName, bytes) }
                    if (saved == null) subStatus = "Could not save this subtitle."
                    else { subStatus = null; panel = Panel.NONE; applySavedSubtitle(saved) }
                }
                .onFailure { subStatus = it.message ?: "Download failed." }
            subDownloading = null
        }
    }

    fun removeCustomSubtitle() {
        val cur = item ?: return
        CustomSubtitles.clear(appContext, cur.uri)
        customSubName = null
        reopenWithSubtitle()
        showHud("Subtitle removed")
    }

    /** ExoPlayer reads sideloaded subtitles when it prepares the video, so the video is reopened at the same spot. */
    private fun reopenWithSubtitle() {
        val cur = item ?: return
        pendingCustomSubSelect = customSubName != null
        val pos = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.playWhenReady
        cues = null; ended = false
        engine.open(cur, pos, subtitle = CustomSubtitles.forVideo(appContext, cur.uri))
        player.playWhenReady = wasPlaying
    }

    fun adjustAudioDelay(stepMs: Int) = setAudioDelay(audioDelayMs + stepMs)
    fun setAudioDelay(ms: Int) {
        audioDelayMs = ms.coerceIn(-5_000, 5_000)
        engine.audioSync.offsetUs = audioDelayMs * 1000L
        showHud("Audio sync: ${if (audioDelayMs > 0) "+" else ""}$audioDelayMs ms")
    }

    fun adjustSubtitleDelay(stepMs: Long) { subtitleDelayMs = (subtitleDelayMs + stepMs).coerceIn(0L, 10_000L) }
    fun moveSubtitles(px: Float) { subtitleOffsetPx = (subtitleOffsetPx + px).coerceIn(-400f, 400f) }
    fun resetSubtitleSync() { subtitleDelayMs = 0L; subtitleOffsetPx = 0f }

    private fun readTracks(tracks: Tracks) {
        val a = ArrayList<TrackOption>(); val t = ArrayList<TrackOption>(); val v = ArrayList<TrackOption>()
        tracks.groups.forEachIndexed { gi, g ->
            for (ti in 0 until g.length) {
                val f = g.getTrackFormat(ti)
                val lang = f.language?.let { java.util.Locale(it).displayLanguage }?.takeIf { it.isNotBlank() }
                val label = f.label ?: lang ?: "Track ${ti + 1}"
                val detail = listOfNotNull(f.sampleMimeType?.substringAfter('/')?.uppercase(), if (f.height > 0) "${f.height}p" else null,
                    if (f.channelCount > 0) "${f.channelCount}ch" else null, if (f.bitrate > 0) "${f.bitrate / 1000} kbps" else null).joinToString(" · ")
                val o = TrackOption(g.type, gi, ti, label, detail, g.isTrackSelected(ti))
                when (g.type) { C.TRACK_TYPE_AUDIO -> a += o; C.TRACK_TYPE_TEXT -> t += o; C.TRACK_TYPE_VIDEO -> v += o }
            }
        }
        audioTracks = a; textTracks = t; videoTracks = v
        videoInfo = tracks.groups.firstNotNullOfOrNull { g ->
            if (g.type != C.TRACK_TYPE_VIDEO) null else (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) }
        }?.takeIf { it.width > 0 && it.height > 0 }?.let { f ->
            VideoInfo(f.width, f.height, f.frameRate.takeIf { it > 0f }, codecName(f.sampleMimeType), if (f.bitrate > 0) f.bitrate / 1000 else 0)
        }
        if (pendingCustomSubSelect) {
            val gi = tracks.groups.indexOfFirst { g ->
                g.type == C.TRACK_TYPE_TEXT && (0 until g.length).any { i ->
                    val f = g.getTrackFormat(i); f.id == CustomSubtitles.ID || (customSubName != null && f.label == customSubName)
                }
            }
            if (gi >= 0) { pendingCustomSubSelect = false; selectTrack(TrackOption(C.TRACK_TYPE_TEXT, gi, 0, "", "", false)) }
        }
    }

    // ---- play as audio in background ----
    /**
     * With "Play as audio in background" on, leaving the app (home, recents, screen off) does not pause. The picture is switched
     * off (nothing is decoded or downloaded for it) and only the sound plays, with the media notification as controls.
     */
    fun enterBackgroundAudio() {
        if (inBackgroundAudio) return
        inBackgroundAudio = true
        engine.setVideoEnabled(false)
        engine.setWakeLock(true, network = !isLocalItem(item))
        BackgroundAudioService.start(appContext)
        PlayerNotifications.update(this)
        // While the app is off screen the player screen is not redrawn, so it cannot start the next video of the list.
        // This loop does it: it watches which video the queue moved to (auto play next, notification Next / Previous).
        bgJob?.cancel()
        bgJob = coroutineScope.launch {
            currentFlow?.collect { p ->
                val (next, start) = p ?: return@collect
                if (next.id != item?.id) { backgroundLoadedId = next.id; load(next, start) }
            }
        }
    }

    fun exitBackgroundAudio() {
        if (!inBackgroundAudio) return
        inBackgroundAudio = false
        bgJob?.cancel(); bgJob = null
        engine.setVideoEnabled(true)
        engine.setWakeLock(false, false)
        PlayerNotifications.update(this)
    }

    /** The switch in the Tracks panel. */
    fun setBackgroundAudio(on: Boolean) {
        settings.update { it.copy(backgroundAudio = on) }
        syncBackgroundService()
        showHud(if (on) "Background audio: On" else "Background audio: Off")
    }

    /** The service that keeps the app alive exists only while the switch is on and the video plays (started while the app is on screen). */
    private fun syncBackgroundService() {
        if (settings.current.backgroundAudio) { if (isPlaying) BackgroundAudioService.start(appContext) }
        else BackgroundAudioService.stop(appContext)
    }

    // ---- hud ----
    fun showHud(text: String) { hud = Hud(text) }
    fun clearHud() { hud = null }

    fun togglePanel(p: Panel) { panel = if (panel == p) Panel.NONE else p }

    // ---- close ----
    fun saveProgress(save: (PlayItem, Long, Long) -> Unit) {
        val it = item ?: return
        if (!playedOnce && it.uri.startsWith("http", ignoreCase = true)) return   // an online video that never started is not history
        save(it, player.currentPosition, player.duration.coerceAtLeast(0L))
    }

    fun release() {
        ytJob?.cancel()
        playlistJob?.cancel()
        bgJob?.cancel()
        BackgroundAudioService.stop(appContext)
        sleepJob?.cancel()
        watchOutputs(false)
        main.removeCallbacksAndMessages(null)
        player.removeListener(listener)
        PlayerNotifications.stop(this)
        scrubPreview?.release()
        fx.release()
        engine.release()
        activity.requestedOrientation = originalOrientation
        activity.window.attributes = activity.window.attributes.apply { screenBrightness = -1f }
        if (PlayerHost.session === this) PlayerHost.session = null
    }
}

/** The real picture format of the playing file: what the Quality panel shows as "original quality". */
class VideoInfo(val width: Int, val height: Int, val fps: Float?, val codec: String, val kbps: Int) {
    /** 1920x1080 is "1080p", a phone video of 1080x1920 too; 3840x2160 is "4K". */
    val label: String get() = minOf(width, height).let { if (it >= 2160) "4K (${it}p)" else "${it}p" }
}

private fun codecName(mime: String?): String = when (mime) {
    MimeTypes.VIDEO_H264 -> "H.264"
    MimeTypes.VIDEO_H265 -> "H.265 (HEVC)"
    MimeTypes.VIDEO_AV1 -> "AV1"
    MimeTypes.VIDEO_VP9 -> "VP9"
    MimeTypes.VIDEO_VP8 -> "VP8"
    null -> "Unknown"
    else -> mime.orEmpty().substringAfter('/').uppercase()
}

private const val MIN_BRIGHTNESS = 0.01f   // 0.0 turns the screen fully off on some phones
private const val AUTO_PULL = 0.10f         // extra swipe (fraction of screen height) at 0% before it switches to auto

/** The one place the Activity can reach the open player (volume keys, PiP, notification buttons). */
object PlayerHost {
    @Volatile var session: PlayerSession? = null

    fun onVolumeKey(up: Boolean): Boolean {
        val s = session ?: return false
        if (s.inPip) return false
        s.controlsVisible = false // adjusting the volume hides the control buttons
        s.adjustVolume(if (up) 0.0667f else -0.0667f)
        return true
    }

    fun onPipChanged(inPip: Boolean) { session?.let { it.inPip = inPip; if (inPip) it.controlsVisible = false } }
}
