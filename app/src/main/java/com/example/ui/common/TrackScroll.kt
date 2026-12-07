package com.example.ui.common

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import com.example.core.Background

/**
 * Put this next to every scrolling list (LazyColumn / LazyVerticalGrid state).
 * While the list is dragged or flung, [Background] holds back every heavy job (scans, thumbnail making, update check),
 * so the CPU is free for drawing. When the list stops, the held jobs continue.
 */
@Composable
fun TrackScroll(state: ScrollableState) {
    DisposableEffect(state) { onDispose { Background.setScrolling(state, false) } }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.collect { Background.setScrolling(state, it) }
    }
}

/** A remembered list state that already reports its scrolling to [Background]. Use instead of rememberLazyListState(). */
@Composable
fun rememberTrackedListState(): androidx.compose.foundation.lazy.LazyListState {
    val s = androidx.compose.foundation.lazy.rememberLazyListState()
    TrackScroll(s)
    return s
}

/** Same for grids: use instead of rememberLazyGridState(). */
@Composable
fun rememberTrackedGridState(): androidx.compose.foundation.lazy.grid.LazyGridState {
    val s = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    TrackScroll(s)
    return s
}
