package com.example.player

import com.example.ui.common.SquashSwitch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.ui.common.combinedClickableCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import com.example.core.settings.SeekStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Remove
import com.example.ui.common.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import com.example.core.settings.Settings
import com.example.core.settings.SettingsStore

@Composable
private fun Chip(label: String, selected: Boolean, d: DesignSpec, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (selected) d.accent else d.onPanel.copy(alpha = 0.12f))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
    ) { Text(label, color = if (selected) Color.Black else d.onPanel, fontSize = 13.sp, maxLines = 1) }
}

@Composable
private fun Section(title: String, d: DesignSpec, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(title, color = d.onPanel.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
        content()
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, d: DesignSpec, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = d.onPanel, modifier = Modifier.weight(1f))
        SquashSwitch(checked, onChange)
    }
}

@Composable
private fun SliderRow(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, d: DesignSpec, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = d.onPanel, modifier = Modifier.weight(1f))
            Text(valueText, color = d.accent, fontSize = 13.sp)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

/** Repeat: off / this video / shuffle. Shown in the queue and in the three dot menu. (Auto play next is its own switch.) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepeatRow(s: PlayerSession, settings: Settings, d: DesignSpec) {
    Section("Repeat & shuffle", d) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Off", settings.repeatMode == RepeatMode.OFF, d) { s.setRepeat(RepeatMode.OFF) }
            Chip("Repeat this video", settings.repeatMode == RepeatMode.ONE, d) { s.setRepeat(RepeatMode.ONE) }
            Chip("Shuffle", settings.repeatMode == RepeatMode.SHUFFLE, d) { s.setRepeat(RepeatMode.SHUFFLE) }
        }
        if (settings.repeatMode == RepeatMode.SHUFFLE) Text(
            "Plays the videos in random order, each one once before any repeats. Next and Previous follow the shuffle too.",
            color = d.onPanel.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** The picture of the video that is playing. The panels use it to tint their frosted background. */
val LocalPlayerThumb = androidx.compose.runtime.compositionLocalOf<String?> { null }

/**
 * Frosted glass that matches the video: the video's thumbnail is decoded at a tiny size and stretched back up (that smoothing
 * is the frost), then covered with the panel colour. It is drawn once and never re-blurred, so it costs nothing while the video plays.
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.FrostedBackdrop(uri: String?, d: DesignSpec) {
    val context = androidx.compose.ui.platform.LocalContext.current
    if (uri != null) {
        val request = remember(uri) {
            coil.request.ImageRequest.Builder(context)
                .data(com.example.core.youtube.YoutubeResolver.thumbnailUrl(uri) ?: com.example.core.media.VideoThumb(uri))
                .size(coil.size.Size(48, 48)).precision(coil.size.Precision.INEXACT).build()
        }
        coil.compose.AsyncImage(
            model = request, contentDescription = null, modifier = Modifier.matchParentSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
        )
    }
    // panel colour over the picture: the frost
    Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(d.panel.copy(alpha = 0.55f), d.panel.copy(alpha = 0.80f)))))
    // soft light edge at the top, like frosted glass catching light
    Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), endY = 220f)))
}

/** Side panel in landscape, bottom sheet in portrait. A tap on the dark area closes it. Frosted glass in the video's colours. */
@Composable
fun PanelFrame(title: String, d: DesignSpec, onClose: () -> Unit, content: @Composable () -> Unit) {
    val thumb = LocalPlayerThumb.current
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.40f))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)) {
        val landscape = maxWidth > maxHeight
        val frame = if (landscape) Modifier.align(Alignment.CenterEnd).width(380.dp).fillMaxHeight().imePadding()
        else Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().heightIn(max = maxHeight * 0.72f)
        Box(
            frame.clip(RoundedCornerShape(24.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        ) {
            FrostedBackdrop(thumb, d)
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = d.onPanel, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = d.onPanel) }
                }
                Column(Modifier.verticalScroll(rememberScrollState())) { content() }
            }
        }
    }
}

/**
 * What plays next, in the same single-column design as the Videos tab: thumbnail with its length, title below.
 * At the top: the auto play next switch. Tap a video to jump to it.
 */
