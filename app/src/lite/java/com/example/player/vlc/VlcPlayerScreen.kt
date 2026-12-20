package com.example.player.vlc

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.PlayItem

/**
 * Stand-in for the VLC screen in the lite version, so the rest of the app is the same in both versions.
 * It is never opened (the menu entries and the automatic backup are off when [VlcSupport.AVAILABLE] is false); it only
 * exists so the code compiles, and says so if it is ever reached.
 */
@Composable
fun VlcPlayerScreen(
    item: PlayItem,
    startMs: Long,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onEnded: () -> Boolean,
    onProgress: (PlayItem, Long, Long) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xCC000000)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("The VLC engine is not in Sk Player Lite. Install the full version to use it.", color = Color.White, fontSize = 14.sp)
            TextButton(onClose) { Text("Close", color = MaterialTheme.colorScheme.primary) }
        }
    }
}
