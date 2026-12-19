package com.example

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.player.PlayerHost
import com.example.player.PlayerNotifications

/**
 * Keeps the app alive while a video plays as audio in the background ("Play as audio in background" in Tracks).
 * It plays nothing itself: the player stays in the player screen. This service only owns the media notification as a
 * foreground notification, so Android does not stop the sound when the app is left or the screen turns off.
 * It runs only while background audio is on and a video is open, and it is stopped as soon as the player closes.
 */
class BackgroundAudioService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val session = PlayerHost.session
        // Android requires a foreground notification right after the service is started, even when there is nothing to play any more
        val n = session?.let { PlayerNotifications.build(it) } ?: PlayerNotifications.placeholder(this)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(PlayerNotifications.NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else startForeground(PlayerNotifications.NOTIFICATION_ID, n)
        }.onFailure { stopSelf() }
        if (session == null) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() { running = false; super.onDestroy() }

    override fun onTaskRemoved(rootIntent: Intent?) { stopSelf(); super.onTaskRemoved(rootIntent) }

    companion object {
        @Volatile var running = false; private set

        /** Safe to call at any time: Android may refuse to start it from the background, then the sound simply stops with the app. */
        fun start(context: Context) {
            if (running) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, BackgroundAudioService::class.java)); running = true }
        }

        fun stop(context: Context) {
            if (!running) return
            running = false
            runCatching { context.stopService(Intent(context, BackgroundAudioService::class.java)) }
        }
    }
}
