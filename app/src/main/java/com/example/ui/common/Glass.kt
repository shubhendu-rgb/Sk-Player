package com.example.ui.common

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import com.example.core.settings.Settings

/**
 * Glass behind pop-ups (selection options, the settings panel).
 *
 * How it stays cheap: the blur is done by the system compositor ("blur behind" on the pop-up's own window, Android 12+).
 * It exists only while a pop-up is open, there is nothing running when it is closed, and the system switches it off by itself
 * in battery saver. On older phones, or when the system blur is off, the pop-up falls back to a more solid tint.
 */
@Immutable
data class GlassStyle(val enabled: Boolean, val blur: Float, val transparency: Float, val theme: Boolean = true)

val LocalGlass = compositionLocalOf { GlassStyle(true, 0.6f, 0.35f) }

fun Settings.glass() = GlassStyle(glassTheme && glassOn, glassBlur, glassTransparency, glassTheme)

/** True when this phone can blur what is behind a window right now. */
fun crossWindowBlurSupported(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    return runCatching { context.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled }.getOrDefault(false)
}

private fun dialogWindowOf(view: View): Window? {
    var v: Any? = view
    while (v != null) {
        if (v is DialogWindowProvider) return v.window
        v = (v as? View)?.parent
    }
    return null
}

/** Call inside a pop-up. Blurs the app behind that pop-up's window while it is shown. */
@Composable
fun WindowBlurBehind(strength: Float) {
    val view = LocalView.current
    val density = LocalContext.current.resources.displayMetrics.density
    DisposableEffect(view, strength) {
        val window = dialogWindowOf(view)
        if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val lp = window.attributes
            lp.blurBehindRadius = (strength.coerceIn(0f, 1f) * 40f * density).toInt()
            window.attributes = lp
        }
        onDispose { }
    }
}

/** A bottom sheet with the glass look: translucent surface, blurred app behind it, strength and transparency from the settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(onDismiss: () -> Unit, skipPartiallyExpanded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val g = LocalGlass.current
    val context = LocalContext.current
    val blurOk = g.enabled && g.blur > 0.01f && remember { crossWindowBlurSupported(context) }
    var alpha = if (g.enabled) (1f - g.transparency).coerceIn(0.10f, 1f) else 1f
    if (g.enabled && !blurOk) alpha = maxOf(alpha, 0.88f)   // nothing blurred behind it, so keep text readable
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha),
        scrimColor = if (blurOk) Color.Black.copy(alpha = 0.10f) else BottomSheetDefaults.ScrimColor,
        tonalElevation = 0.dp,
    ) {
        if (blurOk) WindowBlurBehind(g.blur)
        content()
    }
}

/** True while the phone is in battery saver. Live effects pause themselves then. */
@Composable
fun rememberPowerSave(): Boolean {
    val context = LocalContext.current
    val pm = remember { context.getSystemService(PowerManager::class.java) }
    var saving by remember { mutableStateOf(pm?.isPowerSaveMode == true) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { saving = pm?.isPowerSaveMode == true }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return saving
}

/** Draws the content normally and also records it into [layer], so the floating bar can show a blurred copy of what is under it. */
fun Modifier.recordInto(layer: GraphicsLayer): Modifier = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/** A centred pop-up window with the glass look: blurred app behind it, translucent rounded surface, thin light rim. */
@Composable
fun GlassDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val g = LocalGlass.current
    val context = LocalContext.current
    val blurOk = g.enabled && g.blur > 0.01f && remember { crossWindowBlurSupported(context) }
    var alpha = if (g.enabled) (1f - g.transparency).coerceIn(0.10f, 1f) else 1f
    if (g.enabled && !blurOk) alpha = maxOf(alpha, 0.90f)
    androidx.compose.ui.window.Dialog(onDismiss, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        if (blurOk) WindowBlurBehind(g.blur)
        val view = LocalView.current
        DisposableEffect(view, blurOk) {
            dialogWindowOf(view)?.setDimAmount(if (blurOk) 0.12f else 0.5f)
            onDispose { }
        }
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxWidth().padding(24.dp), contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            androidx.compose.material3.Surface(
                Modifier.widthIn(max = 420.dp),
                shape = MaterialTheme.shapes.extraLarge, // follows the Corner radius setting (28 dp at the default 20)
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha),
                tonalElevation = 0.dp,
                border = if (!g.theme) null else androidx.compose.foundation.BorderStroke(
                    1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.40f), Color.White.copy(alpha = 0.08f)))
                ),
                content = content,
            )
        }
    }
}

/** Drop-in for Material's AlertDialog, in glass. Same parameter names, so the existing dialogs only change their name. */
@Composable
fun GlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
) {
    GlassDialog(onDismissRequest) {
        androidx.compose.foundation.layout.Column(modifier.padding(24.dp)) {
            if (icon != null) androidx.compose.foundation.layout.Box(Modifier.padding(bottom = 12.dp).align(androidx.compose.ui.Alignment.CenterHorizontally)) { icon() }
            if (title != null) androidx.compose.foundation.layout.Box(Modifier.padding(bottom = 16.dp)) {
                androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.headlineSmall) { title() }
            }
            if (text != null) androidx.compose.foundation.layout.Box(
                Modifier.weight(1f, fill = false).padding(bottom = 24.dp)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
            ) { androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() } }
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                if (dismissButton != null) dismissButton()
                confirmButton()
            }
        }
    }
}
