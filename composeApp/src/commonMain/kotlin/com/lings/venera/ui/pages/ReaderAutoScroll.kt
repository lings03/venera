package com.lings.venera.ui.pages

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlin.time.Duration.Companion.milliseconds

/** How long the reader rests on the last screen before the end-of-chapter action. */
private const val READER_AUTO_SCROLL_END_PAUSE_MILLIS = 1_500L

/** A long frame (window hidden, heavy decode) must not turn into a visible jump. */
private const val READER_AUTO_SCROLL_MAX_FRAME_NANOS = 50_000_000L

/** Pixels to scroll for one frame of [frameNanos] at [screensPerMinute] viewport lengths per minute. */
internal fun readerAutoScrollDelta(
    viewport: Int,
    screensPerMinute: Int,
    frameNanos: Long,
): Float {
    if (viewport <= 0 || screensPerMinute <= 0 || frameNanos <= 0L) return 0F
    val seconds = frameNanos.coerceAtMost(READER_AUTO_SCROLL_MAX_FRAME_NANOS) / 1_000_000_000F
    return viewport * screensPerMinute / 60F * seconds
}

/**
 * Scrolls [state] at a constant speed while [active]. A finger or mouse button on the reader pauses
 * it, and any other scroll (drag, fling, wheel, tap-to-turn) takes over and is allowed to settle
 * first. At the end of the list it waits, so images still loading can extend the list; when nothing
 * more arrives it calls [onReachedEnd] once.
 */
@Composable
internal fun Modifier.readerAutoScroll(
    state: LazyListState,
    active: Boolean,
    screensPerMinute: Int,
    horizontal: Boolean,
    onReachedEnd: () -> Unit,
): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val currentOnReachedEnd by rememberUpdatedState(onReachedEnd)
    LaunchedEffect(state, active, screensPerMinute, horizontal) {
        if (!active) return@LaunchedEffect
        while (true) {
            snapshotFlow { pressed || state.isScrollInProgress }.first { busy -> !busy }
            if (!state.canScrollForward) {
                delay(READER_AUTO_SCROLL_END_PAUSE_MILLIS.milliseconds)
                if (pressed || state.isScrollInProgress) continue
                if (!state.canScrollForward) {
                    currentOnReachedEnd()
                    // Stay idle until the list grows or the reader moves on.
                    snapshotFlow { state.canScrollForward }.first { it }
                }
                continue
            }
            try {
                state.scroll {
                    var previous = withFrameNanos { it }
                    while (!pressed) {
                        val now = withFrameNanos { it }
                        val viewportSize = state.layoutInfo.viewportSize
                        val viewport = if (horizontal) viewportSize.width else viewportSize.height
                        val delta = readerAutoScrollDelta(viewport, screensPerMinute, now - previous)
                        previous = now
                        if (delta > 0F) scrollBy(delta)
                        if (!state.canScrollForward) break
                    }
                }
            } catch (interrupted: CancellationException) {
                // Another scroll took priority. Only a cancelled effect ends the loop.
                currentCoroutineContext().ensureActive()
            }
        }
    }
    return pointerInput(state) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                pressed = event.changes.any { change -> change.pressed }
            }
        }
    }
}
