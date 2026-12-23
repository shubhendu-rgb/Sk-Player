package com.example.ui.common

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** Light catching a glass edge: bright top-left, nearly clear in the middle, a glint bottom-right. */
val SpecularRim = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.30f)))

fun Modifier.glassCard(shape: Shape, fill: Color): Modifier = composed {
    if (LocalGlass.current.theme) clip(shape).background(fill).border(1.dp, SpecularRim, shape)
    else clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
}

/** Shrinks a little while held and springs back. Only animates during a touch. */
fun Modifier.bouncy(source: InteractionSource): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.4f, stiffness = 500f), label = "bounce")
    graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSlider(value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, enabled: Boolean) {
    val scheme = MaterialTheme.colorScheme
    if (!LocalGlass.current.theme) {
        Slider(value, onChange, enabled = enabled, valueRange = range)
        return
    }
    Slider(
        value, onChange, enabled = enabled, valueRange = range,
        thumb = { Box(Modifier.size(24.dp).glassCard(CircleShape, Color.White.copy(alpha = 0.85f))) },
        track = { state ->
            val span = state.valueRange.endInclusive - state.valueRange.start
            val f = if (span > 0f) ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().height(10.dp).glassCard(CircleShape, scheme.onSurface.copy(alpha = 0.10f))) {
                Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(scheme.primary.copy(alpha = 0.75f)))
            }
        },
    )
}

/** A blob that turns and morphs between 3, 4, 6 and 8 lobes. It exists only while something is loading. */
@Composable
fun MorphingLoader(color: Color, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "loader").animateFloat(0f, 4f, infiniteRepeatable(tween(2800, easing = LinearEasing)), label = "morph")
    val path = remember { Path() }
    Canvas(modifier) {
        val lobes = intArrayOf(3, 4, 6, 8)
        val v = t.value
        val i = v.toInt() % 4
        val f = (v - v.toInt()).let { it * it * (3 - 2 * it) }
        val turn = v / 4f * 2f * PI.toFloat()
        path.reset()
        for (k in 0..72) {
            val a = k / 72f * 2f * PI.toFloat()
            val wave = cos(lobes[i] * a) * (1 - f) + cos(lobes[(i + 1) % 4] * a) * f
            val r = size.minDimension / 2f * (0.84f + 0.15f * wave)
            val x = center.x + r * cos(a + turn)
            val y = center.y + r * sin(a + turn)
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, color)
    }
}
