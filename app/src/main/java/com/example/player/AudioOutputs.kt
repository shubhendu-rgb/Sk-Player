package com.example.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

/** One place the sound can go: the phone speaker, a wired headset or a Bluetooth device. */
class AudioOutput(val id: Int, val label: String, val info: AudioDeviceInfo)

object AudioOutputs {
    /** The outputs that are connected right now. Phone speaker first. Phone call and earpiece outputs are left out. */
    fun list(context: Context): List<AudioOutput> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val out = ArrayList<AudioOutput>()
        for (d in am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            val name = d.productName?.toString()?.takeIf { it.isNotBlank() }
            val label = when (d.type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Phone speaker"
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET -> "Wired headset"
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER ->
                    if (name != null) "Bluetooth: $name" else "Bluetooth"
                AudioDeviceInfo.TYPE_HEARING_AID -> "Hearing aid"
                else -> null
            } ?: continue
            out += AudioOutput(d.id, label, d)
        }
        return out.sortedBy { if (it.label == "Phone speaker") 0 else 1 }
    }
}
