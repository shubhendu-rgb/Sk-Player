package com.example.ui.folders

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import com.example.ui.common.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.example.ui.common.GlassSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.Folder
import com.example.core.Video
import androidx.compose.ui.graphics.Color
import com.example.core.PlayItem
import com.example.core.SuggestedStream
import com.example.core.db.PlaylistItem
import com.example.core.db.PlaylistKind
import com.example.core.db.PlaylistSummary
import com.example.core.formatDuration
import com.example.core.formatSize
import com.example.core.section.SuggestedChannels
import com.example.core.settings.FolderVideoSort
import com.example.core.settings.Settings
import com.example.ui.common.ActionRow
import com.example.ui.common.ConfirmDialog
import com.example.ui.common.EmptyState
import com.example.ui.common.InfoDialog
import com.example.ui.common.TextInputDialog
import com.example.ui.common.Thumb
import com.example.ui.common.Tile
import com.example.ui.local.AddToPlaylistDialog
import com.example.ui.local.Badge
import com.example.ui.local.SelectionState
import com.example.ui.local.VideoActions
import com.example.ui.local.VideoGrid

enum class FoldersPage(val label: String) { FOLDERS("Folders"), PLAYLISTS("Playlists"), NETWORK("Network") }

/** Where the user is inside the Folders tab. Owned by the main screen so the Back button can step out of it. */
@androidx.compose.runtime.Stable
class FoldersNav(page: FoldersPage = FoldersPage.FOLDERS, openPath: String? = null) {
    var page by mutableStateOf(page)
    var openPath by mutableStateOf(openPath)

    companion object {
        val Saver = androidx.compose.runtime.saveable.listSaver<FoldersNav, Any?>(
            save = { listOf(it.page.name, it.openPath) },
            restore = { FoldersNav(FoldersPage.valueOf(it[0] as String), it[1] as String?) },
        )
    }
}

@Composable
fun FoldersTab(actions: VideoActions, settings: Settings, selection: SelectionState, nav: FoldersNav, query: String = "") {
    val page = nav.page
    Column(Modifier.fillMaxSize()) {
        // only the selected page is composed, so the other two cost nothing
        when (page) {
            FoldersPage.FOLDERS -> FolderPage(actions, settings, selection, nav, query)
            FoldersPage.PLAYLISTS -> PlaylistPage(actions)
            FoldersPage.NETWORK -> NetworkPage(actions)
        }
    }
}

// ---------------- folders ----------------

/** The virtual "Favourites" folder: videos marked with the heart. It sits at the top of the folder list like any other folder. */
const val FAV_PATH = "__favorites__"

