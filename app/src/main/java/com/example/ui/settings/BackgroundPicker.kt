package com.example.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.example.core.settings.ColorSource
import com.example.core.settings.SettingsStore
import com.example.core.settings.Settings
import com.example.core.settings.backgroundModel
import com.example.core.settings.hasWallpaper
import com.example.core.settings.isBuiltInBackground
import com.example.ui.theme.WallpaperColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The built-in backgrounds shown in Settings. The first one is the default of the app. */
object BuiltInBackgrounds {
    class Bg(val id: String, val name: String) { val path get() = "asset:backgrounds/$id.jpg" }
    val all = listOf(
        Bg("spiderman", "Spider-Man"), Bg("spiderman_petals", "Petals"), Bg("lotus_city", "Lotus city"), Bg("moon_lake", "Moonlit lake"),
        Bg("butterfly", "Butterfly"), Bg("red_squares", "Red squares"), Bg("flower_spiral", "Flower spiral"),
    )
}

/** A row of pictures to choose the app background from: none, the built-in ones, and the person's own photo. */
@Composable
fun BackgroundPicker(settings: Settings, store: SettingsStore, pickOwnPhoto: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val own = settings.wallpaperUri?.takeIf { it.isNotBlank() && !it.isBuiltInBackground() }

    fun choose(path: String) {
        val old = store.current.wallpaperUri
        store.update { it.copy(wallpaperUri = path, wallpaperSeed = 0) }
        // an own photo that is replaced is deleted from the app's storage
        if (old != null && old.isNotBlank() && !old.isBuiltInBackground() && old != path) scope.launch(Dispatchers.IO) { runCatching { File(old).delete() } }
        // "Wallpaper" colours follow the picture: read its colour once
        if (store.current.colorSource == ColorSource.WALLPAPER && path.isNotBlank()) scope.launch {
            val seed = withContext(Dispatchers.IO) { WallpaperColor.extractSeed(context, path) ?: 0 }
            if (store.current.wallpaperUri == path) store.update { it.copy(wallpaperSeed = seed) }
        }
    }

    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile("None", !settings.hasWallpaper, onClick = {
            val old = store.current.wallpaperUri
            store.update { it.copy(wallpaperUri = "", wallpaperSeed = 0, colorSource = if (it.colorSource == ColorSource.WALLPAPER) ColorSource.DEFAULT else it.colorSource) }
            if (old != null && old.isNotBlank() && !old.isBuiltInBackground()) scope.launch(Dispatchers.IO) { runCatching { File(old).delete() } }
        }) { Icon(Icons.Rounded.Block, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        BuiltInBackgrounds.all.forEach { bg ->
            Tile(bg.name, settings.wallpaperUri == bg.path, onClick = { choose(bg.path) }) { Thumb(bg.path) }
        }
        Tile("My photo", own != null, onClick = pickOwnPhoto) {
            if (own != null) Thumb(own) else Icon(Icons.Rounded.AddPhotoAlternate, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun Thumb(path: String) {
    val context = LocalContext.current
    val request = remember(path) { ImageRequest.Builder(context).data(backgroundModel(path)).size(Size(200, 360)).build() }
    AsyncImage(request, null, Modifier.size(width = 64.dp, height = 112.dp), contentScale = ContentScale.Crop)
}

@Composable
private fun Tile(name: String, selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.width(68.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(width = 64.dp, height = 112.dp).clip(shape)
                .border(if (selected) 2.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { content() }
        Text(
            name, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
        )
    }
}
