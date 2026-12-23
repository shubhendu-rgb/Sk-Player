package com.example.ui.local

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoLibrary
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.graph
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PlayItem
import com.example.core.Video
import com.example.core.db.PlaylistSummary
import com.example.core.formatDuration
import com.example.core.formatSize
import com.example.core.formatTag
import com.example.core.media.AudioExtractor
import com.example.core.section.LibraryViewModel
import com.example.core.section.PlaylistViewModel
import com.example.core.settings.Settings
import com.example.core.toPlayItem
import com.example.ui.common.ConfirmDialog
import com.example.ui.common.EmptyState
import com.example.ui.common.TextInputDialog
import com.example.ui.common.Thumb
import com.example.ui.common.combinedClickableCompat
import com.example.ui.common.vibrate
import com.example.ui.permissions.PermissionBanner
import com.example.ui.permissions.PermissionState
import kotlinx.coroutines.launch

/** Shared "what is open" bundle used by Local and Folder detail so both behave the same. */
class VideoActions(
    val lib: LibraryViewModel,
    val playlists: PlaylistViewModel,
    val onPlay: (PlayItem, List<PlayItem>) -> Unit,
)

@Composable
fun LocalTab(
    actions: VideoActions,
    settings: Settings,
    perms: PermissionState,
    requestRuntime: () -> Unit,
    selection: SelectionState,
    query: String = "",
) {
    val lib = actions.lib
    val allVideos by lib.videos.collectAsStateWithLifecycle()
    val q = query.trim()
    val videos = remember(allVideos, q) { if (q.isEmpty()) allVideos else allVideos.filter { it.title.contains(q, ignoreCase = true) } }
    val scanning by lib.scanning.collectAsStateWithLifecycle()
    val columns = settings.gridSize.coerceIn(1, 3)

    Column(Modifier.fillMaxSize()) {
        PermissionBanner(perms, requestRuntime)
        when {
            videos.isEmpty() && q.isNotEmpty() -> EmptyState(Icons.Rounded.VideoLibrary, "No matches", "No video name contains \"$q\".")
            videos.isEmpty() && scanning -> EmptyState(Icons.Rounded.VideoLibrary, "Scanning storage for videos...")
            videos.isEmpty() -> EmptyState(Icons.Rounded.VideoLibrary, "No Videos found", "Videos on your phone will show up here.", "Scan / Refresh Storage") { lib.refresh() }
            else -> VideoGrid(
                videos = videos, columns = columns, settings = settings, actions = actions, selection = selection,
            )
        }
    }
}