@Composable
private fun FolderPage(actions: VideoActions, settings: Settings, selection: SelectionState, nav: FoldersNav, query: String) {
    val folders by actions.lib.folders.collectAsStateWithLifecycle()
    val favUris by actions.lib.favorites.collectAsStateWithLifecycle()
    var rearrange by remember { mutableStateOf(false) }
    val q = query.trim()

    // favourite videos in the order they were hearted (newest first), taken from the folders already in memory
    val favVideos = remember(folders, favUris) {
        val byUri = HashMap<String, Video>()
        folders.forEach { f -> f.videos.forEach { byUri[it.uri] = it } }
        favUris.mapNotNull { byUri[it] }
    }
    val open: Folder? =
        if (nav.openPath == FAV_PATH) Folder(FAV_PATH, "Favourites", favVideos, favVideos.sumOf { it.sizeBytes })
        else folders.firstOrNull { it.path == nav.openPath }

    if (open != null) { FolderDetail(open, actions, settings, selection, q); return }

    val shown = remember(folders, q) {
        if (q.isEmpty()) folders else folders.filter { f -> f.name.contains(q, true) || f.videos.any { it.title.contains(q, true) } }
    }
    val showFav = q.isEmpty() || "favourites".contains(q, true)
    if (folders.isEmpty() && favVideos.isEmpty()) { EmptyState(Icons.Rounded.Folder, "No folders yet", "Folders with videos will appear here."); return }
    if (shown.isEmpty() && !showFav) { EmptyState(Icons.Rounded.Folder, "No matches", "No folder or video name contains \"$q\"."); return }

    fun move(from: Int, to: Int) {
        if (to !in folders.indices) return
        val list = folders.map { it.path }.toMutableList()
        list.add(to, list.removeAt(from))
        actions.lib.setFolderOrder(list)
    }

    val newInfo = com.example.ui.common.LocalNewInfo.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${folders.size} folders", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (q.isEmpty()) TextButton({ rearrange = !rearrange }) { Icon(Icons.Rounded.SwapVert, null); Text(if (rearrange) "Done" else "Rearrange") }
        }
        LazyColumn(state = com.example.ui.common.rememberTrackedListState(), contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, com.example.ui.common.LocalBottomPad.current), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showFav) item(key = FAV_PATH) {
                Tile(Modifier.fillMaxWidth(), onClick = { if (!rearrange) nav.openPath = FAV_PATH }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.Favorite, null, Modifier.size(36.dp), tint = Color(0xFFFF5C7A))
                        Column(Modifier.weight(1f)) {
                            Text("Favourites", fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("${favVideos.size} videos  ·  ${formatSize(favVideos.sumOf { it.sizeBytes })}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            itemsIndexed(shown, key = { _, f -> f.path }) { i, f ->
                val hasNew = remember(f, newInfo) { f.videos.any { newInfo.isNew(it) } }
                Tile(Modifier.fillMaxWidth(), onClick = { if (!rearrange) nav.openPath = f.path }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box {
                            Icon(Icons.Rounded.Folder, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                            if (hasNew) com.example.ui.common.NewDot(Modifier.align(Alignment.TopEnd))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(f.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${f.videos.size} videos  ·  ${formatSize(f.totalBytes)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (rearrange) {
                            IconButton({ move(i, i - 1) }, enabled = i > 0) { Icon(Icons.Rounded.ArrowUpward, "Move up") }
                            IconButton({ move(i, i + 1) }, enabled = i < folders.lastIndex) { Icon(Icons.Rounded.ArrowDownward, "Move down") }
                        }
                    }
                }
            }
        }
    }
}

/** The inside of a folder. Its back arrow, name and sort button are in the main toolbar (see GlassHeader in AppRoot). */
@Composable
private fun FolderDetail(folder: Folder, actions: VideoActions, settings: Settings, selection: SelectionState, query: String) {
    val isFav = folder.path == FAV_PATH
    val sorted = remember(folder, settings.folderSort, query) {
        val base = if (isFav) folder.videos else actions.lib.sortInFolder(folder.videos, settings.folderSort)
        if (query.isEmpty()) base else base.filter { it.title.contains(query, true) }
    }
    when {
        sorted.isEmpty() && isFav && query.isEmpty() -> EmptyState(Icons.Rounded.Favorite, "No favourites yet", "Tap the heart in the player to keep a video here.")
        sorted.isEmpty() -> EmptyState(Icons.Rounded.Folder, "No matches", "No video in this folder matches your search.")
        else -> VideoGrid(sorted, settings.gridSize.coerceIn(1, 3), settings, actions, selection)
    }
}

/** Sort choices for the videos inside a folder. Opens from the toolbar's sort button. */
@Composable
fun FolderSortSheet(current: FolderVideoSort, onPick: (FolderVideoSort) -> Unit, onDismiss: () -> Unit) {
    GlassSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
            Text("Sort videos by", Modifier.padding(12.dp), fontWeight = FontWeight.SemiBold)
            FolderVideoSort.entries.forEach { s ->
                ActionRow(if (current == s) Icons.Rounded.Check else Icons.Rounded.Sort, when (s) { FolderVideoSort.DATE -> "Date (newest first)"; FolderVideoSort.TITLE -> "Title (A to Z)"; FolderVideoSort.SIZE -> "Size (largest first)" }) { onPick(s); onDismiss() }
            }
        }
    }
}

// ---------------- playlists ----------------

@Composable
private fun PlaylistPage(actions: VideoActions) {
    val vm = actions.playlists
    val lists by vm.playlists.collectAsStateWithLifecycle()
    val openId by vm.openPlaylist.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<PlaylistSummary?>(null) }
    var detecting by remember { mutableStateOf(false) }

    val open = lists.firstOrNull { it.id == openId }
    if (open != null) { PlaylistDetail(open, actions) { vm.open(null) }; return }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ creating = true }) { Icon(Icons.Rounded.Add, null); Text("New List") }
            FilledTonalButton({
                detecting = true
                vm.autoDetectSeries(actions.lib.videos.value) { n -> detecting = false; Toast.makeText(context, if (n > 0) "Found $n new series" else "No new series found", Toast.LENGTH_SHORT).show() }
            }, enabled = !detecting) { Icon(Icons.Rounded.AutoAwesome, null); Text(if (detecting) "Scanning..." else "Auto Detect Series") }
        }
        Text("My Playlists", Modifier.padding(12.dp), fontWeight = FontWeight.SemiBold)
        LazyColumn(state = com.example.ui.common.rememberTrackedListState(), contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, com.example.ui.common.LocalBottomPad.current), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(lists, key = { it.id }) { p ->
                Tile(Modifier.fillMaxWidth(), onClick = { vm.open(p.id) }) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(64.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surface)) {
                            when {
                                p.coverUri == null -> Icon(Icons.Rounded.PlaylistPlay, null, Modifier.align(Alignment.Center), tint = MaterialTheme.colorScheme.primary)
                                p.coverUri.startsWith("content") -> Thumb(p.coverUri, Modifier.fillMaxSize())
                                else -> Icon(Icons.Rounded.LiveTv, null, Modifier.align(Alignment.Center), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("${p.itemCount} items" + if (p.note.isNotEmpty()) "  ·  ${p.note}" else "", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        IconButton({ deleting = p }) { Icon(Icons.Rounded.Delete, "Delete playlist") }
                    }
                }
            }
        }
    }
    if (creating) TextInputDialog("New List", hint = "Playlist name", confirm = "Create", onConfirm = { vm.create(it) }, onDismiss = { creating = false })
    deleting?.let { p -> ConfirmDialog("Delete playlist", "Delete \"${p.name}\"? Your videos are not deleted.", "Delete", { vm.delete(p.id) }, { deleting = null }) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistDetail(p: PlaylistSummary, actions: VideoActions, back: () -> Unit) {
    val vm = actions.playlists
    val items by vm.items.collectAsStateWithLifecycle()
    val lists by vm.playlists.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menuFor by remember { mutableStateOf<Pair<Int, PlaylistItem>?>(null) }
    var infoFor by remember { mutableStateOf<PlaylistItem?>(null) }
    var addFor by remember { mutableStateOf<PlaylistItem?>(null) }
    var rearrangeFor by remember { mutableStateOf<Pair<Int, PlaylistItem>?>(null) }
    val queue = remember(items) { vm.toPlayItems(items) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(Icons.Rounded.ArrowBack, "Back to playlists") }
            Text(p.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (items.isNotEmpty()) FilledIconButton({ actions.onPlay(queue.first(), queue) }, Modifier.padding(end = 8.dp)) { Icon(Icons.Rounded.PlayArrow, "Play all episodes") }
        }
        if (items.isEmpty()) { EmptyState(Icons.Rounded.PlaylistPlay, "This playlist is empty", "Add videos from the Local tab or channels from Network."); return }
        LazyColumn(state = com.example.ui.common.rememberTrackedListState(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, com.example.ui.common.LocalBottomPad.current), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(items, key = { _, it -> it.id }) { i, it ->
                Tile(Modifier.fillMaxWidth(), onClick = { actions.onPlay(queue[i], queue) }) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(width = 96.dp, height = 54.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surface)) {
                            when {
                                it.isLive && !it.logo.isNullOrEmpty() -> AsyncImage(it.logo, null, Modifier.fillMaxSize().padding(6.dp))
                                it.isLive -> Icon(Icons.Rounded.LiveTv, null, Modifier.align(Alignment.Center))
                                else -> Thumb(it.uri, Modifier.fillMaxSize())
                            }
                            if (it.isLive) Badge("LIVE", Modifier.align(Alignment.BottomEnd)) else if (it.durationMs > 0) Badge(formatDuration(it.durationMs), Modifier.align(Alignment.BottomEnd))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(it.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                            Text("${i + 1}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton({ menuFor = i to it }) { Icon(Icons.Rounded.MoreVert, "Options") }
                    }
                }
            }
        }
    }

    menuFor?.let { (i, item) ->
        GlassSheet({ menuFor = null }) {
            Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
                Text(item.title, Modifier.padding(12.dp), maxLines = 1)
                ActionRow(Icons.Rounded.PlayArrow, "Play Video") { menuFor = null; actions.onPlay(queue[i], queue) }
                ActionRow(Icons.Rounded.Info, if (item.isLive) "Channel Info" else "Video Details & Info") { menuFor = null; infoFor = item }
                ActionRow(Icons.Rounded.PlaylistAdd, "Add to another Playlist") { menuFor = null; addFor = item }
                ActionRow(Icons.Rounded.SwapVert, "Rearrange Position") { menuFor = null; rearrangeFor = i to item }
                ActionRow(Icons.Rounded.Share, "Share Video") {
                    menuFor = null
                    val send = Intent(Intent.ACTION_SEND)
                    if (item.isLive || item.uri.startsWith("http")) { send.type = "text/plain"; send.putExtra(Intent.EXTRA_TEXT, item.uri) }
                    else { send.type = "video/*"; send.putExtra(Intent.EXTRA_STREAM, Uri.parse(item.uri)); send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    context.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                ActionRow(Icons.Rounded.Delete, "Remove from this Playlist") { menuFor = null; vm.remove(p.id, item.id) }
            }
        }
    }
    infoFor?.let { item ->
        InfoDialog(if (item.isLive) "Channel Info" else "Video Details",
            listOfNotNull("Name" to item.title, (if (item.isLive) "Stream address" else "Location") to item.uri,
                if (item.isLive) "Type" to "Live stream" else "Duration" to formatDuration(item.durationMs),
                if (!item.isLive && item.sizeBytes > 0) "Size" to formatSize(item.sizeBytes) else null)) { infoFor = null }
    }
    addFor?.let { item -> AddToPlaylistDialog(lists.filter { it.id != p.id }, { vm.copyItem(it, item) }, { name -> vm.create(name) { id -> vm.copyItem(id, item) } }) { addFor = null } }
    rearrangeFor?.let { (i, item) ->
        GlassSheet({ rearrangeFor = null }) {
            Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
                Text("Rearrange: ${item.title}", Modifier.padding(12.dp), maxLines = 1)
                ActionRow(Icons.Rounded.VerticalAlignTop, "Move to Top") { rearrangeFor = null; vm.move(p.id, i, 0) }
                ActionRow(Icons.Rounded.ArrowUpward, "Move Up") { rearrangeFor = null; vm.move(p.id, i, i - 1) }
                ActionRow(Icons.Rounded.ArrowDownward, "Move Down") { rearrangeFor = null; vm.move(p.id, i, i + 1) }
                ActionRow(Icons.Rounded.VerticalAlignBottom, "Move to Bottom") { rearrangeFor = null; vm.move(p.id, i, items.lastIndex) }
            }
        }
    }
}

