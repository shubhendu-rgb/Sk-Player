package com.example.player

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import com.example.R

/** Actions shared by the notification buttons and the Picture-in-Picture window buttons. */
object PlayerActions {
    const val PREVIOUS = "com.skplayer.org.PLAYER_PREVIOUS"
    const val PLAY_PAUSE = "com.skplayer.org.PLAYER_PLAY_PAUSE"
    const val NEXT = "com.skplayer.org.PLAYER_NEXT"

    fun pending(context: Context, action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context, code, Intent(action).setPackage(context.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/**
 * Media notification + MediaSession (lock screen / Bluetooth buttons).
 * It exists only while the player is open. The receiver is registered on start and removed on stop.
 */
object PlayerNotifications {
    const val CHANNEL_ID = "video_playback_channel"
    const val NOTIFICATION_ID = 12345

    private var mediaSession: MediaSession? = null
    private var receiver: BroadcastReceiver? = null

    fun start(s: PlayerSession) {
        val ctx = s.activity.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Video playback", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
            }
        }
        mediaSession = runCatching { MediaSession.Builder(ctx, s.player).setId("sk_player_session").build() }.getOrNull()
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    PlayerActions.PREVIOUS -> s.onPreviousCallback?.invoke()
                    PlayerActions.NEXT -> s.onNextCallback?.invoke()
                    PlayerActions.PLAY_PAUSE -> s.togglePlay()
                }
            }
        }
        receiver = r
        ContextCompat.registerReceiver(
            ctx, r,
            IntentFilter().apply { addAction(PlayerActions.PREVIOUS); addAction(PlayerActions.PLAY_PAUSE); addAction(PlayerActions.NEXT) },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    /** Builds the notification for the open player. Also used by [com.example.BackgroundAudioService] as its foreground notification. */
    fun build(s: PlayerSession): android.app.Notification? {
        val ctx = s.activity.applicationContext
        val item = s.item ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Video playback", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
            }
        }
        val open = PendingIntent.getActivity(
            ctx, 0, ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val b = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_play_arrow_m3)
            .setContentTitle(item.title)
            .setContentText(if (item.isLive) "Live" else if (s.inBackgroundAudio) "Playing as audio" else "Sk Player")
            .setContentIntent(open)
            .setOngoing(s.isPlaying)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(R.drawable.ic_skip_previous_m3, "Previous", PlayerActions.pending(ctx, PlayerActions.PREVIOUS, 1))
            .addAction(if (s.isPlaying) R.drawable.ic_pause_m3 else R.drawable.ic_play_arrow_m3, if (s.isPlaying) "Pause" else "Play", PlayerActions.pending(ctx, PlayerActions.PLAY_PAUSE, 2))
            .addAction(R.drawable.ic_skip_next_m3, "Next", PlayerActions.pending(ctx, PlayerActions.NEXT, 3))
        mediaSession?.let { b.setStyle(MediaStyleNotificationHelper.MediaStyle(it).setShowActionsInCompactView(0, 1, 2)) }
        return b.build()
    }

    /** A bare notification, only so a foreground service that has nothing to show can still satisfy Android before it stops. */
    fun placeholder(ctx: Context): android.app.Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Video playback", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
            }
        }
        return NotificationCompat.Builder(ctx, CHANNEL_ID).setSmallIcon(R.drawable.ic_play_arrow_m3).setContentTitle("Sk Player").setSilent(true).build()
    }

    fun update(s: PlayerSession) {
        val ctx = s.activity.applicationContext
        if (mediaSession == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val n = build(s) ?: return
        // the same id updates the notification in place, also when the background-audio service holds it as its foreground notification
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, n) }
    }

    fun stop(s: PlayerSession) {
        val ctx = s.activity.applicationContext
        runCatching { NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID) }
        receiver?.let { runCatching { ctx.unregisterReceiver(it) } }; receiver = null
        runCatching { mediaSession?.release() }; mediaSession = null
    }
}
