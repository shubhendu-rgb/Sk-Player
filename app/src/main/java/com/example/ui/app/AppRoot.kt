package com.example.ui.app

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.AppGraph
import com.example.R
import com.example.VmFactory
import com.example.core.Background
import com.example.core.PlayItem
import com.example.core.Repository
import com.example.core.Tab
import com.example.core.formatDuration
import com.example.core.playback.PlaybackViewModel
import com.example.core.youtube.YoutubeResolver
import com.example.core.section.HiddenViewModel
import com.example.core.section.LibraryViewModel
import com.example.core.section.PlaylistViewModel
import com.example.core.section.StatusViewModel
import com.example.player.PlayerScreen
import com.example.ui.about.UpdateDialog
import com.example.ui.about.UpdateInfo
import com.example.ui.about.checkForUpdate
import com.example.ui.common.AppBackground
import com.example.ui.common.LocalBottomPad
import com.example.ui.common.PlainField
import com.example.ui.history.HistoryScreen
import com.example.ui.folders.FoldersNav
import com.example.ui.folders.FoldersPage
import com.example.ui.folders.FoldersTab
import com.example.ui.hidden.HiddenScreen
import com.example.ui.local.LocalTab
import com.example.ui.local.SelectionState
import com.example.ui.local.VideoActions
import com.example.ui.permissions.rememberPermissionState
import com.example.ui.settings.SettingsDrawer
import com.example.ui.status.StatusTab
import com.example.ui.theme.SkTheme
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

@Composable
fun AppRoot(activity: FragmentActivity, graph: AppGraph, externalItem: PlayItem?, onExternalConsumed: () -> Unit) {
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    SkTheme(settings.theme, settings.fontUri, settings.cornerRadius) {
        val vmf = remember { VmFactory(graph) }
        val playback: PlaybackViewModel = viewModel(factory = vmf)
        val pb by playback.state.collectAsStateWithLifecycle()
        val holder = rememberSaveableStateHolder()

        LaunchedEffect(externalItem) { externalItem?.let { playback.play(it); onExternalConsumed() } }

        val current = pb.current
        if (current != null) {
            // The library screens are removed from composition while a video plays, so nothing behind it works.
            PlayerScreen(
                item = current, startMs = pb.startPositionMs, hasPrevious = pb.hasPrevious, hasNext = pb.hasNext,
                settingsStore = graph.settings,
                onPrevious = playback::previous, onNext = playback::next,
                onEnded = { playback.onEnded(graph.settings.current.autoPlayNext) },
                onProgress = playback::saveProgress, onClose = playback::stop,
            )
        } else {
            holder.SaveableStateProvider("main") { MainScreen(activity, graph, vmf, playback) }
        }
    }
}

