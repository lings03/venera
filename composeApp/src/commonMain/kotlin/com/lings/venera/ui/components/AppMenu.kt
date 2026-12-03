package com.lings.venera.ui.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.round
import com.lings.venera.ui.LocalVeneraOverlayBackdrop
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.GlassPopup
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout

/** Long enough for the slowest glass exit spring; these popups report no finished callback. */
private const val GLASS_MENU_EXIT_MILLIS = 650L

/**
 * Hosts a glass menu above the whole window. Glass popups read root coordinates, so the layer is
 * shifted back to the root origin when the app sits inside a desktop title-bar frame.
 */
@Composable
private fun GlassMenuHost(
    show: Boolean,
    content: @Composable BoxScope.(visible: Boolean) -> Unit,
) {
    val mounted = remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(show) {
        if (show) {
            mounted.value = true
        } else if (mounted.value) {
            visible = false
            awaitFrames(GLASS_MENU_EXIT_MILLIS)
            mounted.value = false
        }
    }
    if (!mounted.value) return
    PopupLayout(
        visible = mounted,
        enableWindowDim = false,
        enableBackHandler = false,
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
        renderInRootScaffold = true,
    ) {
        // PopupLayout registers content with the root scaffold asynchronously. Start from
        // inside that content, after it has actually composed closed, rather than from the
        // trigger's frame clock (which can reach "visible" before the popup exists).
        LaunchedEffect(show) {
            if (show) {
                withFrameNanos {}
                visible = true
            }
        }
        var origin by remember { mutableStateOf(IntOffset.Zero) }
        Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot().round() }) {
            Box(
                modifier =
                    Modifier.layout { measurable, constraints ->
                        val placeable =
                            measurable.measure(
                                Constraints.fixed(constraints.maxWidth + origin.x, constraints.maxHeight + origin.y),
                            )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(-origin.x, -origin.y)
                        }
                    },
            ) { content(visible) }
        }
    }
}

/** Place beside the trigger inside its Box; the menu anchors to that parent's bounds. */
@Composable
fun AppMenuPopup(
    entries: List<DropdownEntry>,
    show: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    collapseOnSelection: Boolean = true,
    onDismissFinished: () -> Unit = {},
) {
    val menuEntries = entries.filter { it.items.isNotEmpty() }
    val hapticFeedback = LocalHapticFeedback.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnDismissFinished by rememberUpdatedState(onDismissFinished)
    LaunchedEffect(show, menuEntries.isEmpty()) {
        if (show && menuEntries.isEmpty()) currentOnDismiss()
    }
    LaunchedEffect(show) {
        if (!show) {
            awaitFrames(GLASS_MENU_EXIT_MILLIS)
            currentOnDismissFinished()
        }
    }
    var anchorBounds by remember { mutableStateOf(Rect.Zero) }
    Box(
        modifier =
            modifier.onGloballyPositioned { coordinates ->
                anchorBounds = (coordinates.parentLayoutCoordinates ?: coordinates).boundsInRoot()
            },
    )
    val backdrop = LocalVeneraOverlayBackdrop.current
    GlassMenuHost(show = show && menuEntries.isNotEmpty()) { visible ->
        GlassPopup(
            show = visible,
            onDismissRequest = onDismiss,
            anchorBounds = anchorBounds,
            backdrop = backdrop,
        ) {
            menuEntries.forEachIndexed { entryIndex, entry ->
                entry.items.forEachIndexed { itemIndex, item ->
                    key(entryIndex, itemIndex) {
                        GlassPopupItem(
                            text = item.text,
                            summary = item.summary,
                            enabled = entry.enabled && item.enabled,
                            selected = item.selected,
                            onClick = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                                item.onClick?.invoke()
                                if (collapseOnSelection) onDismiss()
                            },
                        )
                    }
                }
                if (entryIndex != menuEntries.lastIndex) AppMenuDivider()
            }
        }
    }
}

@Composable
private fun AppMenuDivider() {
    HorizontalDivider(
        modifier =
            Modifier.padding(
                horizontal = GlassPopupDefaults.DividerPaddingHorizontal,
                vertical = GlassPopupDefaults.DividerPaddingVertical,
            ),
        thickness = GlassPopupDefaults.DividerThickness,
    )
}

/**
 * The menu grows out of its button: a transform inside a top bar, an anchored popup anywhere else.
 * Entries with children open a submenu.
 */
@Composable
fun AppMenuButton(
    entries: List<DropdownEntry>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    collapseOnSelection: Boolean = true,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val currentOnExpandedChange by rememberUpdatedState(onExpandedChange)
    val hapticFeedback = LocalHapticFeedback.current
    val menuEntries = entries.filter { it.items.isNotEmpty() }
    val actualEnabled = enabled && menuEntries.isNotEmpty()

    fun setExpanded(value: Boolean) {
        if (expanded != value) {
            expanded = value
            currentOnExpandedChange?.invoke(value)
        }
    }

    LaunchedEffect(actualEnabled) {
        if (!actualEnabled) setExpanded(false)
    }
    val toggle = {
        if (actualEnabled) {
            setExpanded(!expanded)
            if (expanded) hapticFeedback.performHapticFeedback(HapticFeedbackType.ContextClick)
        }
    }
    val hasSubmenu = menuEntries.any { entry -> entry.items.any { !it.children.isNullOrEmpty() } }
    if (LocalVeneraActionBar.current || hasSubmenu) {
        val anchor = rememberGlassPopupAnchor()
        val backdrop = LocalVeneraOverlayBackdrop.current
        GlassIconButton(
            onClick = toggle,
            modifier =
                modifier
                    .semantics {
                        role = Role.Button
                        if (!actualEnabled) disabled()
                    }.glassPopupAnchor(
                        anchor = anchor,
                        cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
                        floating = LocalVeneraActionBar.current,
                    ),
        ) {
            Box(Modifier.glassPopupAnchorContent(anchor).alpha(if (actualEnabled) 1f else 0.38f)) { content() }
        }
        GlassMenuHost(show = expanded && actualEnabled) { visible ->
            GlassIconDropdownMenu(
                show = visible,
                onDismissRequest = { setExpanded(false) },
                anchor = anchor,
                anchorContent = content,
                entries = menuEntries,
                backdrop = backdrop,
                collapseOnSelection = collapseOnSelection,
            )
        }
    } else {
        Box(modifier = modifier) {
            VeneraIconButton(
                enabled = actualEnabled,
                holdDownState = expanded,
                onClick = toggle,
                content = content,
            )
            AppMenuPopup(
                entries = menuEntries,
                show = expanded,
                onDismiss = { setExpanded(false) },
                collapseOnSelection = collapseOnSelection,
            )
        }
    }
}

/** A menu row, or a direct top-bar action when it fits; the icon is what a direct action shows. */
@Composable
fun appMenuItem(
    text: String,
    icon: ImageVector,
    summary: String? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    destructive: Boolean = false,
    onClick: () -> Unit,
): DropdownItem {
    val iconColor =
        when {
            !enabled -> MiuixTheme.colorScheme.disabledOnSecondaryVariant
            destructive -> MiuixTheme.colorScheme.error
            selected -> MiuixTheme.colorScheme.primary
            else -> MiuixTheme.colorScheme.onSurfaceContainer
        }
    return DropdownItem(
        text = text,
        summary = summary,
        enabled = enabled,
        selected = selected,
        onClick = onClick,
        icon = { modifier -> Icon(icon, contentDescription = null, modifier = modifier, tint = iconColor) },
    )
}
