package com.example.ui.history

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LiveTv
import com.example.ui.common.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.Repository
import com.example.core.db.Recent
import com.example.core.formatDuration
import com.example.core.section.LibraryViewModel
import com.example.core.settings.Settings
import com.example.ui.common.AppBackground
import com.example.ui.common.ConfirmDialog
import com.example.ui.common.EmptyState
import com.example.ui.common.Thumb
import com.example.ui.common.combinedClickableCompat

/** Watch history. Opened from the toolbar; its data is read only while this screen is open. */
@Composable
fun HistoryScreen(lib: LibraryViewModel, settings: Settings, onPlay: (Recent) -> Unit, onClose: () -> Unit) {
    val recents by lib.recents.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    BackHandler(onBack = onClose)

    Box(Modifier.fillMaxSize()) {
    AppBackground(settings)
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Rounded.ArrowBack, "Close history") }
            Text("History", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            if (recents.isNotEmpty()) TextButton({ confirmClear = true }) { Text("Clear") }
        }
        if (recents.isEmpty()) EmptyState(Icons.Rounded.History, "No history yet", "Videos you watch will appear here.")
        else LazyColumn(state = com.example.ui.common.rememberTrackedListState(), 
            contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 16.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(recents, key = { it.uri }) { r ->
                val whenText = remember(r.playedAt) { DateUtils.getRelativeTimeSpanString(r.playedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString() }
                val resumable = r.progressMs > 0 && r.durationMs > Repository.MIN_RESUME_DURATION_MS
                val online = r.uri.startsWith("http", true)
                val youtube = remember(r.uri) { com.example.core.youtube.YoutubeResolver.isYoutubeUrl(r.uri) }
                Row(
                    Modifier.fillMaxWidth().combinedClickableCompat({ onPlay(r) }, null, MaterialTheme.shapes.medium).padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.width(128.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        // a web stream has no picture to make; YouTube has its own
                        if (online && !youtube) Icon(Icons.Rounded.LiveTv, null, Modifier.align(Alignment.Center)) else Thumb(r.uri, Modifier.fillMaxSize())
                        if (resumable)
                            LinearProgressIndicator(progress = { (r.progressMs.toFloat() / r.durationMs).coerceIn(0f, 1f) }, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(r.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                        Text(if (resumable) "Resume at ${formatDuration(r.progressMs)} of ${formatDuration(r.durationMs)}" else if (r.durationMs <= 0 && online) "Online stream" else formatDuration(r.durationMs), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(whenText, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton({ lib.removeRecent(r.uri) }) { Icon(Icons.Rounded.Close, "Remove from history") }
                }
            }
        }
    }
    }
    if (confirmClear) ConfirmDialog("Clear History", "Remove everything from your watch history?", "Clear", { lib.clearHistory() }, { confirmClear = false })
}
