package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.block_tag
import com.lings.venera.generated.resources.blocked_tag_matched
import com.lings.venera.generated.resources.view_anyway
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppMenuPopup
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.vector
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Blocklist

/** A details-page tag whose long press offers blocking it. No extra button is added to the row. */
@Composable
internal fun BlockableTagChip(
    label: String,
    canBlock: Boolean,
    onClick: () -> Unit,
    onBlock: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    Box {
        ComicTagChip(
            label = label,
            onClick = onClick,
            onLongClick = if (canBlock) ({ showMenu = true }) else null,
        )
        AppMenuPopup(
            entries =
                listOf(
                    DropdownEntry(
                        items =
                            listOf(
                                appMenuItem(
                                    text = stringResource(Res.string.block_tag),
                                    icon = MiuixIcons.Symbol.Blocklist.vector,
                                    destructive = true,
                                    onClick = {
                                        showMenu = false
                                        onBlock()
                                    },
                                ),
                            ),
                    ),
                ),
            show = showMenu,
            onDismiss = { showMenu = false },
        )
    }
}

/** Shown instead of a details page whose tags match a blocked tag. Per visit, never remembered. */
@Composable
internal fun BlockedTagGate(
    title: String,
    rule: String,
    onProceed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The title says which comic was held back; the cover stays hidden. The only action is tinted so it
    // stays visible on the dark, cover-less page.
    MessageState(
        title = title,
        message = stringResource(Res.string.blocked_tag_matched, rule),
        modifier = modifier,
        action = {
            AppInlineAction(
                text = stringResource(Res.string.view_anyway),
                onClick = onProceed,
                modifier = Modifier.padding(top = 8.dp),
                tone = AppActionTone.Primary,
            )
        },
    )
}
