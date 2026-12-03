package com.lings.venera.ui.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Space occupied by an overlaid root navigation bar.
 *
 * Root content remains full-screen so blur can sample the content behind navigation. Scrollable
 * containers add this value only to their trailing content padding, allowing their final item to be
 * scrolled completely above the navigation bar.
 */
val LocalRootNavigationBottomPadding = staticCompositionLocalOf { 0.dp }

@Composable
fun PaddingValues.withRootNavigationBottomPadding(): PaddingValues {
    val layoutDirection = LocalLayoutDirection.current
    val navigationPadding = LocalRootNavigationBottomPadding.current
    return PaddingValues(
        start = calculateStartPadding(layoutDirection),
        top = calculateTopPadding(),
        end = calculateEndPadding(layoutDirection),
        bottom = calculateBottomPadding() + navigationPadding,
    )
}
