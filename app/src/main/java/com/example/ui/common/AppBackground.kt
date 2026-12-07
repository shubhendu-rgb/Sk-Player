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
import coil.size.Precision
import coil.size.Size
import com.example.core.settings.Settings
import java.io.File

/**
 * The app background: theme colour, the chosen wallpaper, and the theme colour on top at the "App background opacity".
 * Every full-screen page (main screen, history, hidden videos) uses this one function so they all look the same.
 *
 * "UI blur" used to be Modifier.blur(18.dp) on the full-screen wallpaper. A live blur is re-run by the GPU for every
 * frame the screen is redrawn, which is every frame of a scroll, and that alone can make a list stutter on mid-range
 * phones. Now the wallpaper is simply decoded at a tiny size and stretched back up: the smoothing of the stretch IS the
 * blur, it looks the same, it is made once, and drawing it costs the same as an ordinary picture.
 */
@Composable
fun AppBackground(settings: Settings, modifier: Modifier = Modifier) {
    val base = MaterialTheme.colorScheme.background
    val context = LocalContext.current
    Box(modifier.fillMaxSize().background(base)) {
        settings.wallpaperUri?.let { path ->
            val blur = settings.uiBlur
            val request = remember(path, blur) {
                ImageRequest.Builder(context).data(File(path)).apply {
                    if (blur) size(Size(BLUR_W, BLUR_H)).precision(Precision.INEXACT)
                }.build()
            }
            AsyncImage(
                model = request, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                filterQuality = if (blur) FilterQuality.High else FilterQuality.Medium,
            )
            Box(Modifier.fillMaxSize().background(base.copy(alpha = settings.appBgOpacity)))
        }
    }
}

// roughly 1/10 of a phone screen: about the same softness as the old 18 dp blur
private const val BLUR_W = 108
private const val BLUR_H = 240
