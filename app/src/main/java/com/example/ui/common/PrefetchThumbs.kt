package com.example.ui.common

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import com.example.core.media.Thumbs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * Loads the pictures of the cards that are ABOUT to appear (a few screens ahead and a little behind) into memory,
 * so a card that scrolls in already has its picture and never shows an empty box.
 *
 * It waits 80 ms after the visible range changes, so a fast fling does no work at all (collectLatest cancels it),
 * and it only starts requests for cards that were not requested before.
 */
@Composable
fun PrefetchThumbs(
    state: LazyGridState,
    count: Int,
    uriAt: (Int) -> String?,
    sizePx: Int,
    ahead: Int = 30,
    behind: Int = 12,
) {
    val context = LocalContext.current
    val currentUriAt by rememberUpdatedState(uriAt)
    val currentCount by rememberUpdatedState(count)
    val range by remember(state) {
        derivedStateOf {
            val first = state.firstVisibleItemIndex
            val last = state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: first
            first to last
        }
    }
    LaunchedEffect(state, sizePx) {
        val requested = HashSet<String>()
        snapshotFlow { range }.collectLatest { (first, last) ->
            delay(80)
            if (requested.size > 800) requested.clear()
            val total = currentCount
            val from = (first - behind).coerceAtLeast(0)
            val to = (last + ahead).coerceAtMost(total - 1)
            // nearest cards first: forwards from the end of the screen, then backwards
            for (i in (last + 1)..to) {
                val u = currentUriAt(i) ?: continue
                if (requested.add(u)) Thumbs.prefetch(context, u, sizePx)
            }
            for (i in (first - 1) downTo from) {
                val u = currentUriAt(i) ?: continue
                if (requested.add(u)) Thumbs.prefetch(context, u, sizePx)
            }
        }
    }
}