@Composable
private fun MainScreen(activity: FragmentActivity, graph: AppGraph, vmf: VmFactory, playback: PlaybackViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val store = graph.settings

    val lib: LibraryViewModel = viewModel(factory = vmf)
    val playlists: PlaylistViewModel = viewModel(factory = vmf)
    val actions = remember(lib, playlists) { VideoActions(lib, playlists) { item, queue -> playback.play(item, queue) } }
    val selection = remember { SelectionState() }
    val foldersNav = rememberSaveable(saver = FoldersNav.Saver) { FoldersNav() }

    var tab by rememberSaveable { mutableStateOf(Tab.LOCAL) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var statusReload by remember { mutableIntStateOf(0) }
    var statusInfo by remember { mutableStateOf(false) }
    var streamDialog by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    val (perms, requestRuntime) = rememberPermissionState(onChanged = { lib.refresh(); statusReload++ })
    val drawer = rememberDrawerState(DrawerValue.Closed)

    LaunchedEffect(Unit) {
        // last stage: a network call, so it waits 15 s and never runs while a list scrolls
        val info = Background.heavy(startDelayMs = 15_000) { checkForUpdate(context) }
        if (info != null && info.version != store.current.dismissedUpdate) update = info
    }
    fun go(t: Tab) { if (t != tab) { selection.clear(); tab = t } }

    // Back steps out one level at a time: drawer, selection, folder or playlist, other tab. Only on the Local tab does it leave the app.
    val openPlaylistId by playlists.openPlaylist.collectAsStateWithLifecycle()
    val drawerOpen = drawer.currentValue == DrawerValue.Open
    BackHandler(enabled = !showHidden && !showHistory && (drawerOpen || selection.active || tab != Tab.LOCAL)) {
        when {
            drawerOpen -> scope.launch { drawer.close() }
            selection.active -> selection.clear()
            tab == Tab.FOLDERS && foldersNav.page == FoldersPage.FOLDERS && foldersNav.openPath != null -> foldersNav.openPath = null
            tab == Tab.FOLDERS && foldersNav.page == FoldersPage.PLAYLISTS && openPlaylistId != null -> playlists.open(null)
            tab == Tab.FOLDERS && foldersNav.page != FoldersPage.FOLDERS -> foldersNav.page = FoldersPage.FOLDERS
            else -> go(Tab.LOCAL)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.currentValue == DrawerValue.Open,
        drawerContent = {
            // composed only while the drawer is open or animating
            if (drawer.currentValue != DrawerValue.Closed || drawer.targetValue != DrawerValue.Closed) ModalDrawerSheet(
                drawerContainerColor = if (settings.uiBlur) MaterialTheme.colorScheme.surface.copy(alpha = 0.82f) else MaterialTheme.colorScheme.surface
            ) {
                SettingsDrawer(settings, store, graph.backup, activity, onClearHistory = lib::clearHistory)
            }
        },
    ) {
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .pointerInput(settings.swipeTabs, tab) {
                    if (!settings.swipeTabs) return@pointerInput
                    var total = 0f
                    detectHorizontalDragGestures(onDragStart = { total = 0f }, onDragEnd = {
                        val order = Tab.entries
                        val i = order.indexOf(tab)
                        if (total < -160f && i < order.lastIndex) go(order[i + 1]) else if (total > 160f && i > 0) go(order[i - 1])
                    }) { _, d -> total += d }
                }
                .twoFingerSwipeDown { showHidden = true }
        ) {
            AppBackground(settings)
            // Lists use the whole height and scroll behind the dock and the navigation bar. LocalBottomPad keeps the last item reachable.
            val bottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 92.dp
            Column(Modifier.fillMaxSize()) {
                Header(tab, settings.toolbarOffset,
                    onHistory = { showHistory = true },
                    onMenu = { scope.launch { drawer.open() } },
                    onStream = { streamDialog = true },
                    onRefresh = { statusReload++ }, onStatusInfo = { statusInfo = true })
                CompositionLocalProvider(LocalBottomPad provides (if (tab == Tab.FOLDERS) bottomPad + 52.dp else bottomPad)) { Box(Modifier.weight(1f)) {
                    // Only the visible tab is composed. Leaving a tab stops its flows and scans.
                    when (tab) {
                        Tab.LOCAL -> {
                            LocalTab(actions, settings, perms, requestRuntime, selection)
                            QuickResume(lib, playback, Modifier.align(Alignment.BottomEnd).padding(bottom = bottomPad - 12.dp))
                        }
                        Tab.FOLDERS -> FoldersTab(actions, settings, selection, foldersNav)
                        Tab.STATUSES -> {
                            val statusVm: StatusViewModel = viewModel(factory = vmf)
                            StatusTab(statusVm, settings, perms, requestRuntime, statusReload, statusInfo, { statusInfo = false },
                                onPickFolder = { u -> store.update { it.copy(statusFolderUri = u) } },
                                onPlayVideo = { playback.play(it, listOf(it), resume = false) })
                        }
                    }
                } }
            }
            // Dark fade behind the dock and the system navigation bar, so they stay readable over any content or wallpaper.
            val lightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
            val fadeHeight = bottomPad - 12.dp + (if (tab == Tab.FOLDERS) 52.dp else 0.dp)
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(fadeHeight).background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (lightTheme) 0.28f else 0.5f), Color.Black.copy(alpha = if (lightTheme) 0.55f else 0.85f)))
                )
            )
            Dock(tab, settings.transparentNav, ::go, Modifier.align(Alignment.BottomCenter))
            if (tab == Tab.FOLDERS) FoldersPill(foldersNav, settings.transparentNav, onChanged = { selection.clear() },
                Modifier.align(Alignment.BottomCenter).padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 70.dp))
        }
    }

    if (showHidden) {
        val hiddenVm: HiddenViewModel = viewModel(factory = vmf)
        LaunchedEffect(Unit) { hiddenVm.reload() }
        HiddenScreen(hiddenVm, settings, onPlay = { playback.play(it, listOf(it), resume = false) }, onClose = { showHidden = false })
    }
    if (showHistory) HistoryScreen(lib, settings, onPlay = { r ->
        val i = PlayItem("r${r.uri}", r.title, r.uri, r.durationMs)
        playback.play(i, listOf(i), resume = true)
    }, onClose = { showHistory = false })
    if (!settings.hiddenHintSeen && tab == Tab.LOCAL) AlertDialog(
        onDismissRequest = {}, title = { Text("Hidden videos") },
        text = { Text("Swipe down with two fingers to view hidden videos") },
        confirmButton = { TextButton({ store.update { it.copy(hiddenHintSeen = true) } }) { Text("Got it") } },
    )
    if (streamDialog) StreamDialog(onPlay = { name, url ->
        playlists.rememberStream(name, url)
        val yt = YoutubeResolver.isYoutubeUrl(url)   // a YouTube video is not a live channel: it has a seek bar and resumes
        val i = PlayItem("s$url", name, url, isLive = !yt)
        playback.play(i, listOf(i), resume = yt)
    }) { streamDialog = false }
    update?.let { info -> UpdateDialog(info, onLater = { store.update { it.copy(dismissedUpdate = info.version) } }) { update = null } }
}

