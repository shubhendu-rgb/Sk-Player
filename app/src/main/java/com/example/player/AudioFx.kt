package com.example.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import com.example.core.settings.Settings

class EqInfo(
    val bands: Int,
    val minLevel: Int,
    val maxLevel: Int,
    val centerHz: List<Int>,
    val presets: List<String>,
)

/**
 * Equalizer, bass boost, virtualizer (3D audio) and volume boost.
 * Created only while a video is open and tied to the player's audio session. Every effect is optional:
 * if a phone does not support one, that part is skipped instead of crashing.
 */
class AudioFx {
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var virt: Virtualizer? = null
    private var loud: LoudnessEnhancer? = null
    private var session = 0

    var info: EqInfo? = null; private set
    var bassSupported = false; private set
    var virtSupported = false; private set
    var boostSupported = false; private set

    fun attach(sessionId: Int, s: Settings) {
        if (sessionId == 0 || sessionId == session) return
        release()
        session = sessionId
        eq = runCatching { Equalizer(0, sessionId) }.getOrNull()
        bass = runCatching { BassBoost(0, sessionId) }.getOrNull()
        virt = runCatching { Virtualizer(0, sessionId) }.getOrNull()
        loud = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()
        bassSupported = bass?.strengthSupported == true
        virtSupported = virt?.strengthSupported == true
        boostSupported = loud != null
        info = eq?.let { e ->
            val r = e.bandLevelRange
            EqInfo(
                e.numberOfBands.toInt(), r[0].toInt(), r[1].toInt(),
                (0 until e.numberOfBands).map { e.getCenterFreq(it.toShort()) / 1000 },
                (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) }
            )
        }
        apply(s)
    }

    fun apply(s: Settings) {
        eq?.let { e ->
            runCatching {
                e.enabled = s.eqEnabled
                if (s.eqEnabled) {
                    if (s.eqPreset >= 0 && s.eqPreset < e.numberOfPresets) e.usePreset(s.eqPreset.toShort())
                    else s.eqBands.forEach { (band, level) -> if (band in 0 until e.numberOfBands) e.setBandLevel(band.toShort(), level.toShort()) }
                }
            }
        }
        bass?.let { b -> runCatching { b.enabled = s.bassBoost > 0; if (b.strengthSupported) b.setStrength(s.bassBoost.toShort()) } }
        virt?.let { v -> runCatching { v.enabled = s.virtualizer > 0; if (v.strengthSupported) v.setStrength(s.virtualizer.toShort()) } }
    }

    /** Band levels the equalizer is using right now (so the sliders show a preset's values). */
    fun currentBands(): Map<Int, Int> = eq?.let { e ->
        runCatching { (0 until e.numberOfBands).associate { it.toInt() to e.getBandLevel(it.toShort()).toInt() } }.getOrNull()
    }.orEmpty()

    /** [extra] is 0f..1f of the extra loudness above 100% volume (up to +15 dB). */
    fun setBoost(extra: Float) {
        loud?.let { l -> runCatching { l.enabled = extra > 0f; l.setTargetGain((extra * 1500).toInt()) } }
    }

    fun release() {
        listOf<android.media.audiofx.AudioEffect?>(eq, bass, virt, loud).forEach { runCatching { it?.release() } }
        eq = null; bass = null; virt = null; loud = null; session = 0; info = null
    }
}
