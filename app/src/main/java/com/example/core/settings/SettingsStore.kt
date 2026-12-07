package com.example.core.settings

import android.content.Context
import android.content.SharedPreferences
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
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("sk_settings", Context.MODE_PRIVATE)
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

    fun resetLook() = update {
        it.copy(
            theme = ThemeMode.SYSTEM, wallpaperUri = null, fontUri = null, cornerRadius = 20,
            toolbarOffset = 0, transparentNav = true, uiBlur = false, navButtonOpacity = 0.15f,
            appBgOpacity = 0.55f, playerBgOpacity = 0.70f
        )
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

    private fun read(): Settings {
        val d = Settings()
        val p = prefs
        return Settings(
            theme = p.enum("theme", d.theme),
            wallpaperUri = p.getString("wallpaper", null),
            fontUri = p.getString("font", null),
            cornerRadius = p.getInt("corner", d.cornerRadius),
            toolbarOffset = p.getInt("toolbar_offset", d.toolbarOffset),
            transparentNav = p.getBoolean("transparent_nav", d.transparentNav),
            uiBlur = p.getBoolean("ui_blur", d.uiBlur),
            navButtonOpacity = p.getFloat("nav_opacity", d.navButtonOpacity),
            appBgOpacity = p.getFloat("app_bg_opacity", d.appBgOpacity),
            gallerySort = p.enum("gallery_sort", d.gallerySort),
            folderSort = p.enum("folder_sort", d.folderSort),
            gridSize = p.getInt("grid", d.gridSize),
            folderOrder = (p.getString("folder_order", "") ?: "").split('\n').filter { it.isNotEmpty() },
            swipeTabs = p.getBoolean("swipe_tabs", d.swipeTabs),
            vibration = p.getBoolean("vibration", d.vibration),
            deleteSound = p.getBoolean("delete_sound", d.deleteSound),
            playerDesign = p.getString("player_design", d.playerDesign) ?: d.playerDesign,
            playerBgOpacity = p.getFloat("player_bg_opacity", d.playerBgOpacity),
            seekStyle = p.enum("seek_style", d.seekStyle),
            videoFilter = p.getString("filter", d.videoFilter) ?: d.videoFilter,
            resizeMode = p.getInt("resize", d.resizeMode),
            autoRotate = p.getBoolean("auto_rotate", d.autoRotate),
            autoPlayNext = p.getBoolean("auto_next", d.autoPlayNext),
            holdToSpeed = p.getBoolean("hold_speed_on", d.holdToSpeed),
            holdSpeed = p.getFloat("hold_speed", d.holdSpeed),
            subtitlesOn = p.getBoolean("sub_on", d.subtitlesOn),
            subtitleBackground = p.getBoolean("sub_bg", d.subtitleBackground),
            subtitleColor = p.getInt("sub_color", d.subtitleColor),
            subtitleOutline = p.getBoolean("sub_outline", d.subtitleOutline),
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
            .putString("wallpaper", s.wallpaperUri)
            .putString("font", s.fontUri)
            .putInt("corner", s.cornerRadius)
            .putInt("toolbar_offset", s.toolbarOffset)
            .putBoolean("transparent_nav", s.transparentNav)
            .putBoolean("ui_blur", s.uiBlur)
            .putFloat("nav_opacity", s.navButtonOpacity)
            .putFloat("app_bg_opacity", s.appBgOpacity)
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
            .putInt("resize", s.resizeMode)
            .putBoolean("auto_rotate", s.autoRotate)
            .putBoolean("auto_next", s.autoPlayNext)
            .putBoolean("hold_speed_on", s.holdToSpeed)
            .putFloat("hold_speed", s.holdSpeed)
            .putBoolean("sub_on", s.subtitlesOn)
            .putBoolean("sub_bg", s.subtitleBackground)
            .putInt("sub_color", s.subtitleColor)
            .putBoolean("sub_outline", s.subtitleOutline)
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
