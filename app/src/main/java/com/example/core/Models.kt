package com.example.core

import androidx.compose.runtime.Immutable

/** A video found on the device. Display strings are derived on demand (see Format.kt), never stored. */
@Immutable
data class Video(
    val id: Long,
    val uri: String,        // content:// uri used for playback and thumbnails
    val path: String,       // real file path, used for file operations and folder grouping
    val title: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val mime: String,
    val addedMs: Long,
) {
    // Built once at scan time, so scrolling never has to format text.
    val folderPath: String = path.substringBeforeLast('/', "")
    val folderName: String = folderPath.substringAfterLast('/', folderPath)
    val durationText: String = formatDuration(durationMs)
    val sizeText: String = formatSize(sizeBytes)
    val tagText: String = formatTag(path, mime)
    /** Lower-case title, made once, so sorting by name does not allocate two strings per comparison. */
    val sortKey: String = title.lowercase()
}

@Immutable
data class Folder(
    val path: String,
    val name: String,
    val videos: List<Video>,
    val totalBytes: Long,
)

/** One WhatsApp status file. */
@Immutable
data class Status(
    val uri: String,        // file:// or SAF document uri
    val name: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val isSaved: Boolean,
)

/** Anything the player can open: a local video, a playlist entry, or a live stream. */
@Immutable
data class PlayItem(
    val id: String,
    val title: String,
    val uri: String,
    val durationMs: Long = 0L,
    val isLive: Boolean = false,
    val logo: String? = null,
)

fun Video.toPlayItem() = PlayItem(id = "v$id", title = title, uri = uri, durationMs = durationMs)

@Immutable
data class SuggestedStream(val name: String, val url: String, val logo: String = "")
