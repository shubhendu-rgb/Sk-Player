package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.lerp
import com.example.core.settings.ColorSource
import com.example.core.settings.Settings
import com.example.core.settings.ThemeMode
import java.io.File

private val PureLight = lightColorScheme(
    primary = Color(0xFF6200EE), onPrimary = Color.White, secondary = Color(0xFF495057), onSecondary = Color(0xFF212529),
    background = Color(0xFFF8F9FA), onBackground = Color(0xFF212529), surface = Color.White, onSurface = Color(0xFF212529),
    surfaceVariant = Color(0xFFE9ECEF), onSurfaceVariant = Color(0xFF495057),
)

private val Elegant = darkColorScheme(
    primary = Color(0xFF73E0C0), onPrimary = Color(0xFF06251D), secondary = Color(0xFFA8BCB7), onSecondary = Color(0xFFEAF4F1),
    background = Color(0xFF0B1114), onBackground = Color(0xFFEAF4F1), surface = Color(0xFF111B1F), onSurface = Color(0xFFEAF4F1),
    surfaceVariant = Color(0xFF1A292D), onSurfaceVariant = Color(0xFFA8BCB7),
)

/** AMOLED: true black behind everything so the pixels switch off. Accent colours are kept. */
private fun ColorScheme.toAmoled(): ColorScheme = copy(
    background = Color.Black, surface = Color.Black,
    surfaceVariant = lerp(surfaceVariant, Color.Black, 0.6f),
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF080808), surfaceContainer = Color(0xFF0E0E0E),
    surfaceContainerHigh = Color(0xFF141414), surfaceContainerHighest = Color(0xFF1A1A1A),
    surfaceDim = Color.Black, surfaceBright = Color(0xFF1F1F1F),
)

private fun hsv(h: Float, s: Float, v: Float): Color =
    Color(android.graphics.Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))))

/** Builds a full colour scheme from one colour (the wallpaper colour). Plain maths, runs once per change. */
private fun schemeFromSeed(seed: Int, dark: Boolean): ColorScheme {
    val h = FloatArray(3).also { android.graphics.Color.colorToHSV(seed, it) }
    val hue = h[0]
    val sat = h[1].coerceIn(0.30f, 0.85f)
    return if (dark) darkColorScheme(
        primary = hsv(hue, sat * 0.55f, 0.96f), onPrimary = hsv(hue, sat, 0.20f),
        primaryContainer = hsv(hue, sat, 0.38f), onPrimaryContainer = hsv(hue, 0.20f, 1f),
        secondary = hsv(hue + 25f, sat * 0.35f, 0.86f), onSecondary = hsv(hue + 25f, sat * 0.6f, 0.2f),
        secondaryContainer = hsv(hue + 25f, sat * 0.40f, 0.32f), onSecondaryContainer = hsv(hue + 25f, 0.15f, 0.95f),
        tertiary = hsv(hue + 70f, sat * 0.5f, 0.9f), onTertiary = hsv(hue + 70f, sat, 0.2f),
        background = hsv(hue, sat * 0.35f, 0.09f), onBackground = hsv(hue, 0.06f, 0.93f),
        surface = hsv(hue, sat * 0.35f, 0.10f), onSurface = hsv(hue, 0.06f, 0.93f),
        surfaceVariant = hsv(hue, sat * 0.30f, 0.22f), onSurfaceVariant = hsv(hue, 0.12f, 0.80f),
        outline = hsv(hue, 0.15f, 0.60f), outlineVariant = hsv(hue, sat * 0.25f, 0.30f),
        surfaceContainerLowest = hsv(hue, sat * 0.35f, 0.06f), surfaceContainerLow = hsv(hue, sat * 0.35f, 0.11f),
        surfaceContainer = hsv(hue, sat * 0.33f, 0.13f), surfaceContainerHigh = hsv(hue, sat * 0.32f, 0.17f),
        surfaceContainerHighest = hsv(hue, sat * 0.30f, 0.21f),
    ) else lightColorScheme(
        primary = hsv(hue, sat, 0.55f), onPrimary = Color.White,
        primaryContainer = hsv(hue, sat * 0.25f, 1f), onPrimaryContainer = hsv(hue, sat, 0.25f),
        secondary = hsv(hue + 25f, sat * 0.45f, 0.45f), onSecondary = Color.White,
        secondaryContainer = hsv(hue + 25f, sat * 0.18f, 0.96f), onSecondaryContainer = hsv(hue + 25f, sat * 0.5f, 0.2f),
        tertiary = hsv(hue + 70f, sat * 0.6f, 0.5f), onTertiary = Color.White,
        background = hsv(hue, sat * 0.06f, 0.99f), onBackground = hsv(hue, 0.25f, 0.12f),
        surface = hsv(hue, sat * 0.05f, 0.99f), onSurface = hsv(hue, 0.25f, 0.12f),
        surfaceVariant = hsv(hue, sat * 0.15f, 0.92f), onSurfaceVariant = hsv(hue, 0.20f, 0.30f),
        outline = hsv(hue, 0.15f, 0.50f), outlineVariant = hsv(hue, sat * 0.15f, 0.80f),
        surfaceContainerLowest = Color.White, surfaceContainerLow = hsv(hue, sat * 0.05f, 0.97f),
        surfaceContainer = hsv(hue, sat * 0.08f, 0.95f), surfaceContainerHigh = hsv(hue, sat * 0.10f, 0.93f),
        surfaceContainerHighest = hsv(hue, sat * 0.12f, 0.91f),
    )
}