@Composable
fun QueuePanel(s: PlayerSession, settings: Settings, d: DesignSpec, onClose: () -> Unit) = PanelFrame("Queue", d, onClose) {
    ToggleRow("Auto play next", settings.autoPlayNext, d) { s.toggleAutoPlay() }
    RepeatRow(s, settings, d)
    Text(
        when {
            s.queueIsRelated && s.queue.size > 1 -> "Related videos from YouTube · ${s.queueIndex + 1} of ${s.queue.size}"
            s.queueIsRelated -> "Looking for related videos…"
            s.queue.size > 1 -> "${s.queueIndex + 1} of ${s.queue.size}"
            else -> "Only this video is in the list."
        },
        color = d.onPanel.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp),
    )
    // a long folder can hold hundreds of videos: only the rows on screen are built
    val state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (s.queueIndex - 1).coerceAtLeast(0))
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp), state = state) {
        itemsIndexed(s.queue, key = { _, it -> it.id }) { i, it ->
            val current = i == s.queueIndex
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .background(if (current) d.accent.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable { if (!current) s.onPlayAtCallback?.invoke(i); onClose() }
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.width(132.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small).background(d.onPanel.copy(alpha = 0.10f))) {
                    // a channel has no video picture: its logo (or a TV icon) is shown instead
                    if (it.isLive) {
                        if (!it.logo.isNullOrEmpty()) coil.compose.AsyncImage(it.logo, null, Modifier.fillMaxSize().padding(10.dp))
                        else Icon(androidx.compose.material.icons.Icons.Rounded.LiveTv, null, Modifier.align(Alignment.Center).size(32.dp), tint = d.onPanel.copy(alpha = 0.7f))
                    } else com.example.ui.common.Thumb(it.uri, Modifier.fillMaxSize())
                    if (it.durationMs > 0) com.example.ui.local.Badge(com.example.core.formatDuration(it.durationMs), Modifier.align(Alignment.BottomEnd))
                    if (current) Icon(Icons.Rounded.PlayArrow, "Playing", Modifier.align(Alignment.Center).size(28.dp), tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(it.title, color = if (current) d.accent else d.onPanel, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, fontSize = 14.sp)
                    Text(if (current) "Playing now" else "${i + 1}", color = d.onPanel.copy(alpha = 0.6f), fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeedPanel(s: PlayerSession, d: DesignSpec, onClose: () -> Unit) = PanelFrame("Playback Speed", d, onClose) {
    Text("${"%.2f".format(s.speed)}x", color = d.accent, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    Slider(value = s.speed, onValueChange = { s.setSpeed(Math.round(it * 20) / 20f) }, valueRange = 0.25f..2f)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { Chip("${it}x", s.speed == it, d) { s.setSpeed(it) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EffectsPanel(s: PlayerSession, settings: Settings, store: SettingsStore, d: DesignSpec, onClose: () -> Unit) = PanelFrame("Audio Effects", d, onClose) {
    val info = s.fx.info
    fun commit(change: (Settings) -> Settings) { store.update(change); s.fx.apply(store.current) }

    Section("Volume (above 100% is boosted)", d) {
        Slider(value = s.volume, onValueChange = { s.adjustVolume(it - s.volume) }, valueRange = 0f..(if (s.fx.boostSupported) 2f else 1f))
        Text("${(s.volume * 100).toInt()}%", color = d.onPanel, fontSize = 12.sp)
    }
    if (info == null) {
        Text("Equalizer is not available on this device.", color = d.onPanel.copy(alpha = 0.7f))
    } else {
        ToggleRow("Equalizer", settings.eqEnabled, d) { on -> commit { it.copy(eqEnabled = on, eqBands = if (on && it.eqBands.isEmpty()) s.fx.currentBands() else it.eqBands) } }
        if (settings.eqEnabled) {
            Section("Presets", d) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Custom", settings.eqPreset < 0, d) { commit { it.copy(eqPreset = -1) } }
                    info.presets.forEachIndexed { i, name ->
                        Chip(name, settings.eqPreset == i, d) {
                            commit { it.copy(eqPreset = i) }
                            commit { it.copy(eqBands = s.fx.currentBands()) } // show the preset's band values on the sliders
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (band in 0 until info.bands) {
                    val level = settings.eqBands[band] ?: 0
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${level / 100}", color = d.onPanel, fontSize = 11.sp)
                        Box(Modifier.width(44.dp).height(140.dp), contentAlignment = Alignment.Center) {
                            Slider(
                                value = level.toFloat(),
                                onValueChange = { v -> commit { it.copy(eqPreset = -1, eqBands = it.eqBands + (band to v.toInt())) } },
                                valueRange = info.minLevel.toFloat()..info.maxLevel.toFloat(),
                                modifier = Modifier.requiredWidth(140.dp).rotate(-90f),
                            )
                        }
                        Text(if (info.centerHz[band] >= 1000) "${info.centerHz[band] / 1000}k" else "${info.centerHz[band]}", color = d.onPanel.copy(alpha = 0.7f), fontSize = 11.sp)
                    }
                }
            }
        }
    }
    if (s.fx.bassSupported) Section("Bass Boost", d) {
        Slider(value = settings.bassBoost.toFloat(), onValueChange = { v -> commit { it.copy(bassBoost = v.toInt()) } }, valueRange = 0f..1000f)
    }
    if (s.fx.virtSupported) Section("3D Audio (Virtualizer)", d) {
        Slider(value = settings.virtualizer.toFloat(), onValueChange = { v -> commit { it.copy(virtualizer = v.toInt()) } }, valueRange = 0f..1000f)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TracksPanel(s: PlayerSession, settings: Settings, d: DesignSpec, onClose: () -> Unit) = PanelFrame("Tracks", d, onClose) {
    Section("Select Audio Language", d) {
        if (s.audioTracks.isEmpty()) Text("No embedded tracks found", color = d.onPanel.copy(alpha = 0.7f))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.audioTracks.forEach { Chip(it.label, it.selected, d) { s.selectTrack(it) } }
        }
    }
    DisposableEffect(Unit) { s.watchOutputs(true); onDispose { s.watchOutputs(false) } }
    Section("Audio output", d) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Automatic", s.outputId == -1, d) { s.selectOutput(null) }
            s.outputs.forEach { o -> Chip(o.label, s.outputId == o.id, d) { s.selectOutput(o) } }
        }
        Text(
            "Choose where the sound plays: the phone speaker, a wired headset or a Bluetooth device that is connected now.",
            color = d.onPanel.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
        )
    }
    Section("Audio sync", d) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { s.adjustAudioDelay(-100) }) { Icon(Icons.Rounded.Remove, "Sound earlier", tint = d.onPanel) }
            Text(
                if (s.audioDelayMs == 0) "In sync" else "${if (s.audioDelayMs > 0) "+" else ""}${s.audioDelayMs} ms",
                color = d.onPanel, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            IconButton(onClick = { s.adjustAudioDelay(100) }) { Icon(Icons.Rounded.Add, "Sound later", tint = d.onPanel) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("-10 ms", false, d) { s.adjustAudioDelay(-10) }
            Chip("Reset", s.audioDelayMs == 0, d) { s.setAudioDelay(0) }
            Chip("+10 ms", false, d) { s.adjustAudioDelay(10) }
        }
        Text(
            "Sound before the picture? Press + (the sound plays later). Sound after the picture? Press - (earlier). Only for this video.",
            color = d.onPanel.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
        )
    }
    Section("Background play", d) {
        ToggleRow("Play as audio in background", settings.backgroundAudio, d) { s.setBackgroundAudio(it) }
        Text(
            "When you leave the app or turn the screen off, the video goes on as sound only. The picture is switched off, so it uses less battery and data. " +
                "Open the app again and the video is back. Pause, Next and Previous are in the notification (allow notifications for the buttons).",
            color = d.onPanel.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
        )
    }
    Section("Subtitle Track", d) {
        if (s.textTracks.isEmpty()) Text("No embedded tracks found", color = d.onPanel.copy(alpha = 0.7f))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.textTracks.forEach { Chip(it.label, it.selected, d) { s.selectTrack(it) } }
        }
    }
    Section("All embedded tracks", d) {
        val all = s.videoTracks + s.audioTracks + s.textTracks
        if (all.isEmpty()) Text("No embedded tracks found", color = d.onPanel.copy(alpha = 0.7f))
        all.forEach {
            val kind = when (it.type) { C.TRACK_TYPE_VIDEO -> "Video"; C.TRACK_TYPE_AUDIO -> "Audio"; else -> "Subtitle" }
            Text("$kind: ${it.label}${if (it.detail.isNotEmpty()) " (${it.detail})" else ""}${if (it.selected) "  •  active" else ""}",
                color = d.onPanel, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 3.dp))
        }
    }
}

private val SubtitleColors = listOf(Color.White, Color(0xFFFFEB3B), Color(0xFF00E5FF), Color(0xFF76FF03), Color(0xFFFF80AB), Color(0xFFFFAB40))

@Composable
fun SubtitlesPanel(s: PlayerSession, settings: Settings, store: SettingsStore, d: DesignSpec, onClose: () -> Unit) {
  val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) s.addCustomSubtitle(uri)
  }
  PanelFrame("Subtitles", d, onClose) {
    ToggleRow("Show subtitles", settings.subtitlesOn, d) { s.setSubtitlesEnabled(it) }
    Section("Your own subtitle file", d) {
        Text(s.customSubName?.let { "Using: $it" } ?: "Pick an .srt, .vtt, .ass or .ttml file for this video.", color = d.onPanel, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(if (s.customSubName == null) "Add subtitle file" else "Change file", false, d) { picker.launch(arrayOf("*/*")) }
            if (s.customSubName != null) Chip("Remove", false, d) { s.removeCustomSubtitle() }
        }
    }
    OnlineSubtitlesSection(s, settings, store, d)
    Section("Sync (later only)", d) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { s.adjustSubtitleDelay(-50) }) { Icon(Icons.Rounded.Remove, "Less delay", tint = d.onPanel) }
            Text("${s.subtitleDelayMs} ms delay", color = d.onPanel, modifier = Modifier.weight(1f))
            IconButton(onClick = { s.adjustSubtitleDelay(50) }) { Icon(Icons.Rounded.Add, "More delay", tint = d.onPanel) }
        }
    }
    Section("Vertical position", d) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { s.moveSubtitles(-20f) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Move up", tint = d.onPanel) }
            Text("Move up / down", color = d.onPanel, modifier = Modifier.weight(1f))
            IconButton(onClick = { s.moveSubtitles(20f) }) { Icon(Icons.Rounded.KeyboardArrowDown, "Move down", tint = d.onPanel) }
        }
    }
    Section("Text colour", d) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SubtitleColors.forEach { c ->
                Box(Modifier.size(if (settings.subtitleColor == c.toArgb()) 36.dp else 28.dp).clip(CircleShape).background(c)
                    .clickable { store.update { it.copy(subtitleColor = c.toArgb()) } })
            }
        }
    }
    ToggleRow("Background", settings.subtitleBackground, d) { v -> store.update { it.copy(subtitleBackground = v) } }
    ToggleRow("Outline", settings.subtitleOutline, d) { v -> store.update { it.copy(subtitleOutline = v) } }
    Chip("Reset sync and position", false, d) { s.resetSubtitleSync() }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FiltersPanel(s: PlayerSession, settings: Settings, d: DesignSpec, onClose: () -> Unit) = PanelFrame("Filters", d, onClose) {
    Section("Auto enhance", d) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EnhanceLevels.forEachIndexed { i, l -> Chip(l.label, settings.videoEnhance == i, d) { s.setEnhance(i) } }
        }
        Text(
            if (SharpenShader.supported) "Improves contrast, colour and sharpness automatically while the video plays."
            else "Improves contrast and colour automatically. Sharpness needs Android 13 or newer.",
            color = d.onPanel.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
        )
        if (settings.videoEnhance > 0) Text("Uses a little more power while it is on.", color = d.onPanel.copy(alpha = 0.7f), fontSize = 12.sp)
    }
    Section("Filters", d) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VideoFilters.forEach { f -> Chip(f.label, settings.videoFilter == f.key, d) { s.setFilter(f.key) } }
        }
    }
    Box(Modifier.padding(top = 12.dp)) { Chip("Reset", false, d) { s.setFilter("ORIGINAL"); s.setEnhance(0) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QualityPanel(s: PlayerSession, d: DesignSpec, onClose: () -> Unit) = PanelFrame("Quality & Codec", d, onClose) {
    if (s.isLocalVideo) {
        // a file on this phone has one picture quality: its own. Nothing is lowered, so the panel shows what the file really is.
        val info = s.videoInfo
        Section("Original quality", d) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(d.onPanel.copy(alpha = 0.08f)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (info == null) Text("Reading the video…", color = d.onPanel.copy(alpha = 0.7f), fontSize = 13.sp)
                else {
                    Text(info.label, color = d.accent, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("${info.width} × ${info.height}", color = d.onPanel, fontSize = 14.sp)
                    Text(
                        listOfNotNull(info.codec, info.fps?.let { "${Math.round(it)} fps" }, info.kbps.takeIf { it > 0 }?.let { if (it >= 1000) "${"%.1f".format(it / 1000f)} Mbps" else "$it kbps" }).joinToString(" · "),
                        color = d.onPanel.copy(alpha = 0.8f), fontSize = 13.sp,
                    )
                }
            }
            Row(Modifier.padding(top = 8.dp)) { Chip("Original", true, d) { } }
            Text(
                "Videos from your phone always play at their own quality, so nothing is lowered. Lower qualities are for online streams.",
                color = d.onPanel.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
            )
        }
    } else {
        Section("Maximum quality", d) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoQuality.entries.forEach { Chip(it.label, s.quality == it, d) { s.setQuality(it) } }
            }
        }
    }
    Section("Preferred codec", d) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VideoCodec.entries.forEach { Chip(it.label, s.codec == it, d) { s.setCodec(it) } }
        }
    }
}

