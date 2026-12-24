package com.example.ui.settings

import androidx.compose.foundation.layout.height
import com.example.ui.common.GlassSlider
import com.example.ui.common.glassCard
import com.example.ui.common.bouncy
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.example.ui.common.SquashSwitch
import android.content.Context
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import com.example.ui.common.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import coil.imageLoader
import com.example.core.Backup
import com.example.core.settings.ColorSource
import com.example.core.settings.hasWallpaper
import com.example.core.settings.isBuiltInBackground
import com.example.core.settings.FolderVideoSort
import com.example.core.settings.Settings
import com.example.core.settings.SettingsStore
import com.example.core.settings.ThemeMode
import com.example.core.settings.VideoSort
import com.example.player.PlayerDesignLabels
import com.example.player.SeekStylePicker
import com.example.ui.about.AboutDialog
import com.example.ui.about.DeveloperAvatar
import com.example.ui.about.UpdateDialog
import com.example.ui.about.currentVersion
import com.example.ui.about.fetchLatestRelease
import com.example.ui.common.ConfirmDialog
import com.example.ui.common.GlassSheet
import com.example.ui.common.crossWindowBlurSupported
import com.example.ui.lock.biometricAvailable
import com.example.ui.theme.ThemeLabels
import com.example.ui.theme.WallpaperColor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The settings are grouped into a few categories. The home page lists them, each opens its own page. */
private enum class Cat(val title: String, val hint: String, val icon: ImageVector) {
    APPEARANCE("Appearance", "Theme, colours, wallpaper, font", Icons.Rounded.Palette),
    NAVBAR("Navigation bar", "Blur, transparency, size and position", Icons.Rounded.LinearScale),
    GLASS("Glass pop-ups", "Blur behind menus and this panel", Icons.Rounded.BlurOn),
    LIBRARY("Library & feel", "Grid, sorting, swipes, vibration", Icons.Rounded.VideoLibrary),
    PLAYER("Player", "Design, seek bar, gestures, controls", Icons.Rounded.PlayCircle),
    SUBTITLES("Subtitles", "Show, background, outline", Icons.Rounded.Subtitles),
    SECURITY("Security", "App lock, secret key, fingerprint", Icons.Rounded.Lock),
    STORAGE("Storage & backup", "Clear cache and history, export, import", Icons.Rounded.Storage),
    SUPPORT("Support the developer", "Help keep Sk Player free", Icons.Rounded.Favorite),
    ABOUT("About", "Updates and the developer", Icons.Rounded.Info),
}

private fun copyToFiles(context: Context, uri: Uri, name: String): String? = runCatching {
    val out = File(context.filesDir, name)
    context.contentResolver.openInputStream(uri)!!.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
    out.absolutePath
}.getOrNull()

