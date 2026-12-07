package com.example.core.settings

import androidx.compose.runtime.Immutable

enum class ThemeMode {
    SYSTEM, LIGHT, BASIC_LIGHT, MY_THEME_LIGHT, DAWN_GLOW, OCEAN_BREEZE, SPRING_MORNING,
    COSMIC, AMBER, FOREST, PURPLE, MY_THEME
}

enum class VideoSort { NAME_ASC, NAME_DESC, DATE_ASC, DATE_DESC, SIZE_ASC, SIZE_DESC }

enum class FolderVideoSort { DATE, TITLE, SIZE }

enum class SeekStyle { DEFAULT, WAVY, SLIM, SQUIGGLY }

/** Every user setting in one immutable snapshot. UI reads one StateFlow instead of 40 separate ones. */
@Immutable
data class Settings(
    // look
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val wallpaperUri: String? = null,
    val fontUri: String? = null,
    val cornerRadius: Int = 20,
    val toolbarOffset: Int = 0,
    val transparentNav: Boolean = true,
    val uiBlur: Boolean = false,
    val navButtonOpacity: Float = 0.15f,
    val appBgOpacity: Float = 0.55f,        // how strongly the theme colour covers the wallpaper
    // library
    val gallerySort: VideoSort = VideoSort.NAME_ASC,
    val folderSort: FolderVideoSort = FolderVideoSort.DATE,
    val gridSize: Int = 1,
    val folderOrder: List<String> = emptyList(),
    val swipeTabs: Boolean = true,
    val vibration: Boolean = true,
    val deleteSound: Boolean = true,
    // player
    val playerDesign: String = "MIDNIGHT",
    val playerBgOpacity: Float = 0.70f,
    val seekStyle: SeekStyle = SeekStyle.DEFAULT,
    val videoFilter: String = "ORIGINAL",
    val resizeMode: Int = 0,
    val autoRotate: Boolean = true,
    val autoPlayNext: Boolean = true,
    val holdToSpeed: Boolean = true,
    val holdSpeed: Float = 2f,
    // subtitles
    val subtitlesOn: Boolean = true,
    val subtitleBackground: Boolean = false,
    val subtitleColor: Int = -1, // white
    val subtitleOutline: Boolean = true,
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
