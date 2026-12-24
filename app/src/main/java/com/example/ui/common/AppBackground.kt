package com.example.ui.common

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.settings.Settings
import com.example.core.settings.backgroundModel

/**
 * The app background: theme colour, the chosen wallpaper, and the theme colour on top at the "photo dimming" setting.
 * Every full-screen page (main screen, history, hidden videos) uses this one function so they all look the same.
 * The wallpaper is a plain picture (no live blur here), so it costs the same as any image while a list scrolls.
 */
@Composable
fun AppBackground(settings: Settings, modifier: Modifier = Modifier) {
    val base = MaterialTheme.colorScheme.background
    val context = LocalContext.current
    Box(modifier.fillMaxSize().background(base)) {
        val scheme = MaterialTheme.colorScheme
        // still mesh gradient: three soft colour pools, drawn once and never animated
        if (settings.glassTheme && settings.wallpaperUri.isNullOrBlank()) Box(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithCache {
            val w = size.width
            val h = size.height
            val pools = listOf(scheme.primary to Offset(0f, h * 0.08f), scheme.tertiary to Offset(w, h * 0.45f), scheme.secondary to Offset(w * 0.2f, h))
                .map { (c, at) -> Brush.radialGradient(listOf(c.copy(alpha = 0.24f), Color.Transparent), center = at, radius = w) }
            onDrawBehind { pools.forEach { drawRect(it) } }
        })
        settings.wallpaperUri?.takeIf { it.isNotBlank() }?.let { path ->
            val request = remember(path) { ImageRequest.Builder(context).data(backgroundModel(path)).build() }
            AsyncImage(
                model = request, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
            )
            Box(Modifier.fillMaxSize().background(base.copy(alpha = settings.appBgOpacity)))
        }
    }
}
