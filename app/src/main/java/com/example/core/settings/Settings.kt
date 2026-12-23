package com.example.core.settings

import androidx.compose.runtime.Immutable
import com.google.gson.annotations.SerializedName

/** The three theme types. The alternates let old backups (which used the removed themes) still load. */
enum class ThemeMode {
    @SerializedName(value = "DAY", alternate = ["LIGHT", "BASIC_LIGHT", "MY_THEME_LIGHT", "DAWN_GLOW", "OCEAN_BREEZE", "SPRING_MORNING"]) DAY,
    @SerializedName(value = "DARK", alternate = ["SYSTEM", "COSMIC", "AMBER", "FOREST", "PURPLE", "MY_THEME"]) DARK,
    @SerializedName("AMOLED") AMOLED,
}

/** The app background of a new install: the Spider-Man picture that ships inside the app. "" in [Settings.wallpaperUri] means no background. */
const val DEFAULT_WALLPAPER = "asset:backgrounds/spiderman.jpg"

/** Coil model for a background: a picture inside the app ("asset:...") or a file of the person's own photo. */
fun backgroundModel(path: String): Any = if (path.startsWith("asset:")) "file:///android_asset/" + path.removePrefix("asset:") else java.io.File(path)

fun String.isBuiltInBackground() = startsWith("asset:")

/** True when the app shows a background picture. */
val Settings.hasWallpaper: Boolean get() = !wallpaperUri.isNullOrBlank()

/** Where the accent colours come from. */
enum class ColorSource { DEFAULT, MATERIAL_YOU, WALLPAPER }

enum class VideoSort { NAME_ASC, NAME_DESC, DATE_ASC, DATE_DESC, SIZE_ASC, SIZE_DESC }

enum class FolderVideoSort { DATE, TITLE, SIZE }

enum class SeekStyle { DEFAULT, WAVY, SLIM, SQUIGGLY }

/** Every user setting in one immutable snapshot. UI reads one StateFlow instead of 40 separate ones. */
@Immutable
data class Settings(
    // look
    val theme: ThemeMode = ThemeMode.DARK,
    val colorSource: ColorSource = ColorSource.DEFAULT,
    val wallpaperUri: String? = DEFAULT_WALLPAPER,   // "asset:..." = built-in picture, a file path = own photo, "" = none
    val wallpaperSeed: Int = 0,             // accent colour taken once from the chosen photo, 0 = none
    val fontUri: String? = null,
    val cornerRadius: Int = 20,
    val toolbarOffset: Int = 0,
    val navButtonOpacity: Float = 0.15f,    // player control buttons
    val appBgOpacity: Float = 0.55f,        // how strongly the theme colour covers the wallpaper
    // floating navigation bar
    val navBlur: Float = 0.2f,              // 0 = no blur
    val navTransparency: Float = 0.8f,      // 1 = fully see-through
    val navBottomOffset: Int = 20,          // dp above the system navigation bar
    val navWidth: Float = 0.86f,            // fraction of the screen width
    // glass behind pop-ups (selection options, settings). Only active while one is open.
    val playerStatusBar: Boolean = false,   // keep the (transparent) status bar visible over the video
    val tutorialDone: Boolean = false,
    val lastSeenVersion: Int = 0,           // versionCode whose "What's new" was shown (0 = never)
    val libraryBaselineMs: Long = 0L,       // videos added after this moment count as "new" until they are played
    val glassTheme: Boolean = true,
    val glassOn: Boolean = true,
    val glassBlur: Float = 0.6f,
    val glassTransparency: Float = 0.35f,
    // library
    val gallerySort: VideoSort = VideoSort.DATE_DESC,
    val folderSort: FolderVideoSort = FolderVideoSort.DATE,
    val gridSize: Int = 1,
    val folderOrder: List<String> = emptyList(),
    val swipeTabs: Boolean = true,
    val vibration: Boolean = true,
    val deleteSound: Boolean = true,
    // player
    val playerDesign: String = "MIDNIGHT",
    val playerBgOpacity: Float = 0.70f,
    val seekStyle: SeekStyle = SeekStyle.SQUIGGLY,
    val videoFilter: String = "ORIGINAL",
    val videoEnhance: Int = 0,              // auto enhance: 0 off, 1 low, 2 medium, 3 high
    val resizeMode: Int = 0,
    val autoRotate: Boolean = true,
    val autoPlayNext: Boolean = true,
    val repeatMode: Int = 0,                // 0 off, 1 repeat this video, 2 shuffle
    val holdToSpeed: Boolean = true,
    val holdSpeed: Float = 2f,
    val onlineQuality: String = "AUTO",     // start quality of YouTube and web streams: AUTO, P1080, P720, P480, P360
    val vlcFallback: Boolean = true,       // when a video cannot be played, the VLC engine tries it
    val softwareDecoding: Boolean = false,  // FFmpeg software decoders first (MX Player "SW"); off = hardware first, software as the backup
    val backgroundAudio: Boolean = false,   // keep playing as audio only when the app is left (home button, screen off)
    // subtitles
    val subtitlesOn: Boolean = true,
    val subtitleBackground: Boolean = false,
    val subtitleColor: Int = -1, // white
    val subtitleOutline: Boolean = true,
    val subdlKey: String = "",             // the person's own SubDL API key; blank = the built-in key (10 searches a day)
    val subtitleSearchLang: String = "",   // blank = no language chosen yet: the player asks for one before the first search
    // audio effects
    val eqEnabled: Boolean = false,
    val eqPreset: Int = -1,
    val eqBands: Map<Int, Int> = emptyMap(),
    val bassBoost: Int = 0,
    val virtualizer: Int = 0,
    // security (only hashes are stored, never the code itself)
    val lockHash: String = "",
    val lockSalt: String = "",
    val secretHash: String = "",
    val secretSalt: String = "",
    val wrongAttempts: Int = 0,
    val fingerprint: Boolean = false,
    // status saver
    val statusFolderUri: String? = null,
    // one-time flags
    val hiddenHintSeen: Boolean = false,
    val dismissedUpdate: String = "",
) {
    val hasLock: Boolean get() = lockHash.isNotEmpty()
    val hasSecret: Boolean get() = secretHash.isNotEmpty()
}
