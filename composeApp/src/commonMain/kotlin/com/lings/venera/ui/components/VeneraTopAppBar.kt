package com.lings.venera.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.back
import com.lings.venera.generated.resources.cancel
import com.lings.venera.ui.LocalVeneraPageBackdrop
import com.lings.venera.ui.vector
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButtonDefaults
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.TopAppBarState
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton

internal val LocalVeneraActionBar = staticCompositionLocalOf { false }

/** The leading edge is reserved for leaving a page or dismissing a temporary mode. */
enum class TopBarNavigation { Back, Close }

/**
 * [GlassTopAppBar] plus the app's navigation convention. See doc/ui_design.md.
 * Trailing actions must contain at most two controls, including More.
 */
@Composable
fun VeneraTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    backdrop: LayerBackdrop? = null,
    scrollBehavior: ScrollBehavior? = null,
    isContentScrolled: Boolean? = null,
    color: Color = MiuixTheme.colorScheme.surface,
    titleAlpha: () -> Float = { 1f },
    navigation: TopBarNavigation? = null,
    onNavigationClick: () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
) {
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val textStyles = MiuixTheme.textStyles
        val contentScrolled = isContentScrolled ?: (scrollBehavior?.state?.contentOffset?.let { it < 0f } ?: false)
        // Without a behavior the bar stays collapsed: the large title is only for scrolling pages.
        val compactState =
            remember(maxWidth, density.density, density.fontScale, title, subtitle, textStyles) {
                TopAppBarState(
                    initialHeightOffsetLimit = -Float.MAX_VALUE,
                    initialHeightOffset = -Float.MAX_VALUE,
                    initialContentOffset = if (contentScrolled) -Float.MAX_VALUE else 0f,
                )
            }
        val compactScrollBehavior = MiuixScrollBehavior(state = compactState, canScroll = { false })
        SideEffect {
            compactState.contentOffset =
                if (contentScrolled) -with(density) { GlassTopAppBarDefaults.RampDistance.toPx() } else 0f
        }
        GlassTopAppBar(
            title = title,
            isContentScrolled = contentScrolled,
            contentModifier =
                if (scrollBehavior == null) {
                    Modifier.onSizeChanged { compactState.heightOffset = compactState.heightOffsetLimit }
                } else {
                    Modifier
                },
            backdrop = backdrop,
            subtitle = subtitle,
            scrollBehavior = scrollBehavior ?: compactScrollBehavior,
            bandBrush = GlassTopAppBarDefaults.bandBrush(color),
            titleAlpha = titleAlpha,
            navigationIcon = {
                navigation?.let {
                    GlassIconButton(
                        onClick = onNavigationClick,
                        modifier = Modifier.semantics { role = Role.Button },
                    ) {
                        Icon(
                            imageVector =
                                if (it ==
                                    TopBarNavigation.Back
                                ) {
                                    MiuixIcons.Symbol.Back.vector
                                } else {
                                    MiuixIcons.Symbol.Close1.vector
                                },
                            contentDescription =
                                stringResource(if (it == TopBarNavigation.Back) Res.string.back else Res.string.cancel),
                        )
                    }
                }
            },
            actions = {
                CompositionLocalProvider(LocalVeneraActionBar provides true) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions,
                    )
                }
            },
            bottomContent = {
                CompositionLocalProvider(
                    LocalVeneraPageBackdrop provides backdrop,
                    LocalAppTabSurfaceAlpha provides if (contentScrolled) 1f else 0f,
                    content = bottomContent,
                )
            },
        )
    }
}

/** A glass button inside a top bar; elsewhere the quiet MIUIX icon button, because glass marks floating chrome only. */
@Composable
fun VeneraIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    holdDownState: Boolean = false,
    backgroundColor: Color = Color.Unspecified,
    cornerRadius: Dp = IconButtonDefaults.CornerRadius,
    minHeight: Dp = 48.dp,
    minWidth: Dp = 48.dp,
    content: @Composable () -> Unit,
) {
    if (LocalVeneraActionBar.current && backgroundColor == Color.Unspecified) {
        GlassIconButton(
            onClick = { if (enabled) onClick() },
            modifier =
                modifier.semantics {
                    role = Role.Button
                    if (!enabled) disabled()
                },
        ) {
            Row(
                modifier = Modifier.alpha(if (enabled) 1f else 0.38f),
                verticalAlignment = Alignment.CenterVertically,
            ) { content() }
        }
    } else {
        MiuixIconButton(
            onClick = onClick,
            modifier =
                modifier.semantics {
                    role = Role.Button
                    if (!enabled) disabled()
                },
            enabled = enabled,
            holdDownState = holdDownState,
            backgroundColor = backgroundColor,
            cornerRadius = cornerRadius,
            minHeight = minHeight,
            minWidth = minWidth,
            content = content,
        )
    }
}
