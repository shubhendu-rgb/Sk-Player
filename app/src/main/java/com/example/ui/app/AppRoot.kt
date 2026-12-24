package com.example.ui.app

import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.positionInParent
import com.example.ui.common.SearchRevealShape
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PlaylistPlay
import com.example.ui.common.GlassAlertDialog
import androidx.compose.material3.FloatingActionButton
import com.example.ui.common.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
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
import com.example.core.settings.Settings
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import com.example.core.Folder
import com.example.ui.common.GlassSurface
import com.example.ui.common.LocalNewInfo
import com.example.ui.common.NewInfo
import com.example.ui.folders.FAV_PATH
import com.example.ui.folders.FolderSortSheet
import com.example.ui.tutorial.TutorialOverlay
import com.example.ui.common.AppBackground
import com.example.ui.common.GlassLogo
import com.example.ui.common.GlassPill
import com.example.ui.common.LocalGlass
import com.example.ui.common.NavGlass
import com.example.ui.common.PillItem
import com.example.ui.common.glass
import com.example.ui.common.recordInto
import com.example.ui.common.rememberPowerSave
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
import com.example.ui.settings.SettingsSheet
import com.example.ui.status.StatusTab
import com.example.ui.theme.SkTheme
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

@Composable
fun AppRoot(activity: FragmentActivity, graph: AppGraph, externalItem: PlayItem?, onExternalConsumed: () -> Unit) {
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { graph.backup.runAutoBackup() }
    SkTheme(settings) { CompositionLocalProvider(LocalGlass provides settings.glass()) {
        val vmf = remember { VmFactory(graph) }
        val playback: PlaybackViewModel = viewModel(factory = vmf)
        val pb by playback.state.collectAsStateWithLifecycle()
        val holder = rememberSaveableStateHolder()

        // A video opened from another app (Files, WhatsApp...): closing the player goes straight back to that app.
        var externalId by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(externalItem) { externalItem?.let { externalId = it.id; playback.play(it); onExternalConsumed() } }
        val favs by playback.favorites.collectAsStateWithLifecycle()

        val current = pb.current
        if (current != null) {
            // The library screens are removed from composition while a video plays, so nothing behind it works.
            val closePlayer = {
                val fromOutside = externalId != null && current.id == externalId
                playback.stop()
                if (fromOutside) { externalId = null; activity.finish() }
            }
            if (pb.useVlc) androidx.compose.runtime.key(current.id) {
                com.example.player.vlc.VlcPlayerScreen(
                    item = current, startMs = pb.startPositionMs, hasPrevious = pb.hasPrevious, hasNext = pb.hasNext,
                    onPrevious = playback::previous, onNext = playback::next,
                    onEnded = { playback.onEnded(graph.settings.current.autoPlayNext) },
                    onProgress = playback::saveProgress, onClose = closePlayer,
                )
            } else PlayerScreen(
                item = current, startMs = pb.startPositionMs, hasPrevious = pb.hasPrevious, hasNext = pb.hasNext,
                settingsStore = graph.settings,
                onPrevious = playback::previous, onNext = playback::next,
                onEnded = { playback.onEnded(graph.settings.current.autoPlayNext) },
                onProgress = playback::saveProgress,
                onClose = {
                    val fromOutside = externalId != null && current.id == externalId
                    playback.stop()
                    if (fromOutside) { externalId = null; activity.finish() }
                },
                queue = pb.queue, queueIndex = pb.index, onPlayAt = playback::playAt,
                isFavorite = playback.favoriteKey(current.uri) in favs && !current.isLive,
                onToggleFavorite = { v, durationMs ->
                    // the video as the player knows it: a YouTube link has its real title only after it was read
                    if (!v.isLive) playback.setFavorite(v.uri, playback.favoriteKey(v.uri) !in favs, v.title, durationMs)
                },
                queueIsRelated = pb.relatedQueue,
                onYoutubeRelated = playback::onYoutubeRelated,
                onYoutubePlaylist = playback::onYoutubePlaylist,
                onQueueAppend = playback::appendToQueue,
                currentFlow = playback.currentWithStart,
                onUseVlc = playback::switchToVlc,
            )
        } else {
            holder.SaveableStateProvider("main") { MainScreen(activity, graph, vmf, playback) }
        }
    } }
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
    var streamError by remember { mutableStateOf<String?>(null) }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    val (perms, requestRuntime) = rememberPermissionState(onChanged = { lib.refresh(); statusReload++ })
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // last stage: a network call, so it waits 15 s and never runs while a list scrolls
        val info = Background.heavy(startDelayMs = 15_000) { checkForUpdate(context) }
        if (info != null && info.version != store.current.dismissedUpdate) update = info
    }
    // ---- search (toolbar) ----
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortOpen by remember { mutableStateOf(false) }
    fun closeSearch() { searchOpen = false; query = "" }
    fun go(t: Tab) { if (t != tab) { selection.clear(); closeSearch(); tab = t } }
    val tutorialOn = !settings.tutorialDone
    // The first-run tour is on screen: scan the library and make the first pictures now, so everything is ready when it ends.
    LaunchedEffect(tutorialOn, perms.media) { if (tutorialOn && perms.media) lib.prepareFirstRun() }

    // Back steps out one level at a time: selection, folder or playlist, other tab. Only on the Local tab does it leave the app.
    // (The settings sheet handles its own back.)
    val openPlaylistId by playlists.openPlaylist.collectAsStateWithLifecycle()
    val openChannelList by playlists.openList.collectAsStateWithLifecycle()
    BackHandler(enabled = !showHidden && !showHistory && !settingsOpen && !tutorialOn && (selection.active || searchOpen || tab != Tab.LOCAL)) {
        when {
            selection.active -> selection.clear()
            searchOpen -> closeSearch()
            tab == Tab.FOLDERS && foldersNav.page == FoldersPage.FOLDERS && foldersNav.openPath != null -> foldersNav.openPath = null
            tab == Tab.FOLDERS && foldersNav.page == FoldersPage.PLAYLISTS && openPlaylistId != null -> playlists.open(null)
            tab == Tab.FOLDERS && foldersNav.page == FoldersPage.NETWORK && openChannelList != null -> playlists.closeList()
            tab == Tab.FOLDERS && foldersNav.page != FoldersPage.FOLDERS -> foldersNav.page = FoldersPage.FOLDERS
            else -> go(Tab.LOCAL)
        }
    }

    val navInsets = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dockHeight = 60.dp
    // Lists use the whole height and scroll behind the floating bar. LocalBottomPad keeps the last item reachable.
    val bottomPad = navInsets + settings.navBottomOffset.dp + dockHeight + 16.dp
    val foldersExtra = if (tab == Tab.FOLDERS) 52.dp else 0.dp
    val headerHeight = 52.dp
    val headerBlock = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + settings.toolbarOffset.dp + 6.dp + headerHeight + 6.dp

    // Live blur of what is under the floating bars: only while Blur > 0, on Android 12+, and not in battery saver.
    val powerSave = rememberPowerSave()
    val blurLive = settings.glassTheme && settings.navBlur > 0.01f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !powerSave
    val layer = rememberGraphicsLayer()
    var sourceOrigin by remember { mutableStateOf(Offset.Zero) }
    val navGlass = NavGlass(if (blurLive) layer else null, sourceOrigin, if (blurLive) settings.navBlur * 32f else 0f)
    // see-through setting; if blur was asked for but cannot run, keep the bars a little more solid so icons stay readable
    val rawTint = (1f - settings.navTransparency).coerceIn(0.05f, 1f)
    val navTint = if (settings.navBlur > 0.01f && !blurLive) maxOf(rawTint, 0.6f) else rawTint

    // new-video dot: the played list is small and changes only when a video is opened
    val played by lib.played.collectAsStateWithLifecycle()
    val newInfo = remember(settings.libraryBaselineMs, played) { NewInfo(settings.libraryBaselineMs, played) }

    // the folder that is open (for the toolbar: back arrow, name, sort)
    val folders = if (tab == Tab.FOLDERS) lib.folders.collectAsStateWithLifecycle().value else emptyList<Folder>()
    val openPath = foldersNav.openPath
    val folderHeader: FolderHeader? = if (tab == Tab.FOLDERS && foldersNav.page == FoldersPage.FOLDERS && openPath != null) {
        if (openPath == FAV_PATH) FolderHeader("Favourites", "Videos you marked with the heart", false)
        else folders.firstOrNull { it.path == openPath }?.let { FolderHeader(it.name, it.path, true) }
    } else null
    val searchable = tab == Tab.LOCAL || (tab == Tab.FOLDERS && foldersNav.page == FoldersPage.FOLDERS)
    LaunchedEffect(searchable) { if (!searchable) closeSearch() }
    LaunchedEffect(openPath) { closeSearch() }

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
        androidx.compose.runtime.LaunchedEffect(tab) { navShrink.floatValue = 0f }
        // Everything the glass bars blur is in this box. The bars themselves are outside it (a bar must not blur itself).
        Box(
            Modifier.fillMaxSize().onGloballyPositioned { sourceOrigin = it.positionInRoot() }.nestedScroll(navScroll)
                .then(if (blurLive) Modifier.recordInto(layer) else Modifier)
        ) {
            AppBackground(settings)
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(headerBlock))
                CompositionLocalProvider(LocalBottomPad provides (bottomPad + foldersExtra), LocalNewInfo provides newInfo) { Box(Modifier.weight(1f)) {
                    // Only the visible tab is composed. Leaving a tab stops its flows and scans.
                    when (tab) {
                        Tab.LOCAL -> {
                            LocalTab(actions, settings, perms, requestRuntime, selection, query)
                            QuickResume(lib, playback, Modifier.align(Alignment.BottomEnd).padding(bottom = bottomPad - 12.dp))
                        }
                        Tab.FOLDERS -> FoldersTab(actions, settings, selection, foldersNav, query)
                        Tab.STATUSES -> {
                            val statusVm: StatusViewModel = viewModel(factory = vmf)
                            StatusTab(statusVm, settings, perms, requestRuntime, statusReload, statusInfo, { statusInfo = false },
                                onPickFolder = { u -> store.update { it.copy(statusFolderUri = u) } },
                                onPlayVideo = { playback.play(it, listOf(it), resume = false) })
                        }
                    }
                } }
            }
            // A soft fade under the bar and the system navigation bar so they stay readable over bright content.
            val lightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(bottomPad - 12.dp + foldersExtra).background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (lightTheme) 0.10f else 0.30f), Color.Black.copy(alpha = if (lightTheme) 0.25f else 0.55f)))
                )
            )
        }
        GlassHeader(
            tab, selection, folderHeader, searchable, searchOpen, query,
            onQuery = { query = it }, onOpenSearch = { searchOpen = true }, onCloseSearch = { closeSearch() },
            glass = navGlass, tint = navTint,
            onFolderBack = { foldersNav.openPath = null; selection.clear() }, onSort = { sortOpen = true },
            onHistory = { showHistory = true }, onStream = { streamDialog = true },
            onRefresh = { statusReload++ }, onStatusInfo = { statusInfo = true },
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
                .padding(top = settings.toolbarOffset.dp + 6.dp, start = 12.dp, end = 12.dp).fillMaxWidth().height(headerHeight),
        )
        Dock(tab, settings, navGlass, navTint, ::go, onSettings = { settingsOpen = true }, Modifier.align(Alignment.BottomCenter).shrinkOnScroll())
        if (tab == Tab.FOLDERS) FoldersPill(foldersNav, settings, navGlass, navTint, onChanged = { selection.clear(); closeSearch() },
            Modifier.align(Alignment.BottomCenter).shrinkOnScroll(12.dp))
    }

    if (sortOpen) FolderSortSheet(settings.folderSort, onPick = { lib.setFolderSort(it) }, onDismiss = { sortOpen = false })
    if (settingsOpen) SettingsSheet(settings, store, graph.backup, activity, onClearHistory = lib::clearHistory, onDismiss = { settingsOpen = false })
    if (showHidden) {
        val hiddenVm: HiddenViewModel = viewModel(factory = vmf)
        LaunchedEffect(Unit) { hiddenVm.reload() }
        HiddenScreen(hiddenVm, settings, onPlay = { playback.play(it, listOf(it), resume = false) }, onClose = { showHidden = false })
    }
    if (showHistory) HistoryScreen(lib, settings, onPlay = { r ->
        // a stream from history is a live channel again (no seek bar, no resume); a YouTube video or a video file is not
        val live = r.uri.startsWith("http", true) && !YoutubeResolver.isYoutubeUrl(r.uri) && r.durationMs <= 0 && com.example.core.network.ChannelUrls.isLive(r.uri)
        val i = PlayItem("r${r.uri}", r.title, r.uri, r.durationMs, isLive = live)
        playback.play(i, listOf(i), resume = !live)
    }, onClose = { showHistory = false })
    if (!tutorialOn && !settings.hiddenHintSeen && tab == Tab.LOCAL) GlassAlertDialog(
        onDismissRequest = {}, title = { Text("Hidden videos") },
        text = { Text("Swipe down with two fingers to view hidden videos") },
        confirmButton = { TextButton({ store.update { it.copy(hiddenHintSeen = true) } }) { Text("Got it") } },
    )
    val linkLoading by playlists.linkLoading.collectAsStateWithLifecycle()
    if (streamDialog) StreamDialog(loading = linkLoading, error = streamError, onPlay = { name, url ->
        streamError = null
        // Like VLC: a playlist link (for example an IPTV .m3u on GitHub) opens its channel list in Folders > Network, any other link plays.
        playlists.openLink(name, url) { r ->
            when (r) {
                is PlaylistViewModel.LinkOutcome.ShowingList -> { streamDialog = false; go(Tab.FOLDERS); foldersNav.page = FoldersPage.NETWORK }
                is PlaylistViewModel.LinkOutcome.Play -> {
                    streamDialog = false
                    playlists.rememberStream(r.name, r.url)
                    val yt = YoutubeResolver.isYoutubeUrl(r.url)   // a YouTube video or a video file is not a live channel: it has a seek bar and resumes
                    val live = !yt && com.example.core.network.ChannelUrls.isLive(r.url)
                    val i = PlayItem("s${r.url}", r.name, r.url, isLive = live)
                    playback.play(i, listOf(i), resume = !live)
                }
                is PlaylistViewModel.LinkOutcome.Error -> streamError = r.message
            }
        }
    }) { playlists.cancelLink(); streamDialog = false; streamError = null }
    if (!tutorialOn) update?.let { info -> UpdateDialog(info, onLater = { store.update { it.copy(dismissedUpdate = info.version) } }) { update = null } }
    // After an update: what changed (once). A fresh install sees the tutorial instead and starts as "already seen".
    val versionCode = remember { com.example.ui.about.currentVersionCode(activity) }
    val newReleases = remember(settings.lastSeenVersion, versionCode) { com.example.ui.about.Changelog.since(settings.lastSeenVersion, versionCode) }
    if (!tutorialOn && update == null && newReleases.isNotEmpty())
        com.example.ui.about.WhatsNewDialog(newReleases) { store.update { it.copy(lastSeenVersion = versionCode) } }
    if (tutorialOn) TutorialOverlay(perms, requestRuntime, onFinish = { store.update { it.copy(tutorialDone = true, hiddenHintSeen = true, lastSeenVersion = versionCode) } })
}

