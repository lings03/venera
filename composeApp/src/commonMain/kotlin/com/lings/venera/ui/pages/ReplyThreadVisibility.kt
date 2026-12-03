package com.lings.venera.ui.pages

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun ReplyThreadVisibility(
    expanded: Boolean,
    content: @Composable () -> Unit,
) {
    val transition = updateTransition(expanded, label = "reply-thread")
    val heightFraction =
        transition.animateFloat(
            transitionSpec = { tween(if (targetState) 220 else 190) },
            label = "reply-thread-height",
        ) { visible -> if (visible) 1F else 0F }
    val opacity =
        transition.animateFloat(
            transitionSpec = { tween(if (targetState) 180 else 140) },
            label = "reply-thread-opacity",
        ) { visible -> if (visible) 1F else 0F }

    if (expanded || heightFraction.value > 0F) {
        Layout(
            content = { Box(Modifier.padding(top = 8.dp)) { content() } },
            modifier = Modifier.clipToBounds().graphicsLayer { alpha = opacity.value },
        ) { measurables, constraints ->
            val placeable = measurables.single().measure(constraints.copy(minHeight = 0))
            // AnimatedVisibility reports the target size in lookahead. LazyColumn then moves
            // the next comment before the reply has finished shrinking. Both passes must
            // reserve the current frame's height, including the gap above the replies.
            val height = constraints.constrainHeight((placeable.height * heightFraction.value).roundToInt())
            layout(placeable.width, height) {
                placeable.placeRelative(0, 0)
            }
        }
    }
}
