package com.example.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.Video

/**
 * "New" means: added to the phone after the first scan of this app, and never opened in the player.
 * Videos that were already on the phone when the app was installed never get a dot.
 */
@Immutable
class NewInfo(val baselineMs: Long, val played: Set<String>) {
    fun isNew(v: Video): Boolean = baselineMs > 0L && v.addedMs > baselineMs && v.uri !in played
}

val LocalNewInfo = compositionLocalOf { NewInfo(0L, emptySet()) }

/** The small dot on a new video or on a folder that holds one. */
@Composable
fun NewDot(modifier: Modifier = Modifier) {
    Box(modifier.size(11.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape))
}
