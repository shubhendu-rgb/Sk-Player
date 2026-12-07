package com.example.core

import androidx.compose.runtime.mutableStateMapOf

/**
 * Live "resume position" of every video the user has started, kept apart from the video list.
 *
 * The list of videos comes from the database index and never contains progress, so a progress
 * change cannot rebuild it. Each key of a Compose state map is tracked on its own: a row that reads
 * `resume[uri]` redraws only when that one video's position changes.
 *
 * The same numbers are saved in the `recent` table (that is the permanent copy); this map is only
 * the fast, in-memory view of it.
 */
class ProgressStore {
    val resume = mutableStateMapOf<String, Long>()
    @Volatile var loaded = false
}
