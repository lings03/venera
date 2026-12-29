package com.lings.venera.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.lings.venera.ui.AppRoute
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val LocalSettingFocus = compositionLocalOf<AppRoute.Setting?> { null }

// Each settings section has a heading item followed by one card. Start there
// so a row inside even the longest off-screen card can request visibility.
@Composable
internal fun rememberSettingsListState(): LazyListState =
    rememberLazyListState(initialFirstVisibleItemIndex = (LocalSettingFocus.current?.section ?: 0) * 2)

@Composable
internal fun Modifier.focusSetting(title: String): Modifier {
    val target = LocalSettingFocus.current ?: return this
    if (target.title != title) return this
    var shown by rememberSaveable(target.title) { mutableStateOf(false) }
    if (shown) return this
    val requester = remember { BringIntoViewRequester() }
    val tint = MiuixTheme.colorScheme.primary
    val highlight = remember { Animatable(0F) }
    val margin = with(LocalDensity.current) { 76.dp.toPx() }
    var height by remember { mutableIntStateOf(0) }
    LaunchedEffect(height) {
        if (height == 0) return@LaunchedEffect
        requester.bringIntoView(Rect(0F, -margin, 1F, height + margin))
        highlight.animateTo(0.16F, tween(180))
        highlight.animateTo(0F, tween(durationMillis = 550, delayMillis = 950))
        shown = true
    }
    return this
        .onSizeChanged { height = it.height }
        .bringIntoViewRequester(requester)
        .drawWithContent {
            drawContent()
            drawRect(tint.copy(alpha = highlight.value))
        }
}
