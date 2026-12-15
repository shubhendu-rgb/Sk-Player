package com.example.core.playback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.PlayItem
import com.example.core.Repository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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

    /** Favourite videos (the heart in the player). Only collected while a video is open. */
    val favorites: StateFlow<Set<String>> =
        repo.favorites.map { it.toHashSet() as Set<String> }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setFavorite(uri: String, on: Boolean) { viewModelScope.launch { repo.setFavorite(uri, on) } }

    private fun markPlayed(item: PlayItem) { if (!item.isLive) viewModelScope.launch { repo.markPlayed(item.uri) } }

    /** [queue] is the list the user was browsing (folder, playlist, gallery) so next/previous follow it. */
    fun play(item: PlayItem, queue: List<PlayItem> = listOf(item), resume: Boolean = true) {
        viewModelScope.launch {
            val start = if (resume && !item.isLive) repo.savedProgress(item.uri, item.durationMs) else 0L
            val q = if (queue.any { it.id == item.id }) queue else listOf(item)
            markPlayed(item)
            _state.update { PlaybackState(item, q, q.indexOfFirst { it.id == item.id }, start, it.speed) }
        }
    }

    fun playAt(index: Int) {
        val s = _state.value
        val item = s.queue.getOrNull(index) ?: return
        viewModelScope.launch {
            val start = if (item.isLive) 0L else repo.savedProgress(item.uri, item.durationMs)
            markPlayed(item)
            _state.update { it.copy(current = item, index = index, startPositionMs = start) }
        }
    }

    fun next() { if (_state.value.hasNext) playAt(_state.value.index + 1) }
    fun previous() { if (_state.value.hasPrevious) playAt(_state.value.index - 1) }

    /** Called by the player when a video ends. Returns true if it moved on to the next item. */
    fun onEnded(autoPlayNext: Boolean): Boolean {
        if (!autoPlayNext || !_state.value.hasNext) return false
        next(); return true
    }

    fun setSpeed(speed: Float) = _state.update { it.copy(speed = speed) }
    fun setPip(inPip: Boolean) = _state.update { it.copy(inPip = inPip) }
    fun stop() = _state.update { it.copy(current = null, queue = emptyList(), index = -1, startPositionMs = 0L, inPip = false) }

    fun saveProgress(item: PlayItem, positionMs: Long, durationMs: Long) {
        viewModelScope.launch { repo.recordProgress(item, positionMs, durationMs) }
    }
}
