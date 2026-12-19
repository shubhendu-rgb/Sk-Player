package com.example.core.section

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.Folder
import com.example.core.Repository
import com.example.core.Video
import com.example.core.db.Recent
import com.example.core.settings.FolderVideoSort
import com.example.core.settings.VideoSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

/**
 * Serves the Local and Folders tabs.
 * Every stream below uses WhileSubscribed: when no tab shows videos, the MediaStore observer is
 * unregistered and no scanning or sorting happens. Data stays in memory for a few seconds so quick
 * tab switches are instant.
 */
class LibraryViewModel(private val repo: Repository) : ViewModel() {

    /** The user asked for a scan (button, permission change): runs at once. */
    private val manualRefresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** After our own rename / delete / hide: the database is already updated, so this is only a quiet double check. */
    private val softRefresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val _scanning = MutableStateFlow(true)
    val scanning: StateFlow<Boolean> = _scanning

    /**
     * The list comes from the saved index (Room), so it shows at once on every start. While somebody collects it,
     * a second coroutine keeps the index in step with MediaStore, in stages, slowly, one heavy job at a time:
     *
     *  1. Names and durations of the Local-tab videos (MediaStore metadata only, no video file is opened).
     *     The very first run has nothing to show yet, so it goes right away; later runs wait a moment, because
     *     the saved list is already on screen, and they never run while the list is scrolling.
     *  2. Thumbnails for the top of the list, one picture at a time (saved on disk, see ThumbStore).
     *  3. From then on only when MediaStore reports a change (debounced) or after the user asks.
     */
    private val raw: StateFlow<List<Video>> =
        channelFlow {
            // listening from the very first moment, so a refresh asked for during the staged start is not lost
            launch { manualRefresh.collectLatest { repo.syncVideos(force = true, urgent = true) } }
            launch {
                val cached = repo.hasIndex()
                repo.syncVideos(force = false, urgent = !cached, startDelayMs = 1_200)
                _scanning.value = false
                launch { warmTopOfList() }
                merge(repo.videoChanges(), softRefresh).collectLatest { repo.syncVideos(force = true) }
            }
            repo.videoIndex.collect { send(it) }
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Stage 2: saved thumbnails for the first screens of the list, in the user's sort order. */
    private suspend fun warmTopOfList() {
        val sort = repo.settings.current.gallerySort
        val top = sortVideos(repo.videoIndex.first(), sort).take(WARM_COUNT)
        repo.warmThumbnails(top.map { it.uri })
    }

    /** Gallery list, sorted by the user's choice. */
    val videos: StateFlow<List<Video>> =
        combine(raw, repo.settings.state.map { it.gallerySort }.distinctUntilChanged()) { list, sort -> sortVideos(list, sort) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Folder cards in the user's custom order (unknown folders go last, alphabetically). */
    val folders: StateFlow<List<Folder>> =
        combine(raw, repo.settings.state.map { it.folderOrder }.distinctUntilChanged()) { list, order -> buildFolders(list, order) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recents: StateFlow<List<Recent>> =
        repo.recents.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Newest history entry only; used by the quick-resume button so it does not follow the whole history. */
    val lastRecent: StateFlow<Recent?> =
        repo.lastRecent.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Videos that were opened before. With the first-scan baseline this decides which ones are "new". */
    val played: StateFlow<Set<String>> =
        repo.played.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Favourite videos, newest favourite first. */
    val favorites: StateFlow<List<String>> =
        repo.favorites.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Favourite online videos (YouTube, web links) with their names, newest first. They have no file, so they are not in the video library. */
    val onlineFavorites: StateFlow<List<com.example.core.db.FavoriteVideo>> =
        repo.onlineFavorites.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setFavorite(uri: String, on: Boolean) { viewModelScope.launch { repo.setFavorite(uri, on) } }

    fun refresh() { manualRefresh.tryEmit(Unit) }

    /**
     * First start, while the tutorial is on screen: scan right away and make the first pictures,
     * so the library is ready (names, durations, thumbnails) when the tutorial ends. Runs once, at normal priority rules.
     */
    fun prepareFirstRun() {
        viewModelScope.launch {
            manualRefresh.tryEmit(Unit)
            // wait (at most 30 s) until the scan has put videos into the saved index
            val list = kotlinx.coroutines.withTimeoutOrNull(30_000) { repo.videoIndex.first { it.isNotEmpty() } } ?: return@launch
            val top = sortVideos(list, repo.settings.current.gallerySort).take(FIRST_RUN_WARM_COUNT)
            repo.warmThumbnails(top.map { it.uri })
        }
    }

    fun sortInFolder(videos: List<Video>, sort: FolderVideoSort): List<Video> = when (sort) {
        FolderVideoSort.DATE -> videos.sortedByDescending { it.addedMs }
        FolderVideoSort.TITLE -> videos.sortedBy { it.sortKey }
        FolderVideoSort.SIZE -> videos.sortedByDescending { it.sizeBytes }
    }

    fun setFolderSort(s: FolderVideoSort) = repo.settings.update { it.copy(folderSort = s) }
    fun setFolderOrder(order: List<String>) = repo.settings.update { it.copy(folderOrder = order) }

    fun rename(v: Video, name: String, done: (Boolean) -> Unit = {}) = launchOp(done) { repo.files.rename(v, name) }
    fun delete(list: List<Video>, done: (Boolean) -> Unit = {}) = launchOp(done) { list.map { v -> repo.files.delete(v).also { ok -> if (ok) repo.progress.resume.remove(v.uri) } }.all { it } }
    fun hide(list: List<Video>, done: (Boolean) -> Unit = {}) = launchOp(done) { list.map { repo.files.hide(it) }.all { it } }
    fun clearHistory() { viewModelScope.launch { repo.clearRecents() } }
    fun removeRecent(uri: String) { viewModelScope.launch { repo.removeRecent(uri) } }

    private fun launchOp(done: (Boolean) -> Unit, op: suspend () -> Boolean) {
        viewModelScope.launch {
            val ok = op()
            softRefresh.tryEmit(Unit)
            done(ok)
        }
    }

    private fun sortVideos(list: List<Video>, sort: VideoSort): List<Video> = when (sort) {
        VideoSort.NAME_ASC -> list.sortedBy { it.sortKey }
        VideoSort.NAME_DESC -> list.sortedByDescending { it.sortKey }
        VideoSort.DATE_ASC -> list.sortedBy { it.addedMs }
        VideoSort.DATE_DESC -> list.sortedByDescending { it.addedMs }
        VideoSort.SIZE_ASC -> list.sortedBy { it.sizeBytes }
        VideoSort.SIZE_DESC -> list.sortedByDescending { it.sizeBytes }
    }

    private fun buildFolders(list: List<Video>, order: List<String>): List<Folder> {
        val folders = list.groupBy { it.folderPath }.map { (path, vids) ->
            Folder(path, vids.first().folderName, vids, vids.sumOf { it.sizeBytes })
        }
        val rank = order.withIndex().associate { it.value to it.index }
        return folders.sortedWith(compareBy<Folder> { rank[it.path] ?: Int.MAX_VALUE }.thenBy { it.name.lowercase() })
    }

    private companion object {
        /** How many videos (from the top of the sorted list) get their thumbnail made ahead of time. */
        const val WARM_COUNT = 80
        const val FIRST_RUN_WARM_COUNT = 160
    }
}
