package com.example.ui.common

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

// Small motion pieces. All of them animate only while something changes, so an idle screen draws nothing (battery).

/** Toggle squash: the thumb stretches while it travels, squashes a little when it lands, and widens while pressed. */
@Composable
fun SquashSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    if (!LocalGlass.current.theme) {
        androidx.compose.material3.Switch(checked, onChange, modifier)
        return
    }
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val p by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 420f), label = "toggle")
    val press by animateFloatAsState(if (pressed) 1f else 0f, spring(stiffness = Spring.StiffnessMedium), label = "press")

    Canvas(
        modifier
            .minimumInteractiveComponentSize()
            .toggleable(checked, interactionSource = interaction, indication = null, role = Role.Switch, onValueChange = onChange)
            .size(52.dp, 32.dp)
    ) {
        val t = p.coerceIn(0f, 1f)
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(lerp(scheme.onSurface.copy(alpha = 0.12f), scheme.primary.copy(alpha = 0.75f), t), cornerRadius = radius)
        drawRoundRect(SpecularRim, cornerRadius = radius, style = Stroke(1.dp.toPx()))
        // positive in mid travel (stretch), negative on the spring overshoot (squash)
        val k = sin(p * PI).toFloat().coerceIn(-0.35f, 1f)
        val base = (18.dp.toPx()) + 6.dp.toPx() * t
        val w = base * (1f + 0.50f * k + 0.22f * press)
        val h = base * (1f - 0.25f * k - 0.06f * press)
        val pad = 4.dp.toPx()
        val from = pad + 12.dp.toPx()
        val to = size.width - from
        val cx = (from + (to - from) * p).coerceIn(w / 2 + 2.dp.toPx(), size.width - w / 2 - 2.dp.toPx())
        drawRoundRect(
            lerp(scheme.onSurface.copy(alpha = 0.60f), Color.White.copy(alpha = 0.95f), t),
            topLeft = Offset(cx - w / 2, (size.height - h) / 2), size = Size(w, h),
            cornerRadius = CornerRadius(h / 2),
        )
    }
}

private const val HOLD_MS = 900f

/** Hold to confirm: the button fills while it is held; letting go early drains it and nothing happens. */
@Composable
fun HoldToConfirmButton(text: String, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val confirm by rememberUpdatedState(onConfirm)
    var progress by remember { mutableFloatStateOf(0f) }
    var holding by remember { mutableStateOf(false) }

    Box(
        modifier
            .clip(CircleShape)
            .background(scheme.error.copy(alpha = 0.16f))
            .drawBehind { drawRect(scheme.error, size = Size(size.width * progress, size.height)) }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    holding = true
                    // counted frame by frame (not with an animation), so "animations off" on the phone cannot skip the hold
                    val job = scope.launch {
                        val from = progress
                        var start = 0L
                        while (progress < 1f) withFrameNanos { now ->
                            if (start == 0L) start = now
                            progress = (from + (now - start) / 1_000_000f / HOLD_MS).coerceAtMost(1f)
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        confirm()
                    }
                    tryAwaitRelease()
                    holding = false
                    if (progress < 1f) {
                        job.cancel()
                        scope.launch {
                            var last = 0L
                            while (!holding && progress > 0f) withFrameNanos { now ->
                                if (last != 0L && !holding) progress = (progress - (now - last) / 1_000_000f / 250f).coerceAtLeast(0f)
                                last = now
                            }
                        }
                    }
                })
            }
            // screen readers cannot "hold": their double tap confirms (the dialog is already a second step)
            .semantics(mergeDescendants = true) { role = Role.Button; onClick("Delete") { confirm(); true } }
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (progress > 0.5f) scheme.onError else scheme.error)
    }
}

/** Search expand: a capsule that grows from [anchorX] (where the search icon sits) to the full bar. */
class SearchRevealShape(private val progress: Float, private val anchorX: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = size.height / 2
        val x = if (anchorX >= 0f) anchorX.coerceAtMost(size.width) else size.width - r
        val left = (x - r) * (1f - progress)
        val right = (x + r) + (size.width - (x + r)) * progress
        return Outline.Rounded(RoundRect(left, 0f, right, size.height, CornerRadius(r)))
    }
}

/** Liquid heart: red liquid with a wavy surface rises inside the heart, and drains again when removed. */
@Composable
fun LiquidHeart(on: Boolean, contentDescription: String, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val level by animateFloatAsState(if (on) 1f else 0f, tween(if (on) 800 else 450, easing = FastOutSlowInEasing), label = "heart")
    val pink = Color(0xFFFF5C7A)
    val path = remember { Path() }
    val wave = remember { Path() }
    Canvas(modifier.size(size).semantics { this.contentDescription = contentDescription }) {
        val w = this.size.width
        val h = this.size.height
        path.reset()
        path.moveTo(w * 0.50f, h * 0.88f)
        path.cubicTo(w * 0.20f, h * 0.66f, w * 0.07f, h * 0.50f, w * 0.07f, h * 0.34f)
        path.cubicTo(w * 0.07f, h * 0.21f, w * 0.17f, h * 0.12f, w * 0.29f, h * 0.12f)
        path.cubicTo(w * 0.38f, h * 0.12f, w * 0.46f, h * 0.17f, w * 0.50f, h * 0.25f)
        path.cubicTo(w * 0.54f, h * 0.17f, w * 0.62f, h * 0.12f, w * 0.71f, h * 0.12f)
        path.cubicTo(w * 0.83f, h * 0.12f, w * 0.93f, h * 0.21f, w * 0.93f, h * 0.34f)
        path.cubicTo(w * 0.93f, h * 0.50f, w * 0.80f, h * 0.66f, w * 0.50f, h * 0.88f)
        path.close()

        if (level > 0f) clipPath(path) {
            val surface = h * (0.92f - 0.84f * level)
            val amp = h * 0.09f * sin(level * PI).toFloat()   // flat when empty or full
            wave.reset()
            wave.moveTo(0f, h)
            val steps = 16
            for (i in 0..steps) {
                val x = w * i / steps
                val y = surface + amp * sin(i / steps.toFloat() * 2 * PI + level * 4 * PI).toFloat()
                wave.lineTo(x, y)
            }
            wave.lineTo(w, h)
            wave.close()
            drawPath(wave, Brush.verticalGradient(listOf(Color(0xFFFF8FA3), pink, Color(0xFFE83E60))))
        }
        drawPath(path, lerp(Color.White, pink, level), style = Stroke(1.8.dp.toPx()))
    }
}

/**
 * Tap pill glide: the highlight behind the selected item slides to the new one. The edge in front moves faster than the
 * one behind, so the pill stretches on the way. [rects] are the item bounds and [origin] the bar's position, both in root pixels.
 */
@Composable
fun PillGlide(rects: Map<Int, Rect>, origin: Offset, selected: Int, color: Color, modifier: Modifier = Modifier) {
    val move = updateTransition(selected, label = "pill")
    val fast = spring<Float>(dampingRatio = 0.8f, stiffness = 700f)
    val slow = spring<Float>(dampingRatio = 0.8f, stiffness = 260f)
    val left by move.animateFloat({ if (targetState > initialState) slow else fast }, label = "left") { rects[it]?.left ?: 0f }
    val right by move.animateFloat({ if (targetState > initialState) fast else slow }, label = "right") { rects[it]?.right ?: 0f }
    Canvas(modifier) {
        val r = rects[selected] ?: return@Canvas
        drawRoundRect(color, Offset(left - origin.x, r.top - origin.y), Size((right - left).coerceAtLeast(0f), r.height), CornerRadius(r.height / 2))
    }
}
