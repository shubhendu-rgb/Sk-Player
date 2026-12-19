package com.example.ui.common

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
