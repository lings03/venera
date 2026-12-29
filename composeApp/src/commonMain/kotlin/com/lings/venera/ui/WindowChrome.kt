package com.lings.venera.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal const val VENERA_GLASS_PRIMARY_TINT_ALPHA = 0.04F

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
    val colors = MiuixTheme.colorScheme
    val material = colors.primary.copy(alpha = VENERA_GLASS_PRIMARY_TINT_ALPHA).compositeOver(colors.surfaceContainer)
    return windowChromeTint(material, colors.onSurfaceContainer, backdropEnabled)
}

// The desktop behind the window can be any colour, even while AppKit is applying
// an appearance change. Tint the entire frame once so the rail and title bar meet
// without a seam. Bound the contrast against the worst possible desktop colour.
internal fun windowChromeTint(material: Color, foreground: Color, backdropEnabled: Boolean): Color {
    if (!backdropEnabled) return material.copy(alpha = 1F)
    val lightText = foreground.luminance() > material.luminance()
    val worstBackdrop = if (lightText) Color.White else Color.Black
    var opacity = if (lightText) 0.68F else 0.54F
    while (opacity < 1F) {
        val tint = material.copy(alpha = opacity)
        val visibleMaterial = tint.compositeOver(worstBackdrop)
        val background = visibleMaterial.luminance()
        val ink = foreground.compositeOver(visibleMaterial).luminance()
        val contrast = if (lightText) (ink + 0.05F) / (background + 0.05F) else (background + 0.05F) / (ink + 0.05F)
        if (contrast >= 5F) return tint
        opacity += 0.04F
    }
    return material.copy(alpha = 1F)
}
