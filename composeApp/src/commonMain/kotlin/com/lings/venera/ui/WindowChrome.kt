package com.lings.venera.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal const val VENERA_GLASS_PRIMARY_TINT_ALPHA = 0.04F
private const val WINDOW_CHROME_SURFACE_TINT_ALPHA = 0.18F

val LocalWindowBackdropEnabled = compositionLocalOf { false }

val LocalWindowFrameActive = staticCompositionLocalOf { false }

val LocalWindowFrameRounded = staticCompositionLocalOf { false }

val WindowFrameCornerRadius = 12.dp

val WindowFrameContentPadding = 8.dp

typealias WindowDragAreaHost = @Composable (Modifier, @Composable () -> Unit) -> Unit

val LocalWindowDragAreaHost =
    staticCompositionLocalOf<WindowDragAreaHost> {
        { _, content -> content() }
    }

@Composable
fun WindowDragArea(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    LocalWindowDragAreaHost.current(modifier, content)
}

@Composable
fun windowChromeMaterialColor(backdropEnabled: Boolean): Color {
    val surface =
        MiuixTheme.colorScheme.surfaceContainer.copy(
            alpha = if (backdropEnabled) WINDOW_CHROME_SURFACE_TINT_ALPHA else 1F,
        )
    return MiuixTheme.colorScheme.primary
        .copy(alpha = VENERA_GLASS_PRIMARY_TINT_ALPHA)
        .compositeOver(surface)
}
