package com.example.ui.common

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.core.settings.Settings
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * What the user feels and hears when a video is deleted: a smooth, rising-then-fading vibration
 * and a short "paper dropped in a bin" sound. The sound is generated in code (no audio file, no extra APK size),
 * plays once on a background thread and follows the phone's normal silent / volume rules.
 */
object DeleteFeedback {

    fun play(context: Context, settings: Settings) {
        if (settings.vibration) smoothVibrate(context)
        if (settings.deleteSound) trashSound()
    }

    // ---------------- vibration ----------------

    private fun smoothVibrate(context: Context) {
        runCatching {
            val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            else @Suppress("DEPRECATION") context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && v.hasAmplitudeControl()) {
                // soft start, a gentle peak, then a long fade: feels like one smooth "thump", not a buzz
                val timings = longArrayOf(0, 14, 16, 20, 26, 34, 44, 60)
                val amps = intArrayOf(0, 25, 60, 110, 170, 120, 60, 20)
                v.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
            } else @Suppress("DEPRECATION") v.vibrate(45)
        }
    }

    // ---------------- sound ----------------

    private const val RATE = 22_050

    /** About 0.4 s of mono 16-bit sound: a soft paper rustle falling into a bin, then a low thud. Built once. */
    private val pcm: ShortArray by lazy {
        val n = RATE * 400 / 1000
        val out = ShortArray(n)
        var seed = 20240611
        var low = 0f
        for (i in 0 until n) {
            val t = i.toFloat() / RATE
            seed = seed * 1103515245 + 12345
            val noise = ((seed shr 16) and 0x7fff) / 16384f - 1f
            low += 0.30f * (noise - low) // low-passed noise = soft rustle
            // rustle: swells up and fades out over the first ~220 ms
            val rustleEnv = if (t < 0.22f) sin((t / 0.22f) * PI.toFloat()) else 0f
            val rustle = low * rustleEnv * 1.1f
            // thud: a short low sine that drops in pitch, starting at 190 ms
            val tt = t - 0.19f
            val thud = if (tt >= 0f) sin(2f * PI.toFloat() * (115f - 260f * tt) * tt) * exp(-tt * 22f) * 0.85f else 0f
            val s = (rustle + thud).coerceIn(-1f, 1f)
            out[i] = (s * 0.55f * Short.MAX_VALUE).toInt().toShort()
        }
        out
    }

    private fun trashSound() {
        Thread {
            runCatching {
                val data = pcm
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                    )
                    .setBufferSizeInBytes(data.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(data, 0, data.size)
                track.play()
                Handler(Looper.getMainLooper()).postDelayed({ runCatching { track.release() } }, 700)
            }
        }.start()
    }
}
