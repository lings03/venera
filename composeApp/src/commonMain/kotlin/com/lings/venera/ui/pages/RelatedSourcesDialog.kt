package com.lings.venera.ui.pages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppResult
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.close
import com.lings.venera.generated.resources.collections_title
import com.lings.venera.generated.resources.no_results
import com.lings.venera.generated.resources.same_work_already_linked
import com.lings.venera.generated.resources.same_work_confirm
import com.lings.venera.generated.resources.same_work_confirm_hint
import com.lings.venera.generated.resources.same_work_confirm_title
import com.lings.venera.generated.resources.same_work_count
import com.lings.venera.generated.resources.same_work_empty
import com.lings.venera.generated.resources.same_work_find
import com.lings.venera.generated.resources.same_work_label
import com.lings.venera.generated.resources.same_work_more
import com.lings.venera.generated.resources.same_work_no_sources
import com.lings.venera.generated.resources.same_work_query
import com.lings.venera.generated.resources.same_work_save_failed
import com.lings.venera.generated.resources.same_work_search_failed
import com.lings.venera.generated.resources.same_work_searching
import com.lings.venera.generated.resources.same_work_stale
import com.lings.venera.generated.resources.same_work_title
import com.lings.venera.generated.resources.same_work_unavailable
import com.lings.venera.generated.resources.same_work_unlink
import com.lings.venera.generated.resources.same_work_unlink_hint
import com.lings.venera.generated.resources.same_work_unlink_title
import com.lings.venera.generated.resources.search
import com.lings.venera.model.ComicCollection
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicPage
import com.lings.venera.model.ComicReference
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.LocalComic
import com.lings.venera.model.OptionGroup
import com.lings.venera.model.SameWorkLink
import com.lings.venera.model.comicReferenceKey
import com.lings.venera.model.toReference
import com.lings.venera.settings.AppSettings
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppBottomSheet
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppImage
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppSearchField
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun relatedWorkRoute(
    reference: ComicReference,
    sources: List<ComicSourceInfo>,
    localComics: List<LocalComic>,
): AppRoute? =
    if (sources.any { it.key == reference.key.sourceKey && it.enabled }) {
        AppRoute.Details(reference.toComic())
    } else {
        localComics.firstOrNull { it.key == reference.key }?.let(AppRoute::LocalDetails)
    }

internal fun AppSettings.sameWorkLinksFor(key: ComicKey): List<SameWorkLink> =
    sameWorkLinks.filter { it.other(key) != null }

internal fun AppSettings.collectionsContaining(key: ComicKey): List<ComicCollection> =
    comicCollections.filter { collection -> collection.members.any { it.reference.key == key } }

/** Which related-source sheet is open. The details menu and the fallback row share it. */
@Stable
internal class RelatedSourcesState {
    var managing by mutableStateOf(false)
    var finding by mutableStateOf(false)

    fun open(hasLinks: Boolean) {
        if (hasLinks) managing = true else finding = true
    }
}

/** Shown after a detail-load failure, when there is no menu, so disconnected links remain manageable. */
@Composable
internal fun RelatedSourcesSection(
    container: AppContainer,
    current: ComicReference,
    navigate: (AppRoute) -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val links = settings.sameWorkLinksFor(current.key)
    val state = remember(current.key) { RelatedSourcesState() }
    ArrowPreference(
        title = stringResource(Res.string.same_work_title),
        summary =
            if (links.isEmpty()) {
                stringResource(Res.string.same_work_empty)
            } else {
                stringResource(Res.string.same_work_count, links.size)
            },
        onClick = { state.open(links.isNotEmpty()) },
    )
    RelatedSourcesOverlays(container, current, state, navigate)
}

