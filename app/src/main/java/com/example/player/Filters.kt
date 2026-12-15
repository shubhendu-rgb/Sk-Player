package com.example.player

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter

class VideoFilter(val key: String, val label: String, val m: FloatArray?) {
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

/**
 * "Auto enhance": the same fixes video apps apply automatically. Contrast, colour richness and a small brightness lift
 * (all in one colour matrix, so it costs almost nothing), plus sharpness on Android 13+ (see [SharpenShader]).
 */
class EnhanceLevel(val label: String, val contrast: Float, val saturation: Float, val lift: Float, val sharpness: Float)

val EnhanceLevels: List<EnhanceLevel> = listOf(
    EnhanceLevel("Off", 1f, 1f, 0f, 0f),
    EnhanceLevel("Low", 1.06f, 1.10f, 0.01f, 0.25f),
    EnhanceLevel("Medium", 1.12f, 1.18f, 0.02f, 0.50f),
    EnhanceLevel("High", 1.20f, 1.28f, 0.03f, 0.80f),
)

/** The enhance step first, then the chosen creative filter on top. Null when neither is on. */
fun combinedColorFilter(filterKey: String, enhance: Int): ColorMatrixColorFilter? {
    val base = filterFor(filterKey).m
    val e = EnhanceLevels.getOrNull(enhance)?.takeIf { enhance > 0 }
    if (e == null) return base?.let { ColorMatrixColorFilter(ColorMatrix(it)) }
    val cm = ColorMatrix().apply { setSaturation(e.saturation) }
    val t = (1f - e.contrast) * 127.5f + e.lift * 255f
    cm.postConcat(ColorMatrix(floatArrayOf(
        e.contrast, 0f, 0f, 0f, t,
        0f, e.contrast, 0f, 0f, t,
        0f, 0f, e.contrast, 0f, t,
        0f, 0f, 0f, 1f, 0f,
    )))
    if (base != null) cm.postConcat(ColorMatrix(base))
    return ColorMatrixColorFilter(cm)
}

/** Sharpening for the picture (Android 13+): adds back the difference between a pixel and its four neighbours. */
object SharpenShader {
    private const val SRC = """
        uniform shader input;
        uniform float amount;
        half4 main(float2 c) {
            half4 col = input.eval(c);
            half3 around = (input.eval(c + float2(1, 0)).rgb + input.eval(c - float2(1, 0)).rgb +
                            input.eval(c + float2(0, 1)).rgb + input.eval(c - float2(0, 1)).rgb) * 0.25;
            return half4(clamp(col.rgb + (col.rgb - around) * amount, 0.0, 1.0), col.a);
        }
    """

    val supported: Boolean get() = android.os.Build.VERSION.SDK_INT >= 33

    /** A render effect for a view, or null below Android 13 or at 0. */
    fun effect(amount: Float): android.graphics.RenderEffect? {
        if (!supported || amount <= 0f) return null
        return runCatching { build(amount) }.getOrNull()
    }

    @androidx.annotation.RequiresApi(33)
    private fun build(amount: Float): android.graphics.RenderEffect {
        val shader = android.graphics.RuntimeShader(SRC)
        shader.setFloatUniform("amount", amount)
        return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "input")
    }
}
