package com.example.ui.folders

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import com.example.core.db.SavedLink
import com.example.core.network.Channel
import com.example.core.network.ChannelUrls
import com.example.core.network.toPlayItem
import com.example.core.section.PlaylistViewModel
import com.example.ui.common.PlainField
import com.example.ui.common.combinedClickableCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.LaunchedEffect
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
    val onlineFavs by actions.lib.onlineFavorites.collectAsStateWithLifecycle()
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

    if (open != null) { FolderDetail(open, actions, settings, selection, q, if (open.path == FAV_PATH) onlineFavs else emptyList()); return }

    val shown = remember(folders, q) {
        if (q.isEmpty()) folders else folders.filter { f -> f.name.contains(q, true) || f.videos.any { it.title.contains(q, true) } }
    }
    val showFav = q.isEmpty() || "favourites".contains(q, true)
    if (folders.isEmpty() && favVideos.isEmpty() && onlineFavs.isEmpty()) { EmptyState(Icons.Rounded.Folder, "No folders yet", "Folders with videos will appear here."); return }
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
                            Text("${favVideos.size + onlineFavs.size} videos  ·  ${formatSize(favVideos.sumOf { it.sizeBytes })}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun FolderDetail(folder: Folder, actions: VideoActions, settings: Settings, selection: SelectionState, query: String, online: List<com.example.core.db.FavoriteVideo> = emptyList()) {
    val isFav = folder.path == FAV_PATH
    val sorted = remember(folder, settings.folderSort, query) {
        val base = if (isFav) folder.videos else actions.lib.sortInFolder(folder.videos, settings.folderSort)
        if (query.isEmpty()) base else base.filter { it.title.contains(query, true) }
    }
    val onlineShown = remember(online, query) { if (query.isEmpty()) online else online.filter { it.title.contains(query, true) } }
    when {
        // favourites of YouTube / web videos live next to the files on the phone: two tabs, so file actions never touch a web video
        isFav && online.isNotEmpty() -> {
            var showOnline by rememberSaveable { mutableStateOf(sorted.isEmpty()) }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!showOnline, { showOnline = false }, { Text("On this phone (${sorted.size})") })
                    FilterChip(showOnline, { showOnline = true }, { Text("Online (${onlineShown.size})") })
                }
                when {
                    showOnline && onlineShown.isEmpty() -> EmptyState(Icons.Rounded.Favorite, "No matches", "No online favourite matches your search.")
                    showOnline -> OnlineFavouriteList(onlineShown, actions)
                    sorted.isEmpty() -> EmptyState(Icons.Rounded.Favorite, "No favourites on this phone", "Tap the heart in the player to keep a video here.")
                    else -> VideoGrid(sorted, settings.gridSize.coerceIn(1, 3), settings, actions, selection)
                }
            }
        }
        sorted.isEmpty() && isFav && query.isEmpty() -> EmptyState(Icons.Rounded.Favorite, "No favourites yet", "Tap the heart in the player to keep a video here.")
        sorted.isEmpty() -> EmptyState(Icons.Rounded.Folder, "No matches", "No video in this folder matches your search.")
        else -> VideoGrid(sorted, settings.gridSize.coerceIn(1, 3), settings, actions, selection)
    }
}

