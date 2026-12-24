package com.example.ui.common

import androidx.compose.ui.layout.onPlaced
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.example.ui.common.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** What the floating bar needs to show a blurred copy of the screen behind it. [layer] is null when blur is off. */
class NavGlass(val layer: GraphicsLayer?, val sourceOrigin: Offset, val blurDp: Float)

class PillItem(val label: String, val icon: ImageVector, val iconOn: ImageVector)

/**
 * Rounded glass: a real blur of what is behind it (when [glass] has a layer), a tint, a light sheen and a thin light rim.
 * The floating bar, the top toolbar and the search field all use it, so they match.
 */
@Composable
fun GlassSurface(
    modifier: Modifier, tintAlpha: Float, glass: NavGlass, shape: androidx.compose.ui.graphics.Shape = CircleShape,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    if (!LocalGlass.current.theme) {
        Box(modifier.clip(shape).background(scheme.surfaceContainerHigh), content = content)
        return
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val rim = SpecularRim
    Box(modifier.onGloballyPositioned { origin = it.positionInRoot() }.clip(shape).border(1.dp, rim, shape)) {
        val layer = glass.layer
        if (layer != null && glass.blurDp > 0f) {
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer {
                        clip = true
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val r = glass.blurDp * density
                            renderEffect = BlurEffect(r, r, TileMode.Clamp)
                        }
                    }
                    .drawBehind {
                        val dx = origin.x - glass.sourceOrigin.x
                        val dy = origin.y - glass.sourceOrigin.y
                        translate(-dx, -dy) { drawLayer(layer) }
                    }
            )
        }
        Box(Modifier.matchParentSize().background(scheme.surface.copy(alpha = tintAlpha)))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent))))
        content()
    }
}

/** The floating capsule bar (YouTube-style): icons only, the current one in a soft highlight. */
@Composable
fun GlassPill(
    items: List<PillItem>, selected: Int, showLabels: Boolean, height: Dp, tintAlpha: Float, glass: NavGlass,
    onSelect: (Int) -> Unit, modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    GlassSurface(modifier.height(height), tintAlpha, glass) {
        val rects = remember { mutableStateMapOf<Int, Rect>() }
        val bar = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
        Box(Modifier.matchParentSize()) {
            if (rects[selected] != null) PillGlide(rects, Offset.Zero, selected, scheme.onSurface.copy(alpha = 0.16f), Modifier.matchParentSize())
        }
        Row(Modifier.fillMaxSize().onPlaced { bar[0] = it }.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { i, item ->
                val on = i == selected
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier.onGloballyPositioned { c -> bar[0]?.takeIf { it.isAttached }?.let { rects[i] = it.localBoundingBoxOf(c) } }.clip(CircleShape)
                            .padding(horizontal = if (showLabels) 14.dp else 20.dp, vertical = if (showLabels) 6.dp else 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (on) item.iconOn else item.icon, item.label, Modifier.size(if (showLabels) 20.dp else 26.dp),
                            tint = if (on) scheme.onSurface else scheme.onSurface.copy(alpha = 0.78f),
                        )
                        if (showLabels) Text(item.label, Modifier.padding(start = 5.dp), fontSize = 12.sp, maxLines = 1, color = if (on) scheme.onSurface else scheme.onSurface.copy(alpha = 0.78f))
                    }
                }
            }
        }
    }
}