/**
 * The settings panel. It rises from the bottom as a glass sheet. Only the category that is open is composed,
 * so the panel is light even though there are many settings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    settings: Settings, store: SettingsStore, backup: Backup, activity: FragmentActivity,
    onClearHistory: () -> Unit, onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf<Cat?>(null) }
    var about by remember { mutableStateOf(false) }
    var whatsNew by remember { mutableStateOf(false) }
    var confirmCache by remember { mutableStateOf(false) }
    var confirmHistory by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<com.example.ui.about.UpdateInfo?>(null) }
    var pinFlow by remember { mutableStateOf<PinFlow?>(null) }
    var secretOpen by remember { mutableStateOf(false) }
    var needLock by remember { mutableStateOf(false) }
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_SHORT).show()

    // Copy the photo, then read its colour once (off the main thread) so "Wallpaper" colours need no work later.
    val pickWallpaper = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val old = store.current.wallpaperUri
            val result = withContext(Dispatchers.IO) {
                copyToFiles(context, uri, "wallpaper_${System.currentTimeMillis()}.img")?.let { it to (WallpaperColor.extractSeed(it) ?: 0) }
            }
            if (result != null) {
                store.update { it.copy(wallpaperUri = result.first, wallpaperSeed = result.second) }
                if (old != null && old.isNotBlank() && !old.isBuiltInBackground() && old != result.first) withContext(Dispatchers.IO) { runCatching { File(old).delete() } }
            } else toast("Could not read this photo")
        }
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

    GlassSheet(onDismiss, skipPartiallyExpanded = true) {
        BackHandler(enabled = page != null) { page = null }
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 8.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (page != null) IconButton({ page = null }) { Icon(Icons.Rounded.ArrowBack, "Back to settings") } else Box(Modifier.size(16.dp))
                Text(page?.title ?: "Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Crossfade(page, Modifier.weight(1f), label = "settings page") { p ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
                    if (p == null) {
                        Cat.entries.forEach { c -> CategoryRow(c) { page = c } }
                    } else when (p) {
                        Cat.APPEARANCE -> AppearancePage(settings, store, pickWallpaper = { pickWallpaper.launch("image/*") }, pickFont = { pickFont.launch("*/*") })
                        Cat.NAVBAR -> NavBarPage(settings, store)
                        Cat.GLASS -> GlassPage(settings, store)
                        Cat.LIBRARY -> LibraryPage(settings, store)
                        Cat.PLAYER -> PlayerPage(settings, store)
                        Cat.SUBTITLES -> SubtitlesPage(settings, store)
                        Cat.SECURITY -> SecurityPage(settings, store, activity, { pinFlow = it }, { secretOpen = true }, { needLock = true })
                        Cat.STORAGE -> StoragePage(backup, { confirmCache = true }, { confirmHistory = true }, { export.launch("sk-player-backup.json") }, { importer.launch(arrayOf("application/json", "*/*")) })
                        Cat.SUPPORT -> SupportPage()
                        Cat.ABOUT -> AboutPage(context, { about = true }, { store.update { it.copy(tutorialDone = false) }; onDismiss() }, { whatsNew = true }) { info -> if (info == null) toast("Could not load update information. Check your internet connection.") else update = info }
                    }
                }
            }
        }
    }

    if (about) AboutDialog { about = false }
    if (whatsNew) com.example.ui.about.WhatsNewDialog(com.example.ui.about.Changelog.releases.take(1)) { whatsNew = false }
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

// ---------------------------------------------------------------- pages

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearancePage(settings: Settings, store: SettingsStore, pickWallpaper: () -> Unit, pickFont: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dynamicOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Label("Theme type")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeLabels.forEach { (m, name) -> FilterChip(settings.theme == m, { store.update { it.copy(theme = m) } }, { Text(name) }) }
    }
    if (settings.theme == ThemeMode.AMOLED) Hint("True black background. Saves battery on OLED screens.")

    Label("Colours")
    SourceRow("App colours", "The built-in palette", settings.colorSource == ColorSource.DEFAULT, true) { store.update { it.copy(colorSource = ColorSource.DEFAULT) } }
    SourceRow(
        "Material You", if (dynamicOk) "Colours from your phone's wallpaper" else "Needs Android 12 or newer",
        settings.colorSource == ColorSource.MATERIAL_YOU, dynamicOk,
    ) { store.update { it.copy(colorSource = ColorSource.MATERIAL_YOU) } }
    SourceRow(
        "Wallpaper", if (!settings.hasWallpaper) "Colours from the picture you choose as app background" else "Colours from your app background",
        settings.colorSource == ColorSource.WALLPAPER, true,
    ) {
        if (!settings.hasWallpaper) { pickWallpaper() }
        else if (settings.wallpaperSeed == 0) {
            // a picture whose colour was not read yet (the built-in ones, or a photo chosen before this feature existed): read it now, once
            scope.launch {
                val seed = withContext(Dispatchers.IO) { WallpaperColor.extractSeed(context, settings.wallpaperUri ?: "") ?: 0 }
                store.update { it.copy(wallpaperSeed = seed, colorSource = ColorSource.WALLPAPER) }
            }
        } else store.update { it.copy(colorSource = ColorSource.WALLPAPER) }
    }

    Label("App background")
    BackgroundPicker(settings, store) { pickWallpaper() }
    if (settings.hasWallpaper) SliderRow("Photo dimming", "${(settings.appBgOpacity * 100).toInt()}%", settings.appBgOpacity, 0f..1f) { v -> store.update { it.copy(appBgOpacity = v) } }

    SliderRow("Corner radius", "${settings.cornerRadius} dp", settings.cornerRadius.toFloat(), 0f..32f) { v -> store.update { it.copy(cornerRadius = v.toInt()) } }

    Label("Font")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(pickFont) { Text("Custom font") }
        if (settings.fontUri != null) TextButton({ store.update { it.copy(fontUri = null) } }) { Text("Remove font") }
    }
    TextButton({ store.resetLook() }, Modifier.padding(top = 8.dp)) { Text("Reset appearance") }
}

