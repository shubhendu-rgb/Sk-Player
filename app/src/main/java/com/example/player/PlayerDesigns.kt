package com.example.player

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

val PlayerDesignLabels = linkedMapOf(
    "MIDNIGHT" to "Midnight",
    "MINIMAL" to "Minimal HUD",
    "CLASSIC" to "Classic Dark",
    "NEON_DREAM" to "Neon Dream",
    "MATERIAL_YOU" to "Material You",
    "SOLAR_BURST" to "Solar Burst",
)

/** Colours and shapes of the controls for one design. Layout is shared, so a design costs nothing extra to render. */
@Immutable
class DesignSpec(
    val scrimTop: Brush,
    val scrimBottom: Brush,
    val solidBar: Color,
    val buttonShape: Shape,
    val playShape: Shape,
    val buttonBg: Color,
    val accent: Color,
    val panel: Color,
    val onPanel: Color,
)

@Composable
fun rememberDesign(key: String, navOpacity: Float, bgOpacity: Float): DesignSpec {
    val scheme = MaterialTheme.colorScheme
    fun fade(c: Color) = Brush.verticalGradient(listOf(c.copy(alpha = bgOpacity), Color.Transparent))
    fun fadeUp(c: Color) = Brush.verticalGradient(listOf(Color.Transparent, c.copy(alpha = bgOpacity)))
    val clear = Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
    return when (key) {
        "MINIMAL" -> DesignSpec(clear, fadeUp(Color.Black), Color.Transparent, CircleShape, CircleShape,
            Color.White.copy(alpha = navOpacity), Color.White, Color(0xFF1C1C1E), Color.White)
        "CLASSIC" -> DesignSpec(clear, clear, Color.Black.copy(alpha = 0.85f), RoundedCornerShape(8.dp), RoundedCornerShape(8.dp),
            Color.White.copy(alpha = navOpacity), Color(0xFFE53935), Color(0xFF121212), Color.White)
        "NEON_DREAM" -> DesignSpec(fade(Color(0xFF0D0214)), fadeUp(Color(0xFF14020D)), Color.Transparent, RoundedCornerShape(16.dp), RoundedCornerShape(16.dp),
            Color(0xFFFF007F).copy(alpha = navOpacity), Color(0xFFFF007F), Color(0xFF14041F), Color(0xFFFFD6F0))
        "MATERIAL_YOU" -> DesignSpec(fade(scheme.surface), fadeUp(scheme.surface), Color.Transparent, RoundedCornerShape(24.dp), RoundedCornerShape(28.dp),
            scheme.secondaryContainer.copy(alpha = navOpacity), scheme.primary, scheme.surfaceContainerHigh, scheme.onSurface)
        "SOLAR_BURST" -> DesignSpec(fade(Color(0xFF211510)), fadeUp(Color(0xFF140B04)), Color.Transparent, RoundedCornerShape(6.dp), RoundedCornerShape(6.dp),
            Color(0xFFFFB300).copy(alpha = navOpacity), Color(0xFFFFB300), Color(0xFF211510), Color(0xFFFFE9B3))
        else -> DesignSpec(fade(Color.Black), fadeUp(Color.Black), Color.Transparent, CircleShape, CircleShape,
            Color.White.copy(alpha = navOpacity), scheme.primary, Color(0xFF14161C), Color.White) // MIDNIGHT
    }
}
