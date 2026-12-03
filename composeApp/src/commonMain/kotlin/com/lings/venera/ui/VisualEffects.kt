package com.lings.venera.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

val LocalVisualEffectsEnabled = staticCompositionLocalOf { false }

val LocalVeneraOverlayBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

val LocalVeneraPageBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

@Composable
fun rememberVeneraBackdrop(
    enabled: Boolean = LocalVisualEffectsEnabled.current,
): LayerBackdrop? {
    if (!enabled || !isRuntimeShaderSupported()) return null
    val background = MiuixTheme.colorScheme.surface
    return rememberLayerBackdrop {
        drawRect(background)
        drawContent()
    }
}

fun Modifier.captureVeneraBackdrop(backdrop: LayerBackdrop?): Modifier =
    if (backdrop == null) this else layerBackdrop(backdrop)