@Composable
internal fun RelatedSourcesOverlays(
    container: AppContainer,
    current: ComicReference,
    state: RelatedSourcesState,
    navigate: (AppRoute) -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val sources by container.sourceService.sources.collectAsState()
    val locals by container.database.localComics.items
        .collectAsState(emptyList())
    val links = settings.sameWorkLinksFor(current.key)
    if (state.managing) {
        RelatedLinksDialog(
            current = current,
            links = links,
            sources = sources,
            onDismissRequest = { state.managing = false },
            canOpen = { relatedWorkRoute(it, sources, locals) != null },
            onOpen = { target ->
                relatedWorkRoute(target, sources, locals)?.let { route ->
                    state.managing = false
                    navigate(route)
                }
            },
            onRemove = container.sameWorkRepository::removeConfirmed,
            onFind = {
                state.managing = false
                state.finding = true
            },
        )
    }
    if (state.finding) {
        RelatedSourcesPicker(
            current = current,
            sources = sources,
            linkedKeys = links.mapNotNull { it.other(current.key)?.key }.toSet(),
            loadOptions = container.sourceService::searchOptions,
            search = { source, query, options, page, next ->
                container.sourceService.search(source, query, options, page, next)
            },
            onDismissRequest = { state.finding = false },
            onConfirm = { candidate -> container.sameWorkRepository.addConfirmed(current, candidate) },
        )
    }
}

/**
 * Where else a comic can be found and which collections hold it, beside its other metadata. Adding
 * either is an occasional chore that lives in the page's menu, so this only appears once there is
 * something to show.
 */
