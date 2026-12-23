package com.example.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** The app logo as a glass bead: tinted see-through body, top shine, bright rim and a rounded play mark. */
@Composable
fun GlassLogo(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val light = scheme.surface.luminance() > 0.5f
    val tint = scheme.primary
    if (!LocalGlass.current.theme) {
        Box(modifier.background(tint, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PlayArrow, null, tint = scheme.onPrimary) }
        return
    }
    Box(modifier.drawWithCache {
        val w = size.width
        val end = Offset(w, w)
        val body = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.18f)), Offset.Zero, end)
        val rim = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.55f)), Offset.Zero, end)
        val shine = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.Transparent), startY = w * 0.06f, endY = w * 0.46f)
        val play = Path().apply {
            moveTo(w * 0.41f, w * 0.34f)
            lineTo(w * 0.68f, w * 0.50f)
            lineTo(w * 0.41f, w * 0.66f)
            close()
        }
        val soft = Stroke(width = w * 0.07f, join = StrokeJoin.Round)
        val edge = Stroke(width = 1.5.dp.toPx())
        onDrawBehind {
            // light theme needs a stronger tint so the white mark stays readable
            drawCircle(tint.copy(alpha = if (light) 0.80f else 0.24f))
            drawCircle(body)
            drawOval(shine, Offset(w * 0.17f, w * 0.06f), Size(w * 0.66f, w * 0.40f))
            drawCircle(rim, radius = (w - edge.width) / 2f, style = edge)
            drawCircle(Color.White.copy(alpha = 0.22f), radius = w * 0.37f, style = Stroke(width = 1.dp.toPx()))
            translate(top = w * 0.035f) { drawPath(play, Color.Black.copy(alpha = 0.22f), style = soft) }
            drawPath(play, Color.White)
            drawPath(play, Color.White, style = soft)
        }
    })
}
