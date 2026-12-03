package com.lings.venera.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lings.venera.ui.LocalVeneraPageBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRowDefaults
import top.yukonga.miuix.kmp.glass.GlassTabRow
import top.yukonga.miuix.kmp.glass.GlassTabRowDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class AppTabStyle {
    Primary,
    Neutral,
    Segmented,
}

internal val LocalAppTabSurfaceAlpha = staticCompositionLocalOf { 1f }

@Composable
fun AppTabRow(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    style: AppTabStyle = AppTabStyle.Neutral,
    minWidth: Dp = 72.dp,
    edgePadding: Dp = 0.dp,
) {
    if (tabs.isEmpty()) return
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val textStyle = MiuixTheme.textStyles.subtitle
    val naturalWidth =
        remember(tabs, textStyle, textMeasurer) {
            tabs.maxOf { textMeasurer.measure(it, textStyle, softWrap = false, maxLines = 1).size.width }
        }
    val backdrop = LocalVeneraPageBackdrop.current
    // The MIUIX fallback applies alpha to the entire tab, including its label.
    val surfaceAlpha = if (backdrop == null) 1f else LocalAppTabSurfaceAlpha.current
    val selected = selectedTabIndex.coerceIn(tabs.indices)
    val scrollState = rememberScrollState()
    var previousSelection by remember { mutableIntStateOf(-1) }
    val fontScale = density.fontScale.coerceAtLeast(1f)
    val gap =
        if (style == AppTabStyle.Segmented) {
            GlassSegmentedTabRowDefaults.TabGap
        } else {
            GlassTabRowDefaults.TabGap
        }
    val height =
        when (style) {
            AppTabStyle.Neutral -> GlassTabRowDefaults.NeutralHeight
            AppTabStyle.Primary -> GlassTabRowDefaults.Height
            AppTabStyle.Segmented -> GlassSegmentedTabRowDefaults.Height
        } * fontScale
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val labelWidth = with(density) { naturalWidth.toDp() } + GlassTabRowDefaults.TabPaddingHorizontal * 2
        // GlassTabRow is equal-width, so one long folder name must not stretch every tab.
        val tabWidth = labelWidth.coerceIn(minWidth * fontScale, maxOf(152.dp, minWidth) * fontScale)
        val naturalRowWidth = tabWidth * tabs.size + gap * (tabs.size - 1)
        val viewportWidth = if (constraints.hasBoundedWidth) maxWidth - edgePadding * 2 else naturalRowWidth
        val rowWidth = maxOf(viewportWidth, naturalRowWidth)
        val actualTabWidth = (rowWidth - gap * (tabs.size - 1)) / tabs.size
        LaunchedEffect(selected, rowWidth, viewportWidth, density) {
            val destination =
                with(density) {
                    (
                        selected * (actualTabWidth.value + gap.value) -
                            (viewportWidth.value - actualTabWidth.value) / 2
                    ).dp
                        .roundToPx()
                        .coerceIn(0, (rowWidth - viewportWidth).roundToPx().coerceAtLeast(0))
                }
            if (previousSelection < 0) scrollState.scrollTo(destination) else scrollState.animateScrollTo(destination)
            previousSelection = selected
        }
        val wheelStep = with(density) { 40.dp.toPx() }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .pointerInput(scrollState, wheelStep) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type != PointerEventType.Scroll) continue
                                val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                                if (delta.x == 0f && delta.y != 0f && scrollState.maxValue > 0) {
                                    val consumed = scrollState.dispatchRawDelta(delta.y * wheelStep)
                                    if (consumed != 0f) event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }.horizontalScroll(scrollState)
                    .padding(horizontal = edgePadding, vertical = 4.dp),
        ) {
            when (style) {
                AppTabStyle.Segmented -> {
                    GlassSegmentedTabRow(
                        tabs = tabs,
                        selectedIndex = selected,
                        onSelect = onTabSelected,
                        backdrop = backdrop ?: rememberLayerBackdrop(),
                        surfaceAlpha = surfaceAlpha,
                        height = height,
                        modifier = Modifier.width(rowWidth),
                    )
                }

                AppTabStyle.Primary, AppTabStyle.Neutral -> {
                    GlassTabRow(
                        tabs = tabs,
                        selectedIndex = selected,
                        onSelect = onTabSelected,
                        backdrop = backdrop,
                        surfaceAlpha = surfaceAlpha,
                        height = height,
                        colors =
                            if (style == AppTabStyle.Primary) {
                                GlassTabRowDefaults.primaryColors()
                            } else {
                                GlassTabRowDefaults.neutralColors()
                            },
                        modifier = Modifier.width(rowWidth),
                    )
                }
            }
        }
    }
}