/** A rounded "chat bar": text on the left, a round button on the right. Used for the search bar and the API key bar. */
@Composable
private fun PillBar(
    value: String, onChange: (String) -> Unit, placeholder: String, d: DesignSpec, imeAction: ImeAction, onIme: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(d.onPanel.copy(alpha = 0.12f)).padding(start = 18.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(end = 8.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, color = d.onPanel.copy(alpha = 0.5f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true, modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = d.onPanel, fontSize = 14.sp), cursorBrush = SolidColor(d.accent),
                keyboardOptions = KeyboardOptions(imeAction = imeAction), keyboardActions = KeyboardActions(onSearch = { onIme() }, onDone = { onIme() }, onSend = { onIme() }),
            )
        }
        trailing()
    }
}

@Composable
private fun RoundButton(d: DesignSpec, active: Boolean = true, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(
        Modifier.size(40.dp).background(if (active) d.accent else d.onPanel.copy(alpha = 0.18f), CircleShape)
            .combinedClickableCompat(onClick = onClick, onLongClick = onLongClick, shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun OnlineSubtitlesSection(s: PlayerSession, settings: Settings, store: SettingsStore, d: DesignSpec) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = LocalHapticFeedback.current
    var query by remember(s.item?.id) { mutableStateOf(OnlineSubtitles.cleanTitle(s.item?.title.orEmpty())) }
    var lang by remember { mutableStateOf(settings.subtitleSearchLang) }
    var langOpen by remember { mutableStateOf(false) }       // the language list starts collapsed
    var keyText by remember(settings.subdlKey) { mutableStateOf(settings.subdlKey) }
    LaunchedEffect(Unit) { s.refreshSubQuota() }

    fun toast(t: String) = android.widget.Toast.makeText(context, t, android.widget.Toast.LENGTH_SHORT).show()
    val langLabel = OnlineSubtitles.languages.firstOrNull { it.code == lang }?.label

    val search = {
        if (lang.isBlank()) { langOpen = true; toast("Select a language first") }   // open the list and ask
        else s.searchSubtitlesOnline(query, lang)
    }
    val webSearch = {
        openUrl(context, "https://www.google.com/search?q=" + android.net.Uri.encode(listOfNotNull(query, langLabel, "subtitles srt").joinToString(" ")))
    }
    val saveKey = {
        val k = keyText.trim()
        store.update { it.copy(subdlKey = k) }
        toast(if (k.isBlank()) "Key removed. The free key is used again." else "Key saved")
    }

    Section("Find subtitles online", d) {
        Column(Modifier.fillMaxWidth().animateContentSize()) {
            // the search bar: the video's name, with the search button at its end. Press and hold the button to search the web.
            PillBar(query, { query = it }, "Movie or show name (add S01E02 or E05 for episodes)", d, ImeAction.Search, search) {
                RoundButton(d, onClick = { search() }, onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); webSearch() }) {
                    if (s.subSearching) CircularProgressIndicator(Modifier.size(20.dp), color = Color.Black, strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.Search, "Search (hold to search the web)", tint = Color.Black)
                }
            }

            // the language row: collapsed until it is tapped, or until a search is started without a language
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(d.onPanel.copy(alpha = 0.08f))
                    .clickable { langOpen = !langOpen }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Language", color = d.onPanel.copy(alpha = 0.7f), fontSize = 12.sp)
                Text(
                    langLabel ?: "Select a language", color = if (langLabel == null) d.accent else d.onPanel, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(start = 10.dp),
                )
                Icon(if (langOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, if (langOpen) "Collapse" else "Expand", tint = d.onPanel)
            }
            if (langOpen) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OnlineSubtitles.languages.forEach { l ->
                    Chip(l.label, lang == l.code, d) { lang = l.code; langOpen = false; store.update { it.copy(subtitleSearchLang = l.code) } }
                }
            }

            s.subStatus?.let { Text(it, color = d.onPanel.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }

            // An episode search: the results that fit the video are highlighted, and the list scrolls to the first one by itself.
            val exactAt = s.subResults.indexOfFirst { it.match == OnlineSubtitles.Match.EXACT }
            val focusAt = if (exactAt >= 0) exactAt else s.subResults.indexOfFirst { it.match == OnlineSubtitles.Match.PACK }
            val focus = remember { BringIntoViewRequester() }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            LaunchedEffect(s.subResults) { if (focusAt >= 0) { delay(300); runCatching { focus.bringIntoView() } } }
            if (focusAt >= 0 && s.subResults.size > 4) Row(Modifier.padding(top = 6.dp)) {
                Chip("Jump to episode ${s.subTarget?.episode ?: ""}".trim(), false, d) { scope.launch { runCatching { focus.bringIntoView() } } }
            }
            s.subResults.forEachIndexed { i, r ->
                val busy = s.subDownloading == r.downloadUrl
                val exact = r.match == OnlineSubtitles.Match.EXACT
                val pack = r.match == OnlineSubtitles.Match.PACK
                val shape = MaterialTheme.shapes.small
                Column(
                    Modifier.fillMaxWidth().padding(top = 6.dp)
                        .then(if (i == focusAt) Modifier.bringIntoViewRequester(focus) else Modifier)
                        .clip(shape)
                        .background(when { exact -> d.accent.copy(alpha = 0.30f); pack -> d.accent.copy(alpha = 0.16f); else -> d.onPanel.copy(alpha = 0.08f) })
                        .then(if (exact) Modifier.border(1.5.dp, d.accent, shape) else Modifier)
                        .clickable { s.downloadOnlineSubtitle(r, lang) }.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    if (r.label.isNotBlank() || exact) Text(
                        (if (exact) "✓ " else "") + r.label.ifBlank { "Episode ${s.subTarget?.episode ?: ""}".trim() } + (if (exact) " · matches your video" else if (pack) " · has your episode" else ""),
                        color = if (exact || pack) d.accent else d.onPanel.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    )
                    Text(r.title, color = d.onPanel, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (busy) "Downloading…" else listOf(r.language, r.author).filter { it.isNotBlank() }.joinToString(" · "),
                        color = d.onPanel.copy(alpha = 0.6f), fontSize = 11.sp,
                    )
                }
            }

            // the API key bar: looks like a chat box. It shows only the key the person added; the built-in key is never shown.
            Text(
                if (settings.subdlKey.isBlank()) "Add your own API key" else "Your API key", color = d.onPanel.copy(alpha = 0.7f),
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
            )
            PillBar(keyText, { keyText = it.trim() }, "Paste your SubDL API key", d, ImeAction.Send, saveKey) {
                RoundButton(d, active = keyText.trim() != settings.subdlKey.trim(), onClick = { saveKey() }) {
                    Icon(Icons.AutoMirrored.Rounded.Send, "Save key", Modifier.size(20.dp), tint = if (keyText.trim() != settings.subdlKey.trim()) Color.Black else d.onPanel.copy(alpha = 0.6f))
                }
            }
            Text(
                if (settings.subdlKey.isBlank()) "No key needed: ${s.subFreeLeft} of ${OnlineSubtitles.FREE_PER_DAY} free searches left today. A key of your own has no limit."
                else "Using your own key, no daily limit. Clear the box and tap send to use the free key again.",
                color = d.onPanel.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
            )
            Row(Modifier.padding(top = 8.dp)) { Chip("Get free key", false, d) { openUrl(context, OnlineSubtitles.KEY_PAGE) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepPanel(s: PlayerSession, d: DesignSpec, onClose: () -> Unit) = PanelFrame("Sleep timer", d, onClose) {
    var now by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    // the countdown is only drawn (and only ticks) while this panel is open
    LaunchedEffect(s.sleepEndAtMs) { while (s.sleepEndAtMs > 0L) { now = android.os.SystemClock.elapsedRealtime(); delay(1000) } }
    val left = (s.sleepEndAtMs - now).coerceAtLeast(0L)
    Text(
        when {
            s.sleepAtEnd -> "Pauses when this video ends"
            s.sleepEndAtMs > 0L -> "Pauses in ${com.example.core.formatDuration(left)}"
            else -> "Off"
        },
        color = d.accent, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(5, 10, 15, 30, 45, 60, 90).forEach { m -> Chip("$m min", false, d) { s.startSleepTimer(m); onClose() } }
        if (s.item?.isLive != true) Chip("End of video", s.sleepAtEnd, d) { s.sleepAtEndOfVideo(); onClose() }
    }
    if (s.sleepEndAtMs > 0L || s.sleepAtEnd) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.sleepEndAtMs > 0L) Chip("+5 min", false, d) { s.addSleepMinutes(5) }
        Chip("Turn off", false, d) { s.cancelSleep(); s.showHud("Sleep timer off") }
    }
    Text("The video pauses when time is up. Nothing runs in between, so it uses no extra battery.",
        color = d.onPanel.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MorePanel(s: PlayerSession, settings: Settings, store: SettingsStore, d: DesignSpec, onShare: () -> Unit, onClose: () -> Unit) = PanelFrame("More", d, onClose) {
    Section("Tools", d) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Speed", false, d) { s.panel = Panel.SPEED }
            Chip("Audio Effects", false, d) { s.panel = Panel.EFFECTS }
            Chip("Tracks & Output", false, d) { s.panel = Panel.TRACKS }
            Chip("Subtitles", false, d) { s.panel = Panel.SUBTITLES }
            Chip("Filters", false, d) { s.panel = Panel.FILTERS }
            Chip("Quality & Codec", false, d) { s.panel = Panel.QUALITY }
            Chip("Queue", false, d) { s.panel = Panel.QUEUE }
            Chip(if (s.sleepEndAtMs > 0L || s.sleepAtEnd) "Sleep timer (on)" else "Sleep timer", s.sleepEndAtMs > 0L || s.sleepAtEnd, d) { s.panel = Panel.SLEEP }
            if (s.canUseVlc) Chip("Play with VLC engine", false, d) { onClose(); s.switchToVlc() }
            Chip("Share", false, d) { onClose(); onShare() }
        }
    }
    Section("Playback", d) {
        ToggleRow("Auto play next", settings.autoPlayNext, d) { s.toggleAutoPlay() }
        RepeatRow(s, settings, d)
        ToggleRow("Rotate to fit video", settings.autoRotate, d) { s.toggleAutoRotate() }
        ToggleRow("Hold to speed up", settings.holdToSpeed, d) { v -> store.update { it.copy(holdToSpeed = v) } }
        if (settings.holdToSpeed) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1.5f, 2f, 2.5f, 3f, 4f).forEach { sp -> Chip("${sp}x", settings.holdSpeed == sp, d) { store.update { it.copy(holdSpeed = sp) } } }
        }
        ToggleRow("Status bar in player", settings.playerStatusBar, d) { v -> store.update { it.copy(playerStatusBar = v) } }
    }
    Section("Player design", d) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayerDesignLabels.forEach { (k, v) -> Chip(v, settings.playerDesign == k, d) { store.update { it.copy(playerDesign = k) } } }
        }
    }
    Section("Seek bar design", d) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SeekStyle.entries.forEach { st -> Chip(st.name.lowercase().replaceFirstChar { c -> c.uppercase() }, settings.seekStyle == st, d) { store.update { it.copy(seekStyle = st) } } }
        }
    }
    Section("Controls", d) {
        SliderRow("Controls shade", "${(settings.playerBgOpacity * 100).toInt()}%", settings.playerBgOpacity, 0f..1f, d) { v -> store.update { it.copy(playerBgOpacity = v) } }
        SliderRow("Button opacity", "${(settings.navButtonOpacity / 0.6f * 100).toInt()}%", settings.navButtonOpacity, 0f..0.6f, d) { v -> store.update { it.copy(navButtonOpacity = v) } }
    }
}
