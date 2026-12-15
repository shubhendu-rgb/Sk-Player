package com.example.ui.common

import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * The app's one Icon. Every screen imports this instead of the Material one, so every icon in the app has the same glass look:
 * a light, bright edge at the top-left fading into a softer, more see-through body, like a piece of frosted glass.
 * It is a plain gradient over the icon's own shape (no blur, no animation), so it costs next to nothing to draw.
 */
@Composable
fun Icon(imageVector: ImageVector, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    Icon(rememberVectorPainter(imageVector), contentDescription, modifier, tint)
}

@Composable
fun Icon(painter: Painter, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    val base = if (tint == Color.Unspecified) LocalContentColor.current else tint
    val brush = remember(base) {
        val a = base.alpha
        Brush.linearGradient(
            listOf(
                lerp(base, Color.White, 0.55f).copy(alpha = minOf(1f, a)),
                base.copy(alpha = a * 0.92f),
                base.copy(alpha = a * 0.60f),
            )
        )
    }
    val sized = if (painter.intrinsicSize == Size.Unspecified || painter.intrinsicSize.width.isInfinite()) Modifier.size(24.dp) else Modifier
    val semantic = if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription; this.role = Role.Image } else Modifier
    androidx.compose.foundation.layout.Box(
        modifier.then(sized).then(semantic)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(brush = brush, blendMode = BlendMode.SrcIn)
            }
            .paint(painter, colorFilter = ColorFilter.tint(Color.White), contentScale = ContentScale.Fit)
    )
}
