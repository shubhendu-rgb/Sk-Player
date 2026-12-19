package com.example.core

import android.content.Context
import com.example.core.db.AppDb
import com.example.core.db.FavoriteVideo
import com.example.core.youtube.YoutubeResolver
import com.example.core.db.HiddenVideo
import com.example.core.db.PlayedVideo
import com.example.core.db.Playlist
import com.example.core.db.PlaylistItem
import com.example.core.db.PlaylistKind
import com.example.core.db.Recent
import com.example.core.db.SavedLink
import com.example.core.db.SavedStream
import com.example.core.media.FileOps
import com.example.core.media.SeriesDetector
import com.example.core.media.StatusScanner
import com.example.core.media.Thumbs
import com.example.core.media.VideoScanner
import com.example.core.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Thin facade: the only class view models talk to. Holds no state, starts no work on its own. */
class Repository(private val context: Context, val db: AppDb, val settings: SettingsStore) {
    private val dao = db.dao()
    val files = FileOps(context, dao)

    // ---- library ----
    /** Every list screen reads this: the saved index, never MediaStore or the files. */
    val videoIndex: Flow<List<Video>> = dao.videoRows().map { rows ->
        rows.map { Video(it.mediaId, it.uri, it.path, it.title, it.durationMs, it.sizeBytes, it.mime, it.addedMs) }
    }

    private val syncLock = Mutex()
    private var lastSyncMs = 0L

    /** True when the saved index already has videos (so the screen can be filled from it without scanning first). */
    suspend fun hasIndex(): Boolean = dao.videoCount() > 0

    /**
     * Brings the saved index in line with MediaStore. The first run fills it; later runs compare and write
     * only rows that are new, changed or gone. Nothing is written (so no screen is redrawn) when nothing changed.
     *
     * [force] = false skips the work if a sync finished less than a minute ago.
     * [urgent] = true runs right now (first ever scan, the user's own refresh, a permission change).
     * Otherwise the work is a background job: it starts after [startDelayMs], only while no list is scrolling, and
     * never together with another heavy job (see [Background]).
     */
    suspend fun syncVideos(force: Boolean = true, urgent: Boolean = false, startDelayMs: Long = 0L) {
        if (urgent) withContext(Dispatchers.IO) { doSync(force) }
        else Background.heavy(startDelayMs) { doSync(force) }
    }

    private suspend fun doSync(force: Boolean) = syncLock.withLock {
        val now = android.os.SystemClock.elapsedRealtime()
        if (!force && lastSyncMs != 0L && now - lastSyncMs < 60_000) return@withLock
        val fresh = VideoScanner.readAllBlocking(context) ?: return@withLock // query failed: keep what is saved
        val saved = dao.allVideoEntities().associateBy { it.mediaId }
        val changed = fresh.filter { saved[it.mediaId] != it }
        val alive = fresh.mapTo(HashSet(fresh.size * 2)) { it.mediaId }
        val removed = saved.keys.filter { it !in alive }
        if (changed.isNotEmpty() || removed.isNotEmpty()) dao.applySync(changed, removed)
        lastSyncMs = android.os.SystemClock.elapsedRealtime()
        // The first finished scan fixes the line between "already on the phone" and "new": only videos added later get the dot.
        if (settings.current.libraryBaselineMs == 0L && fresh.isNotEmpty()) {
            settings.update { it.copy(libraryBaselineMs = System.currentTimeMillis()) }
        }
    }

    /** Makes the saved thumbnails for these videos ahead of time, one at a time, only while the list is calm. */
    suspend fun warmThumbnails(uris: List<String>) = Thumbs.warmUp(context, uris)

    /** Emits (debounced) when MediaStore changes. Idle when nobody collects. */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    fun videoChanges(): Flow<Unit> = VideoScanner.changes(context).debounce(6_000) // slow on purpose: thumbnail creation also pings MediaStore

    suspend fun scanStatuses(): List<Status> = StatusScanner.scan(context, settings.current.statusFolderUri)

