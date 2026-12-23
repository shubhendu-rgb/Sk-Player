package com.example.ui.common

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.common.GlassAlertDialog
import com.example.ui.common.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.media.VideoThumb

/** Short tick on selection or long press. Respects the vibration setting. */
fun vibrate(context: Context, enabled: Boolean) {
    if (!enabled) return
    runCatching {
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) v.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE)) else @Suppress("DEPRECATION") v.vibrate(18)
    }
}

/** A thumbnail for a local video. Loaded lazily; only visible items decode. */
@Composable
fun Thumb(uri: String, modifier: Modifier = Modifier) {
    AsyncImage(
        // YouTube links use YouTube's own picture; everything else the local thumbnail loader
        model = remember(uri) { com.example.core.youtube.YoutubeResolver.thumbnailUrl(uri) ?: VideoThumb(uri) }, contentDescription = null, modifier = modifier,
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        filterQuality = androidx.compose.ui.graphics.FilterQuality.Low, // cheaper to draw while scrolling
    )
}

/** Filled surface used instead of any outlined/bordered container. */
@Composable
fun Tile(modifier: Modifier = Modifier, selected: Boolean = false, onClick: (() -> Unit)? = null, onLongClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    val m = modifier.clip(MaterialTheme.shapes.medium).background(color)
    Box(
        if (onClick != null || onLongClick != null)
            m.combinedClickableCompat(onClick, onLongClick) else m
    ) { content() }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String = "", action: String? = null, onAction: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.padding(top = 12.dp))
        if (body.isNotEmpty()) Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        if (action != null && onAction != null) TextButton(onAction, Modifier.padding(top = 8.dp)) { Text(action) }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, hold: Boolean = false) {
    GlassAlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
        confirmButton = {
            if (hold) HoldToConfirmButton("Hold to ${confirm.lowercase()}", { onConfirm(); onDismiss() })
            else TextButton({ onConfirm(); onDismiss() }) { Text(confirm) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun TextInputDialog(title: String, initial: String = "", hint: String = "", confirm: String = "OK", onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    GlassAlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            TextField(
                value = text, onValueChange = { text = it }, singleLine = true, placeholder = { Text(hint) },
                shape = MaterialTheme.shapes.medium,
                colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { TextButton({ if (text.isNotBlank()) { onConfirm(text.trim()); onDismiss() } }) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun InfoDialog(title: String, lines: List<Pair<String, String>>, onDismiss: () -> Unit) {
    GlassAlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lines.forEach { (k, v) ->
                    Column { Text(k, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(v, fontSize = 14.sp) }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
    )
}

/** One row inside a menu or sheet. */
@Composable
fun ActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(label, Modifier.padding(start = 16.dp))
    }
}

@Composable
fun PlainField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    TextField(
        value = value, onValueChange = onChange, singleLine = true, placeholder = { Text(hint) },
        shape = MaterialTheme.shapes.medium, // all four corners follow the Corner radius setting
        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent),
        modifier = modifier.fillMaxWidth()
    )
}

/** Space a scrolling list leaves at its end so the last item can be lifted above the floating dock and navigation bar. */
val LocalBottomPad = androidx.compose.runtime.compositionLocalOf { 120.dp }
