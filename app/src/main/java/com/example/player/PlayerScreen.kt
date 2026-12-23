package com.example.player

import com.example.ui.common.MorphingLoader
import com.example.ui.common.LiquidHeart
import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.view.LayoutInflater
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import com.example.ui.common.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.example.R
import com.example.core.PlayItem
import com.example.core.formatDuration
import com.example.core.settings.SettingsStore
import kotlinx.coroutines.delay

/**
 * Full-screen player. Create it when a video is opened and remove it from composition to close:
 * closing releases the player, audio effects, scrub preview, notification and orientation lock.
 */
@Composable
fun PlayerScreen(
    item: PlayItem,
    startMs: Long,
    hasPrevious: Boolean,
    hasNext: Boolean,
    settingsStore: SettingsStore,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onEnded: () -> Boolean,
    onProgress: (PlayItem, Long, Long) -> Unit,
    onClose: () -> Unit,
    queue: List<PlayItem> = emptyList(),
    queueIndex: Int = -1,
    onPlayAt: (Int) -> Unit = {},
    isFavorite: Boolean = false,
    onToggleFavorite: (PlayItem, Long) -> Unit = { _, _ -> },
    queueIsRelated: Boolean = false,
    onYoutubeRelated: (String, List<com.example.core.youtube.YoutubeResolver.YtItem>) -> Unit = { _, _ -> },
    onYoutubePlaylist: (String, List<com.example.core.youtube.YoutubeResolver.YtItem>, Int) -> Unit = { _, _, _ -> },
    onQueueAppend: (String, List<com.example.core.youtube.YoutubeResolver.YtItem>) -> Unit = { _, _ -> },
    currentFlow: kotlinx.coroutines.flow.Flow<Pair<PlayItem, Long>?>? = null,
    onUseVlc: (Long) -> Unit = {},
) {
    val context = LocalContext.current
    val activity = remember { context.findActivity()!! }
    val scope = rememberCoroutineScope()
    val settings by settingsStore.state.collectAsStateWithLifecycle()
    val session = remember { PlayerSession(activity, settingsStore, scope) }
    val design = rememberDesign(settings.playerDesign, settings.navButtonOpacity, settings.playerBgOpacity)
    var interaction by remember { mutableIntStateOf(0) }

    SideEffect {
        session.onEndedCallback = onEnded
        session.queue = queue
        session.queueIndex = queueIndex
        session.onPlayAtCallback = onPlayAt
        // With shuffle on, Next picks a random video and Previous returns to the one played before
        session.onPreviousCallback = { if (!session.shufflePrevious()) onPrevious() }
        session.onNextCallback = { if (!session.shuffleNext()) onNext() }
        session.hasPrevious = hasPrevious || session.canShufflePrevious
        session.hasNext = hasNext || session.shuffleOn
        session.isFavorite = isFavorite
        session.onToggleFavoriteCallback = onToggleFavorite
        session.queueIsRelated = queueIsRelated
        session.onYoutubeRelatedCallback = onYoutubeRelated
        session.onYoutubePlaylistCallback = onYoutubePlaylist
        session.onQueueAppendCallback = onQueueAppend
        session.currentFlow = currentFlow
        session.onUseVlcCallback = onUseVlc
    }
    LaunchedEffect(item.id) { session.loadFromScreen(item, startMs) }

    // Full screen while the player is open. With "Status bar in player" on, only the navigation bar hides and the
    // (transparent) status bar stays over the video, with light icons.
    DisposableEffect(settings.playerStatusBar) {
        val window = activity.window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val c = WindowInsetsControllerCompat(window, window.decorView)
        val wasLightIcons = c.isAppearanceLightStatusBars
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (settings.playerStatusBar) {
            c.hide(WindowInsetsCompat.Type.navigationBars())
            c.show(WindowInsetsCompat.Type.statusBars())
            c.isAppearanceLightStatusBars = false
        } else c.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            c.show(WindowInsetsCompat.Type.systemBars())
            c.isAppearanceLightStatusBars = wasLightIcons
        }
    }
    // The screen stays on while the video plays or loads. When it is paused (or ended, or has an error) the normal screen timeout
    // of the phone applies again, so a forgotten pause does not drain the battery.
    val keepScreenOn = (session.isPlaying || session.isBuffering) && !session.ended && session.error == null
    DisposableEffect(keepScreenOn) {
        val window = activity.window
        if (keepScreenOn) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    DisposableEffect(Unit) {
        onDispose {
            session.saveProgress(onProgress)
            session.release()
        }
    }

    // light timer: 4 reads per second with controls on, 1 per second otherwise; progress saved every 5 s
    val lastSave = remember { longArrayOf(android.os.SystemClock.elapsedRealtime()) }
    // keyed on visibility: the loop restarts (and reads the position at once) whenever the controls show or hide
    LaunchedEffect(session, session.controlsVisible || session.scrubbing) {
        while (true) {
            session.tick()
            val fast = session.controlsVisible || session.scrubbing
            delay(if (fast) 120L else 1000L) // smooth bar while controls are visible
            val now = android.os.SystemClock.elapsedRealtime()
            if (session.isPlaying && now - lastSave[0] >= 5000) { lastSave[0] = now; session.saveProgress(onProgress) }
        }
    }
    LaunchedEffect(session.controlsVisible, session.isPlaying, session.panel, session.scrubbing, interaction) {
        if (session.controlsVisible && session.isPlaying && session.panel == Panel.NONE && !session.scrubbing) {
            delay(3500); session.controlsVisible = false
        }
    }
    // a failed video shows only the error card: controls, pop-ups and panels are put away
    LaunchedEffect(session.error) {
        if (session.error != null) { session.controlsVisible = false; session.panel = Panel.NONE; session.clearHud() }
    }
    LaunchedEffect(session.hud) { if (session.hud != null) { delay(900); session.clearHud() } }
    LaunchedEffect(settings.autoRotate) { session.applyOrientation() }

    BackHandler {
        when {
            session.panel != Panel.NONE -> session.panel = Panel.NONE
            session.locked -> session.showHud("Unlock to exit")
            else -> onClose()
        }
    }

    // Filters and Auto enhance need the video on a TextureView (a surface that can be coloured and sharpened).
    val textured = settings.videoFilter != "ORIGINAL" || settings.videoEnhance > 0
    val videoColorFilter = remember(settings.videoFilter, settings.videoEnhance) { combinedColorFilter(settings.videoFilter, settings.videoEnhance) }
    val sharpen = remember(settings.videoEnhance) { SharpenShader.effect(EnhanceLevels[settings.videoEnhance.coerceIn(0, 3)].sharpness) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // ---- video ----
        key(textured) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val layout = if (textured) R.layout.player_texture_view else R.layout.player_surface_view
                    (LayoutInflater.from(ctx).inflate(layout, null) as PlayerView).apply {
                        useController = false
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        subtitleView?.visibility = View.GONE // we draw subtitles ourselves so sync and styling work
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    }
                },
                update = { v ->
                    if (v.player !== session.player) v.player = session.player
                    if (v.resizeMode != session.resizeMode) v.resizeMode = session.resizeMode
                    (v.videoSurfaceView as? TextureView)?.let { tv ->
                        tv.setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply { colorFilter = videoColorFilter })
                        if (android.os.Build.VERSION.SDK_INT >= 31) tv.setRenderEffect(sharpen)
                    }
                },
            )
        }

        // ---- subtitles ----
        if (settings.subtitlesOn) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx -> SubtitleView(ctx).apply { setApplyEmbeddedStyles(false); setFractionalTextSize(0.0533f) } },
                update = { v ->
                    v.setStyle(
                        CaptionStyleCompat(
                            settings.subtitleColor,
                            if (settings.subtitleBackground) 0x99000000.toInt() else android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                            if (settings.subtitleOutline) CaptionStyleCompat.EDGE_TYPE_OUTLINE else CaptionStyleCompat.EDGE_TYPE_NONE,
                            android.graphics.Color.BLACK, null
                        )
                    )
                    v.translationY = session.subtitleOffsetPx
                    v.setCues(session.cues?.cues)
                },
            )
        }

        if (!session.inPip) {
            val failed = session.error != null
            // ---- gestures ----
            Box(
                Modifier.fillMaxSize().playerGestures(
                    locked = session.locked,
                    callbacks = GestureCallbacks(
                        onTap = {
                            interaction++
                            if (session.panel != Panel.NONE) session.panel = Panel.NONE
                            else {
                                if (!session.controlsVisible) session.tick() // show the bar at the real position, not a stale one
                                session.controlsVisible = !session.controlsVisible
                            }
                        },
                        onDoubleTap = { x ->
                            when {
                                x < 0.35f -> { if (session.item?.isLive != true) { session.controlsVisible = false; session.seekBy(-10_000L) } }
                                x > 0.65f -> { if (session.item?.isLive != true) { session.controlsVisible = false; session.seekBy(10_000L) } }
                                else -> { val willPlay = !session.isPlaying; session.togglePlay(); session.showHud(if (willPlay) "Play" else "Pause") }
                            }
                        },
                        onHoldStart = { session.holdSpeedStart() },
                        onHoldEnd = { session.holdSpeedEnd() },
                        onScrubStart = { session.controlsVisible = false; session.scrubStart() },
                        onScrubDelta = { f -> session.scrubBy((f * 120_000f).toLong()) },
                        onScrubEnd = { session.scrubEnd() },
                        onLeftVertical = { f -> if (session.controlsVisible) session.controlsVisible = false; session.adjustBrightness(f * 1.2f) },
                        onRightVertical = { f -> if (session.controlsVisible) session.controlsVisible = false; session.adjustVolume(f * 1.2f) },
                        onVerticalEnd = { session.brightnessGestureEnd() },
                        onPinch = { r ->
                            if (r > 1.15f) { session.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_ZOOM); session.showHud("Zoom (Crop to Fill)") }
                            else if (r < 0.87f) { session.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT); session.showHud("Fit to Screen") }
                        },
                    )
                )
            )

            val loading = session.isBuffering && !session.ended && !failed
            val uri = session.item?.uri.orEmpty()
            val onlineLoading = loading && (uri.startsWith("http") || uri.startsWith("rtsp"))
            if (loading) MorphingLoader(design.accent, Modifier.align(Alignment.Center).size(52.dp))

            if (!failed) ScrubOverlay(session, design)
            session.hud?.let { h -> if (!session.scrubbing && !failed && !onlineLoading) HudBubble(h.text, Modifier.align(Alignment.Center).offset(y = (-80).dp)) }

            session.error?.let { msg ->
                Column(Modifier.align(Alignment.Center).clip(RoundedCornerShape(20.dp)).background(Color(0xCC000000)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(msg, color = Color.White, fontSize = 14.sp)
                    Row {
                        TextButton({ session.retry() }) { Text("Retry", color = design.accent) }
                        if (session.canUseVlc) TextButton({ session.switchToVlc() }) { Text("Try VLC engine", color = design.accent) }
                        TextButton(onClose) { Text("Close", color = Color.White) }
                    }
                }
            }

            if (session.controlsVisible && !failed && !onlineLoading) {
                if (session.locked) {
                    Box(Modifier.fillMaxSize()) {
                        CtrlButton(Icons.Rounded.Lock, "Unlock screen", design, Modifier.align(Alignment.CenterEnd).padding(24.dp)) { session.toggleLock(); interaction++ }
                    }
                } else {
                    Controls(session, settings.seekStyle, settings.autoPlayNext, settings.videoFilter != "ORIGINAL" || settings.videoEnhance > 0, design, onClose, { interaction++ })
                }
            }

            val close = { session.panel = Panel.NONE }
            if (!failed) androidx.compose.runtime.CompositionLocalProvider(LocalPlayerThumb provides (session.item?.uri ?: item.uri)) { when (session.panel) {
                Panel.NONE -> Unit
                Panel.MORE -> MorePanel(session, settings, settingsStore, design, onShare = { shareFrom(session, context) }, onClose = close)
                Panel.SPEED -> SpeedPanel(session, design, close)
                Panel.EFFECTS -> EffectsPanel(session, settings, settingsStore, design, close)
                Panel.TRACKS -> TracksPanel(session, settings, design, close)
                Panel.SUBTITLES -> SubtitlesPanel(session, settings, settingsStore, design, close)
                Panel.FILTERS -> FiltersPanel(session, settings, design, close)
                Panel.QUALITY -> QualityPanel(session, design, close)
                Panel.QUEUE -> QueuePanel(session, settings, design, close)
                Panel.SLEEP -> SleepPanel(session, design, close)
            } }
        }
    }
}

