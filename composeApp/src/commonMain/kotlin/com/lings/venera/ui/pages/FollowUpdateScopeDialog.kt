package com.lings.venera.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lings.venera.data.FollowUpdateScope
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.confirm
import com.lings.venera.generated.resources.disable
import com.lings.venera.generated.resources.follow_scope_all_folders
import com.lings.venera.generated.resources.follow_scope_all_folders_hint
import com.lings.venera.generated.resources.follow_scope_choose_folders
import com.lings.venera.generated.resources.follow_scope_empty_selection
import com.lings.venera.generated.resources.follow_scope_interval
import com.lings.venera.generated.resources.follow_scope_interval_hours
import com.lings.venera.generated.resources.follow_scope_schedule_hint
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppDropdownPreference
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Edits are local until confirmation, including when dismissed with Back or outside the dialog. */
@Composable
internal fun FollowUpdateScopeDialog(
    show: Boolean,
    folders: List<String>,
    currentScope: FollowUpdateScope,
    intervalHours: Int,
    busy: Boolean,
    error: String?,
    onDismissRequest: () -> Unit,
    onConfirm: (FollowUpdateScope, Int) -> Unit,
    onDisable: () -> Unit,
) {
    var allFolders by remember(show, currentScope) { mutableStateOf(currentScope.allFolders) }
    var selected by remember(show, currentScope) { mutableStateOf(currentScope.folderNames.intersect(folders.toSet())) }
    var hours by remember(show, intervalHours) { mutableIntStateOf(intervalHours) }
    val intervals =
        remember(intervalHours) { (listOf(1, 3, 6, 12, 24, 48, 72, 168) + intervalHours).distinct().sorted() }
    val validSelection = allFolders || selected.any { it in folders }
    AppDialog(
        show = show,
        title = stringResource(Res.string.follow_scope_choose_folders),
        onDismissRequest = onDismissRequest,
        dismissText = stringResource(Res.string.cancel),
        dismissEnabled = !busy,
        confirmText = stringResource(Res.string.confirm),
        confirmEnabled = validSelection && !busy,
        onConfirm = { onConfirm(FollowUpdateScope(allFolders, selected.intersect(folders.toSet())), hours) },
    ) {
        if (error != null) {
            Text(text = error, color = MiuixTheme.colorScheme.error, style = MiuixTheme.textStyles.footnote1)
        }
        CheckboxPreference(
            title = stringResource(Res.string.follow_scope_all_folders),
            summary = stringResource(Res.string.follow_scope_all_folders_hint),
            checked = allFolders,
            enabled = !busy,
            onCheckedChange = { allFolders = it },
        )
        if (!allFolders) {
            folders.forEach { folder ->
                CheckboxPreference(
                    title = folder,
                    checked = folder in selected,
                    enabled = !busy,
                    onCheckedChange = { checked -> selected = if (checked) selected + folder else selected - folder },
                )
            }
        }
        if (!validSelection) {
            Text(
                text = stringResource(Res.string.follow_scope_empty_selection),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
            )
        }
        AppDropdownPreference(
            title = stringResource(Res.string.follow_scope_interval),
            items = intervals.map { stringResource(Res.string.follow_scope_interval_hours, it) },
            selectedIndex = intervals.indexOf(hours).coerceAtLeast(0),
            enabled = !busy,
            onSelectedIndexChange = { index -> intervals.getOrNull(index)?.let { hours = it } },
        )
        Text(
            text = stringResource(Res.string.follow_scope_schedule_hint),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.footnote1,
        )
        if (currentScope.isEnabled) {
            BasicComponent(
                title = stringResource(Res.string.disable),
                titleColor = BasicComponentDefaults.titleColor(color = MiuixTheme.colorScheme.error),
                enabled = !busy,
                onClick = onDisable,
            )
        }
    }
}
