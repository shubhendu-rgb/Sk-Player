package com.example.ui.hidden

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.example.core.PlayItem
import com.example.core.db.HiddenVideo
import com.example.core.formatDuration
import com.example.core.formatSize
import com.example.core.section.HiddenViewModel
import com.example.core.settings.Settings
import com.example.ui.common.AppBackground
import com.example.ui.common.ConfirmDialog
import com.example.ui.common.EmptyState
import com.example.ui.common.Thumb
import com.example.ui.common.combinedClickableCompat
import java.io.File

/** Opened with a two-finger swipe down. Its view model exists only while this screen is open. */
@Composable
fun HiddenScreen(vm: HiddenViewModel, settings: Settings, onPlay: (PlayItem) -> Unit, onClose: () -> Unit) {
    val items by vm.items.collectAsStateWithLifecycle()
    var unhide by remember { mutableStateOf<HiddenVideo?>(null) }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize()) {
    AppBackground(settings)
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClose) { Icon(Icons.Rounded.ArrowBack, "Close hidden videos") }
            Text("Hidden Videos", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        }
        if (items.isEmpty()) EmptyState(Icons.Rounded.VisibilityOff, "No hidden videos", "Videos you hide will appear here.")
        else LazyColumn(state = com.example.ui.common.rememberTrackedListState(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 48.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.hiddenPath }) { h ->
                val uri = Uri.fromFile(File(h.hiddenPath)).toString()
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .combinedClickableCompat({ onPlay(PlayItem("h${h.hiddenPath}", h.title, uri, h.durationMs)) }, null).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.width(112.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surface)) { Thumb(uri, Modifier.fillMaxSize()) }
                    Column(Modifier.weight(1f)) {
                        Text(h.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                        Text("${formatDuration(h.durationMs)}  ·  ${formatSize(h.sizeBytes)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton({ unhide = h }) { Icon(Icons.Rounded.Visibility, "Unhide") }
                }
            }
        }
    }
    }
    unhide?.let { h -> ConfirmDialog("Unhide", "Do you want to unhide this video?", "Unhide", { vm.unhide(h) }, { unhide = null }) }
}
