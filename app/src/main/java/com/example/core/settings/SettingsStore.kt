package com.example.core.settings

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Single source of truth for settings.
 * - State updates instantly (sliders stay smooth).
 * - Disk writes are debounced into one batched commit, so dragging a slider never hammers storage.
 */
class SettingsStore(context: Context) {
    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences("sk_settings", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null

    private val _state = MutableStateFlow(read())
    val state: StateFlow<Settings> = _state.asStateFlow()
    val current: Settings get() = _state.value

    fun update(change: (Settings) -> Settings) {
        _state.update(change)
        saveJob?.cancel()
        saveJob = scope.launch { delay(400); write(_state.value) }
    }

    /** Call from Activity.onStop so nothing is lost if the process is killed. */
    fun flush() {
        saveJob?.cancel()
        write(_state.value)
    }

    private fun systemDark(): Boolean =
        (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun resetLook() = update {
        val d = Settings()
        it.copy(
            theme = if (systemDark()) ThemeMode.AMOLED else ThemeMode.DAY, colorSource = ColorSource.DEFAULT,
            wallpaperUri = d.wallpaperUri, wallpaperSeed = 0, fontUri = null, cornerRadius = d.cornerRadius,
            toolbarOffset = 0, navButtonOpacity = d.navButtonOpacity, appBgOpacity = d.appBgOpacity, playerBgOpacity = d.playerBgOpacity,
        )
    }

    fun resetNavBar() = update {
        val d = Settings()
        it.copy(navBlur = d.navBlur, navTransparency = d.navTransparency, navBottomOffset = d.navBottomOffset, navWidth = d.navWidth)
    }

    fun resetGlass() = update {
        val d = Settings()
        it.copy(glassOn = d.glassOn, glassBlur = d.glassBlur, glassTransparency = d.glassTransparency)
    }

    // ---- security ----
    fun setLockCode(code: String) = update {
        if (code.isEmpty()) it.copy(lockHash = "", lockSalt = "", wrongAttempts = 0)
        else { val salt = newSalt(); it.copy(lockHash = hash(code, salt), lockSalt = salt, wrongAttempts = 0) }
    }

    /** The lock and its secret key are always created together: a lock without a secret key is not allowed. */
    fun setLockAndSecret(code: String, word: String) = update {
        val ls = newSalt(); val ss = newSalt()
        it.copy(
            lockHash = hash(code, ls), lockSalt = ls,
            secretHash = hash(word.trim().lowercase(), ss), secretSalt = ss, wrongAttempts = 0
        )
    }

    /** Removing the lock also removes its secret key and fingerprint unlock. */
    fun removeLock() = update {
        it.copy(lockHash = "", lockSalt = "", secretHash = "", secretSalt = "", wrongAttempts = 0, fingerprint = false)
    }

    fun setSecretWord(word: String) = update {
        val salt = newSalt(); it.copy(secretHash = hash(word.trim().lowercase(), salt), secretSalt = salt)
    }

    fun checkLock(code: String): Boolean {
        val s = current
        val ok = s.hasLock && hash(code, s.lockSalt) == s.lockHash
        update { it.copy(wrongAttempts = if (ok) 0 else it.wrongAttempts + 1) }
        return ok
    }

    /** Correct secret word removes the lock, which is what "Reset Lock" does. */
    fun checkSecret(word: String): Boolean {
        val s = current
        val ok = s.secretHash.isNotEmpty() && hash(word.trim().lowercase(), s.secretSalt) == s.secretHash
        if (ok) update { it.copy(lockHash = "", lockSalt = "", secretHash = "", secretSalt = "", wrongAttempts = 0, fingerprint = false) }
        return ok
    }

    private fun newSalt(): String {
        val b = ByteArray(12); SecureRandom().nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }

    private fun hash(text: String, salt: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + text).toByteArray())
            .joinToString("") { "%02x".format(it) }

    // ---- persistence ----
    private inline fun <reified E : Enum<E>> SharedPreferences.enum(key: String, def: E): E =
        runCatching { enumValueOf<E>(getString(key, def.name) ?: def.name) }.getOrDefault(def)

    /** Old installs stored one of twelve themes. They become Day / Dark / AMOLED; a fresh install follows the phone once. */
    private fun readTheme(p: SharedPreferences): ThemeMode = when (p.getString("theme", null)) {
        null, "SYSTEM" -> if (systemDark()) ThemeMode.AMOLED else ThemeMode.DAY
        "DAY", "LIGHT", "BASIC_LIGHT", "MY_THEME_LIGHT", "DAWN_GLOW", "OCEAN_BREEZE", "SPRING_MORNING" -> ThemeMode.DAY
        "AMOLED" -> ThemeMode.AMOLED
        else -> ThemeMode.DARK
    }

    /** Old "System" and "My Theme" used the phone's dynamic colours, so they become Material You (Android 12+). */
    private fun readColorSource(p: SharedPreferences): ColorSource {
        if (p.contains("color_source")) return p.enum("color_source", ColorSource.DEFAULT)
        val old = p.getString("theme", null)
        val dynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        return if (dynamic && (old == null || old == "SYSTEM" || old == "MY_THEME" || old == "MY_THEME_LIGHT")) ColorSource.MATERIAL_YOU else ColorSource.DEFAULT
    }

    private fun read(): Settings {
        val d = Settings()
        val p = prefs
        return Settings(
            theme = readTheme(p),
            colorSource = readColorSource(p),
            wallpaperUri = p.getString("wallpaper", d.wallpaperUri),
            wallpaperSeed = p.getInt("wallpaper_seed", d.wallpaperSeed),
            fontUri = p.getString("font", null),
            cornerRadius = p.getInt("corner", d.cornerRadius),
            toolbarOffset = p.getInt("toolbar_offset", d.toolbarOffset),
            navButtonOpacity = p.getFloat("nav_opacity", d.navButtonOpacity),
            appBgOpacity = p.getFloat("app_bg_opacity", d.appBgOpacity),
            navBlur = p.getFloat("nav_blur", d.navBlur),
            navTransparency = p.getFloat("nav_transparency", d.navTransparency),
            navBottomOffset = p.getInt("nav_bottom", d.navBottomOffset),
            navWidth = p.getFloat("nav_width", d.navWidth),
            playerStatusBar = p.getBoolean("player_status_bar", d.playerStatusBar),
            tutorialDone = p.getBoolean("tutorial_done", d.tutorialDone),
            lastSeenVersion = p.getInt("last_seen_version", d.lastSeenVersion),
            libraryBaselineMs = p.getLong("library_baseline", d.libraryBaselineMs),
            glassTheme = p.getBoolean("glass_theme", d.glassTheme),
            glassOn = p.getBoolean("glass_on", d.glassOn),
            glassBlur = p.getFloat("glass_blur", d.glassBlur),
            glassTransparency = p.getFloat("glass_transparency", d.glassTransparency),
            gallerySort = p.enum("gallery_sort", d.gallerySort),
            folderSort = p.enum("folder_sort", d.folderSort),
            gridSize = p.getInt("grid", d.gridSize).coerceIn(1, 3),   // the 4-column layout was removed
            folderOrder = (p.getString("folder_order", "") ?: "").split('\n').filter { it.isNotEmpty() },
            swipeTabs = p.getBoolean("swipe_tabs", d.swipeTabs),
            vibration = p.getBoolean("vibration", d.vibration),
            deleteSound = p.getBoolean("delete_sound", d.deleteSound),
            playerDesign = p.getString("player_design", d.playerDesign) ?: d.playerDesign,
            playerBgOpacity = p.getFloat("player_bg_opacity", d.playerBgOpacity),
            seekStyle = p.enum("seek_style", d.seekStyle),
            videoFilter = p.getString("filter", d.videoFilter) ?: d.videoFilter,
            videoEnhance = p.getInt("enhance", d.videoEnhance).coerceIn(0, 3),
            resizeMode = p.getInt("resize", d.resizeMode),
            autoRotate = p.getBoolean("auto_rotate", d.autoRotate),
            autoPlayNext = p.getBoolean("auto_next", d.autoPlayNext),
            repeatMode = p.getInt("repeat_mode", d.repeatMode).coerceIn(0, 2),
            holdToSpeed = p.getBoolean("hold_speed_on", d.holdToSpeed),
            holdSpeed = p.getFloat("hold_speed", d.holdSpeed),
            backgroundAudio = p.getBoolean("bg_audio", d.backgroundAudio),
            softwareDecoding = p.getBoolean("sw_decode", d.softwareDecoding),
            vlcFallback = p.getBoolean("vlc_fallback", d.vlcFallback),
            onlineQuality = p.getString("online_quality", d.onlineQuality) ?: d.onlineQuality,
            subtitlesOn = p.getBoolean("sub_on", d.subtitlesOn),
            subtitleBackground = p.getBoolean("sub_bg", d.subtitleBackground),
            subtitleColor = p.getInt("sub_color", d.subtitleColor),
            subtitleOutline = p.getBoolean("sub_outline", d.subtitleOutline),
            subdlKey = p.getString("subdl_key", "") ?: "",
            subtitleSearchLang = p.getString("sub_search_lang", d.subtitleSearchLang) ?: d.subtitleSearchLang,
            eqEnabled = p.getBoolean("eq_on", d.eqEnabled),
            eqPreset = p.getInt("eq_preset", d.eqPreset),
            eqBands = decodeBands(p.getString("eq_bands", "") ?: ""),
            bassBoost = p.getInt("bass", d.bassBoost),
            virtualizer = p.getInt("virt", d.virtualizer),
            lockHash = p.getString("lock_hash", "") ?: "",
            lockSalt = p.getString("lock_salt", "") ?: "",
            secretHash = p.getString("secret_hash", "") ?: "",
            secretSalt = p.getString("secret_salt", "") ?: "",
            wrongAttempts = p.getInt("wrong_attempts", 0),
            fingerprint = p.getBoolean("fingerprint", false),
            statusFolderUri = p.getString("status_folder", null),
            hiddenHintSeen = p.getBoolean("hidden_hint", false),
            dismissedUpdate = p.getString("dismissed_update", "") ?: "",
        )
    }

    private fun write(s: Settings) {
        prefs.edit()
            .putString("theme", s.theme.name)
            .putString("color_source", s.colorSource.name)
            .putString("wallpaper", s.wallpaperUri ?: "")
            .putInt("wallpaper_seed", s.wallpaperSeed)
            .putString("font", s.fontUri)
            .putInt("corner", s.cornerRadius)
            .putInt("toolbar_offset", s.toolbarOffset)
            .putFloat("nav_opacity", s.navButtonOpacity)
            .putFloat("app_bg_opacity", s.appBgOpacity)
            .putFloat("nav_blur", s.navBlur)
            .putFloat("nav_transparency", s.navTransparency)
            .putInt("nav_bottom", s.navBottomOffset)
            .putFloat("nav_width", s.navWidth)
            .putBoolean("player_status_bar", s.playerStatusBar)
            .putBoolean("tutorial_done", s.tutorialDone)
            .putInt("last_seen_version", s.lastSeenVersion)
            .putLong("library_baseline", s.libraryBaselineMs)
            .putBoolean("glass_theme", s.glassTheme)
            .putBoolean("glass_on", s.glassOn)
            .putFloat("glass_blur", s.glassBlur)
            .putFloat("glass_transparency", s.glassTransparency)
            .putString("gallery_sort", s.gallerySort.name)
            .putString("folder_sort", s.folderSort.name)
            .putInt("grid", s.gridSize)
            .putString("folder_order", s.folderOrder.joinToString("\n"))
            .putBoolean("swipe_tabs", s.swipeTabs)
            .putBoolean("vibration", s.vibration)
            .putBoolean("delete_sound", s.deleteSound)
            .putString("player_design", s.playerDesign)
            .putFloat("player_bg_opacity", s.playerBgOpacity)
            .putString("seek_style", s.seekStyle.name)
            .putString("filter", s.videoFilter)
            .putInt("enhance", s.videoEnhance)
            .putInt("resize", s.resizeMode)
            .putBoolean("auto_rotate", s.autoRotate)
            .putBoolean("auto_next", s.autoPlayNext)
            .putInt("repeat_mode", s.repeatMode)
            .putBoolean("hold_speed_on", s.holdToSpeed)
            .putFloat("hold_speed", s.holdSpeed)
            .putBoolean("bg_audio", s.backgroundAudio)
            .putBoolean("sw_decode", s.softwareDecoding)
            .putBoolean("vlc_fallback", s.vlcFallback)
            .putString("online_quality", s.onlineQuality)
            .putBoolean("sub_on", s.subtitlesOn)
            .putBoolean("sub_bg", s.subtitleBackground)
            .putInt("sub_color", s.subtitleColor)
            .putBoolean("sub_outline", s.subtitleOutline)
            .putString("subdl_key", s.subdlKey)
            .putString("sub_search_lang", s.subtitleSearchLang)
            .putBoolean("eq_on", s.eqEnabled)
            .putInt("eq_preset", s.eqPreset)
            .putString("eq_bands", s.eqBands.entries.joinToString(",") { "${it.key}:${it.value}" })
            .putInt("bass", s.bassBoost)
            .putInt("virt", s.virtualizer)
            .putString("lock_hash", s.lockHash)
            .putString("lock_salt", s.lockSalt)
            .putString("secret_hash", s.secretHash)
            .putString("secret_salt", s.secretSalt)
            .putInt("wrong_attempts", s.wrongAttempts)
            .putBoolean("fingerprint", s.fingerprint)
            .putString("status_folder", s.statusFolderUri)
            .putBoolean("hidden_hint", s.hiddenHintSeen)
            .putString("dismissed_update", s.dismissedUpdate)
            .apply()
    }

    private fun decodeBands(raw: String): Map<Int, Int> =
        raw.split(',').mapNotNull {
            val p = it.split(':')
            val k = p.getOrNull(0)?.toIntOrNull(); val v = p.getOrNull(1)?.toIntOrNull()
            if (k != null && v != null) k to v else null
        }.toMap()
}
