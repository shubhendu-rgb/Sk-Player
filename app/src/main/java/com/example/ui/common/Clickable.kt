package com.example.ui.common

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape

/**
 * Click + long click. Pass [shape] (usually MaterialTheme.shapes.medium) so the press highlight and everything inside
 * follow the "Corner radius" setting instead of showing as a sharp rectangle.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.combinedClickableCompat(onClick: (() -> Unit)?, onLongClick: (() -> Unit)?, shape: Shape? = null): Modifier =
    (if (shape != null) clip(shape) else this).combinedClickable(onClick = { onClick?.invoke() }, onLongClick = onLongClick)
