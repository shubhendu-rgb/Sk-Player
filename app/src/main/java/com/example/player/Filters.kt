package com.example.player

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter

class VideoFilter(val key: String, val label: String, private val m: FloatArray?) {
    val colorFilter: ColorMatrixColorFilter? by lazy { m?.let { ColorMatrixColorFilter(ColorMatrix(it)) } }
}

private fun rows(vararg v: Float) = v

val VideoFilters: List<VideoFilter> = listOf(
    VideoFilter("ORIGINAL", "Original", null),
    VideoFilter("HDR_DEEP_CONTRAST", "Deep Contrast", rows(1.6f,-0.2f,-0.2f,0f,-15f, -0.2f,1.6f,-0.2f,0f,-15f, -0.2f,-0.2f,1.6f,0f,-15f, 0.3f,0.3f,0.3f,1f,0f)),
    VideoFilter("HDR_ULTRA_BRIGHT", "Ultra Bright", rows(1.5f,-0.05f,-0.05f,0f,30f, -0.05f,1.5f,-0.05f,0f,30f, -0.05f,-0.05f,1.5f,0f,30f, 0.25f,0.25f,0.25f,1f,0f)),
    VideoFilter("HDR_CINEMA", "Cinema", rows(1.4f,-0.05f,-0.1f,0f,15f, -0.05f,1.35f,-0.05f,0f,5f, -0.1f,-0.1f,1.2f,0f,-15f, 0.25f,0.25f,0.25f,1f,0f)),
    VideoFilter("HDR_SUNSET", "Sunset", rows(1.5f,0.1f,-0.1f,0f,20f, 0.1f,1.2f,-0.1f,0f,5f, -0.2f,-0.1f,1.1f,0f,-10f, 0.2f,0.2f,0.2f,1f,0f)),
    VideoFilter("HDR_GOLDEN_GLOW", "Golden Glow", rows(1.4f,0.2f,-0.1f,0f,25f, 0.1f,1.4f,-0.1f,0f,15f, -0.2f,-0.2f,0.9f,0f,-20f, 0.2f,0.2f,0.2f,1f,0f)),
    VideoFilter("HDR_VIVID", "Vivid", rows(1.35f,-0.1f,-0.1f,0f,10f, -0.1f,1.35f,-0.1f,0f,10f, -0.1f,-0.1f,1.35f,0f,10f, 0.25f,0.25f,0.25f,1f,0f)),
    VideoFilter("HDR_CRYSTAL", "Crystal", rows(1.1f,-0.1f,0.2f,0f,5f, -0.1f,1.3f,-0.1f,0f,10f, 0.1f,0.1f,1.5f,0f,25f, 0.2f,0.2f,0.2f,1f,0f)),
    VideoFilter("WARM_SUNSET", "Warm Sunset", rows(1.2f,0f,0f,0f,15f, 0f,1.1f,0f,0f,5f, 0f,0f,0.8f,0f,-10f, 0f,0f,0f,1f,0f)),
    VideoFilter("CYBERPUNK", "Cyberpunk", rows(0.9f,0f,0.3f,0f,20f, 0f,0.9f,0f,0f,-5f, 0.2f,0f,1.2f,0f,15f, 0f,0f,0f,1f,0f)),
    VideoFilter("VINTAGE_NOIR", "Vintage Noir", rows(0.299f,0.587f,0.114f,0f,10f, 0.299f,0.587f,0.114f,0f,10f, 0.299f,0.587f,0.114f,0f,10f, 0f,0f,0f,1f,0f)),
    VideoFilter("COOL_MIST", "Cool Mist", rows(0.85f,0f,0f,0f,-10f, 0f,0.95f,0f,0f,-5f, 0f,0f,1.25f,0f,15f, 0f,0f,0f,1f,0f)),
    VideoFilter("MUTED_FOREST", "Muted Forest", rows(0.7f,0.2f,0.1f,0f,5f, 0.1f,0.8f,0.2f,0f,10f, 0.2f,0.2f,0.6f,0f,-5f, 0f,0f,0f,1f,0f)),
    VideoFilter("GLITCH_RGB_SPLIT", "Glitch RGB", rows(1.4f,0.4f,-0.2f,0f,15f, -0.2f,0.8f,0.4f,0f,-10f, 0.4f,-0.2f,1.4f,0f,20f, 0f,0f,0f,1f,0f)),
    VideoFilter("GLITCH_WAVE", "Glitch Wave", rows(0.7f,0.9f,-0.3f,0f,35f, -0.3f,1.2f,0.6f,0f,-25f, 0.8f,-0.4f,0.9f,0f,15f, 0f,0f,0f,1f,0f)),
)

fun filterFor(key: String): VideoFilter = VideoFilters.firstOrNull { it.key == key } ?: VideoFilters.first()
