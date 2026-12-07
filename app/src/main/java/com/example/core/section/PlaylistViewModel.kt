package com.example.core.section

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.PlayItem
import com.example.core.Repository
import com.example.core.SuggestedStream
import com.example.core.Video
import com.example.core.db.PlaylistItem
import com.example.core.db.PlaylistSummary
import com.example.core.db.SavedStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Playlists, series, TV channels and network streams. Database flows only run while a screen collects them. */
class PlaylistViewModel(private val repo: Repository) : ViewModel() {

    val playlists: StateFlow<List<PlaylistSummary>> =
        repo.playlists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentStreams: StateFlow<List<SavedStream>> =
        repo.streams.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val openId = MutableStateFlow<Long?>(null)
    val openPlaylist: StateFlow<Long?> = openId.asStateFlow()

    /** Items of the playlist that is open. Null id = nothing queried. */
    val items: StateFlow<List<PlaylistItem>> =
        openId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repo.items(id) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), emptyList())

    fun open(id: Long?) { openId.value = id }

    fun create(name: String, videos: List<Video> = emptyList(), done: (Long) -> Unit = {}) {
        if (name.isBlank()) return
        viewModelScope.launch { done(repo.createPlaylist(name, videos)) }
    }

    fun copyItem(destId: Long, item: PlaylistItem) { viewModelScope.launch { repo.copyItem(destId, item) } }
    fun delete(id: Long) { viewModelScope.launch { repo.deletePlaylist(id); if (openId.value == id) openId.value = null } }
    fun addVideos(playlistId: Long, videos: List<Video>) { viewModelScope.launch { repo.addVideos(playlistId, videos) } }
    fun addStream(playlistId: Long, s: SuggestedStream) { viewModelScope.launch { repo.addStream(playlistId, s) } }
    fun remove(playlistId: Long, itemId: Long) { viewModelScope.launch { repo.removeItem(playlistId, itemId) } }

    /** direction helpers used by "Move to Top / Up / Down / Bottom". */
    fun move(playlistId: Long, from: Int, to: Int) { viewModelScope.launch { repo.moveItem(playlistId, from, to) } }

    fun autoDetectSeries(all: List<Video>, done: (Int) -> Unit) {
        viewModelScope.launch { done(repo.autoDetectSeries(all).size) }
    }

    fun clearRecentStreams() { viewModelScope.launch { repo.clearStreams() } }

    fun rememberStream(name: String, url: String, logo: String = "") {
        viewModelScope.launch { repo.rememberStream(SavedStream(url = url.trim(), name = name.ifBlank { url }.trim(), logo = logo)) }
    }

    fun toPlayItems(items: List<PlaylistItem>): List<PlayItem> =
        items.map { PlayItem("p${it.id}", it.title, it.uri, it.durationMs, it.isLive, it.logo) }
}
