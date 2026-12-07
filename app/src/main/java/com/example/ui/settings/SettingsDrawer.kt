package com.example.ui.settings

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import coil.imageLoader
import com.example.core.Backup
import com.example.core.settings.FolderVideoSort
import com.example.core.settings.SeekStyle
import com.example.core.settings.Settings
import com.example.core.settings.SettingsStore
import com.example.core.settings.VideoSort
import com.example.player.PlayerDesignLabels
import com.example.player.SeekStylePicker
import com.example.ui.about.AboutDialog
import com.example.ui.about.DeveloperAvatar
import com.example.ui.about.UpdateDialog
import com.example.ui.about.fetchLatestRelease
import com.example.ui.about.currentVersion
import com.example.ui.common.ConfirmDialog
import com.example.ui.common.PlainField
import com.example.ui.lock.biometricAvailable
import com.example.ui.theme.ThemeLabels
import java.io.File
import kotlinx.coroutines.launch

private enum class Group(val title: String, val icon: ImageVector) {
    APPEARANCE("Appearance & Style", Icons.Rounded.Palette),
    CONTROLS("Control UI", Icons.Rounded.Tune),
    LAYOUT("Layout & Sorting", Icons.Rounded.Sort),
    PLAYER("Player", Icons.Rounded.PlayCircle),
    SUBTITLES("Subtitles", Icons.Rounded.Subtitles),
    STORAGE("Clear Storage", Icons.Rounded.CleaningServices),
    SECURITY("Security", Icons.Rounded.Lock),
    BACKUP("Data Backup", Icons.Rounded.Backup),
}

private fun copyToFiles(context: Context, uri: Uri, name: String): String? = runCatching {
    val out = File(context.filesDir, name)
    context.contentResolver.openInputStream(uri)!!.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
    out.absolutePath
}.getOrNull()