/** Selection state is owned by the screen so the top bar and the grid share it. */
class SelectionState {
    var ids by mutableStateOf<Set<Long>>(emptySet())
    /** The videos currently on screen, so the toolbar's "select all" knows what to select. Set by the grid. */
    var visible: List<Video> = emptyList()
    /** The toolbar's actions button sets this; the grid that owns the sheet opens it. */
    var actionsRequested by mutableStateOf(false)
    val active: Boolean get() = ids.isNotEmpty()
    fun toggle(id: Long) { ids = if (id in ids) ids - id else ids + id }
    fun clear() { ids = emptySet() }
    fun selectAll(all: List<Video>) { ids = all.map { it.id }.toSet() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoGrid(
    videos: List<Video>, columns: Int, settings: Settings,
    actions: VideoActions, selection: SelectionState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playlists by actions.playlists.playlists.collectAsStateWithLifecycle()
    var optionsFor by remember { mutableStateOf<Video?>(null) }
    var renameFor by remember { mutableStateOf<Video?>(null) }
    var deleteList by remember { mutableStateOf<List<Video>?>(null) }
    var detailsFor by remember { mutableStateOf<Video?>(null) }
    var addList by remember { mutableStateOf<List<Video>?>(null) }
    var batchOpen by remember { mutableStateOf(false) }
    var extracting by remember { mutableStateOf<String?>(null) }

    fun play(v: Video) = actions.onPlay(v.toPlayItem(), videos.map { it.toPlayItem() })
    fun selected(): List<Video> = videos.filter { it.id in selection.ids }
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_SHORT).show()
    fun extractAudio(list: List<Video>) {
        scope.launch {
            var ok = 0
            list.forEachIndexed { i, v ->
                extracting = "${i + 1} of ${list.size}: ${v.title}"
                if (AudioExtractor.extract(context, v.uri, v.title.substringBeforeLast('.')) != null) ok++
            }
            extracting = null; selection.clear()
            toast(if (ok > 0) "$ok audio file(s) saved to Music" else "No audio track could be extracted")
        }
    }

    // The selection tools (close, count, select all, actions) live in the main toolbar, see Header in AppRoot.
    androidx.compose.runtime.SideEffect { selection.visible = videos }
    androidx.compose.runtime.LaunchedEffect(selection.actionsRequested) {
        if (selection.actionsRequested) { selection.actionsRequested = false; if (selection.active) batchOpen = true }
    }

    Column(Modifier.fillMaxSize()) {
        val gridState = com.example.ui.common.rememberTrackedGridState()
        // Pictures of the cards just outside the screen are loaded ahead of time (no empty cards while scrolling)
        val density = androidx.compose.ui.platform.LocalDensity.current.density
        val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
        val thumbPx = if (columns == 1) (132 * density).toInt() else (((screenWidthDp - 24 - 10 * (columns - 1)) / columns - 8) * density).toInt()
        com.example.ui.common.PrefetchThumbs(gridState, videos.size, { i -> videos.getOrNull(i)?.uri }, thumbPx.coerceAtLeast(96))
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns), modifier = Modifier.fillMaxSize(), state = gridState,
            contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, com.example.ui.common.LocalBottomPad.current),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(videos, key = { it.id }, contentType = { "video" }) { v ->
                VideoItem(
                    v, columns, v.id in selection.ids, selection.active,
                    onClick = { if (selection.active) selection.toggle(v.id) else play(v) },
                    onLongClick = { vibrate(context, settings.vibration); selection.toggle(v.id) },
                    onMore = { optionsFor = v },
                )
            }
        }
    }

    optionsFor?.let { v ->
        VideoOptionsSheet(
            v, { optionsFor = null }, onPlay = { play(v) }, onRename = { renameFor = v },
            onHide = { actions.lib.hide(listOf(v)) { ok -> if (!ok) toast("Could not hide this video") } },
            onDelete = { deleteList = listOf(v) }, onShare = { shareVideos(context, listOf(v)) },
            onDetails = { detailsFor = v }, onAddToPlaylist = { addList = listOf(v) }, onExtractAudio = { extractAudio(listOf(v)) },
        )
    }
    renameFor?.let { v -> TextInputDialog("Rename video", v.title.substringBeforeLast('.'), confirm = "Rename", onConfirm = { actions.lib.rename(v, it) { ok -> if (!ok) toast("Could not rename") } }, onDismiss = { renameFor = null }) }
    detailsFor?.let { VideoDetailsDialog(it) { detailsFor = null } }
    deleteList?.let { list ->
        ConfirmDialog("Delete", if (list.size == 1) "Delete \"${list[0].title}\" permanently?" else "Delete ${list.size} videos permanently?", "Delete",
            onConfirm = { actions.lib.delete(list) { ok -> selection.clear(); if (ok) com.example.ui.common.DeleteFeedback.play(context, settings) else toast("Some files could not be deleted. Grant All Storage Access.") } },
            onDismiss = { deleteList = null }, hold = true)
    }
    addList?.let { list ->
        AddToPlaylistDialog(playlists, onPick = { actions.playlists.addVideos(it, list); selection.clear(); toast("Added to playlist") },
            onCreate = { name -> actions.playlists.create(name, list) { selection.clear(); toast("Playlist created") } }, onDismiss = { addList = null })
    }
    if (batchOpen) BatchActionSheet(
        selection.ids.size, { batchOpen = false },
        onHide = { actions.lib.hide(selected()) { selection.clear() } },
        onDelete = { deleteList = selected() },
        onExtractAudio = { extractAudio(selected()) },
        onAddToPlaylist = { addList = selected() },
        onShare = { shareVideos(context, selected()); selection.clear() },
    )
    extracting?.let { ProgressDialog("Extracting Audio Tracks", it) }
}

