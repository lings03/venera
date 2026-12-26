package com.lings.venera.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

val LocalVisualEffectsEnabled = staticCompositionLocalOf { false }

val LocalVeneraOverlayBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

val LocalVeneraPageBackdrop = compositionLocalOf<LayerBackdrop?> { null }

@Composable
fun rememberVeneraBackdrop(
    enabled: Boolean = LocalVisualEffectsEnabled.current,
    backgroundColor: Color = MiuixTheme.colorScheme.surface,
): LayerBackdrop? {
    if (!enabled || !isRuntimeShaderSupported()) return null
    return rememberLayerBackdrop(backgroundColor = backgroundColor)
}

fun Modifier.captureVeneraBackdrop(backdrop: LayerBackdrop?): Modifier =
    if (backdrop == null) this else layerBackdrop(backdrop)
