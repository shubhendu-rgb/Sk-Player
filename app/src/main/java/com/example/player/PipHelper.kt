package com.example.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import com.example.R

fun Context.findActivity(): Activity? {
    var c = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/** Picture-in-Picture with Previous / Play-Pause / Next buttons. */
object PipHelper {
    fun supported(activity: Activity): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    fun enter(activity: Activity, s: PlayerSession) {
        if (!supported(activity)) return
        runCatching { activity.enterPictureInPictureMode(params(activity, s)) }
    }

    /** Refresh the window buttons and aspect ratio. Safe to call any time. */
    fun update(s: PlayerSession) {
        val a = s.activity
        if (!supported(a)) return
        runCatching { a.setPictureInPictureParams(params(a, s)) }
    }

    private fun params(a: Activity, s: PlayerSession): PictureInPictureParams {
        fun action(icon: Int, title: String, code: Int, action: String, enabled: Boolean) =
            RemoteAction(Icon.createWithResource(a, icon), title, title, PlayerActions.pending(a, action, 100 + code)).also { it.isEnabled = enabled }
        val actions = listOf(
            action(R.drawable.ic_skip_previous_m3, "Previous", 1, PlayerActions.PREVIOUS, s.hasPrevious),
            action(if (s.isPlaying) R.drawable.ic_pause_m3 else R.drawable.ic_play_arrow_m3, if (s.isPlaying) "Pause" else "Play", 2, PlayerActions.PLAY_PAUSE, true),
            action(R.drawable.ic_skip_next_m3, "Next", 3, PlayerActions.NEXT, s.hasNext),
        )
        val b = PictureInPictureParams.Builder().setActions(actions)
        if (s.videoWidth > 0 && s.videoHeight > 0) {
            // Android rejects ratios outside 1:2.39 – 2.39:1
            val r = (s.videoWidth.toFloat() / s.videoHeight).coerceIn(0.42f, 2.39f)
            b.setAspectRatio(Rational((r * 1000).toInt(), 1000))
        }
        // never enter Picture-in-Picture by itself (for example when pressing home); only the button does it
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) b.setAutoEnterEnabled(false)
        return b.build()
    }
}