private fun shareFrom(session: PlayerSession, context: android.content.Context) {
    val i = session.item ?: return
    val send = Intent(Intent.ACTION_SEND)
    if (i.uri.startsWith("content") || i.uri.startsWith("file")) {
        send.type = "video/*"; send.putExtra(Intent.EXTRA_STREAM, Uri.parse(i.uri)); send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } else { send.type = "text/plain"; send.putExtra(Intent.EXTRA_TEXT, i.uri) }
    context.startActivity(Intent.createChooser(send, "Share video").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun CtrlButton(icon: ImageVector, desc: String, d: DesignSpec, modifier: Modifier = Modifier, size: Int = 44, onClick: () -> Unit) {
    Box(
        modifier.size(size.dp).clip(d.buttonShape).background(d.buttonBg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, desc, tint = Color.White, modifier = Modifier.size((size * 0.55f).dp)) }
}

/** An icon painted with a rainbow gradient (used for the Filters button while a filter is on). */
@Composable
private fun RainbowIcon(icon: ImageVector, desc: String, size: androidx.compose.ui.unit.Dp) {
    val brush = remember { Brush.linearGradient(listOf(Color(0xFFFF4081), Color(0xFFFFC107), Color(0xFF00E5FF), Color(0xFF7C4DFF))) }
    Icon(
        icon, desc, tint = Color.White,
        modifier = Modifier.size(size).graphicsLayer(alpha = 0.99f).drawWithContent { drawContent(); drawRect(brush, blendMode = BlendMode.SrcAtop) }
    )
}

@Composable
private fun HudBubble(text: String, modifier: Modifier) {
    Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
        modifier = modifier.clip(RoundedCornerShape(50)).background(Color(0xB3000000)).padding(horizontal = 18.dp, vertical = 8.dp))
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun androidx.compose.foundation.layout.BoxScope.ScrubOverlayContent(session: PlayerSession, d: DesignSpec) {
    val timeText = "${formatDuration(session.scrubPositionMs)} / ${formatDuration(session.durationMs)}"
    val preview = session.scrubPreview
    val cfg = LocalConfiguration.current
    val landscape = cfg.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    // The seek bar sits about 100 dp above the bottom edge; the preview floats just above it.
    val above = bottomInset + 108.dp
    if (preview?.available == true) {
        val screenW = cfg.screenWidthDp.toFloat()
        // smaller in landscape (the screen is short there), and it follows the seek position along the bar
        val w = if (landscape) minOf(screenW * 0.26f, 200f) else minOf(screenW * 0.5f, 260f)
        val fraction = if (session.durationMs > 0) (session.scrubPositionMs.toFloat() / session.durationMs).coerceIn(0f, 1f) else 0f
        val barStart = 60f; val barEnd = screenW - 60f
        val x = (barStart + (barEnd - barStart) * fraction - w / 2f).coerceIn(8f, screenW - w - 8f)
        val shape = RoundedCornerShape(14.dp)
        val frame = preview.frame
        Box(
            Modifier.align(Alignment.BottomStart).padding(bottom = above).offset(x = x.dp).width(w.dp).aspectRatio(16f / 9f)
                .clip(shape).background(Color.Black).border(2.dp, Color.White, shape)
        ) {
            if (frame != null) {
                val img: ImageBitmap = remember(frame) { frame.asImageBitmap() }
                Image(img, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))).padding(top = 14.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
                Text(timeText, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = if (landscape) 12.sp else 14.sp)
            }
        }
    } else {
        HudBubble(timeText, Modifier.align(Alignment.BottomCenter).padding(bottom = above))
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.ScrubOverlay(session: PlayerSession, d: DesignSpec) {
    if (session.scrubbing) ScrubOverlayContent(session, d)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun androidx.compose.foundation.layout.BoxScope.Controls(
    s: PlayerSession,
    seekStyle: com.example.core.settings.SeekStyle,
    autoPlay: Boolean,
    filterActive: Boolean,
    d: DesignSpec,
    onClose: () -> Unit,
    touched: () -> Unit,
) {
    val live = s.item?.isLive == true
    // "ignoring visibility" keeps the space of the status bar even while it is hidden in full screen
    val topSafe = WindowInsets.statusBarsIgnoringVisibility.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    val bottomSafe = WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
    // top bar
    Row(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().background(d.scrimTop).background(d.solidBar)
            .windowInsetsPadding(topSafe).padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CtrlButton(Icons.Rounded.ArrowBack, "Close player", d, onClick = onClose)
        Text(s.item?.title.orEmpty(), color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        CtrlButton(Icons.Rounded.Audiotrack, "Tracks", d) { touched(); s.togglePanel(Panel.TRACKS) }
        CtrlButton(Icons.Rounded.Subtitles, "Subtitles", d) { touched(); s.togglePanel(Panel.SUBTITLES) }
        if (!live) Box(Modifier.size(44.dp).clip(d.buttonShape).background(d.buttonBg).clickable { touched(); s.item?.let { v -> s.onToggleFavoriteCallback?.invoke(v, s.durationMs) } }, contentAlignment = Alignment.Center) {
            LiquidHeart(s.isFavorite, if (s.isFavorite) "Remove from favourites" else "Add to favourites")
        }
        CtrlButton(Icons.Rounded.Equalizer, "Audio effects", d) { touched(); s.togglePanel(Panel.EFFECTS) }
        CtrlButton(Icons.Rounded.MoreVert, "More", d) { touched(); s.togglePanel(Panel.MORE) }
    }

    // centre transport
    Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        CtrlButton(Icons.Rounded.SkipPrevious, "Previous", d, Modifier.alpha(if (s.hasPrevious) 1f else 0.35f), 52) { touched(); if (s.hasPrevious) s.onPreviousCallback?.invoke() }
        Box(Modifier.size(72.dp).clip(d.playShape).background(d.accent).clickable { touched(); s.togglePlay() }, contentAlignment = Alignment.Center) {
            Icon(if (s.ended) Icons.Rounded.Replay else if (s.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", tint = Color.Black, modifier = Modifier.size(40.dp))
        }
        CtrlButton(Icons.Rounded.SkipNext, "Next", d, Modifier.alpha(if (s.hasNext) 1f else 0.35f), 52) { touched(); if (s.hasNext) s.onNextCallback?.invoke() }
    }

    // bottom bar
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(d.scrimBottom).background(d.solidBar).windowInsetsPadding(bottomSafe).padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (live) {
            Text("● LIVE", color = Color(0xFFFF5252), fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatDuration(if (s.scrubbing) s.scrubPositionMs else s.positionMs), color = Color.White, fontSize = 12.sp)
                CustomSeekBar(
                    value = if (s.durationMs > 0) ((if (s.scrubbing) s.scrubPositionMs else s.positionMs).toFloat() / s.durationMs).coerceIn(0f, 1f) else 0f,
                    onValueChange = { f -> if (!s.scrubbing) { touched(); s.scrubStart() }; s.scrubTo((f * s.durationMs).toLong()) },
                    onValueChangeFinished = { s.scrubEnd() },
                    style = seekStyle, isPlaying = s.isPlaying,
                    trackColor = Color.White.copy(alpha = 0.3f), progressColor = d.accent,   // readable on top of a video
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
                )
                Text(formatDuration(s.durationMs), color = Color.White, fontSize = 12.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            CtrlButton(Icons.Rounded.LockOpen, "Lock screen", d, size = 40) { s.toggleLock() }
            Box(Modifier.clip(d.buttonShape).background(d.buttonBg).clickable { touched(); s.togglePanel(Panel.SPEED) }.padding(horizontal = 10.dp, vertical = 9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Speed, "Speed", tint = Color.White, modifier = Modifier.size(18.dp))
                    Text(" ${"%.2g".format(s.speed)}x", color = Color.White, fontSize = 13.sp)
                }
            }
            // Filters: plain white when off, multicolour when a filter is on
            Box(Modifier.size(40.dp).clip(d.buttonShape).background(d.buttonBg).clickable { touched(); s.togglePanel(Panel.FILTERS) }, contentAlignment = Alignment.Center) {
                if (filterActive) RainbowIcon(Icons.Rounded.AutoFixHigh, "Filters (on)", 22.dp)
                else Icon(Icons.Rounded.AutoFixHigh, "Filters", tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Box(Modifier.size(40.dp).clip(d.buttonShape).background(if (autoPlay) d.accent else d.buttonBg).clickable { touched(); s.togglePanel(Panel.QUEUE) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlaylistPlay, "Queue and auto play next", tint = if (autoPlay) Color.Black else Color.White, modifier = Modifier.size(24.dp))
            }
            // the icon shows the screen position you are in now; tapping flips it
            val landscape = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            CtrlButton(if (landscape) Icons.Rounded.StayCurrentLandscape else Icons.Rounded.StayCurrentPortrait, if (landscape) "Rotate to portrait" else "Rotate to landscape", d, size = 40) { touched(); s.rotateNow() }
            CtrlButton(Icons.Rounded.AspectRatio, "Resize", d, size = 40) { touched(); s.cycleResize() }
            CtrlButton(Icons.Rounded.PictureInPictureAlt, "Picture in picture", d, size = 40) { touched(); PipHelper.enter(s.activity, s) }
        }
    }
}
