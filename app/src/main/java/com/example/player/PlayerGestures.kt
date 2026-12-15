package com.example.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

class GestureCallbacks(
    val onTap: () -> Unit,
    val onDoubleTap: (xFraction: Float) -> Unit,
    val onHoldStart: () -> Unit,
    val onHoldEnd: () -> Unit,
    val onScrubStart: () -> Unit,
    val onScrubDelta: (fractionOfWidth: Float) -> Unit,
    val onScrubEnd: () -> Unit,
    val onLeftVertical: (fractionOfHeight: Float) -> Unit,
    val onRightVertical: (fractionOfHeight: Float) -> Unit,
    val onPinch: (ratio: Float) -> Unit,
    val onVerticalEnd: () -> Unit = {},
)

/**
 * One pointer handler for every video gesture so they never fight each other:
 * tap, double tap (seek), long press (hold for speed), horizontal drag (scrub),
 * vertical drag on the left (brightness) or right (volume), and pinch (zoom/fit).
 * When the screen is locked only a tap is reported.
 */
fun Modifier.playerGestures(locked: Boolean, callbacks: GestureCallbacks): Modifier = composed {
    val scope = rememberCoroutineScope()
    val config = LocalViewConfiguration.current
    val st = remember { TapState() }
    val cb by rememberUpdatedState(callbacks)

    pointerInput(locked) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = down.position
            val w = size.width.toFloat(); val h = size.height.toFloat()

            // 0 = long press, 1 = tap, 2 = pinch, 3 = drag
            val kind: Int? = withTimeoutOrNull<Int>(config.longPressTimeoutMillis) {
                while (true) {
                    val e = awaitPointerEvent()
                    if (e.changes.size > 1) return@withTimeoutOrNull 2
                    val c = e.changes.first()
                    if (c.changedToUp()) return@withTimeoutOrNull 1
                    if ((c.position - start).getDistance() > config.touchSlop) return@withTimeoutOrNull 3
                }
                @Suppress("UNREACHABLE_CODE")
                0
            }

            when (kind) {
                1 -> {
                    val now = System.currentTimeMillis()
                    if (!locked && st.pendingTap?.isActive == true && now - st.lastTapAt < 300 && abs(start.x - st.lastTapX) < w * 0.25f) {
                        st.pendingTap?.cancel(); st.pendingTap = null
                        cb.onDoubleTap(start.x / w)
                    } else {
                        st.lastTapAt = now; st.lastTapX = start.x
                        st.pendingTap = scope.launch { delay(if (locked) 0 else 260); cb.onTap() }
                    }
                }
                null -> if (!locked) {
                    cb.onHoldStart()
                    do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed })
                    cb.onHoldEnd()
                }
                2 -> if (!locked) {
                    var first = 0f; var last = 0f
                    do {
                        val e = awaitPointerEvent()
                        if (e.changes.size >= 2) {
                            val d = (e.changes[0].position - e.changes[1].position).getDistance()
                            if (first == 0f) first = d
                            last = d
                        }
                    } while (e.changes.any { it.pressed })
                    if (first > 0f) cb.onPinch(last / first)
                }
                3 -> if (!locked) {
                    var mode = 0 // 1 horizontal, 2 left vertical, 3 right vertical
                    var total = Offset.Zero
                    var started = false
                    do {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        if (c.pressed) {
                            val d = c.positionChange()
                            total += d
                            if (mode == 0 && (abs(total.x) > config.touchSlop || abs(total.y) > config.touchSlop)) {
                                mode = if (abs(total.x) > abs(total.y)) 1 else if (start.x < w / 2f) 2 else 3
                                if (mode == 1) cb.onScrubStart()
                                started = true
                            }
                            if (started) {
                                c.consume()
                                when (mode) {
                                    1 -> cb.onScrubDelta(d.x / w)
                                    2 -> cb.onLeftVertical(-d.y / h)
                                    3 -> cb.onRightVertical(-d.y / h)
                                }
                            }
                        }
                    } while (e.changes.any { it.pressed })
                    if (mode == 1) cb.onScrubEnd() else if (mode == 2 || mode == 3) cb.onVerticalEnd()
                }
            }
        }
    }
}

private class TapState { var pendingTap: Job? = null; var lastTapAt = 0L; var lastTapX = 0f }
