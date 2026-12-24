package com.lings.venera.ui.components

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Lets a vertical mouse wheel move a horizontal row, whose own scrollable only reads the horizontal axis.
 * Wheel deltas arrive in notches, so they are converted to pixels the way the platform scrolls lists.
 */
fun Modifier.horizontalWheelScroll(state: LazyListState): Modifier =
    pointerInput(state) {
        coroutineScope {
            // Distance not yet scrolled; each frame takes its step from here, so a new notch extends the glide.
            var pending = 0F
            var glide: Job? = null
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type != PointerEventType.Scroll) continue
                    val delta = event.changes.fold(Offset.Zero) { total, change -> total + change.scrollDelta }
                    // Shift+wheel and touchpad swipes are horizontal already; the row handles them itself.
                    if (delta.y == 0F || abs(delta.x) > abs(delta.y)) continue
                    val distance = wheelScrollDistance(event, delta.y, size.width)
                    // At either end the wheel goes on to scroll the page.
                    if (if (distance > 0F) !state.canScrollForward else !state.canScrollBackward) continue
                    event.changes.forEach { change -> change.consume() }
                    // A glide that finished or was interrupted by a drag leaves nothing to carry over.
                    if (glide?.isActive != true) pending = 0F
                    pending += distance
                    glide?.cancel()
                    glide =
                        launch {
                            state.scroll(MutatePriority.UserInput) {
                                var previous = 0F
                                AnimationState(0F).animateTo(
                                    targetValue = pending,
                                    animationSpec = tween(WHEEL_GLIDE_MILLIS, easing = LinearOutSlowInEasing),
                                ) {
                                    val step = value - previous
                                    previous = value
                                    pending -= step
                                    if (abs(scrollBy(step) - step) > 0.5F) {
                                        pending = 0F
                                        cancelAnimation()
                                    }
                                }
                            }
                        }
                }
            }
        }
    }

/** Pixels to scroll for [delta] wheel units over a viewport [viewportExtent] pixels long. */
internal expect fun Density.wheelScrollDistance(
    event: PointerEvent,
    delta: Float,
    viewportExtent: Int,
): Float

private const val WHEEL_GLIDE_MILLIS = 200