@Composable
private fun NavBarPage(settings: Settings, store: SettingsStore) {
    val blurAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Hint("The floating bar at the bottom. Settings sits at its right end.")
    SliderRow(
        "Blur", if (settings.navBlur < 0.01f) "Off" else "${(settings.navBlur * 100).toInt()}%", settings.navBlur, 0f..1f, enabled = blurAvailable,
    ) { v -> store.update { it.copy(navBlur = v) } }
    if (!blurAvailable) Hint("Live blur needs Android 12 or newer. The bar stays a plain translucent glass on this phone.")
    else Hint("The blur pauses by itself in battery saver. Set it to Off if you want the lightest option.")
    SliderRow("Transparency", "${(settings.navTransparency * 100).toInt()}%", settings.navTransparency, 0f..1f) { v -> store.update { it.copy(navTransparency = v) } }
    SliderRow("Distance from bottom", "${settings.navBottomOffset} dp", settings.navBottomOffset.toFloat(), 0f..48f) { v -> store.update { it.copy(navBottomOffset = v.toInt()) } }
    SliderRow("Width", "${(settings.navWidth * 100).toInt()}%", settings.navWidth, 0.6f..1f) { v -> store.update { it.copy(navWidth = v) } }
    TextButton({ store.resetNavBar() }, Modifier.padding(top = 8.dp)) { Text("Reset navigation bar") }
}

