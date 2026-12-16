package com.example.player

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.settings.SeekStyle
import kotlinx.coroutines.delay

// Note: Ensure the caller handles haptic feedback if needed, 
// or we can pass a performHaptic lambda.
@Composable
fun CustomSeekBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    style: SeekStyle,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    performHaptic: ((Int) -> Unit)? = null,
    trackColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
    progressColor: Color = MaterialTheme.colorScheme.primary,
    scrubbingPreview: @Composable ((percent: Float, isDragging: Boolean, thumbXOffset: Float) -> Unit)? = null
) {
    var width by remember { mutableStateOf(0f) }
    var height by remember { mutableStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    // PERF: keep animated values as State objects and read them ONLY inside the draw lambda.
    // Reading them in composition (the old `by` delegates) recomposed this whole composable
    // every animation frame (wave phase = every frame while playing).
    val animatedValueState = animateFloatAsState(
        targetValue = value,
        // Linear + slightly longer than the 100ms position poll, so consecutive ticks blend into one
        // continuous motion (ease-out over 200ms made the bar visibly stop-start between ticks).
        animationSpec = if (isDragging) snap() else tween(durationMillis = 120, easing = LinearEasing),
        label = "SeekProgress"
    )

    val needsWaveAnimation = isPlaying && (style == SeekStyle.WAVY || style == SeekStyle.SQUIGGLY)
    val phaseState: State<Float> = if (needsWaveAnimation) {
        val infiniteTransition = rememberInfiniteTransition(label = "WavePhaseTransition")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 2f * Math.PI.toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3500, easing = LinearEasing),
                repeatMode = androidx.compose.animation.core.RepeatMode.Restart
            ),
            label = "WavePhase"
        )
    } else remember { mutableStateOf(0f) }

    // Used for wavy/squiggly animations and scaling thumbs
    val amplitudeState = animateDpAsState(
        targetValue = if (needsWaveAnimation || (isDragging && (style == SeekStyle.WAVY || style == SeekStyle.SQUIGGLY))) 4.dp else 0.dp,
        animationSpec = tween(durationMillis = 300),
        label = "Amplitude"
    )

    val thumbScaleState = animateFloatAsState(
        targetValue = if (isDragging) 1.2f else 1f,
        animationSpec = tween(durationMillis = 200, easing = LinearOutSlowInEasing),
        label = "ThumbScale"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(
            modifier = Modifier
                .height(24.dp)
                .fillMaxWidth()
                .onSizeChanged { size ->
                    width = size.width.toFloat()
                    height = size.height.toFloat()
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { offset ->
                            if (width > 0) {
                                val newValue = (offset.x / width).coerceIn(0f, 1f)
                                onValueChange(newValue)
                                onValueChangeFinished?.invoke()
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            performHaptic?.invoke(1)
                            isDragging = true
                            if (width > 0) {
                                val newValue = (offset.x / width).coerceIn(0f, 1f)
                                onValueChange(newValue)
                            }
                        },
                        onDragEnd = {
                            performHaptic?.invoke(1)
                            isDragging = false
                            onValueChangeFinished?.invoke()
                        },
                        onDragCancel = {
                            isDragging = false
                            onValueChangeFinished?.invoke()
                        },
                        onHorizontalDrag = { change, _ ->
                            if (width > 0) {
                                val newValue = (change.position.x / width).coerceIn(0f, 1f)
                                onValueChange(newValue)
                            }
                        }
                    )
                }
        ) {
        val displayValue = animatedValueState.value
        val phase = phaseState.value
        val amplitudeDp = amplitudeState.value
        val thumbScale = thumbScaleState.value

        val drawWidth = size.width
        val drawHeight = size.height

        val thumbX = drawWidth * displayValue
        val centerY = drawHeight / 2f

        when (style) {
            SeekStyle.DEFAULT -> {
                val gap = 4.dp.toPx()
                val lineThickness = 2.dp.toPx() * thumbScale
                val lineLen = 6.dp.toPx() * thumbScale
                val trackThickness = 6.dp.toPx()

                // Played track
                if (thumbX - gap > 0) {
                    drawLine(progressColor, Offset(0f, centerY), Offset(thumbX - gap, centerY), trackThickness, StrokeCap.Round)
                }
                // Unplayed track
                if (thumbX + gap < drawWidth) {
                    drawLine(trackColor, Offset(thumbX + gap, centerY), Offset(drawWidth, centerY), trackThickness, StrokeCap.Round)
                }
                // Vertical handle
                drawLine(progressColor, Offset(thumbX, centerY - lineLen), Offset(thumbX, centerY + lineLen), lineThickness, StrokeCap.Round)
                // End dot
                drawCircle(trackColor, 3.dp.toPx(), Offset(drawWidth, centerY))
            }
            SeekStyle.WAVY -> {
                val frequency = 40.dp.toPx()
                val amplitude = amplitudeDp.toPx()
                val trackThickness = 6.dp.toPx()

                // Wavy Played Track
                val wavePath = Path()
                for (x in 0..thumbX.toInt() step 5) {
                    val dy = centerY + Math.sin(((x / frequency) * 2 * Math.PI - phase)).toFloat() * amplitude
                    if (x == 0) wavePath.moveTo(x.toFloat(), dy) else wavePath.lineTo(x.toFloat(), dy)
                }
                if (thumbX > 0) {
                    val endDy = centerY + Math.sin(((thumbX / frequency) * 2 * Math.PI - phase)).toFloat() * amplitude
                    wavePath.lineTo(thumbX, endDy)
                }
                drawPath(wavePath, progressColor, style = Stroke(trackThickness, cap = StrokeCap.Round, join = StrokeJoin.Round))

                // Straight Unplayed Track
                val headY = centerY + Math.sin(((thumbX / frequency) * 2 * Math.PI - phase)).toFloat() * amplitude
                drawLine(trackColor, Offset(thumbX, headY), Offset(drawWidth, centerY), trackThickness, StrokeCap.Round)

                // Thumb
                drawCircle(progressColor, 6.dp.toPx() * thumbScale, Offset(thumbX, headY))
            }
            SeekStyle.SLIM -> {
                val trackHeightTarget = if (isDragging) 8.dp.toPx() else 4.dp.toPx()
                val trackHeight = 4.dp.toPx() + (trackHeightTarget - 4.dp.toPx()) * (thumbScale - 1f) / 0.2f
                val thumbAlpha = (thumbScale - 1f) / 0.2f
                
                // Played
                drawLine(progressColor, Offset(0f, centerY), Offset(thumbX, centerY), trackHeight, StrokeCap.Round)
                // Unplayed
                drawLine(trackColor, Offset(thumbX, centerY), Offset(drawWidth, centerY), trackHeight, StrokeCap.Round)
                
                // Fade-in thumb
                if (thumbAlpha > 0f) {
                    drawCircle(progressColor, trackHeight, Offset(thumbX, centerY), alpha = thumbAlpha)
                }
            }
            SeekStyle.SQUIGGLY -> {
                val frequency = 40.dp.toPx()
                val amplitude = amplitudeDp.toPx()
                val trackThickness = 6.dp.toPx()
                val snakeLength = 80.dp.toPx()

                val headY = centerY + Math.sin(((thumbX / frequency) * 2 * Math.PI - phase)).toFloat() * amplitude

                // Inactive Track (Tapered snake)
                val pathInactive = Path()
                for (x in thumbX.toInt()..drawWidth.toInt() step 5) {
                    val dx = x.toFloat()
                    val distFromHead = dx - thumbX
                    val currentAmplitude = if (distFromHead > snakeLength) 0f else {
                        val p = 1f - (distFromHead / snakeLength)
                        amplitude * (p * p * (3 - 2 * p))
                    }
                    val dy = centerY + Math.sin(((dx / frequency) * 2 * Math.PI - phase)).toFloat() * currentAmplitude
                    if (x == thumbX.toInt()) pathInactive.moveTo(dx, dy) else pathInactive.lineTo(dx, dy)
                }
                if (drawWidth > thumbX) {
                    val distFromHead = drawWidth - thumbX
                    val currentAmplitude = if (distFromHead > snakeLength) 0f else {
                        val p = 1f - (distFromHead / snakeLength)
                        amplitude * (p * p * (3 - 2 * p))
                    }
                    val endDy = centerY + Math.sin(((drawWidth / frequency) * 2 * Math.PI - phase)).toFloat() * currentAmplitude
                    pathInactive.lineTo(drawWidth, endDy)
                }
                drawPath(pathInactive, trackColor, style = Stroke(trackThickness, cap = StrokeCap.Round, join = StrokeJoin.Round))

                // Active Track (Tapered snake)
                val pathActive = Path()
                for (x in 0..thumbX.toInt() step 5) {
                    val dx = x.toFloat()
                    val distFromHead = thumbX - dx
                    val currentAmplitude = if (distFromHead > snakeLength) 0f else {
                        val p = 1f - (distFromHead / snakeLength)
                        amplitude * (p * p * (3 - 2 * p))
                    }
                    val dy = centerY + Math.sin(((dx / frequency) * 2 * Math.PI - phase)).toFloat() * currentAmplitude
                    if (x == 0) pathActive.moveTo(dx, dy) else pathActive.lineTo(dx, dy)
                }
                if (thumbX > 0) {
                    pathActive.lineTo(thumbX, headY)
                }
                drawPath(pathActive, progressColor, style = Stroke(trackThickness, cap = StrokeCap.Round, join = StrokeJoin.Round))

                // Vertical handle
                val lineThickness = 2.dp.toPx() * thumbScale
                val lineLen = 6.dp.toPx() * thumbScale
                drawLine(progressColor, Offset(thumbX, headY - lineLen), Offset(thumbX, headY + lineLen), lineThickness, StrokeCap.Round)
            }
        }
    }

    if (scrubbingPreview != null && isDragging && width > 0f) {
            // While dragging the animation is snap(), so `value` == displayed value.
            val thumbX = width * value
            scrubbingPreview(value, isDragging, thumbX)
        }
    }
}

@Composable
fun SeekStylePicker(selectedStyle: SeekStyle, onStyleSelected: (SeekStyle) -> Unit) {
    val styles = SeekStyle.values()
    
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        for (i in styles.indices step 2) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (j in 0..1) {
                    if (i + j < styles.size) {
                        val style = styles[i + j]
                        val isSelected = style == selectedStyle
                        val bgColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bgColor)
                                .clickable { onStyleSelected(style) }
                                .padding(16.dp)
                        ) {
                            // Mini preview of the seekbar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CustomSeekBar(
                                    value = 0.6f, // Show it at 60% progress
                                    onValueChange = {},
                                    style = style,
                                    isPlaying = isSelected, // animate only if selected to save resources, or animate all
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(12.dp))
                            
                            Text(
                                text = style.name.lowercase().replaceFirstChar { it.uppercase() },
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

fun getSeekStyle(designName: String): SeekStyle {
    return try {
        SeekStyle.valueOf(designName)
    } catch (e: Exception) {
        SeekStyle.DEFAULT
    }
}
