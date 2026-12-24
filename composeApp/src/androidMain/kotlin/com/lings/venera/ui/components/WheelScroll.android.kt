package com.lings.venera.ui.components

import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

// Android's default scroll factor (config_verticalScrollFactor) is 64dp per wheel unit.
internal actual fun Density.wheelScrollDistance(
    event: PointerEvent,
    delta: Float,
    viewportExtent: Int,
): Float = delta * 64.dp.toPx()
