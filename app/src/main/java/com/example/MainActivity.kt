package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.content.res.Configuration
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.fragment.app.FragmentActivity
import com.example.core.PlayItem
import com.example.player.PlayerHost
import com.example.ui.app.AppRoot
import com.example.ui.lock.LockScreen
import com.example.ui.theme.SkTheme

/** FragmentActivity because BiometricPrompt needs it. */
class MainActivity : FragmentActivity() {
    private var locked by mutableStateOf(false)
    private var external by mutableStateOf<PlayItem?>(null)
    private val graph get() = application.graph

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        // no grey strip behind 3-button navigation: the content shows through
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        locked = graph.settings.current.hasLock && savedInstanceState == null
        if (savedInstanceState == null) handleIntent(intent)
        startService(Intent(this, AppCleanupService::class.java))
        setContent {
            val settings by graph.settings.state.collectAsState()
            if (locked && settings.hasLock) {
                SkTheme(settings.theme, settings.fontUri, settings.cornerRadius) {
                    LockScreen(graph.settings, settings, this, onUnlocked = { locked = false })
                }
            } else {
                AppRoot(this, graph, external) { external = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleIntent(intent) }

    /** Videos opened from other apps ("Open with"). */
    private fun handleIntent(i: Intent?) {
        val uri: Uri = i?.takeIf { it.action == Intent.ACTION_VIEW }?.data ?: return
        val name = if (uri.scheme == "content") runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c: Cursor -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() else uri.lastPathSegment
        external = PlayItem("x$uri", name ?: "Video", uri.toString())
    }

    override fun onStop() {
        super.onStop()
        graph.settings.flush()
        // Leaving the app (home, recents) pauses the video. Picture-in-Picture only starts from its button in the player.
        if (!isChangingConfigurations && !isInPictureInPictureMode) PlayerHost.session?.pause()
        // lock again after leaving the app, unless a video keeps playing in a Picture-in-Picture window
        if (!isChangingConfigurations && graph.settings.current.hasLock && PlayerHost.session?.isPlaying != true) locked = true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) && PlayerHost.onVolumeKey(keyCode == KeyEvent.KEYCODE_VOLUME_UP)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PlayerHost.onPipChanged(isInPictureInPictureMode)
        // the small window was closed (the activity is not even started): stop the sound
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) PlayerHost.session?.pause()
    }
}
