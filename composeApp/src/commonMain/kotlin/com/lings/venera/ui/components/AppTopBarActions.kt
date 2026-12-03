package com.lings.venera.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.more_4bab2d
import com.lings.venera.ui.vector
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.More

/** Two visible controls at most, including More. Put the most useful action first. */
@Composable
fun AppTopBarActions(
    actions: List<DropdownItem> = emptyList(),
    menuEntries: List<DropdownEntry> = emptyList(),
) {
    val entries = menuEntries.filter { it.items.isNotEmpty() }
    val visibleCount = topBarVisibleActionCount(actions.size, entries.isNotEmpty())
    actions.take(visibleCount).forEach { action ->
        val modifier = Modifier.semantics { contentDescription = action.text }
        val children = action.children.orEmpty()
        if (children.isNotEmpty()) {
            AppMenuButton(
                entries = listOf(DropdownEntry(items = children)),
                enabled = action.enabled,
            ) {
                action.icon?.invoke(modifier)
            }
        } else {
            VeneraIconButton(
                onClick = { action.onClick?.invoke() },
                modifier = modifier,
                enabled = action.enabled,
                holdDownState = action.selected,
            ) {
                action.icon?.invoke(Modifier)
            }
        }
    }
    val overflow = actions.drop(visibleCount)
    val overflowEntries =
        (if (overflow.isEmpty()) emptyList() else listOf(DropdownEntry(items = overflow))) + entries
    if (overflowEntries.isNotEmpty()) {
        AppMenuButton(entries = overflowEntries) {
            Icon(MiuixIcons.Symbol.More.vector, contentDescription = stringResource(Res.string.more_4bab2d))
        }
    }
}

internal fun topBarVisibleActionCount(actionCount: Int, hasMenu: Boolean): Int =
    if (hasMenu || actionCount > 2) minOf(actionCount, 1) else actionCount
