package com.example.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class LibraryDao {

    // ---- playlists ----
    @Query(
        """SELECT p.id AS id, p.name AS name, p.note AS note, p.kind AS kind,
                  (SELECT COUNT(*) FROM playlist_item WHERE playlistId = p.id) AS itemCount,
                  (SELECT uri FROM playlist_item WHERE playlistId = p.id ORDER BY position LIMIT 1) AS coverUri
           FROM playlist p ORDER BY p.kind DESC, p.createdAt DESC"""
    )
    abstract fun playlistSummaries(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlist WHERE id = :id")
    abstract suspend fun playlist(id: Long): Playlist?

    @Query("SELECT * FROM playlist")
    abstract suspend fun allPlaylists(): List<Playlist>

    @Query("SELECT * FROM playlist_item WHERE playlistId = :id ORDER BY position")
    abstract fun items(id: Long): Flow<List<PlaylistItem>>

    @Query("SELECT * FROM playlist_item WHERE playlistId = :id ORDER BY position")
    abstract suspend fun itemsOnce(id: Long): List<PlaylistItem>

    @Query("SELECT * FROM playlist_item")
    abstract suspend fun allItems(): List<PlaylistItem>

    @Insert abstract suspend fun insertPlaylist(p: Playlist): Long
    @Insert abstract suspend fun insertItems(items: List<PlaylistItem>)
    @Update abstract suspend fun updatePlaylist(p: Playlist)
    @Query("DELETE FROM playlist WHERE id = :id") abstract suspend fun deletePlaylist(id: Long)
    @Query("DELETE FROM playlist_item WHERE id = :id") abstract suspend fun deleteItem(id: Long)
    @Query("UPDATE playlist_item SET position = :pos WHERE id = :id")
    abstract suspend fun setPosition(id: Long, pos: Int)

    @Transaction
    open suspend fun addItems(playlistId: Long, new: List<PlaylistItem>) {
        val existing = itemsOnce(playlistId)
        val uris = existing.map { it.uri }.toHashSet()
        var pos = existing.size
        insertItems(new.filter { uris.add(it.uri) }.map { it.copy(id = 0, playlistId = playlistId, position = pos++) })
    }

    /** Move one item to [to] and renumber the rest, all inside one transaction. */
    @Transaction
    open suspend fun moveItem(playlistId: Long, from: Int, to: Int) {
        val list = itemsOnce(playlistId).toMutableList()
        if (from !in list.indices || to !in list.indices || from == to) return
        list.add(to, list.removeAt(from))
        list.forEachIndexed { i, item -> if (item.position != i) setPosition(item.id, i) }
    }

    @Transaction
    open suspend fun removeItem(playlistId: Long, itemId: Long) {
        deleteItem(itemId)
        itemsOnce(playlistId).forEachIndexed { i, item -> if (item.position != i) setPosition(item.id, i) }
    }

    @Transaction
    open suspend fun createWithItems(p: Playlist, items: List<PlaylistItem>): Long {
        val id = insertPlaylist(p)
        insertItems(items.mapIndexed { i, it -> it.copy(id = 0, playlistId = id, position = i) })
        return id
    }

    // ---- video index ----
    /** The whole library, read from the app's own table. Re-emits only when the index or a label really changes. */
    @Query(
        """SELECT v.mediaId AS mediaId, v.uri AS uri, v.path AS path, COALESCE(l.title, v.name) AS title,
                  v.durationMs AS durationMs, v.sizeBytes AS sizeBytes, v.mime AS mime, v.addedMs AS addedMs
           FROM video v LEFT JOIN label l ON l.uri = v.uri"""
    )
    abstract fun videoRows(): Flow<List<VideoRow>>

    @Query("SELECT * FROM video") abstract suspend fun allVideoEntities(): List<VideoEntity>
    @Query("SELECT COUNT(*) FROM video") abstract suspend fun videoCount(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putVideos(v: List<VideoEntity>)
    @Query("DELETE FROM video WHERE mediaId IN (:ids)") abstract suspend fun dropVideos(ids: List<Long>)
    @Query("DELETE FROM video WHERE mediaId = :id") abstract suspend fun dropVideo(id: Long)
    @Query("UPDATE video SET path = :path, name = :name WHERE mediaId = :id")
    abstract suspend fun renameVideo(id: Long, path: String, name: String)

    /** Applies one sync result in a single transaction, so the list screens see one change, not many. */
    @Transaction
    open suspend fun applySync(changed: List<VideoEntity>, removedIds: List<Long>) {
        putVideos(changed)
        removedIds.chunked(500).forEach { dropVideos(it) } // SQLite limits the number of ? in one statement
    }

    // ---- hidden videos ----
    @Query("SELECT * FROM hidden_video ORDER BY addedMs DESC")
    abstract suspend fun hidden(): List<HiddenVideo>
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putHidden(h: HiddenVideo)
    @Query("DELETE FROM hidden_video WHERE hiddenPath = :path") abstract suspend fun dropHidden(path: String)

    // ---- recents ----
    @Query("SELECT * FROM recent ORDER BY playedAt DESC LIMIT 300")
    abstract fun recents(): Flow<List<Recent>>
    @Query("SELECT * FROM recent ORDER BY playedAt DESC LIMIT 1") abstract fun lastRecent(): Flow<Recent?>
    @Query("SELECT * FROM recent") abstract suspend fun allRecents(): List<Recent>
    @Query("SELECT * FROM recent WHERE uri = :uri") abstract suspend fun recent(uri: String): Recent?
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putRecent(r: Recent)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putRecents(r: List<Recent>)
    @Query("DELETE FROM recent") abstract suspend fun clearRecents()
    @Query("DELETE FROM recent WHERE uri NOT IN (SELECT uri FROM recent ORDER BY playedAt DESC LIMIT 300)")
    abstract suspend fun trimRecents()
    @Query("DELETE FROM recent WHERE uri = :uri") abstract suspend fun dropRecent(uri: String)

    // ---- labels ----
    @Query("SELECT * FROM label") abstract suspend fun labels(): List<Label>
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putLabel(l: Label)
    @Query("DELETE FROM label WHERE uri = :uri") abstract suspend fun dropLabel(uri: String)

    // ---- network streams ----
    @Query("SELECT * FROM stream ORDER BY usedAt DESC LIMIT 20")
    abstract fun streams(): Flow<List<SavedStream>>
    @Query("SELECT * FROM stream") abstract suspend fun allStreams(): List<SavedStream>
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putStream(s: SavedStream)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putStreams(s: List<SavedStream>)
    @Query("DELETE FROM stream") abstract suspend fun clearStreams()

    // ---- saved links (Network section) ----
    @Query("SELECT * FROM saved_link ORDER BY isList DESC, addedAt DESC")
    abstract fun links(): Flow<List<SavedLink>>
    @Query("SELECT * FROM saved_link") abstract suspend fun allLinks(): List<SavedLink>
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putLink(l: SavedLink)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putLinks(l: List<SavedLink>)
    @Query("DELETE FROM saved_link WHERE url = :url") abstract suspend fun deleteLink(url: String)
    @Query("UPDATE saved_link SET name = :name WHERE url = :url") abstract suspend fun renameLink(url: String, name: String)
    @Query("UPDATE saved_link SET count = :count WHERE url = :url") abstract suspend fun setLinkCount(url: String, count: Int)

    // ---- played (new dot) and favourites ----
    /** Everything opened in the player, plus everything in history (older installs had no "played" table). */
    @Query("SELECT uri FROM played UNION SELECT uri FROM recent")
    abstract fun playedUris(): Flow<List<String>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun putPlayed(p: PlayedVideo)

    @Query("SELECT uri FROM favorite ORDER BY addedAt DESC") abstract fun favoriteUris(): Flow<List<String>>
    /** Online favourites (YouTube, web links), newest first. Files on the phone are found by their uri in the library instead. */
    @Query("SELECT * FROM favorite WHERE uri LIKE 'http%' ORDER BY addedAt DESC") abstract fun onlineFavorites(): Flow<List<FavoriteVideo>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putFavorite(f: FavoriteVideo)
    @Query("DELETE FROM favorite WHERE uri = :uri") abstract suspend fun dropFavorite(uri: String)
}