/**
 * One video in the list or grid. Kept light on purpose: one rounded clip so the press highlight follows the corner radius,
 * and the selection tint is drawn only while an item is selected. This is what keeps scrolling smooth on slow phones.
 */
@Composable
private fun VideoItem(v: Video, columns: Int, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, onMore: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val surface = MaterialTheme.colorScheme.surfaceVariant
    val base = Modifier.combinedClickableCompat(onClick, onLongClick, MaterialTheme.shapes.medium) // rounded press highlight, follows Corner radius
    // Resume position lives in its own state map: only this row redraws when this video's position changes, the list is untouched.
    val progressStore = LocalContext.current.graph.repository.progress
    val isNew = com.example.ui.common.LocalNewInfo.current.isNew(v)
    val resumeFraction = if (v.durationMs > 0) ((progressStore.resume[v.uri] ?: 0L).toFloat() / v.durationMs).coerceIn(0f, 1f) else 0f
    if (columns == 1) {
        Row(
            (if (selected) base.background(tint, MaterialTheme.shapes.medium) else base).fillMaxWidth().padding(6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.width(132.dp).aspectRatio(16f / 9f).clip(shape).background(surface)) {
                Thumb(v.uri, Modifier.fillMaxSize())
                Badge(v.durationText, Modifier.align(Alignment.BottomEnd))
                if (resumeFraction > 0f) LinearProgressIndicator(progress = { resumeFraction }, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp))
                if (selected) Icon(Icons.Rounded.CheckCircle, null, Modifier.align(Alignment.TopStart).padding(4.dp).size(22.dp), tint = MaterialTheme.colorScheme.primary)
                else if (isNew) com.example.ui.common.NewDot(Modifier.align(Alignment.TopStart).padding(6.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(v.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                Text("${v.sizeText}  ·  ${v.tagText}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!selecting) MoreButton(onMore, Modifier.size(40.dp), MaterialTheme.colorScheme.onSurface)
        }
    } else {
        Column((if (selected) base.background(tint, MaterialTheme.shapes.medium) else base).padding(4.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).background(surface)) {
                Thumb(v.uri, Modifier.fillMaxSize())
                Badge(v.durationText, Modifier.align(Alignment.BottomEnd))
                if (resumeFraction > 0f) LinearProgressIndicator(progress = { resumeFraction }, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp))
                if (selected) Icon(Icons.Rounded.CheckCircle, null, Modifier.align(Alignment.TopStart).padding(4.dp).size(20.dp), tint = MaterialTheme.colorScheme.primary)
                else if (isNew) com.example.ui.common.NewDot(Modifier.align(Alignment.TopStart).padding(6.dp))
                if (!selecting) MoreButton(onMore, Modifier.align(Alignment.TopEnd).size(32.dp), Color.White)
            }
            Text(v.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, start = 2.dp))
            Text(v.sizeText, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp))
        }
    }
}

/**
 * The "..." button of a card. A plain clickable box instead of IconButton: one card has one of these, and a list shows
 * dozens at once, so the lighter node (no extra surface, size rules or clipping) adds up while scrolling.
 */
@Composable
private fun MoreButton(onClick: () -> Unit, modifier: Modifier, tint: Color) {
    // clip first: the press highlight is round, not a square box
    Box(modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MoreVert, "Options", tint = tint) }
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Color.White, fontSize = 10.sp, modifier = modifier.padding(4.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xB3000000)).padding(horizontal = 5.dp, vertical = 1.dp))
}
