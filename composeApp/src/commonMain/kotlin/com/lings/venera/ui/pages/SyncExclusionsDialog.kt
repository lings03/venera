package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.save
import com.lings.venera.generated.resources.sync_exclusions_appearance
import com.lings.venera.generated.resources.sync_exclusions_appearance_summary
import com.lings.venera.generated.resources.sync_exclusions_browsing
import com.lings.venera.generated.resources.sync_exclusions_browsing_summary
import com.lings.venera.generated.resources.sync_exclusions_downloads
import com.lings.venera.generated.resources.sync_exclusions_downloads_summary
import com.lings.venera.generated.resources.sync_exclusions_favorites
import com.lings.venera.generated.resources.sync_exclusions_favorites_summary
import com.lings.venera.generated.resources.sync_exclusions_network
import com.lings.venera.generated.resources.sync_exclusions_network_summary
import com.lings.venera.generated.resources.sync_exclusions_partial
import com.lings.venera.generated.resources.sync_exclusions_reading
import com.lings.venera.generated.resources.sync_exclusions_reading_statistics
import com.lings.venera.generated.resources.sync_exclusions_reading_statistics_summary
import com.lings.venera.generated.resources.sync_exclusions_reading_summary
import com.lings.venera.generated.resources.sync_exclusions_save_failed
import com.lings.venera.generated.resources.sync_exclusions_search_history
import com.lings.venera.generated.resources.sync_exclusions_search_history_summary
import com.lings.venera.generated.resources.sync_exclusions_summary
import com.lings.venera.generated.resources.sync_exclusions_title
import com.lings.venera.settings.SyncExclusionCategory
import com.lings.venera.settings.SyncExclusions
import com.lings.venera.ui.components.AppDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SyncExclusionsDialog(
    initialValue: String,
    onDismissRequest: () -> Unit,
    onSave: suspend (String) -> Unit,
    unavailableReason: String? = null,
) {
    var draft by remember { mutableStateOf(initialValue) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AppDialog(
        show = true,
        title = stringResource(Res.string.sync_exclusions_title),
        summary = unavailableReason ?: if (failed) stringResource(Res.string.sync_exclusions_save_failed) else null,
        onDismissRequest = { if (!saving) onDismissRequest() },
        dismissText = stringResource(Res.string.cancel),
        confirmText = stringResource(Res.string.save),
        dismissEnabled = !saving,
        confirmEnabled = !saving && unavailableReason == null,
        onConfirm = {
            if (!saving && unavailableReason == null) {
                saving = true
                failed = false
                scope.launch {
                    try {
                        onSave(draft)
                        onDismissRequest()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        saving = false
                    }
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(Res.string.sync_exclusions_summary),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
            )
            SyncExclusionCategory.entries.forEach { category ->
                val selectedCount = SyncExclusions.selectedCount(draft, category)
                val summary = stringResource(category.summaryResource)
                SwitchPreference(
                    modifier = Modifier.fillMaxWidth(),
                    title = stringResource(category.titleResource),
                    summary =
                        if (selectedCount > 0 && selectedCount < category.fields.size) {
                            "$summary\n" +
                                stringResource(Res.string.sync_exclusions_partial, selectedCount, category.fields.size)
                        } else {
                            summary
                        },
                    checked = SyncExclusions.isSelected(draft, category),
                    enabled = !saving && unavailableReason == null,
                    onCheckedChange = { selected ->
                        draft = SyncExclusions.setSelected(draft, category, selected)
                        failed = false
                    },
                )
            }
        }
    }
}

private val SyncExclusionCategory.titleResource: StringResource
    get() =
        when (this) {
            SyncExclusionCategory.Appearance -> Res.string.sync_exclusions_appearance
            SyncExclusionCategory.Reading -> Res.string.sync_exclusions_reading
            SyncExclusionCategory.Downloads -> Res.string.sync_exclusions_downloads
            SyncExclusionCategory.Network -> Res.string.sync_exclusions_network
            SyncExclusionCategory.Browsing -> Res.string.sync_exclusions_browsing
            SyncExclusionCategory.Favorites -> Res.string.sync_exclusions_favorites
            SyncExclusionCategory.ReadingStatistics -> Res.string.sync_exclusions_reading_statistics
            SyncExclusionCategory.SearchHistory -> Res.string.sync_exclusions_search_history
        }

private val SyncExclusionCategory.summaryResource: StringResource
    get() =
        when (this) {
            SyncExclusionCategory.Appearance -> Res.string.sync_exclusions_appearance_summary
            SyncExclusionCategory.Reading -> Res.string.sync_exclusions_reading_summary
            SyncExclusionCategory.Downloads -> Res.string.sync_exclusions_downloads_summary
            SyncExclusionCategory.Network -> Res.string.sync_exclusions_network_summary
            SyncExclusionCategory.Browsing -> Res.string.sync_exclusions_browsing_summary
            SyncExclusionCategory.Favorites -> Res.string.sync_exclusions_favorites_summary
            SyncExclusionCategory.ReadingStatistics -> Res.string.sync_exclusions_reading_statistics_summary
            SyncExclusionCategory.SearchHistory -> Res.string.sync_exclusions_search_history_summary
        }
