package com.example.core.playback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.PlayItem
import com.example.core.Repository
import com.example.core.youtube.YoutubeResolver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlaybackState(
    val current: PlayItem? = null,
    val queue: List<PlayItem> = emptyList(),
    val index: Int = -1,
    val startPositionMs: Long = 0L,
    val speed: Float = 1f,
    val inPip: Boolean = false,
    /** True when the queue is made of YouTube's related videos (a single YouTube link was opened). It grows as the person moves on. */
    val relatedQueue: Boolean = false,
    /** True while the video plays in the VLC engine (its own screen) instead of the normal player. */
    val useVlc: Boolean = false,
) {
    val isPlaying: Boolean get() = current != null
    val hasNext: Boolean get() = index in 0 until queue.lastIndex
    val hasPrevious: Boolean get() = index > 0
}

/**
 * Owns only "what is playing and what comes next". The ExoPlayer itself, audio effects,
 * scrub previews and the notification are created by the player screen and released when it closes.
 */
class PlaybackViewModel(private val repo: Repository) : ViewModel() {
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** Which video the queue is on and where it starts. The player follows it while the app is off screen (background audio). */
    val currentWithStart: kotlinx.coroutines.flow.Flow<Pair<PlayItem, Long>?> =
        _state.map { s -> s.current?.let { it to s.startPositionMs } }.distinctUntilChanged()

    /** Favourite videos (the heart in the player). Only collected while a video is open. */
    val favorites: StateFlow<Set<String>> =
        repo.favorites.map { it.toHashSet() as Set<String> }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setFavorite(uri: String, on: Boolean, title: String = "", durationMs: Long = 0L) { viewModelScope.launch { repo.setFavorite(uri, on, title, durationMs) } }

    /** The key a video is saved as favourite under (one per YouTube video, whatever link it was opened with). */
    fun favoriteKey(uri: String) = repo.favoriteKey(uri)

    private fun markPlayed(item: PlayItem) { if (!item.isLive) viewModelScope.launch { repo.markPlayed(item.uri) } }

    /** [queue] is the list the user was browsing (folder, playlist, gallery) so next/previous follow it. */
    fun play(item: PlayItem, queue: List<PlayItem> = listOf(item), resume: Boolean = true) {
        viewModelScope.launch {
            val start = if (resume && !item.isLive) repo.savedProgress(item.uri, item.durationMs) else 0L
            val q = if (queue.any { it.id == item.id }) queue else listOf(item)
            markPlayed(item)
            // a lone YouTube video gets YouTube's related videos as its queue as soon as the player has read them
            val related = q.size == 1 && YoutubeResolver.isYoutubeUrl(item.uri) && !YoutubeResolver.isPlaylistLink(item.uri)
            _state.update { PlaybackState(item, q, q.indexOfFirst { it.id == item.id }, start, it.speed, relatedQueue = related) }
        }
    }

    private fun ytItem(i: YoutubeResolver.YtItem) = PlayItem("y${YoutubeResolver.videoId(i.url) ?: i.url}", i.title, i.url, i.durationMs)

    /**
     * The player read a YouTube video and got its related videos. They go after the current video, so Next plays the first one
     * and Previous still goes back to what was watched. Only for a queue that was made from related videos: a folder or a
     * playlist the person chose is never changed.
     */
    fun onYoutubeRelated(forId: String, related: List<YoutubeResolver.YtItem>) = _state.update { s ->
        if (!s.relatedQueue || s.current?.id != forId || related.isEmpty()) return@update s
        val head = s.queue.take(s.index + 1)
        val seen = head.mapTo(HashSet()) { it.uri }
        s.copy(queue = head + related.filter { it.url !in seen }.map(::ytItem))
    }

    /**
     * A YouTube playlist or mix link: its videos become the queue and the video named in the link (or the first) plays.
     * [forId] is the link item the player was opened with; nothing happens when something else is playing by now.
     */
    fun onYoutubePlaylist(forId: String, items: List<YoutubeResolver.YtItem>, startIndex: Int) {
        if (_state.value.current?.id != forId || items.isEmpty()) return
        val q = items.map(::ytItem)
        val i = startIndex.coerceIn(0, q.lastIndex)
        viewModelScope.launch {
            val start = repo.savedProgress(q[i].uri, q[i].durationMs)
            markPlayed(q[i])
            _state.update { if (it.current?.id != forId) it else PlaybackState(q[i], q, i, start, it.speed) }
        }
    }

    /** More videos of the same playlist, read in the background after it started playing. */
    fun appendToQueue(afterPlaylistOf: String, items: List<YoutubeResolver.YtItem>) = _state.update { s ->
        if (s.queue.none { it.id == afterPlaylistOf } || items.isEmpty()) return@update s
        val seen = s.queue.mapTo(HashSet()) { it.uri }
        s.copy(queue = s.queue + items.filter { it.url !in seen }.map(::ytItem))
    }

    fun playAt(index: Int) {
        val s = _state.value
        val item = s.queue.getOrNull(index) ?: return
        viewModelScope.launch {
            val start = if (item.isLive) 0L else repo.savedProgress(item.uri, item.durationMs)
            markPlayed(item)
            _state.update { it.copy(current = item, index = index, startPositionMs = start, useVlc = false) }
        }
    }

    fun next() { if (_state.value.hasNext) playAt(_state.value.index + 1) }
    fun previous() { if (_state.value.hasPrevious) playAt(_state.value.index - 1) }

    /** Called by the player when a video ends. Returns true if it moved on to the next item. */
    fun onEnded(autoPlayNext: Boolean): Boolean {
        if (!autoPlayNext || !_state.value.hasNext) return false
        next(); return true
    }

    /** Plays the current video in the VLC engine, from [positionMs]. */
    fun switchToVlc(positionMs: Long) = _state.update { if (it.current == null) it else it.copy(useVlc = true, startPositionMs = positionMs) }

    fun setSpeed(speed: Float) = _state.update { it.copy(speed = speed) }
    fun setPip(inPip: Boolean) = _state.update { it.copy(inPip = inPip) }
    fun stop() = _state.update { it.copy(current = null, queue = emptyList(), index = -1, startPositionMs = 0L, inPip = false, relatedQueue = false, useVlc = false) }

    fun saveProgress(item: PlayItem, positionMs: Long, durationMs: Long) {
        viewModelScope.launch { repo.recordProgress(item, positionMs, durationMs) }
    }
}