@Composable
private fun Header(tab: Tab, offset: Int, onHistory: () -> Unit, onMenu: () -> Unit, onStream: () -> Unit, onRefresh: () -> Unit, onStatusInfo: () -> Unit) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = offset.dp, start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.sk_player_icon_1781932090269), null, Modifier.size(34.dp).clip(CircleShape))
        Text(
            when (tab) { Tab.LOCAL -> "Videos"; Tab.FOLDERS -> "Folders"; Tab.STATUSES -> "Statuses" },
            Modifier.weight(1f).padding(start = 12.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1
        )
        val btn = Modifier.size(42.dp)
        if (tab == Tab.STATUSES) {
            IconButton(onStatusInfo, btn) { Icon(Icons.Rounded.Info, "Status saver info") }
            IconButton(onRefresh, btn) { Icon(Icons.Rounded.Refresh, "Refresh statuses") }
        }
        IconButton(onHistory, btn) { Icon(Icons.Rounded.History, "History") }
        IconButton(onStream, btn) { Icon(Icons.Rounded.Wifi, "Open network stream") }
        IconButton(onMenu, btn) { Icon(Icons.Rounded.Menu, "Open navigation and settings") }
    }
}

/** The bottom pill: main tabs. */
@Composable
private fun Dock(tab: Tab, transparent: Boolean, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val items = listOf(Tab.LOCAL to ("Local" to Icons.Rounded.VideoLibrary), Tab.FOLDERS to ("Folders" to Icons.Rounded.Folder), Tab.STATUSES to ("Statuses" to Icons.Rounded.Photo))
    PillBar(
        labels = items.map { it.second.first }, icons = items.map { it.second.second },
        selected = items.indexOfFirst { it.first == tab }, showAllLabels = false, compact = false, transparent = transparent,
        onSelect = { onSelect(items[it].first) }, modifier = modifier.navigationBarsPadding(),
    )
}

/** Second pill for the Folders tab (Folders / Playlists / Network). It sits right above the main dock. */
@Composable
private fun FoldersPill(nav: FoldersNav, transparent: Boolean, onChanged: () -> Unit, modifier: Modifier) {
    val pages = FoldersPage.entries
    val icons = listOf(Icons.Rounded.Folder, Icons.Rounded.PlaylistPlay, Icons.Rounded.Wifi)
    PillBar(
        labels = pages.map { it.label }, icons = icons, selected = pages.indexOf(nav.page), showAllLabels = true, compact = true,
        transparent = transparent, onSelect = { nav.page = pages[it]; onChanged() }, modifier = modifier,
    )
}