// ---------------- network streams ----------------

@Composable
private fun NetworkPage(actions: VideoActions) {
    val vm = actions.playlists
    val recent by vm.recentStreams.collectAsStateWithLifecycle()
    val lists by vm.playlists.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var addFor by remember { mutableStateOf<SuggestedStream?>(null) }
    var confirmClearStreams by remember { mutableStateOf(false) }

    fun play(s: SuggestedStream) {
        vm.rememberStream(s.name, s.url, s.logo)
        val yt = com.example.core.youtube.YoutubeResolver.isYoutubeUrl(s.url)
        val item = PlayItem("s${s.url}", s.name, s.url, isLive = !yt, logo = s.logo.ifEmpty { null })
        actions.onPlay(item, listOf(item)) // YouTube videos (not live) resume by default
    }
    fun valid(u: String) = u.startsWith("http://") || u.startsWith("https://") || u.startsWith("rtsp://")

    LazyColumn(state = com.example.ui.common.rememberTrackedListState(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, com.example.ui.common.LocalBottomPad.current), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Add Stream", fontWeight = FontWeight.SemiBold)
            Text("Paste a link that starts with http, https or rtsp. YouTube links work too.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            com.example.ui.common.PlainField(name, { name = it }, "Name (optional)", Modifier.padding(top = 8.dp))
            com.example.ui.common.PlainField(url, { url = it }, "Stream URL", Modifier.padding(top = 8.dp))
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({
                    if (valid(url.trim())) play(SuggestedStream(name.ifBlank { url.trim() }, url.trim()))
                    else Toast.makeText(context, "Enter a valid http, https or rtsp link", Toast.LENGTH_SHORT).show()
                }) { Icon(Icons.Rounded.Wifi, null); Text("Play") }
                FilledTonalButton({
                    if (valid(url.trim())) { addFor = SuggestedStream(name.ifBlank { url.trim() }, url.trim()) }
                    else Toast.makeText(context, "Enter a valid http, https or rtsp link", Toast.LENGTH_SHORT).show()
                }) { Icon(Icons.Rounded.PlaylistAdd, null); Text("Add to playlist") }
            }
        }
        if (recent.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent Streams", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    TextButton({ confirmClearStreams = true }) { Text("Clear") }
                }
            }
            items(recent, key = { "r" + it.url }) { s -> StreamRow(s.name, s.url, s.logo, { play(SuggestedStream(s.name, s.url, s.logo)) }, { addFor = SuggestedStream(s.name, s.url, s.logo) }) }
        }
        item { Text("Suggested Channels", Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold) }
        items(SuggestedChannels, key = { "s" + it.url }) { s -> StreamRow(s.name, s.url, s.logo, { play(s) }, { addFor = s }) }
    }
    addFor?.let { s -> AddToPlaylistDialog(lists, { vm.addStream(it, s) }, { n -> vm.create(n) { id -> vm.addStream(id, s) } }) { addFor = null } }
    if (confirmClearStreams) ConfirmDialog("Clear Recent Streams", "Remove all recent streams from this list? Suggested channels and your playlists are not affected.", "Clear", { vm.clearRecentStreams() }, { confirmClearStreams = false })
}

@Composable
private fun StreamRow(name: String, url: String, logo: String, onPlay: () -> Unit, onAdd: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), onClick = onPlay) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surface)) {
                if (logo.isNotEmpty()) AsyncImage(logo, null, Modifier.fillMaxSize().padding(4.dp)) else Icon(Icons.Rounded.LiveTv, null, Modifier.align(Alignment.Center))
            }
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(url, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onAdd) { Icon(Icons.Rounded.PlaylistAdd, "Add to playlist") }
        }
    }
}