    private var hiddenChecked = false
    /** The first call per app run checks the .sk folder against the database; after that the database alone answers. */
    suspend fun hiddenVideos(): List<HiddenVideo> {
        if (hiddenChecked) return dao.hidden()
        return files.hiddenVideos().also { hiddenChecked = true }
    }

    // ---- new dot and favourites ----
    /** Uris of videos that were opened before. Small; read by the lists only through one shared collector. */
    val played: Flow<Set<String>> = dao.playedUris().map { it.toHashSet() }
    suspend fun markPlayed(uri: String) { dao.putPlayed(PlayedVideo(uri)) }

    val favorites: Flow<List<String>> = dao.favoriteUris()
    /** Online favourites with their names (YouTube and web videos). They show in the Favourites folder next to the files on the phone. */
    val onlineFavorites: Flow<List<FavoriteVideo>> = dao.onlineFavorites()
    suspend fun setFavorite(uri: String, on: Boolean, title: String = "", durationMs: Long = 0L) {
        val key = favoriteKey(uri)
        if (on) dao.putFavorite(FavoriteVideo(key, title = if (key.startsWith("http", true)) title else "", durationMs = durationMs)) else dao.dropFavorite(key)
    }
    /** The key a video is saved under: the same for every address of one YouTube video, the uri itself for everything else. */
    fun favoriteKey(uri: String) = YoutubeResolver.canonical(uri)

    // ---- recents and progress ----
    val recents: Flow<List<Recent>> = dao.recents()
    /** Only the newest entry (for the quick-resume button), so a progress save does not re-send the whole history. */
    val lastRecent: Flow<Recent?> = dao.lastRecent()

    /** Live resume positions, separate from the video list (see [ProgressStore]). */
    val progress = ProgressStore()
    private val progressLoad = Mutex()
    private var lastTrimMs = 0L

    companion object {
        /** Videos must be longer than 5 minutes to save and resume playback position. */
        const val MIN_RESUME_DURATION_MS = 5 * 60 * 1000L
    }

    suspend fun loadProgress() = progressLoad.withLock {
        if (progress.loaded) return@withLock
        val rows = dao.allRecents()
        progress.resume.putAll(
            rows.filter { it.progressMs > 0 && it.durationMs > MIN_RESUME_DURATION_MS }
                .associate { it.uri to it.progressMs }
        )
        progress.loaded = true
    }

    /** Re-reads the saved positions, for example after a backup was imported. */
    suspend fun reloadProgress() {
        progress.resume.clear(); progress.loaded = false
        loadProgress()
    }