/**
 * Drawer content. Only one group is expanded at a time and only the expanded group is composed.
 * The drawer itself is composed only while it is open (see AppRoot).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDrawer(
    settings: Settings, store: SettingsStore, backup: Backup, activity: FragmentActivity,
    onClearHistory: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf<Group?>(null) }
    var about by remember { mutableStateOf(false) }
    var confirmCache by remember { mutableStateOf(false) }
    var confirmHistory by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<com.example.ui.about.UpdateInfo?>(null) }
    var pinFlow by remember { mutableStateOf<PinFlow?>(null) }
    var secretOpen by remember { mutableStateOf(false) }
    var needLock by remember { mutableStateOf(false) }
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_SHORT).show()

    val pickWallpaper = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) copyToFiles(context, uri, "wallpaper_${System.currentTimeMillis()}.img")?.let { p -> store.update { it.copy(wallpaperUri = p) } }
    }
    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) copyToFiles(context, uri, "custom_font.ttf")?.let { p -> store.update { it.copy(fontUri = p) }; toast("Font applied") }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { toast(if (backup.export(uri)) "Backup saved" else "Backup failed") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { toast(if (backup.import(uri)) "Backup restored" else "Could not read this backup") }
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Text("Sk Player", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp))
        Group.entries.forEach { g ->
            GroupHeader(g.icon, g.title, open == g) { open = if (open == g) null else g }
            if (open == g) Column(Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                when (g) {
                    Group.APPEARANCE -> {
                        Label("Theme")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeLabels.forEach { (m, name) -> FilterChip(settings.theme == m, { store.update { it.copy(theme = m) } }, { Text(name) }) }
                        }
                        Label("Corner radius: ${settings.cornerRadius} dp")
                        Slider(settings.cornerRadius.toFloat(), { v -> store.update { it.copy(cornerRadius = v.toInt()) } }, valueRange = 0f..32f)
                        ToggleRow("UI blur (uses more battery)", settings.uiBlur) { v -> store.update { it.copy(uiBlur = v) } }
                        ToggleRow("Transparent navigation bar", settings.transparentNav) { v -> store.update { it.copy(transparentNav = v) } }
                        Label("Button opacity")
                        Slider(settings.navButtonOpacity, { v -> store.update { it.copy(navButtonOpacity = v) } }, valueRange = 0f..0.6f)
                        Label("App background opacity: ${(settings.appBgOpacity * 100).toInt()}%")
                        Slider(settings.appBgOpacity, { v -> store.update { it.copy(appBgOpacity = v) } }, valueRange = 0f..1f)
                        if (settings.wallpaperUri == null) Text("Select a photo below to see the background change.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Label("Player controls shade: ${(settings.playerBgOpacity * 100).toInt()}%")
                        Slider(settings.playerBgOpacity, { v -> store.update { it.copy(playerBgOpacity = v) } }, valueRange = 0f..1f)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton({ pickWallpaper.launch("image/*") }) { Text(if (settings.wallpaperUri == null) "Select Photo" else "Change Photo") }
                            FilledTonalButton({ pickFont.launch("*/*") }) { Text("Custom font") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (settings.wallpaperUri != null) TextButton({ store.update { it.copy(wallpaperUri = null) } }) { Text("Remove photo") }
                            if (settings.fontUri != null) TextButton({ store.update { it.copy(fontUri = null) } }) { Text("Remove font") }
                            TextButton({ store.resetLook() }) { Text("Reset") }
                        }
                    }
                    Group.CONTROLS -> {
                        ToggleRow("Swipe to change tabs", settings.swipeTabs) { v -> store.update { it.copy(swipeTabs = v) } }
                        ToggleRow("Hold to speed up", settings.holdToSpeed) { v -> store.update { it.copy(holdToSpeed = v) } }
                        if (settings.holdToSpeed) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1.5f, 2f, 2.5f, 3f, 4f).forEach { s -> FilterChip(settings.holdSpeed == s, { store.update { it.copy(holdSpeed = s) } }, { Text("${s}x") }) }
                        }
                        ToggleRow("Vibration", settings.vibration) { v -> store.update { it.copy(vibration = v) } }
                        ToggleRow("Trash sound when deleting", settings.deleteSound) { v -> store.update { it.copy(deleteSound = v) } }
                        ToggleRow("Auto rotate in player", settings.autoRotate) { v -> store.update { it.copy(autoRotate = v) } }
                        ToggleRow("Auto play next", settings.autoPlayNext) { v -> store.update { it.copy(autoPlayNext = v) } }
                        Label("Toolbar offset: ${settings.toolbarOffset} dp")
                        Slider(settings.toolbarOffset.toFloat(), { v -> store.update { it.copy(toolbarOffset = v.toInt()) } }, valueRange = 0f..48f)
                    }
                    Group.LAYOUT -> {
                        Label("Grid size (1 = list)")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (1..4).forEach { n -> FilterChip(settings.gridSize == n, { store.update { it.copy(gridSize = n) } }, { Text("$n") }) } }
                        Label("Video sort")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VideoSort.entries.forEach { s -> FilterChip(settings.gallerySort == s, { store.update { it.copy(gallerySort = s) } }, { Text(sortLabel(s)) }) }
                        }
                        Label("Videos inside a folder")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FolderVideoSort.entries.forEach { s -> FilterChip(settings.folderSort == s, { store.update { it.copy(folderSort = s) } }, { Text(s.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }) }
                        }
                    }
                    Group.PLAYER -> {
                        Label("Player design")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PlayerDesignLabels.forEach { (k, v) -> FilterChip(settings.playerDesign == k, { store.update { it.copy(playerDesign = k) } }, { Text(v) }) }
                        }
                        Label("Seek bar design")
                        SeekStylePicker(settings.seekStyle) { st -> store.update { it.copy(seekStyle = st) } }
                    }
                    Group.SUBTITLES -> {
                        ToggleRow("Show subtitles", settings.subtitlesOn) { v -> store.update { it.copy(subtitlesOn = v) } }
                        ToggleRow("Background", settings.subtitleBackground) { v -> store.update { it.copy(subtitleBackground = v) } }
                        ToggleRow("Outline", settings.subtitleOutline) { v -> store.update { it.copy(subtitleOutline = v) } }
                        Text("Colour, sync and position are also available inside the player.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Group.STORAGE -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton({ confirmCache = true }) { Text("Clear Cache") }
                            FilledTonalButton({ confirmHistory = true }) { Text("Clear History") }
                        }
                    }
                    Group.SECURITY -> {
                        if (!settings.hasLock) FilledTonalButton({ pinFlow = PinFlow.SET }) { Text("Set app lock code") }
                        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton({ pinFlow = PinFlow.CHANGE }) { Text("Change code") }
                            TextButton({ pinFlow = PinFlow.REMOVE }) { Text("Remove lock") }
                        }
                        if (settings.hasLock && !settings.hasSecret) Text("A secret key is required to use the lock. Please set one.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
                        FilledTonalButton({ if (settings.hasLock) secretOpen = true else needLock = true }, Modifier.padding(top = 4.dp)) { Text(if (settings.hasSecret) "Change Secret Key" else "Set Secret Key") }
                        if (settings.hasLock && biometricAvailable(activity)) ToggleRow("Unlock with fingerprint", settings.fingerprint) { v -> store.update { it.copy(fingerprint = v) } }
                    }
                    Group.BACKUP -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton({ export.launch("sk-player-backup.json") }) { Text("Export Data") }
                        FilledTonalButton({ importer.launch(arrayOf("application/json", "*/*")) }) { Text("Import Data") }
                    }
                }
            }
        }
        GroupHeader(Icons.Rounded.SystemUpdate, "Updates  (v${currentVersion(context)})", false) {
            scope.launch {
                toast("Checking for updates...")
                val info = fetchLatestRelease(context)
                if (info == null) toast("Could not load update information. Check your internet connection.") else update = info
            }
        }
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { about = true }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            DeveloperAvatar(28.dp)
            Text("App Developer", Modifier.padding(start = 12.dp))
        }
    }

    if (about) AboutDialog { about = false }
    update?.let { info -> UpdateDialog(info, onLater = { store.update { it.copy(dismissedUpdate = info.version) } }) { update = null } }
    if (confirmCache) ConfirmDialog("Clear Cache", "Remove cached thumbnails and temporary files?", "Clear", {
        context.imageLoader.memoryCache?.clear(); context.imageLoader.diskCache?.clear()
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        toast("Cache cleared")
    }, { confirmCache = false })
    if (confirmHistory) ConfirmDialog("Clear History", "Remove the Recently Played list?", "Clear", { onClearHistory(); toast("History cleared") }, { confirmHistory = false })
    pinFlow?.let { f -> PinDialogs(f, store, settings) { pinFlow = null } }
    if (secretOpen) SecretDialog(store) { secretOpen = false }
    if (needLock) NeedLockDialog(onSetLock = { pinFlow = PinFlow.SET }) { needLock = false }
}

private fun sortLabel(s: VideoSort) = when (s) {
    VideoSort.NAME_ASC -> "Name A-Z"; VideoSort.NAME_DESC -> "Name Z-A"
    VideoSort.DATE_ASC -> "Oldest"; VideoSort.DATE_DESC -> "Newest"
    VideoSort.SIZE_ASC -> "Smallest"; VideoSort.SIZE_DESC -> "Largest"
}

@Composable
private fun GroupHeader(icon: ImageVector, title: String, expanded: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(title, Modifier.weight(1f).padding(start = 12.dp), fontWeight = FontWeight.Medium)
        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
    }
}

@Composable private fun Label(text: String) = Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f)); Switch(checked, onChange)
    }
}
