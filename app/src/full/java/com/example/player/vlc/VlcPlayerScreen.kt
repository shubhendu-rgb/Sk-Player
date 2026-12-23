package com.example.player.vlc

import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.core.PlayItem
import com.example.core.formatDuration
import kotlinx.coroutines.delay
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * The screen of the libVLC engine: picture, a few controls (play / pause, 10 seconds, previous / next, seek bar) and a Tracks &
 * more panel (audio, subtitles, speed, picture shape, audio sync). Tap shows or hides the controls, double tap on the left or
 * right side jumps 10 seconds.
 */
@Composable
fun VlcPlayerScreen(
    item: PlayItem,
    startMs: Long,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onEnded: () -> Boolean,
    onProgress: (PlayItem, Long, Long) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    // libVLC is native code: if it cannot start on this phone, say so instead of crashing
    val engine = remember { runCatching { VlcEngine(context.applicationContext) }.getOrNull() }
    if (engine == null) {
        BackHandler(onBack = onClose)
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xCC000000)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("The VLC engine could not start on this phone.", color = Color.White, fontSize = 14.sp)
                TextButton(onClose) { Text("Close", color = MaterialTheme.colorScheme.primary) }
            }
        }
        return
    }
    VlcPlayerContent(engine, item, startMs, hasPrevious, hasNext, onPrevious, onNext, onEnded, onProgress, onClose)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VlcPlayerContent(
    engine: VlcEngine,
    item: PlayItem,
    startMs: Long,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onEnded: () -> Boolean,
    onProgress: (PlayItem, Long, Long) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember { var c = context; while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext; c as android.app.Activity }
    var controls by remember { mutableStateOf(true) }
    var panel by remember { mutableStateOf(false) }
    var interaction by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }

    // the end of a video: go on with the next one when the list has one (and the setting says so)
    engine.onEnded = { onEnded() }

    LaunchedEffect(item.id) { engine.open(item, startMs) }

    // full screen, any orientation, screen stays on (the layout below keeps it on)
    DisposableEffect(Unit) {
        val window = activity.window
        val before = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            c.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = before
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            onProgress(item, engine.currentPositionMs(), engine.durationMs)
            engine.release()
        }
    }

    // progress for history, every 5 seconds while playing
    LaunchedEffect(item.id) {
        while (true) {
            delay(5_000)
            if (engine.isPlaying) onProgress(item, engine.currentPositionMs(), engine.durationMs)
        }
    }
    // the controls hide by themselves
    LaunchedEffect(controls, engine.isPlaying, panel, interaction) {
        if (controls && engine.isPlaying && !panel) { delay(3_500); controls = false }
    }

    // a failed video shows only the error card
    LaunchedEffect(engine.error) { if (engine.error != null) { controls = false; panel = false } }

    BackHandler { if (panel) panel = false else onClose() }

    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
            detectTapGestures(
                onTap = { if (panel) panel = false else controls = !controls },
                onDoubleTap = { p ->
                    if (engine.seekable) {
                        if (p.x < size.width / 2) engine.seekBy(-10_000) else engine.seekBy(10_000)
                        interaction++
                    }
                },
            )
        },
    ) {
        AndroidView(
            factory = { ctx -> VLCVideoLayout(ctx).also { engine.attach(it) } },
            update = { it.keepScreenOn = (engine.isPlaying || engine.buffering) && engine.error == null },   // on while playing, the phone's timeout when paused
            modifier = Modifier.fillMaxSize(),
            onRelease = { engine.detach() },
        )

        if (engine.buffering && engine.error == null) CircularProgressIndicator(Modifier.align(Alignment.Center).size(44.dp), color = MaterialTheme.colorScheme.primary)

        engine.error?.let { msg ->
            Column(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(20.dp)).background(Color(0xCC000000)).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(msg, color = Color.White, fontSize = 14.sp)
                Row {
                    TextButton({ engine.open(item, engine.currentPositionMs()) }) { Text("Retry", color = MaterialTheme.colorScheme.primary) }
                    TextButton(onClose) { Text("Close", color = Color.White) }
                }
            }
        }

        if (controls && !panel && engine.error == null) {
            // top: back, title, the panel
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                    .statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton(Icons.Rounded.ArrowBack, "Back", onClose)
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Text(item.title, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("VLC engine", color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                }
                RoundButton(Icons.Rounded.Tune, "Tracks and more", { panel = true })
            }

            // middle: the main buttons
            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Rounded.SkipPrevious, "Previous", { onPrevious(); interaction++ }, enabled = hasPrevious)
                RoundButton(Icons.Rounded.Replay10, "Back 10 seconds", { engine.seekBy(-10_000); interaction++ }, enabled = engine.seekable)
                RoundButton(if (engine.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (engine.isPlaying) "Pause" else "Play", { engine.toggle(); interaction++ }, big = true)
                RoundButton(Icons.Rounded.Forward10, "Forward 10 seconds", { engine.seekBy(10_000); interaction++ }, enabled = engine.seekable)
                RoundButton(Icons.Rounded.SkipNext, "Next", { onNext(); interaction++ }, enabled = hasNext)
            }

            // bottom: time and seek bar
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                val duration = engine.durationMs
                val shown = if (dragging) dragValue.toLong() else engine.positionMs
                if (duration > 0 && engine.seekable) {
                    Slider(
                        value = shown.coerceIn(0L, duration).toFloat(),
                        onValueChange = { dragging = true; dragValue = it; interaction++ },
                        onValueChangeFinished = { engine.seekTo(dragValue.toLong()); dragging = false },
                        valueRange = 0f..duration.toFloat(),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDuration(shown), color = Color.White, fontSize = 12.sp)
                    Text(if (duration > 0) formatDuration(duration) else "Live", color = Color.White, fontSize = 12.sp)
                }
            }
        }

        if (panel && engine.error == null) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 420.dp)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Tracks and more (VLC engine)", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)

                PanelLabel("Audio track")
                if (engine.audioTracks.isEmpty()) PanelHint("No audio tracks found")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    engine.audioTracks.forEach { t -> FilterChip(engine.audioId == t.id, { engine.selectAudio(t.id) }, { Text(t.name, maxLines = 1) }) }
                }

                PanelLabel("Subtitles")
                if (engine.subtitleTracks.isEmpty()) PanelHint("No subtitle tracks found")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    engine.subtitleTracks.forEach { t -> FilterChip(engine.subtitleId == t.id, { engine.selectSubtitle(t.id) }, { Text(t.name, maxLines = 1) }) }
                }

                PanelLabel("Speed")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s -> FilterChip(engine.speed == s, { engine.setSpeed(s) }, { Text("${s}x") }) }
                }

                PanelLabel("Picture")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        MediaPlayer.ScaleType.SURFACE_BEST_FIT to "Fit", MediaPlayer.ScaleType.SURFACE_FILL to "Stretch",
                        MediaPlayer.ScaleType.SURFACE_FIT_SCREEN to "Crop", MediaPlayer.ScaleType.SURFACE_16_9 to "16:9",
                        MediaPlayer.ScaleType.SURFACE_4_3 to "4:3", MediaPlayer.ScaleType.SURFACE_ORIGINAL to "Original",
                    ).forEach { (type, name) -> FilterChip(engine.scale == type, { engine.setScale(type) }, { Text(name) }) }
                }

                PanelLabel("Audio sync")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ engine.setAudioDelay(engine.audioDelayMs - 100) }) { Text("-100") }
                    TextButton({ engine.setAudioDelay(engine.audioDelayMs - 10) }) { Text("-10") }
                    Text(
                        if (engine.audioDelayMs == 0) "In sync" else "${if (engine.audioDelayMs > 0) "+" else ""}${engine.audioDelayMs} ms",
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    TextButton({ engine.setAudioDelay(engine.audioDelayMs + 10) }) { Text("+10") }
                    TextButton({ engine.setAudioDelay(engine.audioDelayMs + 100) }) { Text("+100") }
                }
                TextButton({ engine.setAudioDelay(0) }) { Text("Reset audio sync") }
                PanelHint("Sound before the picture? Press + (the sound plays later). Sound after the picture? Press - (earlier).")

                TextButton({ panel = false }) { Text("Close") }
            }
        }
    }
}

@Composable
private fun PanelLabel(text: String) = Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)

@Composable
private fun PanelHint(text: String) = Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit, enabled: Boolean = true, big: Boolean = false) {
    Box(
        Modifier.size(if (big) 64.dp else 46.dp).clip(CircleShape).background(Color.Black.copy(alpha = if (big) 0.45f else 0.30f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, Modifier.size(if (big) 36.dp else 26.dp), tint = Color.White.copy(alpha = if (enabled) 1f else 0.35f))
    }
}