    suspend fun recordProgress(item: PlayItem, positionMs: Long, durationMs: Long) {
        val online = item.uri.startsWith("http", ignoreCase = true)
        val key = if (online) YoutubeResolver.canonical(item.uri) else item.uri
        // Live channels and web streams have no length or resume position, but they belong in history like everything that was watched.
        if (item.isLive || durationMs <= 0) { if (online) recordOnline(item, key, 0L); return }
        val done = positionMs >= durationMs * 0.95
        // Only videos watched for more than a minute (or half of a very short clip) are remembered in history.
        val minWatch = minOf(60_000L, durationMs / 2)
        // a short look at an online video is listed too (it only costs one row); its resume position stays what it was
        if (positionMs < minWatch && !done) { if (online) recordOnline(item, key, durationMs); return }
        // Only resume videos longer than 5 minutes; shorter videos always play from the start.
        val resumeAt = if (done || durationMs <= MIN_RESUME_DURATION_MS) 0L else positionMs
        // memory first: only the one row that shows this video redraws
        if (resumeAt > 0) progress.resume[key] = resumeAt else progress.resume.remove(key)
        dao.putRecent(Recent(key, item.title, durationMs, resumeAt, System.currentTimeMillis()))
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastTrimMs > 60_000) { lastTrimMs = now; dao.trimRecents() } // the 300-entry limit does not need checking every 5 s
    }

    /** History entry for an online video or stream: refreshed at most once a minute, never touching a saved resume position. */
    private suspend fun recordOnline(item: PlayItem, key: String, durationMs: Long) {
        val now = System.currentTimeMillis()
        val old = dao.recent(key)
        val title = item.title.ifBlank { key }
        if (old != null && old.title == title && now - old.playedAt < 60_000L && (durationMs <= 0 || old.durationMs == durationMs)) return
        dao.putRecent(Recent(key, title, if (durationMs > 0) durationMs else old?.durationMs ?: 0L, old?.progressMs ?: 0L, now))
        dao.trimRecents()
    }

    suspend fun clearRecents() { dao.clearRecents(); progress.resume.clear() }
    suspend fun removeRecent(uri: String) { dao.dropRecent(uri); progress.resume.remove(uri) }
    suspend fun savedProgress(uri: String, durationMs: Long = 0L): Long {
        if (durationMs in 1..MIN_RESUME_DURATION_MS) return 0L
        loadProgress()
        return progress.resume[YoutubeResolver.canonical(uri)] ?: 0L
    }

    // ---- playlists ----
    val playlists = dao.playlistSummaries()
    fun items(id: Long): Flow<List<PlaylistItem>> = dao.items(id)
    suspend fun itemsOnce(id: Long): List<PlaylistItem> = dao.itemsOnce(id)

    suspend fun createPlaylist(name: String, videos: List<Video> = emptyList()): Long =
        dao.createWithItems(Playlist(name = name.trim()), videos.map(::itemOf))

    suspend fun addVideos(playlistId: Long, videos: List<Video>) = dao.addItems(playlistId, videos.map { itemOf(it).copy(playlistId = playlistId) })
    suspend fun addStream(playlistId: Long, s: SuggestedStream) = dao.addItems(
        playlistId, listOf(PlaylistItem(playlistId = playlistId, position = 0, title = s.name, uri = s.url, isLive = true, logo = s.logo.ifEmpty { null }))
    )
    suspend fun copyItem(destId: Long, item: PlaylistItem) = dao.addItems(destId, listOf(item.copy(id = 0, playlistId = destId)))
    suspend fun deletePlaylist(id: Long) = dao.deletePlaylist(id)
    suspend fun removeItem(playlistId: Long, itemId: Long) = dao.removeItem(playlistId, itemId)
    suspend fun moveItem(playlistId: Long, from: Int, to: Int) = dao.moveItem(playlistId, from, to)

    /** Creates or refreshes one playlist per detected series and drops auto playlists that are no longer valid. Returns new names. */
    suspend fun autoDetectSeries(videos: List<Video>): List<String> = withContext(Dispatchers.Default) {
        val found = SeriesDetector.detect(videos)
        val existing = dao.allPlaylists()
        val keep = found.keys.map { it.lowercase() }.toSet()
        existing.filter { it.kind == PlaylistKind.SERIES && it.name.lowercase() !in keep }.forEach { dao.deletePlaylist(it.id) }
        val created = ArrayList<String>()
        for ((name, eps) in found) {
            val have = existing.firstOrNull { it.kind == PlaylistKind.SERIES && it.name.equals(name, true) }
            if (have == null) {
                dao.createWithItems(Playlist(name = name, note = "Web Series (${eps.size} episodes)", kind = PlaylistKind.SERIES), eps.map(::itemOf))
                created += name
            } else dao.addItems(have.id, eps.map { itemOf(it).copy(playlistId = have.id) })
        }
        created
    }

    private fun itemOf(v: Video) = PlaylistItem(playlistId = 0, position = 0, title = v.title, uri = v.uri, durationMs = v.durationMs, sizeBytes = v.sizeBytes)

    // ---- network streams ----
    val streams: Flow<List<SavedStream>> = dao.streams()
    suspend fun rememberStream(s: SavedStream) = dao.putStream(s)
    suspend fun clearStreams() = dao.clearStreams()

    // ---- saved channels and playlists ----
    val links: Flow<List<SavedLink>> = dao.links()
    suspend fun saveLink(l: SavedLink) = dao.putLink(l)
    suspend fun removeLink(url: String) = dao.deleteLink(url)
    suspend fun renameLink(url: String, name: String) = dao.renameLink(url, name)
    suspend fun setLinkCount(url: String, count: Int) = dao.setLinkCount(url, count)
}