@Composable
private fun GlassPage(settings: Settings, store: SettingsStore) {
    val context = LocalContext.current
    val supported = remember { crossWindowBlurSupported(context) }
    ToggleRow("Glass theme", settings.glassTheme) { v -> store.update { it.copy(glassTheme = v) } }
    Hint("Turn off for the normal, solid Material look everywhere outside the player.")
    if (!settings.glassTheme) return
    ToggleRow("Glass blur", settings.glassOn) { v -> store.update { it.copy(glassOn = v) } }
    Hint("Blurs the app behind selection options, menus and this settings panel. It only runs while one of them is open, so it uses nothing the rest of the time.")
    if (!supported) Hint("Your phone's system blur is not available right now (Android 11 or older, or battery saver / blur turned off in system settings). Pop-ups use a more solid glass instead.")
    SliderRow("Blur strength", "${(settings.glassBlur * 100).toInt()}%", settings.glassBlur, 0f..1f, enabled = settings.glassOn) { v -> store.update { it.copy(glassBlur = v) } }
    SliderRow("Transparency", "${(settings.glassTransparency * 100).toInt()}%", settings.glassTransparency, 0f..0.9f, enabled = settings.glassOn) { v -> store.update { it.copy(glassTransparency = v) } }
    Hint("In the video player the options use frosted glass that matches the video's thumbnail instead of a live blur.")
    TextButton({ store.resetGlass() }, Modifier.padding(top = 8.dp)) { Text("Reset glass") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryPage(settings: Settings, store: SettingsStore) {
    Label("Grid size (1 = list)")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (1..3).forEach { n -> FilterChip(settings.gridSize == n, { store.update { it.copy(gridSize = n) } }, { Text("$n") }) } }
    Label("Video sort")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VideoSort.entries.forEach { s -> FilterChip(settings.gallerySort == s, { store.update { it.copy(gallerySort = s) } }, { Text(sortLabel(s)) }) }
    }
    Label("Videos inside a folder")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FolderVideoSort.entries.forEach { s -> FilterChip(settings.folderSort == s, { store.update { it.copy(folderSort = s) } }, { Text(s.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }) }
    }
    Label("Behaviour")
    ToggleRow("Swipe to change tabs", settings.swipeTabs) { v -> store.update { it.copy(swipeTabs = v) } }
    ToggleRow("Vibration", settings.vibration) { v -> store.update { it.copy(vibration = v) } }
    ToggleRow("Trash sound when deleting", settings.deleteSound) { v -> store.update { it.copy(deleteSound = v) } }
    SliderRow("Toolbar offset", "${settings.toolbarOffset} dp", settings.toolbarOffset.toFloat(), 0f..48f) { v -> store.update { it.copy(toolbarOffset = v.toInt()) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerPage(settings: Settings, store: SettingsStore) {
    Label("Player design")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlayerDesignLabels.forEach { (k, v) -> FilterChip(settings.playerDesign == k, { store.update { it.copy(playerDesign = k) } }, { Text(v) }) }
    }
    Label("Seek bar design")
    SeekStylePicker(settings.seekStyle) { st -> store.update { it.copy(seekStyle = st) } }
    Label("Gestures and playback")
    ToggleRow("Hold to speed up", settings.holdToSpeed) { v -> store.update { it.copy(holdToSpeed = v) } }
    if (settings.holdToSpeed) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1.5f, 2f, 2.5f, 3f, 4f).forEach { s -> FilterChip(settings.holdSpeed == s, { store.update { it.copy(holdSpeed = s) } }, { Text("${s}x") }) }
    }
    ToggleRow("Auto rotate in player", settings.autoRotate) { v -> store.update { it.copy(autoRotate = v) } }
    ToggleRow("Auto play next", settings.autoPlayNext) { v -> store.update { it.copy(autoPlayNext = v) } }
    Label("Default quality for online videos")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("AUTO" to "Auto", "P1080" to "1080p", "P720" to "720p", "P480" to "480p", "P360" to "360p").forEach { (key, name) ->
            FilterChip(settings.onlineQuality == key, { store.update { it.copy(onlineQuality = key) } }, { Text(name) })
        }
    }
    Hint("Where YouTube and web videos start. Auto is 1080p (720p on phones with little memory). A lower quality uses less data. You can still change it for one video in the player. Videos on your phone always play at their own quality.")
    if (com.example.player.vlc.VlcSupport.AVAILABLE) {
        ToggleRow("VLC engine as backup", settings.vlcFallback) { v -> store.update { it.copy(vlcFallback = v) } }
        Hint("When a video cannot be played (a format or codec the normal player does not know), it is opened in the VLC engine, the engine of VLC player. You can also start it yourself: player > More > Play with VLC engine.")
    }
    ToggleRow("Software decoding", settings.softwareDecoding) { v -> store.update { it.copy(softwareDecoding = v) } }
    Hint("Off: the phone's hardware decodes, and the software decoder (FFmpeg) takes over when the hardware cannot play a video or its sound. On: software first. Try it when a video is green, black, stutters or has no sound. Applies from the next video.")
    ToggleRow("Status bar in player", settings.playerStatusBar) { v -> store.update { it.copy(playerStatusBar = v) } }
    Hint("Keeps the transparent status bar (time, battery) visible over the video.")
    Label("Controls")
    SliderRow("Controls shade", "${(settings.playerBgOpacity * 100).toInt()}%", settings.playerBgOpacity, 0f..1f) { v -> store.update { it.copy(playerBgOpacity = v) } }
    SliderRow("Button opacity", "${(settings.navButtonOpacity / 0.6f * 100).toInt()}%", settings.navButtonOpacity, 0f..0.6f) { v -> store.update { it.copy(navButtonOpacity = v) } }
}

@Composable
private fun SubtitlesPage(settings: Settings, store: SettingsStore) {
    ToggleRow("Show subtitles", settings.subtitlesOn) { v -> store.update { it.copy(subtitlesOn = v) } }
    ToggleRow("Background", settings.subtitleBackground) { v -> store.update { it.copy(subtitleBackground = v) } }
    ToggleRow("Outline", settings.subtitleOutline) { v -> store.update { it.copy(subtitleOutline = v) } }
    Hint("Colour, sync and position are also available inside the player.")
}

