package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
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
import com.example.core.settings.ThemeMode
import java.io.File

private fun light(primary: Long, onPrimary: Long, secondary: Long, onSecondary: Long, bg: Long, text: Long, variant: Long, onVariant: Long, surface: Long = 0xFFFFFFFF) =
    lightColorScheme(
        primary = Color(primary), onPrimary = Color(onPrimary), secondary = Color(secondary), onSecondary = Color(onSecondary),
        background = Color(bg), onBackground = Color(text), surface = Color(surface), onSurface = Color(text),
        surfaceVariant = Color(variant), onSurfaceVariant = Color(onVariant),
    )

private fun dark(primary: Long, onPrimary: Long, secondary: Long, onSecondary: Long, bg: Long, text: Long, surface: Long, variant: Long, onVariant: Long) =
    darkColorScheme(
        primary = Color(primary), onPrimary = Color(onPrimary), secondary = Color(secondary), onSecondary = Color(onSecondary),
        background = Color(bg), onBackground = Color(text), surface = Color(surface), onSurface = Color(text),
        surfaceVariant = Color(variant), onSurfaceVariant = Color(onVariant),
    )

private val PureLight = light(0xFF6200EE, 0xFFFFFFFF, 0xFF495057, 0xFF212529, 0xFFF8F9FA, 0xFF212529, 0xFFE9ECEF, 0xFF495057)
private val BasicLight = light(0xFF000000, 0xFFFFFFFF, 0xFF495057, 0xFF000000, 0xFFFFFFFF, 0xFF000000, 0xFFF1F3F4, 0xFF000000)
private val DawnGlow = light(0xFFFF7043, 0xFFFFFFFF, 0xFFFFB74D, 0xFF3E2723, 0xFFFFF3E0, 0xFF3E2723, 0xFFFFE0B2, 0xFF5D4037)
private val OceanBreeze = light(0xFF26A69A, 0xFFFFFFFF, 0xFF4DD0E1, 0xFF004D40, 0xFFE0F2F1, 0xFF004D40, 0xFFB2DFDB, 0xFF00695C)
private val SpringMorning = light(0xFF66BB6A, 0xFFFFFFFF, 0xFFFFCA28, 0xFF1B5E20, 0xFFF1F8E9, 0xFF1B5E20, 0xFFDCEDC8, 0xFF33691E)
private val Elegant = dark(0xFF73E0C0, 0xFF06251D, 0xFFA8BCB7, 0xFFEAF4F1, 0xFF0B1114, 0xFFEAF4F1, 0xFF111B1F, 0xFF1A292D, 0xFFA8BCB7)
private val Cosmic = dark(0xFF88C0D0, 0xFF2E3440, 0xFFD8DEE9, 0xFFECEFF4, 0xFF1E222A, 0xFFECEFF4, 0xFF242936, 0xFF2E3440, 0xFFECEFF4)
private val Amber = dark(0xFFFFB300, 0xFF3E2723, 0xFFEAD2C6, 0xFFFBEFEA, 0xFF1B1512, 0xFFFBEFEA, 0xFF241C18, 0xFF2E241E, 0xFFEAD2C6)
private val Forest = dark(0xFF81C784, 0xFF1B5E20, 0xFFD2E6D8, 0xFFEDF5EF, 0xFF111713, 0xFFEDF5EF, 0xFF18221B, 0xFF223026, 0xFFD2E6D8)
private val Purple = dark(0xFFBB86FC, 0xFF3700B3, 0xFFDFD1F0, 0xFFF3EEFA, 0xFF14111B, 0xFFF3EEFA, 0xFF1E1929, 0xFF2A223A, 0xFFDFD1F0)

private fun Typography.withFont(f: FontFamily) = copy(
    displayLarge = displayLarge.copy(fontFamily = f), displayMedium = displayMedium.copy(fontFamily = f), displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f), headlineMedium = headlineMedium.copy(fontFamily = f), headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f), titleMedium = titleMedium.copy(fontFamily = f), titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f), bodyMedium = bodyMedium.copy(fontFamily = f), bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f), labelMedium = labelMedium.copy(fontFamily = f), labelSmall = labelSmall.copy(fontFamily = f),
)

@Composable
fun SkTheme(mode: ThemeMode, fontPath: String?, cornerRadius: Int, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val dynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val isDark = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT, ThemeMode.BASIC_LIGHT, ThemeMode.MY_THEME_LIGHT, ThemeMode.DAWN_GLOW, ThemeMode.OCEAN_BREEZE, ThemeMode.SPRING_MORNING -> false
        else -> true
    }
    val scheme: ColorScheme = when (mode) {
        ThemeMode.SYSTEM -> if (dynamic) (if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)) else if (systemDark) Elegant else PureLight
        ThemeMode.LIGHT -> PureLight
        ThemeMode.BASIC_LIGHT -> BasicLight
        ThemeMode.MY_THEME_LIGHT -> if (dynamic) dynamicLightColorScheme(context) else PureLight
        ThemeMode.DAWN_GLOW -> DawnGlow
        ThemeMode.OCEAN_BREEZE -> OceanBreeze
        ThemeMode.SPRING_MORNING -> SpringMorning
        ThemeMode.COSMIC -> Cosmic
        ThemeMode.AMBER -> Amber
        ThemeMode.FOREST -> Forest
        ThemeMode.PURPLE -> Purple
        ThemeMode.MY_THEME -> if (dynamic) dynamicDarkColorScheme(context) else Elegant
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
    ThemeMode.SYSTEM to "System",
    ThemeMode.LIGHT to "Pure Light", ThemeMode.BASIC_LIGHT to "Basic Light", ThemeMode.MY_THEME_LIGHT to "My Theme (Light)",
    ThemeMode.DAWN_GLOW to "Dawn Glow", ThemeMode.OCEAN_BREEZE to "Ocean Breeze", ThemeMode.SPRING_MORNING to "Spring Morning",
    ThemeMode.COSMIC to "Cosmic", ThemeMode.AMBER to "Amber", ThemeMode.FOREST to "Forest", ThemeMode.PURPLE to "Purple", ThemeMode.MY_THEME to "My Theme",
)