private fun Typography.withFont(f: FontFamily) = copy(
    displayLarge = displayLarge.copy(fontFamily = f), displayMedium = displayMedium.copy(fontFamily = f), displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f), headlineMedium = headlineMedium.copy(fontFamily = f), headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f), titleMedium = titleMedium.copy(fontFamily = f), titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f), bodyMedium = bodyMedium.copy(fontFamily = f), bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f), labelMedium = labelMedium.copy(fontFamily = f), labelSmall = labelSmall.copy(fontFamily = f),
)

/**
 * Theme type (Day / Dark / AMOLED) decides light or dark and how black the surfaces are.
 * Colour source decides the accents: the app's own colours, Material You (the phone wallpaper, Android 12+), or the photo picked as app background.
 * The scheme is built once per change and remembered, so theming costs nothing while the app runs.
 */
@Composable
fun SkTheme(settings: Settings, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val mode = settings.theme
    val fontPath = settings.fontUri
    val cornerRadius = settings.cornerRadius
    val isDark = mode != ThemeMode.DAY
    val dynamicOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val scheme: ColorScheme = remember(mode, settings.colorSource, settings.wallpaperSeed, dynamicOk) {
        val base = when {
            settings.colorSource == ColorSource.MATERIAL_YOU && dynamicOk ->
                if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            settings.colorSource == ColorSource.WALLPAPER && settings.wallpaperSeed != 0 -> schemeFromSeed(settings.wallpaperSeed, isDark)
            else -> if (isDark) Elegant else PureLight
        }
        if (mode == ThemeMode.AMOLED) base.toAmoled() else base
    }
    val family = remember(fontPath) { fontPath?.let { p -> File(p).takeIf { it.exists() }?.let { runCatching { FontFamily(Font(it)) }.getOrNull() } } }
    val typography = remember(family) { if (family != null) Typography().withFont(family) else Typography() }
    val r = cornerRadius.coerceIn(0, 40)
    val shapes = remember(r) {
        Shapes(
            extraSmall = RoundedCornerShape((r * 0.4f).dp), small = RoundedCornerShape((r * 0.6f).dp), medium = RoundedCornerShape(r.dp),
            large = RoundedCornerShape((r * 1.1f).dp), extraLarge = RoundedCornerShape((r * 1.4f).dp)
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { w ->
            val c = WindowCompat.getInsetsController(w, view)
            c.isAppearanceLightStatusBars = !isDark; c.isAppearanceLightNavigationBars = !isDark
        }
    }
    MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes) {
        // Without a Surface, Text and Icon fall back to black, which is invisible on dark themes.
        androidx.compose.material3.Surface(
            modifier = androidx.compose.ui.Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            content = content,
        )
    }
}

val ThemeLabels: List<Pair<ThemeMode, String>> = listOf(
    ThemeMode.DAY to "Day", ThemeMode.DARK to "Dark", ThemeMode.AMOLED to "AMOLED",
)
