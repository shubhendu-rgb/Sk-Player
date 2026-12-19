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
import com.example.core.youtube.YoutubeResolver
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
                SkTheme(settings) {
                    LockScreen(graph.settings, settings, this, onUnlocked = { locked = false })
                }
            } else {
                AppRoot(this, graph, external) { external = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleIntent(intent) }

    /**
     * Opened from another app: a video file ("Open with"), a YouTube link shared with Share > Sk Player, or a YouTube link
     * tapped in another app. A shared text can hold a title and a link ("Song name https://youtu.be/..."); the link is used.
     */
    private fun handleIntent(i: Intent?) {
        i ?: return
        when (i.action) {
            Intent.ACTION_SEND -> {
                val text = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
                val link = Regex("""https?://[^\s<>"']+""").findAll(text).map { it.value.trimEnd('.', ',', ')', ';') }
                    .firstOrNull { YoutubeResolver.isYoutubeUrl(it) } ?: return
                external = youtubeItem(link)
            }
            Intent.ACTION_VIEW -> {
                val uri: Uri = i.data ?: return
                if (uri.scheme == "http" || uri.scheme == "https") {
                    val link = uri.toString()
                    if (YoutubeResolver.isYoutubeUrl(link)) external = youtubeItem(link)
                    return
                }
                val name = if (uri.scheme == "content") runCatching {
                    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c: Cursor -> if (c.moveToFirst()) c.getString(0) else null }
                }.getOrNull() else uri.lastPathSegment
                external = PlayItem("x$uri", name ?: "Video", uri.toString())
            }
        }
    }

    private fun youtubeItem(link: String) = PlayItem("s$link", "YouTube", link)

    override fun onStart() {
        super.onStart()
        // back on screen: the picture comes back (it was switched off while only the sound played)
        PlayerHost.session?.exitBackgroundAudio()
    }

    override fun onStop() {
        super.onStop()
        graph.settings.flush()
        val session = PlayerHost.session
        if (!isChangingConfigurations && !isInPictureInPictureMode) {
            // "Play as audio in background" (Tracks panel): a playing video goes on as sound only. Otherwise leaving the app pauses it.
            // Picture-in-Picture only starts from its button in the player.
            if (session != null && session.isPlaying && graph.settings.current.backgroundAudio) session.enterBackgroundAudio() else session?.pause()
        }
        // lock again after leaving the app, unless a video keeps playing in a Picture-in-Picture window or as background audio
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