@Composable
internal fun ComicOrganizedRows(
    container: AppContainer,
    current: ComicReference,
    relatedState: RelatedSourcesState,
    navigate: (AppRoute) -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val sources by container.sourceService.sources.collectAsState()
    val locals by container.database.localComics.items
        .collectAsState(emptyList())
    val links = settings.sameWorkLinksFor(current.key)
    val collections = settings.collectionsContaining(current.key)
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (links.isNotEmpty()) {
            ComicTagGroup(
                namespace = stringResource(Res.string.same_work_label),
                modifier = Modifier.fillMaxWidth(),
            ) {
                links.forEach { link ->
                    val target = link.other(current.key) ?: return@forEach
                    val route = relatedWorkRoute(target, sources, locals)
                    key(link.id) {
                        ComicTagChip(
                            label =
                                sources.firstOrNull { it.key == target.key.sourceKey }?.name
                                    ?: target.sourceName.ifBlank { target.key.sourceKey },
                            contentColor =
                                if (route != null) {
                                    MiuixTheme.colorScheme.onSurface
                                } else {
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                                },
                            // An unavailable source can only be explained or unlinked.
                            onClick = { if (route != null) navigate(route) else relatedState.managing = true },
                        )
                    }
                }
            }
        }
        if (collections.isNotEmpty()) {
            ComicTagGroup(
                namespace = stringResource(Res.string.collections_title),
                modifier = Modifier.fillMaxWidth(),
            ) {
                collections.forEach { collection ->
                    key(collection.id) {
                        ComicTagChip(
                            label = collection.name,
                            onClick = { navigate(AppRoute.Details(collection.toCollectionComic())) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RelatedLinksDialog(
    current: ComicReference,
    links: List<SameWorkLink>,
    sources: List<ComicSourceInfo>,
    onDismissRequest: () -> Unit,
    canOpen: (ComicReference) -> Boolean,
    onOpen: (ComicReference) -> Unit,
    onRemove: suspend (String) -> AppResult<Unit>,
    onFind: (() -> Unit)? = null,
) {
    var removing by remember(current.key) { mutableStateOf<SameWorkLink?>(null) }
    val selected = removing
    if (selected != null) {
        SameWorkConfirmationDialog(
            first = selected.first,
            second = selected.second,
            removing = true,
            onDismissRequest = { removing = null },
            onConfirm = { onRemove(selected.id) },
        )
        return
    }
    AppBottomSheet(
        show = true,
        title = stringResource(Res.string.same_work_title),
        onDismissRequest = onDismissRequest,
        dismissText = stringResource(Res.string.close),
        confirmText = onFind?.let { stringResource(Res.string.same_work_find) },
        confirmIcon = MiuixIcons.Symbol.Add.vector,
        onConfirm = { onFind?.invoke() },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).testTag("same-work-links"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (links.isEmpty()) {
                item {
                    Text(
                        stringResource(Res.string.same_work_empty),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }
            items(links, key = SameWorkLink::id) { link ->
                val target = link.other(current.key) ?: return@items
                Row(
                    modifier = Modifier.fillMaxWidth().testTag("same-work-link:${link.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .weight(1F)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(
                                    enabled = canOpen(target),
                                    role = Role.Button,
                                    onClick = { onOpen(target) },
                                ).padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        RelatedWorkMetadata(target, sources.firstOrNull { it.key == target.key.sourceKey }?.name)
                        if (sources.none { it.key == target.key.sourceKey && it.enabled }) {
                            Text(
                                stringResource(Res.string.same_work_unavailable),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                    AppInlineAction(
                        text = stringResource(Res.string.same_work_unlink),
                        tone = AppActionTone.Destructive,
                        filled = false,
                        onClick = { removing = link },
                    )
                }
            }
        }
    }
}

@Composable
internal fun RelatedSourcesPicker(
    current: ComicReference,
    sources: List<ComicSourceInfo>,
    linkedKeys: Set<ComicKey>,
    loadOptions: suspend (String) -> AppResult<List<OptionGroup>>,
    search: suspend (String, String, List<String>, Int, String?) -> AppResult<ComicPage>,
    onDismissRequest: () -> Unit,
    show: Boolean = true,
    onConfirm: suspend (ComicReference) -> AppResult<Unit>,
) {
    val available = sources.filter { it.enabled && it.hasSearch && it.key != current.key.sourceKey }
    var selectedKey by remember(current.key) { mutableStateOf(available.firstOrNull()?.key) }
    var query by remember(current.key) { mutableStateOf(current.title) }
    var candidate by remember(current.key) { mutableStateOf<Pair<ComicReference, ComicSourceInfo>?>(null) }
    val selected = available.firstOrNull { it.key == selectedKey }
    val scope = rememberCoroutineScope()
    val controller = remember(current.key) { RelatedSourcesSearch(scope, loadOptions, search) }
    val state by controller.state.collectAsState()
    LaunchedEffect(available) {
        if (available.none { it.key == selectedKey }) selectedKey = available.firstOrNull()?.key
    }
    LaunchedEffect(selected, query) { controller.configure(selected, query) }
    // The title is already filled in, so opening the sheet or switching source searches right away.
    LaunchedEffect(selected?.key) {
        controller.configure(selected, query)
        controller.run()
    }
    DisposableEffect(controller) { onDispose { controller.invalidate() } }
    val reviewed = candidate
    if (reviewed != null) {
        val currentSource = available.firstOrNull { it.key == reviewed.second.key }
        SameWorkConfirmationDialog(
            first = current,
            second = reviewed.first,
            valid = currentSource == reviewed.second,
            onDismissRequest = { candidate = null },
            onConfirm = {
                val result = onConfirm(reviewed.first)
                if (result is AppResult.Success) onDismissRequest()
                result
            },
        )
        return
    }
    AppBottomSheet(
        show = show,
        title = stringResource(Res.string.same_work_find),
        onDismissRequest = {
            controller.invalidate()
            onDismissRequest()
        },
        dismissText = stringResource(Res.string.close),
    ) {
        if (available.isEmpty()) {
            Text(
                stringResource(Res.string.same_work_no_sources),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
            )
        } else {
            ComicSearchControls(
                query = query,
                onQueryChange = {
                    query = it
                    controller.configure(selected, it)
                },
                onSearch = {
                    controller.configure(selected, query)
                    controller.run()
                },
                searchEnabled = selected != null && query.isNotBlank() && !state.loading,
                sources = available,
                selectedKey = selectedKey,
                onSourceSelected = { selectedKey = it },
            )
            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = SEARCH_RESULTS_MIN_HEIGHT)
                        .weight(1f, fill = false)
                        .testTag("same-work-results"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(key = "status") { RelatedSearchStatus(state) }
                items(state.comics, key = { comicReferenceKey(it.key) }) { comic ->
                    val linked = comic.key in linkedKeys
                    val reference = comic.toReference(selected?.name.orEmpty())
                    ComicResultRow(
                        reference = reference,
                        enabled = !linked && !state.loading,
                        status = if (linked) stringResource(Res.string.same_work_already_linked) else null,
                        onClick = {
                            val source = selected
                            if (source != null && comic.sourceKey == source.key) {
                                controller.invalidate()
                                candidate = reference to source
                            }
                        },
                    )
                }
                if (state.canLoadMore) {
                    item(key = "more") {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            AppInlineAction(
                                text = stringResource(Res.string.same_work_more),
                                enabled = !state.loading,
                                onClick = { controller.run(loadMore = true) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Keeps a search sheet from jumping in height while its results arrive. */
internal val SEARCH_RESULTS_MIN_HEIGHT = 240.dp

/** The query and which source to search; a source switch applies immediately. */
@Composable
internal fun ComicSearchControls(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    searchEnabled: Boolean,
    sources: List<ComicSourceInfo>,
    selectedKey: String?,
    onSourceSelected: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val submit = {
        focusManager.clearFocus()
        expanded = false
        onSearch()
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AppSearchField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = { if (searchEnabled) submit() },
                expanded = expanded,
                onExpandedChange = { expanded = it },
                modifier = Modifier.weight(1F),
                label = stringResource(Res.string.same_work_query),
            )
            AppInlineAction(
                text = stringResource(Res.string.search),
                enabled = searchEnabled,
                tone = AppActionTone.Primary,
                filled = false,
                onClick = { submit() },
            )
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(sources, key = ComicSourceInfo::key) { source ->
                val selected = source.key == selectedKey
                ComicTagChip(
                    label = source.name,
                    selected = selected,
                    containerColor =
                        if (selected) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.surfaceContainerHigh
                        },
                    contentColor =
                        if (selected) {
                            MiuixTheme.colorScheme.onPrimary
                        } else {
                            MiuixTheme.colorScheme.onSurface
                        },
                    onClick = { onSourceSelected(source.key) },
                )
            }
        }
    }
}

/** A search result: tapping the row chooses it. */
@Composable
internal fun ComicResultRow(
    reference: ComicReference,
    enabled: Boolean,
    status: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RelatedWorkMetadata(reference, modifier = Modifier.weight(1F))
        status?.let {
            Text(
                it,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
internal fun RelatedSearchStatus(state: RelatedSearchState) {
    val text =
        when {
            state.loading -> stringResource(Res.string.same_work_searching)
            state.error != null -> stringResource(Res.string.same_work_search_failed)
            state.searched && state.comics.isEmpty() -> stringResource(Res.string.no_results)
            else -> return
        }
    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            color =
                if (state.error != null) {
                    MiuixTheme.colorScheme.error
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                },
            style = MiuixTheme.textStyles.body2,
        )
    }
}

@Composable
internal fun SameWorkConfirmationDialog(
    first: ComicReference,
    second: ComicReference,
    removing: Boolean = false,
    valid: Boolean = true,
    onDismissRequest: () -> Unit,
    onConfirm: suspend () -> AppResult<Unit>,
) {
    var busy by remember(first.key, second.key, removing) { mutableStateOf(false) }
    var failed by remember(first.key, second.key, removing) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AppDialog(
        show = true,
        title = stringResource(if (removing) Res.string.same_work_unlink_title else Res.string.same_work_confirm_title),
        onDismissRequest = { if (!busy) onDismissRequest() },
        dismissText = stringResource(Res.string.cancel),
        confirmText = stringResource(if (removing) Res.string.same_work_unlink else Res.string.same_work_confirm),
        dismissEnabled = !busy,
        confirmEnabled = !busy && valid,
        destructive = removing,
        onConfirm = {
            if (!busy && valid) {
                busy = true
                failed = false
                scope.launch {
                    try {
                        when (onConfirm()) {
                            is AppResult.Success -> onDismissRequest()
                            is AppResult.Failure -> failed = true
                        }
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        busy = false
                    }
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RelatedWorkMetadata(first, showSourceKey = true)
            RelatedWorkMetadata(second, showSourceKey = true)
            Text(
                stringResource(if (removing) Res.string.same_work_unlink_hint else Res.string.same_work_confirm_hint),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
            )
            if (!valid) Text(stringResource(Res.string.same_work_stale), color = MiuixTheme.colorScheme.error)
            if (failed) Text(stringResource(Res.string.same_work_save_failed), color = MiuixTheme.colorScheme.error)
        }
    }
}

@Composable
internal fun RelatedWorkMetadata(
    reference: ComicReference,
    liveSourceName: String? = null,
    modifier: Modifier = Modifier,
    showSourceKey: Boolean = false,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (reference.cover.isNotBlank()) {
            AppImage(
                model = reference.cover,
                contentDescription = null,
                sourceKey = reference.key.sourceKey,
                comicId = reference.key.id,
                modifier = Modifier.size(44.dp, 62.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                reference.title.ifBlank { reference.key.id },
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val sourceLabel = liveSourceName ?: reference.sourceName.ifBlank { reference.key.sourceKey }
            Text(
                if (showSourceKey) {
                    "$sourceLabel · ${reference.key.sourceKey}"
                } else {
                    listOf(sourceLabel, reference.subtitle).filter(String::isNotBlank).joinToString(" · ")
                },
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
