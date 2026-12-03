package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.clear
import com.lings.venera.generated.resources.clear_special_settings_confirmation
import com.lings.venera.generated.resources.comic
import com.lings.venera.generated.resources.comic_source
import com.lings.venera.generated.resources.enable_special_settings
import com.lings.venera.generated.resources.no_special_settings
import com.lings.venera.generated.resources.no_special_settings_hint
import com.lings.venera.generated.resources.off
import com.lings.venera.generated.resources.on
import com.lings.venera.generated.resources.special_settings
import com.lings.venera.generated.resources.special_settings_priority
import com.lings.venera.settings.ReaderSettingsOverrideEntry
import com.lings.venera.settings.clearReaderSettingsOverride
import com.lings.venera.settings.readerSettingsOverrideEntries
import com.lings.venera.settings.withReaderSettingsOverrideEnabled
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.SectionTitle
import com.lings.venera.ui.components.rememberSettingsCoroutineScope
import com.lings.venera.ui.vector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.preference.ArrowPreference
import com.lings.venera.ui.components.VeneraIconButton as IconButton

@Composable
fun SpecialReaderSettingsPage(
    container: AppContainer,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val sources by container.sourceService.sources.collectAsState()
    val sourceNames = remember(sources) { sources.associate { it.key to it.name } }
    val entries = remember(settings) { settings.readerSettingsOverrideEntries() }
    val legacyComics = remember(entries) { entries.filter { it.isComic && it.title == null } }
    val legacyTitles by produceState(emptyMap(), legacyComics) {
        value =
            withContext(Dispatchers.Default) {
                legacyComics
                    .mapNotNull { entry ->
                        val comicId = requireNotNull(entry.comicId)
                        val title =
                            container.database.history
                                .get(comicId, entry.sourceKey)
                                ?.title
                                ?: container.database.localComics
                                    .get(comicId, entry.sourceKey)
                                    ?.title
                        title?.let { entry.key to it }
                    }.toMap()
            }
    }
    val scope = rememberSettingsCoroutineScope()
    val listState = rememberLazyListState()
    var pendingClear by remember { mutableStateOf<ReaderSettingsOverrideEntry?>(null) }

    fun entryTitle(entry: ReaderSettingsOverrideEntry): String =
        if (entry.isComic) {
            entry.title ?: legacyTitles[entry.key] ?: entry.comicId.orEmpty()
        } else {
            sourceNames[entry.sourceKey] ?: entry.sourceKey
        }

    AppConfirmDialog(
        show = pendingClear != null,
        title = stringResource(Res.string.clear),
        message =
            stringResource(
                Res.string.clear_special_settings_confirmation,
                pendingClear?.let(::entryTitle).orEmpty(),
            ),
        confirmText = stringResource(Res.string.clear),
        destructive = true,
        onDismissRequest = { pendingClear = null },
        onConfirm = {
            val entry = pendingClear
            pendingClear = null
            if (entry != null) {
                scope.launch { container.settingsStore.update { it.clearReaderSettingsOverride(entry) } }
            }
        },
    )

    PageScaffold(
        title = stringResource(Res.string.special_settings),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                BasicComponent(
                    title = stringResource(Res.string.special_settings),
                    summary = stringResource(Res.string.special_settings_priority),
                )
            }
            if (entries.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        BasicComponent(
                            title = stringResource(Res.string.no_special_settings),
                            summary = stringResource(Res.string.no_special_settings_hint),
                        )
                    }
                }
            }
            listOf(false, true).forEach { isComic ->
                val group = entries.filter { it.isComic == isComic }.sortedBy { entryTitle(it).lowercase() }
                if (group.isNotEmpty()) {
                    item {
                        SectionTitle(stringResource(if (isComic) Res.string.comic else Res.string.comic_source))
                    }
                    items(group, key = { "${it.isComic}:${it.key}" }) { entry ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            ArrowPreference(
                                title = entryTitle(entry),
                                summary =
                                    if (entry.isComic) {
                                        "${sourceNames[entry.sourceKey] ?: entry.sourceKey} · ${entry.comicId}"
                                    } else {
                                        entry.sourceKey
                                    },
                                enabled = entry.sourceKey.isNotEmpty(),
                                onClick = {
                                    navigate(
                                        if (entry.isComic) {
                                            AppRoute.ComicReaderSettings(
                                                requireNotNull(entry.comicId),
                                                entry.sourceKey,
                                                entryTitle(entry),
                                            )
                                        } else {
                                            AppRoute.SourceReaderSettings(entry.sourceKey)
                                        },
                                    )
                                },
                            )
                            BasicComponent(
                                title = stringResource(Res.string.enable_special_settings),
                                summary = stringResource(if (entry.enabled) Res.string.on else Res.string.off),
                                endActions = {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Switch(
                                            checked = entry.enabled,
                                            onCheckedChange = { enabled ->
                                                scope.launch {
                                                    container.settingsStore.update {
                                                        it.withReaderSettingsOverrideEnabled(entry, enabled)
                                                    }
                                                }
                                            },
                                        )
                                        IconButton(onClick = { pendingClear = entry }) {
                                            Icon(
                                                MiuixIcons.Symbol.Delete.vector,
                                                contentDescription = stringResource(Res.string.clear),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
