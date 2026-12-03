package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.chapter_order_ascending
import com.lings.venera.generated.resources.chapter_order_default
import com.lings.venera.generated.resources.chapter_order_descending
import com.lings.venera.generated.resources.chapter_order_group
import com.lings.venera.generated.resources.chapter_order_hint
import com.lings.venera.generated.resources.chapter_order_manual
import com.lings.venera.generated.resources.chapter_order_move_down
import com.lings.venera.generated.resources.chapter_order_move_up
import com.lings.venera.generated.resources.chapter_order_reverse
import com.lings.venera.generated.resources.chapter_order_save_failed
import com.lings.venera.generated.resources.chapter_order_title
import com.lings.venera.generated.resources.default
import com.lings.venera.generated.resources.save
import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicChapters.ChapterGroup
import com.lings.venera.settings.ChapterOrderMode
import com.lings.venera.settings.ChapterOrderPreference
import com.lings.venera.settings.groupOrder
import com.lings.venera.settings.resolveChapterGroups
import com.lings.venera.settings.withGroupOrder
import com.lings.venera.ui.components.AppBottomSheet
import com.lings.venera.ui.components.AppDropdownPreference
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppMoveIcon
import com.lings.venera.ui.components.VeneraIconButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** A draft-only editor. Dismissal never writes; failed saves keep the entire draft available for retry. */
@Composable
internal fun ChapterOrderEditor(
    sourceGroups: List<ChapterGroup>,
    initialPreference: ChapterOrderPreference?,
    initialGroupIndex: Int = 0,
    show: Boolean = true,
    onDismissRequest: () -> Unit,
    onSave: suspend (ChapterOrderPreference) -> Unit,
) {
    var draft by remember(sourceGroups, initialPreference) { mutableStateOf(initialPreference) }
    var groupIndex by remember(sourceGroups, initialGroupIndex) {
        mutableIntStateOf(initialGroupIndex.coerceIn(0, sourceGroups.lastIndex.coerceAtLeast(0)))
    }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val orderedGroups = remember(sourceGroups, draft) { resolveChapterGroups(sourceGroups, draft) }
    val chapters = orderedGroups.getOrNull(groupIndex)?.chapters.orEmpty()
    val mode = draft.groupOrder(sourceGroups, groupIndex)?.mode ?: ChapterOrderMode.Default.storageValue
    val defaultTitle = stringResource(Res.string.default)
    val groupLabels =
        sourceGroups.mapIndexed { index, group ->
            "${index + 1}. ${group.title.ifBlank { defaultTitle }}"
        }
    val modes =
        listOf(
            ChapterOrderMode.Default to stringResource(Res.string.chapter_order_default),
            ChapterOrderMode.NaturalAscending to stringResource(Res.string.chapter_order_ascending),
            ChapterOrderMode.NaturalDescending to stringResource(Res.string.chapter_order_descending),
            ChapterOrderMode.Manual to stringResource(Res.string.chapter_order_manual),
        )

    fun moveChapter(index: Int, offset: Int) {
        if (saving || index !in chapters.indices || index + offset !in chapters.indices) return
        val ids = chapters.map(ComicChapter::id).toMutableList()
        val moved = ids.removeAt(index)
        ids.add(index + offset, moved)
        draft = draft.withGroupOrder(sourceGroups, groupIndex, ChapterOrderMode.Manual, ids)
    }

    AppBottomSheet(
        show = show,
        title = stringResource(Res.string.chapter_order_title),
        onDismissRequest = { if (!saving) onDismissRequest() },
        dismissText = stringResource(Res.string.cancel),
        confirmText = stringResource(Res.string.save),
        dismissEnabled = !saving,
        confirmEnabled = !saving,
        onConfirm = {
            if (!saving) {
                saving = true
                failed = false
                scope.launch {
                    try {
                        onSave(draft ?: ChapterOrderPreference())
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
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).testTag("chapter-order-list"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "hint") {
                Text(
                    stringResource(if (failed) Res.string.chapter_order_save_failed else Res.string.chapter_order_hint),
                    style = MiuixTheme.textStyles.footnote1,
                    color =
                        if (failed) {
                            MiuixTheme.colorScheme.error
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                )
            }
            if (sourceGroups.size > 1) {
                item(key = "group") {
                    AppDropdownPreference(
                        title = stringResource(Res.string.chapter_order_group),
                        items = groupLabels,
                        selectedIndex = groupIndex,
                        enabled = !saving,
                        onSelectedIndexChange = { index -> if (!saving) groupIndex = index },
                    )
                }
            }
            items(modes.size, key = { "mode:${modes[it].first.storageValue}" }) { index ->
                val (choice, title) = modes[index]
                RadioButtonPreference(
                    title = title,
                    selected = mode == choice.storageValue,
                    enabled = !saving,
                    onClick = {
                        if (!saving) {
                            draft =
                                draft.withGroupOrder(sourceGroups, groupIndex, choice, chapters.map(ComicChapter::id))
                        }
                    },
                )
            }
            item(key = "reverse") {
                AppInlineAction(
                    text = stringResource(Res.string.chapter_order_reverse),
                    enabled = !saving && chapters.size > 1,
                    onClick = {
                        if (!saving) {
                            val ids = chapters.map(ComicChapter::id).reversed()
                            draft = draft.withGroupOrder(sourceGroups, groupIndex, ChapterOrderMode.Manual, ids)
                        }
                    },
                )
            }
            itemsIndexed(chapters, key = { _, chapter -> "$groupIndex:${chapter.id}" }) { index, chapter ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(chapter.title, style = MiuixTheme.textStyles.body2)
                        Text(
                            "${index + 1} / ${chapters.size}",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    VeneraIconButton(onClick = { moveChapter(index, -1) }, enabled = !saving && index > 0) {
                        AppMoveIcon(
                            up = true,
                            contentDescription = stringResource(Res.string.chapter_order_move_up, chapter.title),
                        )
                    }
                    VeneraIconButton(
                        onClick = { moveChapter(index, 1) },
                        enabled = !saving && index < chapters.lastIndex,
                    ) {
                        AppMoveIcon(
                            up = false,
                            contentDescription = stringResource(Res.string.chapter_order_move_down, chapter.title),
                        )
                    }
                }
            }
        }
    }
}