@Composable
private fun SecurityPage(
    settings: Settings, store: SettingsStore, activity: FragmentActivity,
    startPin: (PinFlow) -> Unit, openSecret: () -> Unit, needLock: () -> Unit,
) {
    if (!settings.hasLock) FilledTonalButton({ startPin(PinFlow.SET) }) { Text("Set app lock code") }
    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton({ startPin(PinFlow.CHANGE) }) { Text("Change code") }
        TextButton({ startPin(PinFlow.REMOVE) }) { Text("Remove lock") }
    }
    if (settings.hasLock && !settings.hasSecret) Text("A secret key is required to use the lock. Please set one.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
    FilledTonalButton({ if (settings.hasLock) openSecret() else needLock() }, Modifier.padding(top = 8.dp)) { Text(if (settings.hasSecret) "Change Secret Key" else "Set Secret Key") }
    if (settings.hasLock && biometricAvailable(activity)) ToggleRow("Unlock with fingerprint", settings.fingerprint) { v -> store.update { it.copy(fingerprint = v) } }
}

@Composable
private fun StoragePage(backup: Backup, clearCache: () -> Unit, clearHistory: () -> Unit, exportData: () -> Unit, importData: () -> Unit) {
    Label("Clear")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(clearCache) { Text("Clear Cache") }
        FilledTonalButton(clearHistory) { Text("Clear History") }
    }
    Label("Backup")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(exportData) { Text("Export Data") }
        FilledTonalButton(importData) { Text("Import Data") }
    }
    val context = LocalContext.current
    var auto by remember { mutableStateOf(backup.autoTarget != null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }.isSuccess) {
            backup.autoTarget = uri
            auto = true
        }
    }
    ToggleRow("Auto backup", auto) { on -> if (on) pick.launch("sk-player-auto-backup.json") else { backup.autoTarget = null; auto = false } }
    Hint("Pick a file once and it is rewritten after every settings change.")
    Hint("A backup holds your settings, playlists, history and saved streams. The lock code is never included.")
}

@Composable
private fun AboutPage(context: Context, openAbout: () -> Unit, showTutorial: () -> Unit, showWhatsNew: () -> Unit, onUpdate: (com.example.ui.about.UpdateInfo?) -> Unit) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    ActionLine(Icons.Rounded.SystemUpdate, if (checking) "Checking for updates..." else "Check for updates  (v${currentVersion(context)})") {
        if (!checking) scope.launch { checking = true; onUpdate(fetchLatestRelease(context)); checking = false }
    }
    ActionLine(Icons.Rounded.NewReleases, "What's new in this version", showWhatsNew)
    ActionLine(Icons.Rounded.Info, "Show the tutorial again", showTutorial)
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = openAbout).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        DeveloperAvatar(28.dp)
        Text("App Developer", Modifier.padding(start = 12.dp))
    }
}

// ---------------------------------------------------------------- pieces

private fun sortLabel(s: VideoSort) = when (s) {
    VideoSort.NAME_ASC -> "Name A-Z"; VideoSort.NAME_DESC -> "Name Z-A"
    VideoSort.DATE_ASC -> "Oldest"; VideoSort.DATE_DESC -> "Newest"
    VideoSort.SIZE_ASC -> "Smallest"; VideoSort.SIZE_DESC -> "Largest"
}

@Composable
private fun CategoryRow(c: Cat, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).bouncy(source).clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh) // solid card: no glass, no rim
            .clickable(source, LocalIndication.current, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(c.icon, null, tint = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(c.title, fontWeight = FontWeight.Medium, fontSize = 16.sp)
            Text(c.hint, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ActionLine(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(text, Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun SourceRow(title: String, subtitle: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f).clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null, enabled = enabled, modifier = Modifier.padding(horizontal = 8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun Label(text: String) = Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))

@Composable private fun Hint(text: String) = Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 2.dp))

@Composable
private fun SliderRow(title: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean = true, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f).padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f))
            Text(valueText, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        GlassSlider(value.coerceIn(range.start, range.endInclusive), onChange, range, enabled)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).glassCard(MaterialTheme.shapes.medium, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)).padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f)); SquashSwitch(checked, onChange)
    }
}