/** Favourite YouTube and web videos: tap to play (the list is the queue), the heart removes one. */
@Composable
private fun OnlineFavouriteList(items: List<com.example.core.db.FavoriteVideo>, actions: VideoActions) {
    val queue = remember(items) { items.map { PlayItem("f${it.uri}", it.title.ifBlank { it.uri }, it.uri, it.durationMs) } }
    LazyColumn(
        state = com.example.ui.common.rememberTrackedListState(),
        contentPadding = PaddingValues(12.dp, 8.dp, 12.dp, com.example.ui.common.LocalBottomPad.current),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(items, key = { _, f -> f.uri }) { i, f ->
            val yt = remember(f.uri) { com.example.core.youtube.YoutubeResolver.isYoutubeUrl(f.uri) }
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { actions.onPlay(queue[i], queue) }.padding(6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.width(128.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    if (yt) Thumb(f.uri, Modifier.fillMaxSize()) else Icon(Icons.Rounded.LiveTv, null, Modifier.align(Alignment.Center))
                    if (f.durationMs > 0) Badge(formatDuration(f.durationMs), Modifier.align(Alignment.BottomEnd))
                }
                Column(Modifier.weight(1f)) {
                    Text(f.title.ifBlank { f.uri }, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                    Text(if (yt) "YouTube" else "Web video", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton({ actions.lib.setFavorite(f.uri, false) }) { Icon(Icons.Rounded.Favorite, "Remove from favourites", tint = Color(0xFFFF5C7A)) }
            }
        }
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
    deleting?.let { p -> ConfirmDialog("Delete playlist", "Delete \"${p.name}\"? Your videos are not deleted.", "Delete", { vm.delete(p.id) }, { deleting = null }, hold = true) }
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

// ---------------- network: add a link, open IPTV playlists, saved channels ----------------

@Composable
private fun NetworkPage(actions: VideoActions) {
    val open by actions.playlists.openList.collectAsStateWithLifecycle()
    val o = open
    // An open channel list stays open while a channel plays (it lives in the view model), so Back from the player returns to it.
    if (o != null) ChannelBrowser(o, actions) else NetworkHome(actions)
}

@Composable
private fun NetworkHome(actions: VideoActions) {
    val vm = actions.playlists
    val recent by vm.recentStreams.collectAsStateWithLifecycle()
    val saved by vm.savedLinks.collectAsStateWithLifecycle()
    val lists by vm.playlists.collectAsStateWithLifecycle()
    val loading by vm.linkLoading.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var addFor by remember { mutableStateOf<SuggestedStream?>(null) }
    var confirmClearStreams by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<SavedLink?>(null) }
    var renameFor by remember { mutableStateOf<SavedLink?>(null) }

    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_SHORT).show()
    fun valid(u: String) = u.startsWith("http://") || u.startsWith("https://") || u.startsWith("rtsp://")
    fun playDirect(n: String, u: String, logo: String = "") {
        vm.rememberStream(n, u, logo)
        val yt = com.example.core.youtube.YoutubeResolver.isYoutubeUrl(u)
        val item = PlayItem("s$u", n, u, isLive = !yt && ChannelUrls.isLive(u), logo = logo.ifEmpty { null })
        actions.onPlay(item, listOf(item)) // YouTube videos and video files (not live) resume by default
    }
    /** Like VLC's "Open network stream": a playlist link shows its channels, any other link plays. */
    fun open(n: String, u: String) {
        val link = u.trim()
        if (!valid(link)) { toast("Enter a valid http, https or rtsp link"); return }
        vm.openLink(n, link) { r ->
            when (r) {
                is PlaylistViewModel.LinkOutcome.ShowingList -> Unit
                is PlaylistViewModel.LinkOutcome.Play -> playDirect(r.name, r.url)
                is PlaylistViewModel.LinkOutcome.Error -> toast(r.message)
            }
        }
    }
    val savedUrls = remember(saved) { saved.map { it.url }.toHashSet() }
    val savedLists = remember(saved) { saved.filter { it.isList } }
    val savedChannels = remember(saved) { saved.filter { !it.isList } }

    LazyColumn(state = com.example.ui.common.rememberTrackedListState(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, com.example.ui.common.LocalBottomPad.current), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Open Network Link", fontWeight = FontWeight.SemiBold)
            Text(
                "Paste a stream link, or an IPTV playlist (.m3u / .m3u8 file, for example from GitHub) to see all its channels. YouTube links work too.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PlainField(name, { name = it }, "Name (optional)", Modifier.padding(top = 8.dp))
            PlainField(url, { url = it }, "Link (http, https or rtsp)", Modifier.padding(top = 8.dp))
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ open(name, url) }, enabled = !loading) { Icon(Icons.Rounded.Wifi, null); Text("Open") }
                FilledTonalButton({
                    val link = url.trim()
                    if (!valid(link)) toast("Enter a valid http, https or rtsp link")
                    else vm.saveLink(name, link) { _, msg -> toast(msg) }
                }, enabled = !loading) { Icon(Icons.Rounded.BookmarkBorder, null); Text("Save") }
            }
            if (loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp))
                Text("Checking the link...", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (savedLists.isNotEmpty()) {
            item { Text("Saved Playlists", Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold) }
            items(savedLists, key = { "l" + it.url }) { l ->
                StreamRow(l.name, if (l.count > 0) "${l.count} channels" else l.url, l.logo, isList = true, onClick = { vm.showList(l.name, l.url) }) {
                    IconButton({ menuFor = l }) { Icon(Icons.Rounded.MoreVert, "Options") }
                }
            }
        }
        if (savedChannels.isNotEmpty()) {
            item { Text("Saved Channels", Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold) }
            items(savedChannels, key = { "c" + it.url }) { c ->
                StreamRow(c.name, c.url, c.logo, isList = false, onClick = { playDirect(c.name, c.url, c.logo) }) {
                    IconButton({ menuFor = c }) { Icon(Icons.Rounded.MoreVert, "Options") }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    TextButton({ confirmClearStreams = true }) { Text("Clear") }
                }
            }
            items(recent, key = { "r" + it.url }) { s ->
                StreamRow(s.name, s.url, s.logo, isList = false, onClick = { open(s.name, s.url) }) {
                    val isSaved = s.url in savedUrls
                    IconButton({ if (isSaved) vm.removeLink(s.url) else vm.saveStream(s.name, s.url, s.logo) }) {
                        Icon(if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, if (isSaved) "Remove from saved" else "Save", tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton({ addFor = SuggestedStream(s.name, s.url, s.logo) }) { Icon(Icons.Rounded.PlaylistAdd, "Add to playlist") }
                }
            }
        }
        if (saved.isEmpty() && recent.isEmpty()) {
            item {
                Text(
                    "Nothing here yet. Open a link above, then tap the bookmark on a playlist or channel to keep it in Saved for next time.",
                    Modifier.padding(top = 16.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    addFor?.let { s -> AddToPlaylistDialog(lists, { vm.addStream(it, s) }, { n -> vm.create(n) { id -> vm.addStream(id, s) } }) { addFor = null } }
    if (confirmClearStreams) ConfirmDialog("Clear Recent", "Remove everything from the Recent list? Your saved playlists, saved channels and playlists are not affected.", "Clear", { vm.clearRecentStreams() }, { confirmClearStreams = false })
    menuFor?.let { l ->
        GlassSheet({ menuFor = null }) {
            Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
                Text(l.name, Modifier.padding(12.dp), maxLines = 1)
                ActionRow(Icons.Rounded.Edit, "Rename") { menuFor = null; renameFor = l }
                if (l.isList) ActionRow(Icons.Rounded.Refresh, "Update channels") { menuFor = null; vm.showList(l.name, l.url, refresh = true) }
                ActionRow(Icons.Rounded.Delete, "Remove from Saved") { menuFor = null; vm.removeLink(l.url) }
            }
        }
    }
    renameFor?.let { l -> TextInputDialog("Rename", l.name, confirm = "Rename", onConfirm = { vm.renameLink(l.url, it) }, onDismiss = { renameFor = null }) }
}

@Composable
private fun StreamRow(name: String, sub: String, logo: String, isList: Boolean, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    Tile(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surface)) {
                if (logo.isNotEmpty()) AsyncImage(logo, null, Modifier.fillMaxSize().padding(4.dp))
                else Icon(if (isList) Icons.Rounded.PlaylistPlay else Icons.Rounded.LiveTv, null, Modifier.align(Alignment.Center))
            }
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing()
        }
    }
}

/**
 * All channels of an opened IPTV playlist, like VLC's playlist view: search, group chips, tap to play.
 * The list that is on screen becomes the queue, so Next / Previous in the player switch channels.
 */
@Composable
private fun ChannelBrowser(list: PlaylistViewModel.OpenList, actions: VideoActions) {
    val vm = actions.playlists
    val saved by vm.savedLinks.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    var query by rememberSaveable(list.url) { mutableStateOf("") }
    var group by rememberSaveable(list.url) { mutableStateOf<String?>(null) }
    var addFor by remember { mutableStateOf<Channel?>(null) }
    val q = query.trim().lowercase()
    val shown = remember(list.channels, group, q) {
        list.channels.filter { (group == null || it.group == group) && (q.isEmpty() || it.key.contains(q)) }
    }
    val savedUrls = remember(saved) { saved.filter { !it.isList }.map { it.url }.toHashSet() }
    val listSaved = remember(saved, list.url) { saved.any { it.isList && it.url == list.url } }
    val state = rememberLazyListState()
    LaunchedEffect(q, group) { state.scrollToItem(0) }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ vm.closeList() }) { Icon(Icons.Rounded.ArrowBack, "Back to Network") }
            Column(Modifier.weight(1f)) {
                Text(list.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        list.channels.isEmpty() -> if (list.loading) "Loading channels..." else ""
                        shown.size == list.channels.size -> "${list.channels.size} channels"
                        else -> "${shown.size} of ${list.channels.size} channels"
                    },
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton({ vm.toggleSavedList(list, listSaved) }) {
                Icon(if (listSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, if (listSaved) "Remove playlist from saved" else "Save playlist", tint = if (listSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
            IconButton({ vm.showList(list.name, list.url, refresh = true) }) { Icon(Icons.Rounded.Refresh, "Update channels") }
        }
        if (list.loading && list.channels.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (list.channels.isNotEmpty()) {
            PlainField(query, { query = it }, "Search channels", Modifier.padding(top = 4.dp))
            if (list.groups.size > 1) LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "g_all") { GroupChip("All", group == null) { group = null } }
                items(list.groups, key = { "g:" + it.first }) { (g, n) -> GroupChip("$g  $n", group == g) { group = if (group == g) null else g } }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                list.error != null && list.channels.isEmpty() ->
                    EmptyState(Icons.Rounded.Wifi, "Could not open this list", list.error, "Try again") { vm.showList(list.name, list.url, refresh = true) }
                list.channels.isEmpty() && list.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                shown.isEmpty() -> EmptyState(Icons.Rounded.LiveTv, "No channels found", "Nothing matches your search.")
                else -> LazyColumn(
                    state = state, modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = com.example.ui.common.LocalBottomPad.current),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(shown, key = { it.index }, contentType = { "channel" }) { ch ->
                        val isSaved = ch.url in savedUrls
                        ChannelRow(ch, isSaved, onPlay = { actions.onPlay(ch.toPlayItem(), shown.map { it.toPlayItem() }) },
                            onMenu = { addFor = ch }, onSave = { vm.toggleSavedChannel(ch, isSaved) })
                    }
                }
            }
        }
    }
    addFor?.let { c ->
        val s = SuggestedStream(c.name, c.url, c.logo)
        AddToPlaylistDialog(playlists, { vm.addStream(it, s) }, { n -> vm.create(n) { id -> vm.addStream(id, s) } }) { addFor = null }
    }
}

@Composable
private fun GroupChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text, fontSize = 13.sp, maxLines = 1,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clip(MaterialTheme.shapes.small)
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

/** One channel. Tap plays, long press offers "add to playlist", the bookmark saves it in the Network section. */
@Composable
private fun ChannelRow(ch: Channel, saved: Boolean, onPlay: () -> Unit, onMenu: () -> Unit, onSave: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickableCompat(onPlay, onMenu, MaterialTheme.shapes.medium).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(46.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant)) {
            if (ch.logo.isNotEmpty()) AsyncImage(ch.logo, null, Modifier.fillMaxSize().padding(4.dp))
            else Icon(Icons.Rounded.LiveTv, null, Modifier.align(Alignment.Center), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.weight(1f)) {
            Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
            if (ch.group.isNotEmpty()) Text(ch.group, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(onClick = onSave), contentAlignment = Alignment.Center) {
            Icon(
                if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, if (saved) "Remove from saved" else "Save channel",
                tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
