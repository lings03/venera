package com.lings.venera.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.close_window
import com.lings.venera.generated.resources.maximize_window
import com.lings.venera.generated.resources.minimize_window
import com.lings.venera.generated.resources.restore_window
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.LocalWindowBackdropEnabled
import com.lings.venera.ui.LocalWindowDragAreaHost
import com.lings.venera.ui.LocalWindowFrameActive
import com.lings.venera.ui.LocalWindowFrameRounded
import com.lings.venera.ui.WindowFrameContentPadding
import com.lings.venera.ui.WindowFrameCornerRadius
import com.lings.venera.ui.windowChromeMaterialColor
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent

@Composable
internal fun FrameWindowScope.DesktopWindowFrame(
    state: WindowState,
    nativeTitleBar: Boolean,
    systemBackdropController: DesktopSystemBackdropController,
    onCloseRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val surface = MiuixTheme.colorScheme.surface
    val isFullScreen =
        state.placement == WindowPlacement.Fullscreen ||
            remember(window, state.size, state.placement) {
                runCatching { window.graphicsConfiguration.device.fullScreenWindow === window }.getOrDefault(false)
            }
    val isMaximized = state.placement == WindowPlacement.Maximized
    val toggleMaximize = {
        state.placement =
            if (state.placement == WindowPlacement.Maximized) {
                WindowPlacement.Floating
            } else {
                WindowPlacement.Maximized
            }
    }
    val currentToggleMaximize by rememberUpdatedState(toggleMaximize)
    val visualEffects = LocalVisualEffectsEnabled.current && !systemBackdropController.reduceTransparency
    val systemBackdropEnabled = systemBackdropController.isActive && !isFullScreen && visualEffects
    val chromeColor = windowChromeMaterialColor(systemBackdropEnabled)

    SideEffect {
        val darkAppearance = surface.luminance() < 0.45F
        systemBackdropController.updateAppearance(darkAppearance, chromeColor)
    }
    DisposableEffect(window, nativeTitleBar, isFullScreen) {
        if (!nativeTitleBar && !isFullScreen) {
            val doubleClickListener =
                object : MouseAdapter() {
                    override fun mouseClicked(event: MouseEvent) {
                        val overDragArea =
                            event.y in 0 until TITLE_BAR_HEIGHT &&
                                event.x < window.width - FALLBACK_CONTROLS_WIDTH
                        if (event.button == MouseEvent.BUTTON1 && event.clickCount == 2 && overDragArea) {
                            currentToggleMaximize()
                        }
                    }
                }
            val inputComponent = window.findSkiaLayer() ?: window
            inputComponent.addMouseListener(doubleClickListener)
            onDispose { inputComponent.removeMouseListener(doubleClickListener) }
        } else {
            onDispose {}
        }
    }

    val windowScope = this
    val framedContent: @Composable () -> Unit = {
        CompositionLocalProvider(
            LocalVisualEffectsEnabled provides visualEffects,
            LocalWindowBackdropEnabled provides systemBackdropEnabled,
            LocalWindowFrameActive provides !isFullScreen,
            LocalWindowFrameRounded provides !isFullScreen,
            LocalWindowDragAreaHost provides { modifier, dragContent ->
                windowScope.WindowDraggableArea(
                    modifier = modifier,
                    content = dragContent,
                )
            },
        ) {
            content()
        }
    }

    if (isFullScreen) {
        Box(modifier = Modifier.fillMaxSize().background(surface)) { framedContent() }
        return
    }

    val frameShape = if (isMaximized) RectangleShape else RoundedCornerShape(WindowFrameCornerRadius)
    val contentEdgePadding = WindowFrameContentPadding
    val frameModifier =
        if (nativeTitleBar) {
            Modifier.fillMaxSize()
        } else {
            Modifier.fillMaxSize().clip(frameShape)
        }
    Box(modifier = frameModifier.background(chromeColor)) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = TitleBarHeight),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(end = contentEdgePadding, bottom = contentEdgePadding),
            ) {
                framedContent()
            }
            if (!isMaximized) {
                windowScope.WindowDraggableArea(
                    modifier =
                        Modifier
                            .align(Alignment.CenterEnd)
                            .width(contentEdgePadding)
                            .fillMaxHeight(),
                )
                windowScope.WindowDraggableArea(
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(contentEdgePadding),
                )
            }
        }
        DesktopTitleBar(
            backgroundColor = Color.Transparent,
            nativeTitleBar = nativeTitleBar,
            isMaximized = isMaximized,
            onMinimize = { state.isMinimized = true },
            onToggleMaximize = toggleMaximize,
            onCloseRequest = onCloseRequest,
        )
        if (!nativeTitleBar && !isMaximized) {
            Spacer(
                modifier =
                    Modifier
                        .matchParentSize()
                        .border(1.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.45F), frameShape),
            )
        }
    }
}

