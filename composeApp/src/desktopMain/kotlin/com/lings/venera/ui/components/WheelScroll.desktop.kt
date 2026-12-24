package com.lings.venera.ui.components

import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.awt.event.MouseWheelEvent

// Mirrors Compose's desktop ScrollConfig so a row scrolls as far per notch as a list does.
internal actual fun Density.wheelScrollDistance(
    event: PointerEvent,
    delta: Float,
    viewportExtent: Int,
): Float {
    val wheel = event.awtEventOrNull as? MouseWheelEvent
    return when {
        wheel?.scrollType == MouseWheelEvent.WHEEL_BLOCK_SCROLL -> delta * viewportExtent

        // macOS already accelerates its deltas.
        IS_MAC_OS -> delta * 10.dp.toPx()

        // Windows: the system "lines per notch" setting times a twentieth of the viewport.
        else -> delta * (wheel?.scrollAmount ?: 1) * viewportExtent / 20F
    }
}

private val IS_MAC_OS = System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)