/** What the toolbar shows while a folder is open. */
private class FolderHeader(val name: String, val subtitle: String, val canSort: Boolean)

/**
 * The top bar, in the same glass as the bottom bar. It changes with the situation:
 * selecting videos, searching, being inside a folder, or the normal tab title with its icons.
 */
// 0 = full size nav bar, 1 = small. Read only while drawing, so scrolling causes no recomposition.
private val navShrink = androidx.compose.runtime.mutableFloatStateOf(0f)

private val navScroll = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        navShrink.floatValue = if (available.y > 0f) 0f else (navShrink.floatValue - consumed.y / 300f).coerceIn(0f, 1f)
        return Offset.Zero
    }
}

// [drop] moves the folders pill down so it stays snug above the smaller bar
private fun Modifier.shrinkOnScroll(drop: androidx.compose.ui.unit.Dp = 0.dp) = graphicsLayer {
    val c = navShrink.floatValue
    scaleX = 1f - 0.2f * c
    scaleY = 1f - 0.2f * c
    translationY = drop.toPx() * c
    transformOrigin = TransformOrigin(0.5f, 1f)
}

@Composable
private fun GlassHeader(
    tab: Tab, selection: SelectionState, folder: FolderHeader?, searchable: Boolean,
    searchOpen: Boolean, query: String, onQuery: (String) -> Unit, onOpenSearch: () -> Unit, onCloseSearch: () -> Unit,
    glass: NavGlass, tint: Float,
    onFolderBack: () -> Unit, onSort: () -> Unit, onHistory: () -> Unit, onStream: () -> Unit, onRefresh: () -> Unit, onStatusInfo: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val btn = Modifier.size(42.dp)
    // Search expand: 0 = normal toolbar, 1 = the search field fills the bar
    val searching = searchOpen && !selection.active
    val open by animateFloatAsState(if (searching) 1f else 0f, tween(280, easing = FastOutSlowInEasing), label = "search")
    var searchX by remember { mutableFloatStateOf(-1f) }
    val searchBtn = btn.onGloballyPositioned { searchX = it.positionInParent().x + it.size.width / 2f }
    GlassSurface(modifier, tint, glass) {
        androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
            if (!searching || open < 1f) Row(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - open }.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    selection.active -> {
                        // while videos are selected, the selection tools take the place of the toolbar
                        IconButton({ selection.clear() }, btn) { Icon(Icons.Rounded.Close, "Deselect all") }
                        Text("${selection.ids.size} selected", Modifier.weight(1f).padding(start = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        IconButton({ selection.selectAll(selection.visible) }, btn) { Icon(Icons.Rounded.SelectAll, "Select all") }
                        IconButton({ selection.actionsRequested = true }, btn) { Icon(Icons.Rounded.Tune, "Actions") }
                    }
                    folder != null -> {
                        IconButton(onFolderBack, btn) { Icon(Icons.Rounded.ArrowBack, "Return to Folders List") }
                        Column(Modifier.weight(1f).padding(start = 2.dp)) {
                            Text(folder.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(folder.subtitle, fontSize = 10.sp, color = scheme.onSurface.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onOpenSearch, searchBtn) { Icon(Icons.Rounded.Search, "Search") }
                        if (folder.canSort) IconButton(onSort, btn) { Icon(Icons.Rounded.Sort, "Sort videos") }
                    }
                    else -> {
                        GlassLogo(Modifier.padding(start = 4.dp).size(38.dp))
                        Text(
                            when (tab) { Tab.LOCAL -> "Videos"; Tab.FOLDERS -> "Folders"; Tab.STATUSES -> "Statuses" },
                            Modifier.weight(1f).padding(start = 12.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1
                        )
                        if (searchable) IconButton(onOpenSearch, searchBtn) { Icon(Icons.Rounded.Search, "Search") }
                        if (tab == Tab.STATUSES) {
                            IconButton(onStatusInfo, btn) { Icon(Icons.Rounded.Info, "Status saver info") }
                            IconButton(onRefresh, btn) { Icon(Icons.Rounded.Refresh, "Refresh statuses") }
                        }
                        IconButton(onHistory, btn) { Icon(Icons.Rounded.History, "History") }
                        IconButton(onStream, btn) { Icon(Icons.Rounded.Wifi, "Open network stream") }
                    }
                }
            }
            if (!selection.active && (searching || open > 0f)) {
                Row(Modifier.fillMaxSize().clip(SearchRevealShape(open, searchX)).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SearchField(query, if (folder != null) "Search in ${folder.name}" else if (tab == Tab.FOLDERS) "Search folders and videos" else "Search videos", searching, onQuery, onCloseSearch)
                }
            }
        }
    }
}

@Composable
private fun RowScope.SearchField(query: String, hint: String, active: Boolean, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // while the capsule shrinks away the keyboard is already put down
    LaunchedEffect(active) { if (active) { runCatching { focus.requestFocus() }; keyboard?.show() } else keyboard?.hide() }
    IconButton(onClose, Modifier.size(42.dp)) { Icon(Icons.Rounded.ArrowBack, "Close search") }
    Box(Modifier.weight(1f).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
        if (query.isEmpty()) Text(hint, color = scheme.onSurface.copy(alpha = 0.55f), fontSize = 16.sp, maxLines = 1)
        BasicTextField(
            value = query, onValueChange = onQuery, singleLine = true,
            textStyle = TextStyle(color = scheme.onSurface, fontSize = 16.sp), cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
    }
    if (query.isNotEmpty()) IconButton({ onQuery("") }, Modifier.size(42.dp)) { Icon(Icons.Rounded.Close, "Clear search") }
}

/** The floating bar: the three tabs, with Settings on the right end. */
@Composable
private fun Dock(tab: Tab, settings: Settings, glass: NavGlass, tint: Float, onSelect: (Tab) -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val items = remember {
        listOf(
            PillItem("Local", Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
            PillItem("Folders", Icons.Rounded.Folder, Icons.Outlined.Folder),
            PillItem("Statuses", Icons.Rounded.Photo, Icons.Outlined.Photo),
            PillItem("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
        )
    }
    val tabs = listOf(Tab.LOCAL, Tab.FOLDERS, Tab.STATUSES)
    GlassPill(
        items = items, selected = tabs.indexOf(tab), showLabels = false, height = 60.dp, tintAlpha = tint, glass = glass,
        onSelect = { i -> if (i < tabs.size) onSelect(tabs[i]) else onSettings() },
        modifier = modifier.navigationBarsPadding().padding(bottom = settings.navBottomOffset.dp).fillMaxWidth(settings.navWidth.coerceIn(0.5f, 1f)),
    )
}

/** Second capsule for the Folders tab (Folders / Playlists / Network). It floats right above the main bar. */
@Composable
private fun FoldersPill(nav: FoldersNav, settings: Settings, glass: NavGlass, tint: Float, onChanged: () -> Unit, modifier: Modifier) {
    val pages = FoldersPage.entries
    val items = remember {
        listOf(
            PillItem("Folders", Icons.Rounded.Folder, Icons.Rounded.Folder),
            PillItem("Playlists", Icons.Rounded.PlaylistPlay, Icons.Rounded.PlaylistPlay),
            PillItem("Network", Icons.Rounded.Wifi, Icons.Rounded.Wifi),
        )
    }
    GlassPill(
        items = items, selected = pages.indexOf(nav.page), showLabels = true, height = 44.dp, tintAlpha = tint, glass = glass,
        onSelect = { nav.page = pages[it]; onChanged() },
        modifier = modifier.navigationBarsPadding().padding(bottom = settings.navBottomOffset.dp + 60.dp + 8.dp)
            .fillMaxWidth((settings.navWidth - 0.12f).coerceIn(0.4f, 0.95f)),
    )
}

/** Jump back into the last video. Subscribes to the history only while the Local tab is shown. */
@Composable
private fun QuickResume(lib: LibraryViewModel, playback: PlaybackViewModel, modifier: Modifier) {
    val lastRecent by lib.lastRecent.collectAsStateWithLifecycle()
    var ask by remember { mutableStateOf(false) }
    val last = lastRecent ?: return
    val resumable = last.progressMs > 0 && last.durationMs > Repository.MIN_RESUME_DURATION_MS
    FloatingActionButton({ ask = true }, modifier.padding(end = 16.dp, bottom = 12.dp)) { Icon(Icons.Rounded.PlayArrow, "Quick resume") }
    if (ask) GlassAlertDialog(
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
private fun StreamDialog(loading: Boolean, error: String?, onPlay: (String, String) -> Unit, onDismiss: () -> Unit) {
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    GlassAlertDialog(
        onDismissRequest = onDismiss, title = { Text("Network stream") },
        text = {
            Column {
                PlainField(name, { name = it }, "Name (optional)")
                PlainField(url, { url = it; bad = false }, "Stream or playlist link (http, https, rtsp)", Modifier.padding(top = 8.dp))
                if (bad) Text("Enter a valid http, https or rtsp link", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                if (loading) Text("Checking the link...", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton({
                val u = url.trim()
                if (u.startsWith("http://") || u.startsWith("https://") || u.startsWith("rtsp://")) onPlay(name, u) else bad = true
            }, enabled = !loading) { Text("Open") }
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