@Composable
private fun FrameWindowScope.DesktopTitleBar(
    backgroundColor: Color,
    nativeTitleBar: Boolean,
    isMaximized: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onCloseRequest: () -> Unit,
) {
    val windowScope = this
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(TitleBarHeight)
                .background(backgroundColor),
    ) {
        if (nativeTitleBar) {
            windowScope.WindowDraggableArea(modifier = Modifier.matchParentSize())
        } else {
            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                windowScope.WindowDraggableArea(
                    modifier = Modifier.weight(1F).fillMaxHeight(),
                )
                WindowControlButton(
                    icon = WindowControlIcon.Minimize,
                    description = stringResource(Res.string.minimize_window),
                    onClick = onMinimize,
                )
                WindowControlButton(
                    icon = if (isMaximized) WindowControlIcon.Restore else WindowControlIcon.Maximize,
                    description =
                        stringResource(
                            if (isMaximized) Res.string.restore_window else Res.string.maximize_window,
                        ),
                    onClick = onToggleMaximize,
                )
                WindowControlButton(
                    icon = WindowControlIcon.Close,
                    description = stringResource(Res.string.close_window),
                    danger = true,
                    onClick = onCloseRequest,
                )
            }
        }
    }
}

@Composable
private fun WindowControlButton(
    icon: WindowControlIcon,
    description: String,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val onSurface = MiuixTheme.colorScheme.onSurface
    val backgroundColor by
        animateColorAsState(
            targetValue =
                when {
                    pressed && danger -> ClosePressedColor
                    hovered && danger -> CloseHoveredColor
                    pressed -> onSurface.copy(alpha = 0.14F)
                    hovered -> onSurface.copy(alpha = 0.08F)
                    else -> Color.Transparent
                },
            animationSpec = tween(durationMillis = 90),
            label = "window-control-background",
        )
    val foregroundColor by
        animateColorAsState(
            targetValue = if (danger && (hovered || pressed)) Color.White else onSurface.copy(alpha = 0.82F),
            animationSpec = tween(durationMillis = 90),
            label = "window-control-foreground",
        )
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .width(WindowControlWidth)
                .fillMaxHeight()
                .background(backgroundColor)
                .hoverable(interactionSource)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { contentDescription = description },
    ) {
        Canvas(modifier = Modifier.size(14.dp)) {
            val strokeWidth = 1.dp.toPx().coerceAtLeast(1F)
            when (icon) {
                WindowControlIcon.Minimize -> {
                    drawLine(
                        color = foregroundColor,
                        start = Offset(2F, size.height - 3F),
                        end = Offset(size.width - 2F, size.height - 3F),
                        strokeWidth = strokeWidth,
                    )
                }

                WindowControlIcon.Maximize -> {
                    drawRect(
                        color = foregroundColor,
                        topLeft = Offset(2.5F, 2.5F),
                        size = Size(size.width - 5F, size.height - 5F),
                        style = Stroke(width = strokeWidth),
                    )
                }

                WindowControlIcon.Restore -> {
                    drawRect(
                        color = foregroundColor,
                        topLeft = Offset(4F, 2F),
                        size = Size(size.width - 6F, size.height - 6F),
                        style = Stroke(width = strokeWidth),
                    )
                    drawRect(
                        color = foregroundColor,
                        topLeft = Offset(2F, 4F),
                        size = Size(size.width - 6F, size.height - 6F),
                        style = Stroke(width = strokeWidth),
                    )
                }

                WindowControlIcon.Close -> {
                    drawLine(
                        color = foregroundColor,
                        start = Offset(2.5F, 2.5F),
                        end = Offset(size.width - 2.5F, size.height - 2.5F),
                        strokeWidth = strokeWidth,
                    )
                    drawLine(
                        color = foregroundColor,
                        start = Offset(size.width - 2.5F, 2.5F),
                        end = Offset(2.5F, size.height - 2.5F),
                        strokeWidth = strokeWidth,
                    )
                }
            }
        }
    }
}

private enum class WindowControlIcon {
    Minimize,
    Maximize,
    Restore,
    Close,
}

private const val TITLE_BAR_HEIGHT = 40
private const val WINDOW_CONTROL_WIDTH = 46
private const val FALLBACK_CONTROLS_WIDTH = WINDOW_CONTROL_WIDTH * 3
private val TitleBarHeight = TITLE_BAR_HEIGHT.dp
private val WindowControlWidth = WINDOW_CONTROL_WIDTH.dp
private val CloseHoveredColor = Color(0xFFE81123)
private val ClosePressedColor = Color(0xFFC42B1C)
