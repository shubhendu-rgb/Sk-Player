package com.example.core.db

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object PlaylistKind { const val NORMAL = 0; const val SERIES = 2 }

@Immutable
@Entity(tableName = "playlist")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val note: String = "",
    val kind: Int = PlaylistKind.NORMAL,
    val createdAt: Long = System.currentTimeMillis(),
)

@Immutable
@Entity(
    tableName = "playlist_item",
    foreignKeys = [ForeignKey(Playlist::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("playlistId", "position")]
)
data class PlaylistItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val position: Int,
    val title: String,
    val uri: String,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val isLive: Boolean = false,
    val logo: String? = null,
)

/** Row used by the playlist list screen: name, count and a cover uri in one query. */
@Immutable
data class PlaylistSummary(
    val id: Long,
    val name: String,
    val note: String,
    val kind: Int,
    val itemCount: Int,
    val coverUri: String?,
)

/** A video moved into the private ".sk" folder. */
@Immutable
@Entity(tableName = "hidden_video")
data class HiddenVideo(
    @PrimaryKey val hiddenPath: String,
    val originalPath: String?,
    val title: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val addedMs: Long,
)

@Immutable
@Entity(tableName = "recent")
data class Recent(
    @PrimaryKey val uri: String,
    val title: String,
    val durationMs: Long,
    val progressMs: Long,
    val playedAt: Long,
)

/** Display-name override, used only when the real file could not be renamed. */
@Entity(tableName = "label")
data class Label(@PrimaryKey val uri: String, val title: String)

@Immutable
@Entity(tableName = "stream")
data class SavedStream(
    @PrimaryKey val url: String,
    val name: String,
    val logo: String = "",
    val usedAt: Long = System.currentTimeMillis(),
)

/**
 * One row of the video index. Filled from MediaStore once, then kept in step by small diffs.
 * Size, duration and type are stored here, so the lists never ask the system (or the file) again.
 */
@Entity(tableName = "video")
data class VideoEntity(
    @PrimaryKey val mediaId: Long,
    val uri: String,
    val path: String,
    val name: String,        // file name as MediaStore knows it; a rename label (see Label) is applied when reading
    val durationMs: Long,
    val sizeBytes: Long,
    val mime: String,
    val addedMs: Long,
    val modifiedSec: Long,   // DATE_MODIFIED: lets the sync notice a changed file
)

/** What the list screens read: the index row joined with an optional rename label. */
data class VideoRow(
    val mediaId: Long,
    val uri: String,
    val path: String,
    val title: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val mime: String,
    val addedMs: Long,
)

/** A video that has been opened in the player at least once. With the first-run baseline it decides which videos are "new". */
@Entity(tableName = "played")
data class PlayedVideo(@PrimaryKey val uri: String, val at: Long = System.currentTimeMillis())

/** A video the user marked with the heart. */
@Entity(tableName = "favorite")
data class FavoriteVideo(
    @PrimaryKey val uri: String,
    val addedAt: Long = System.currentTimeMillis(),
    /** Only filled for online videos (YouTube, web links): they have no file in the library to take the name from. */
    @androidx.room.ColumnInfo(defaultValue = "''") val title: String = "",
    @androidx.room.ColumnInfo(defaultValue = "0") val durationMs: Long = 0L,
)

/**
 * Something the person saved in the Network section: one channel/stream, or a whole IPTV playlist link.
 * A playlist link ([isList]) opens the channel list; a channel plays right away.
 */
@Immutable
@Entity(tableName = "saved_link")
data class SavedLink(
    @PrimaryKey val url: String,
    val name: String,
    val logo: String = "",
    val isList: Boolean = false,
    val count: Int = 0,          // channels in the playlist when it was last loaded
    val addedAt: Long = System.currentTimeMillis(),
)
