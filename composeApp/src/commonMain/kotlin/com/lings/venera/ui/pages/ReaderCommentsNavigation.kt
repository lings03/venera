package com.lings.venera.ui.pages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.next_page
import com.lings.venera.generated.resources.previous_page
import com.lings.venera.ui.vector
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Dedicated gutters leave the comment list, links and composer free to consume their own input. */
@Composable
internal fun ReaderCommentsNavigation(
    active: Boolean,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    rightToLeft: Boolean,
    contentPadding: PaddingValues,
    content: @Composable BoxScope.(wideNavigation: Boolean) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val leftAction = if (rightToLeft) onNext else onPrevious
    val rightAction = if (rightToLeft) onPrevious else onNext
    val previousLabel = stringResource(Res.string.previous_page)
    val nextLabel = stringResource(Res.string.next_page)
    LaunchedEffect(active) {
        if (active) {
            // BoxWithConstraints subcomposes the focus target during measurement.
            withFrameNanos { }
            focusRequester.requestFocus()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = onPrevious != null && maxWidth >= 720.dp
        val gutterWidth = ((maxWidth - 840.dp) / 2).coerceAtLeast(48.dp)
        Row(
            modifier =
                Modifier
                    .fillMaxSize()
                    .focusRequester(focusRequester)
                    .onKeyEvent { event ->
                        // Bubble after children so cursor movement and text selection stay in text fields.
                        if (!active || event.type != KeyEventType.KeyDown || event.isCtrlPressed ||
                            event.isAltPressed || event.isMetaPressed || event.isShiftPressed
                        ) {
                            return@onKeyEvent false
                        }
                        val action =
                            when (event.key) {
                                Key.DirectionLeft -> leftAction
                                Key.DirectionRight -> rightAction
                                else -> null
                            } ?: return@onKeyEvent false
                        action()
                        true
                    }.focusable(enabled = active),
        ) {
            if (wide) {
                ReaderCommentGutter(
                    left = true,
                    label = if (rightToLeft) nextLabel else previousLabel,
                    action = leftAction.takeIf { active },
                    modifier = Modifier.width(gutterWidth).fillMaxHeight().padding(contentPadding),
                )
            }
            Box(Modifier.weight(1F).fillMaxHeight()) { content(wide) }
            if (wide) {
                ReaderCommentGutter(
                    left = false,
                    label = if (rightToLeft) previousLabel else nextLabel,
                    action = rightAction.takeIf { active },
                    modifier = Modifier.width(gutterWidth).fillMaxHeight().padding(contentPadding),
                )
            }
        }
    }
}

@Composable
private fun ReaderCommentGutter(left: Boolean, label: String, action: (() -> Unit)?, modifier: Modifier) {
    Box(
        modifier =
            modifier.clickable(
                interactionSource = null,
                indication = null,
                enabled = action != null,
                role = Role.Button,
                onClickLabel = label,
                onClick = { action?.invoke() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = (if (left) MiuixIcons.Symbol.ChevronBackward else MiuixIcons.Symbol.ChevronForward).vector,
            contentDescription = label,
            modifier = Modifier.size(28.dp),
            tint = MiuixTheme.colorScheme.onSurface.copy(alpha = if (action != null) 0.45F else 0.12F),
        )
    }
}