/** One pill with several options. Each option shows an icon; the label is shown for every option or only the selected one. */
@Composable
private fun PillBar(
    labels: List<String>, icons: List<ImageVector>, selected: Int, showAllLabels: Boolean, compact: Boolean,
    transparent: Boolean, onSelect: (Int) -> Unit, modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier.fillMaxWidth().padding(horizontal = if (compact) 44.dp else 24.dp, vertical = if (compact) 4.dp else 8.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(if (transparent) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant)
            .padding(if (compact) 4.dp else 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Row(
                Modifier.weight(1f).clip(MaterialTheme.shapes.large)
                    .background(if (on) primary.copy(alpha = 0.2f) else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onSelect(i) }.padding(vertical = if (compact) 8.dp else 10.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icons[i], label, Modifier.size(if (compact) 20.dp else 24.dp), tint = if (on) primary else MaterialTheme.colorScheme.onSurfaceVariant)
                if (showAllLabels || on) Text(label, Modifier.padding(start = 5.dp), fontSize = if (compact) 12.sp else 13.sp, maxLines = 1, color = if (on) primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Jump back into the last video. Subscribes to the history only while the Local tab is shown. */
@Composable
private fun QuickResume(lib: LibraryViewModel, playback: PlaybackViewModel, modifier: Modifier) {
    val lastRecent by lib.lastRecent.collectAsStateWithLifecycle()
    var ask by remember { mutableStateOf(false) }
    val last = lastRecent ?: return
    val resumable = last.progressMs > 0 && last.durationMs > Repository.MIN_RESUME_DURATION_MS
    FloatingActionButton({ ask = true }, modifier.padding(end = 16.dp, bottom = 12.dp)) { Icon(Icons.Rounded.PlayArrow, "Quick resume") }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false }, title = { Text(last.title, maxLines = 2) },
        text = { Text(if (resumable) "You stopped at ${formatDuration(last.progressMs)}." else "Play this video again?") },
        confirmButton = {
            TextButton({
                ask = false
                val i = PlayItem("r${last.uri}", last.title, last.uri, last.durationMs)
                playback.play(i, listOf(i), resume = resumable)
            }) { Text(if (resumable) "Resume" else "Play") }
        },
        dismissButton = {
            if (resumable) {
                TextButton({
                    ask = false
                    val i = PlayItem("r${last.uri}", last.title, last.uri, last.durationMs)
                    playback.play(i, listOf(i), resume = false)
                }) { Text("Start Over") }
            } else {
                TextButton({ ask = false }) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun StreamDialog(onPlay: (String, String) -> Unit, onDismiss: () -> Unit) {
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Network stream") },
        text = {
            Column {
                PlainField(name, { name = it }, "Name (optional)")
                PlainField(url, { url = it; bad = false }, "http, https or rtsp link", Modifier.padding(top = 8.dp))
                if (bad) Text("Enter a valid http, https or rtsp link", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton({
                val u = url.trim()
                if (u.startsWith("http://") || u.startsWith("https://") || u.startsWith("rtsp://")) { onPlay(name.ifBlank { u }, u); onDismiss() } else bad = true
            }) { Text("Play") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** Detects two fingers moving down together without consuming anything, so scrolling still works. */
private fun Modifier.twoFingerSwipeDown(onTriggered: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var fired = false
        var startY = 0f
        do {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            var count = 0
            var sumY = 0f
            for (c in e.changes) if (c.pressed) { count++; sumY += c.position.y }
            if (count >= 2 && !fired) {
                val y = sumY / count
                if (startY == 0f) startY = y
                if (y - startY > 140f) { fired = true; onTriggered() }
            } else if (count < 2) startY = 0f
        } while (e.changes.any { it.pressed })
    }
}
