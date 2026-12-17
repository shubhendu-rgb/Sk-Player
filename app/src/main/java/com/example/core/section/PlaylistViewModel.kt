package com.example.core.section

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.PlayItem
import com.example.core.Repository
import com.example.core.SuggestedStream
import com.example.core.Video
import com.example.core.db.PlaylistItem
import com.example.core.db.PlaylistSummary
import com.example.core.db.SavedLink
import com.example.core.db.SavedStream
import com.example.core.network.Channel
import com.example.core.network.ChannelList
import com.example.core.network.ChannelLoader
import com.example.core.network.ChannelUrls
import com.example.core.network.Loaded
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Playlists, series, TV channels and network streams. Database flows only run while a screen collects them. */
class PlaylistViewModel(private val repo: Repository, private val loader: ChannelLoader) : ViewModel() {

    val playlists: StateFlow<List<PlaylistSummary>> =
        repo.playlists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentStreams: StateFlow<List<SavedStream>> =
        repo.streams.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Channels and playlists the person saved in the Network section. */
    val savedLinks: StateFlow<List<SavedLink>> =
        repo.links.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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


    // ---------------- IPTV playlists and saved channels (Network section) ----------------

    /** The channel list that is open in the Network section. Kept here (not in the screen), because the screen is removed while a channel plays. */
    @Immutable
    data class OpenList(
        val name: String, val url: String,
        val channels: List<Channel> = emptyList(), val groups: List<Pair<String, Int>> = emptyList(),
        val loading: Boolean = true, val error: String? = null,
    )

    sealed interface LinkOutcome {
        /** The link is a channel list: it is now open in the Network section. */
        object ShowingList : LinkOutcome
        /** A single stream: play it. */
        class Play(val name: String, val url: String) : LinkOutcome
        class Error(val message: String) : LinkOutcome
    }

    private val _openList = MutableStateFlow<OpenList?>(null)
    val openList: StateFlow<OpenList?> = _openList.asStateFlow()
    private val _linkLoading = MutableStateFlow(false)
    /** True while a typed or pasted link is being checked. */
    val linkLoading: StateFlow<Boolean> = _linkLoading.asStateFlow()
    private var listJob: Job? = null
    private var linkJob: Job? = null

    /** The link box was closed while a link was still being checked. */
    fun cancelLink() { linkJob?.cancel(); _linkLoading.value = false }

    fun closeList() { listJob?.cancel(); _openList.value = null }

    private fun nameOf(name: String, url: String) = name.trim().ifEmpty { ChannelUrls.nameFor(url) }

    private fun show(name: String, url: String, l: ChannelList, loading: Boolean = false) {
        _openList.value = OpenList(name, url, l.channels, l.groups, loading, null)
        viewModelScope.launch { repo.setLinkCount(url, l.channels.size) }   // keeps the count of a saved playlist up to date
    }

    /**
     * Opens a playlist in the Network section. A saved copy shows at once (works offline too); a fresh copy is
     * downloaded when there is none, when it is older than six hours, or when [refresh] is true.
     */
    fun showList(name: String, rawUrl: String, refresh: Boolean = false) {
        val url = ChannelUrls.direct(rawUrl)
        val title = nameOf(name, url)
        listJob?.cancel()
        _openList.value = OpenList(title, url)
        listJob = viewModelScope.launch {
            val cached = loader.cached(url)
            if (cached != null) show(title, url, cached, loading = refresh || loader.ageMs(url) > 6 * 3_600_000L)
            if (cached != null && !refresh && loader.ageMs(url) <= 6 * 3_600_000L) return@launch
            when (val r = loader.fetch(url)) {
                is Loaded.Ok -> { show(title, url, r.list) }
                is Loaded.NotAList -> {
                    if (cached != null) show(title, url, cached)
                    else _openList.value = OpenList(title, url, loading = false, error = "This link is not a channel list.")
                }
                is Loaded.Failed -> {
                    if (cached != null) show(title, url, cached)
                    else _openList.value = OpenList(title, url, loading = false, error = r.message)
                }
            }
        }
    }

    private suspend fun resolve(url: String): Loaded {
        if (!ChannelUrls.mayBeList(url)) return Loaded.NotAList
        val cached = loader.cached(url)
        if (cached != null) return Loaded.Ok(cached)
        val r = loader.fetch(url)
        // a failed link that does not name a playlist file is simply handed to the player, which shows its own error
        return if (r is Loaded.Failed && !ChannelUrls.looksLikeListFile(url)) Loaded.NotAList else r
    }

    /**
     * What VLC does with "Open network stream": a playlist link shows all its channels, any other link plays.
     * A github.com page link is turned into the raw file link first.
     */
    fun openLink(name: String, rawUrl: String, onOutcome: (LinkOutcome) -> Unit) {
        val url = ChannelUrls.direct(rawUrl)
        linkJob?.cancel()
        linkJob = viewModelScope.launch {
            _linkLoading.value = true
            val r = try { resolve(url) } finally { _linkLoading.value = false }
            when (r) {
                is Loaded.Ok -> {
                    val title = nameOf(name, url)
                    rememberStream(title, url)
                    show(title, url, r.list)
                    onOutcome(LinkOutcome.ShowingList)
                }
                is Loaded.NotAList -> onOutcome(LinkOutcome.Play(name.ifBlank { url }, url))
                is Loaded.Failed -> onOutcome(LinkOutcome.Error(r.message))
            }
        }
    }

    /** "Save" for a link typed into the Add box: a playlist is saved as a playlist, anything else as a channel. Done: true when saved. */
    fun saveLink(name: String, rawUrl: String, done: (saved: Boolean, message: String) -> Unit) {
        val url = ChannelUrls.direct(rawUrl)
        linkJob?.cancel()
        linkJob = viewModelScope.launch {
            _linkLoading.value = true
            val r = try { resolve(url) } finally { _linkLoading.value = false }
            when (r) {
                is Loaded.Ok -> { repo.saveLink(SavedLink(url, nameOf(name, url), isList = true, count = r.list.channels.size)); done(true, "Playlist saved with ${r.list.channels.size} channels") }
                is Loaded.NotAList -> { repo.saveLink(SavedLink(url, name.trim().ifEmpty { url })); done(true, "Channel saved") }
                is Loaded.Failed -> done(false, r.message)
            }
        }
    }

    /** The bookmark on a channel row: save it, or take it off the saved list. */
    fun toggleSavedChannel(c: Channel, saved: Boolean) {
        viewModelScope.launch { if (saved) repo.removeLink(c.url) else repo.saveLink(SavedLink(c.url, c.name, c.logo)) }
    }

    /** The bookmark at the top of an open channel list. */
    fun toggleSavedList(l: OpenList, saved: Boolean) {
        viewModelScope.launch { if (saved) repo.removeLink(l.url) else repo.saveLink(SavedLink(l.url, l.name, isList = true, count = l.channels.size)) }
    }

    fun saveStream(name: String, url: String, logo: String = "") { viewModelScope.launch { repo.saveLink(SavedLink(url, name, logo)) } }
    fun removeLink(url: String) { viewModelScope.launch { repo.removeLink(url) } }
    fun renameLink(url: String, name: String) { viewModelScope.launch { repo.renameLink(url, name) } }

    fun toPlayItems(items: List<PlaylistItem>): List<PlayItem> =
        items.map { PlayItem("p${it.id}", it.title, it.uri, it.durationMs, it.isLive, it.logo) }
}
