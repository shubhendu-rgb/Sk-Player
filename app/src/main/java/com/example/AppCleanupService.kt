package com.example

import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat

/** Clears the playback notification when the app is swiped away from recents. */
class AppCleanupService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_NOT_STICKY
    override fun onTaskRemoved(rootIntent: Intent?) {
        NotificationManagerCompat.from(this).cancelAll()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }
}
