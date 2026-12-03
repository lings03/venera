package com.lings.venera.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap

@Composable
fun VeneraBrandMark(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier,
    ) {
        val strokeWidth = size.minDimension * 0.085F
        val outerBottomY = size.height * 0.88F
        val innerBottom = Offset(size.width * 0.5F, size.height * 0.68F)
        drawLine(
            color = color,
            start = Offset(size.width * 0.1F, size.height * 0.12F),
            end = Offset(size.width * 0.43F, outerBottomY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.9F, size.height * 0.12F),
            end = Offset(size.width * 0.57F, outerBottomY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.3F, size.height * 0.12F),
            end = innerBottom,
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.7F, size.height * 0.12F),
            end = innerBottom,
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}
