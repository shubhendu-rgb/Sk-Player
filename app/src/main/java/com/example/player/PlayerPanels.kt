package com.example.player

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
        Switch(checked, onChange)
    }
}

/** Side panel in landscape, bottom sheet in portrait. A tap on the dark area closes it. No outlines, only filled surfaces. */
@Composable
fun PanelFrame(title: String, d: DesignSpec, onClose: () -> Unit, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)) {
        val landscape = maxWidth > maxHeight
        val frame = if (landscape) Modifier.align(Alignment.CenterEnd).width(380.dp).fillMaxHeight()
        else Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = maxHeight * 0.72f)
        Column(
            frame.clip(RoundedCornerShape(if (landscape) 24.dp else 24.dp)).background(d.panel)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = d.onPanel, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = d.onPanel) }
            }
            Column(Modifier.verticalScroll(rememberScrollState())) { content() }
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
fun TracksPanel(s: PlayerSession, d: DesignSpec, onClose: () -> Unit) = PanelFrame("Tracks", d, onClose) {
    Section("Select Audio Language", d) {
        if (s.audioTracks.isEmpty()) Text("No embedded tracks found", color = d.onPanel.copy(alpha = 0.7f))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.audioTracks.forEach { Chip(it.label, it.selected, d) { s.selectTrack(it) } }
        }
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
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VideoFilters.forEach { f -> Chip(f.label, settings.videoFilter == f.key, d) { s.setFilter(f.key) } }
    }
    Box(Modifier.padding(top = 12.dp)) { Chip("Reset", false, d) { s.setFilter("ORIGINAL") } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QualityPanel(s: PlayerSession, d: DesignSpec, onClose: () -> Unit) = PanelFrame("Quality & Codec", d, onClose) {
    Section("Maximum quality", d) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VideoQuality.entries.forEach { Chip(it.label, s.quality == it, d) { s.setQuality(it) } }
        }
    }
    Section("Preferred codec", d) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VideoCodec.entries.forEach { Chip(it.label, s.codec == it, d) { s.setCodec(it) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MorePanel(s: PlayerSession, settings: Settings, d: DesignSpec, onShare: () -> Unit, onClose: () -> Unit) = PanelFrame("More", d, onClose) {
    ToggleRow("Auto play next", settings.autoPlayNext, d) { s.toggleAutoPlay() }
    ToggleRow("Rotate to fit video", settings.autoRotate, d) { s.toggleAutoRotate() }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Speed", false, d) { s.panel = Panel.SPEED }
        Chip("Audio Effects", false, d) { s.panel = Panel.EFFECTS }
        Chip("Tracks", false, d) { s.panel = Panel.TRACKS }
        Chip("Subtitles", false, d) { s.panel = Panel.SUBTITLES }
        Chip("Filters", false, d) { s.panel = Panel.FILTERS }
        Chip("Quality & Codec", false, d) { s.panel = Panel.QUALITY }
        Chip("Share", false, d) { onClose(); onShare() }
    }
}
