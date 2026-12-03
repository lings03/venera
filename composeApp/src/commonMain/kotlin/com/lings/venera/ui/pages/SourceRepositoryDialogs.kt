package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppResult
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.confirm
import com.lings.venera.generated.resources.disabled
import com.lings.venera.generated.resources.edit
import com.lings.venera.generated.resources.loading_comic_source_list
import com.lings.venera.generated.resources.operation_failed
import com.lings.venera.generated.resources.refresh
import com.lings.venera.generated.resources.remove
import com.lings.venera.generated.resources.save
import com.lings.venera.generated.resources.source_binding_bound
import com.lings.venera.generated.resources.source_binding_change
import com.lings.venera.generated.resources.source_binding_choose
import com.lings.venera.generated.resources.source_binding_choose_another
import com.lings.venera.generated.resources.source_binding_confirm
import com.lings.venera.generated.resources.source_binding_current
import com.lings.venera.generated.resources.source_binding_disconnected
import com.lings.venera.generated.resources.source_binding_invalid
import com.lings.venera.generated.resources.source_binding_missing
import com.lings.venera.generated.resources.source_binding_no_candidates
import com.lings.venera.generated.resources.source_binding_not_checked
import com.lings.venera.generated.resources.source_binding_offline
import com.lings.venera.generated.resources.source_binding_pin
import com.lings.venera.generated.resources.source_binding_repository
import com.lings.venera.generated.resources.source_binding_stale
import com.lings.venera.generated.resources.source_binding_unbound
import com.lings.venera.generated.resources.source_binding_warning
import com.lings.venera.generated.resources.source_repositories_empty
import com.lings.venera.generated.resources.source_repository_add
import com.lings.venera.generated.resources.source_repository_change_url
import com.lings.venera.generated.resources.source_repository_change_url_warning
import com.lings.venera.generated.resources.source_repository_edit
import com.lings.venera.generated.resources.source_repository_enable
import com.lings.venera.generated.resources.source_repository_index_url
import com.lings.venera.generated.resources.source_repository_name
import com.lings.venera.generated.resources.source_repository_remove
import com.lings.venera.generated.resources.source_repository_remove_warning
import com.lings.venera.generated.resources.source_repository_script_url
import com.lings.venera.generated.resources.source_repository_sources_count
import com.lings.venera.source.RepositoryCatalog
import com.lings.venera.source.SourceBinding
import com.lings.venera.source.SourceBindingState
import com.lings.venera.source.SourceCatalogEntry
import com.lings.venera.source.SourceRepository
import com.lings.venera.source.canonicalSourceUrl
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class SourceRepositoryRow(
    val key: String,
    val catalog: RepositoryCatalog,
    val canEdit: Boolean,
    val canRemove: Boolean,
)

/** Imported malformed identities remain visible without colliding in a lazy list or mutating another row. */
internal fun sourceRepositoryRows(catalogs: List<RepositoryCatalog>): List<SourceRepositoryRow> {
    val counts = catalogs.groupingBy { it.repository.id }.eachCount()
    return catalogs.mapIndexed { index, catalog ->
        val id = catalog.repository.id
        val unique = counts[id] == 1
        val valid = id.isNotBlank() && unique
        SourceRepositoryRow(
            key = if (valid) "id:$id" else "invalid:$index",
            catalog = catalog,
            canEdit = valid,
            canRemove = unique,
        )
    }
}

internal fun sourceCandidateIsBound(candidate: SourceCatalogEntry, state: SourceBindingState?): Boolean {
    val binding = (state as? SourceBindingState.Bound)?.binding ?: return false
    return binding.repositoryId == candidate.repository.id &&
        binding.indexUrl == canonicalSourceUrl(candidate.repository.url) && binding.scriptUrl == candidate.scriptUrl
}

/** A refreshed candidate must still refer to the exact origin the user reviewed. */
internal fun sourceCandidateIsCurrent(candidate: SourceCatalogEntry, catalogs: List<RepositoryCatalog>): Boolean =
    catalogs.any { catalog ->
        catalog.repository.id == candidate.repository.id &&
            canonicalSourceUrl(catalog.repository.url) == canonicalSourceUrl(candidate.repository.url) &&
            catalog.repository.enabled && !catalog.loading && catalog.error == null &&
            catalog.entries.any { item ->
                item.id == candidate.id && item.entry == candidate.entry && item.scriptUrl == candidate.scriptUrl
            }
    }

@Composable
internal fun SourceBindingSummary(
    sourceKey: String,
    state: SourceBindingState?,
    catalogs: List<RepositoryCatalog>,
    modifier: Modifier = Modifier,
    showUrls: Boolean = false,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (state) {
            null, SourceBindingState.Unbound -> {
                RepositorySummaryText(stringResource(Res.string.source_binding_unbound))
            }

            SourceBindingState.Invalid -> {
                RepositorySummaryText(stringResource(Res.string.source_binding_invalid))
            }

            is SourceBindingState.Bound -> {
                val binding = state.binding
                val catalog = catalogs.singleOrNull { it.repository.id == binding.repositoryId }
                RepositorySummaryText(
                    stringResource(
                        Res.string.source_binding_repository,
                        catalog?.repository?.name ?: binding.repositoryId,
                    ),
                )
                RepositorySummaryText(stringResource(sourceBindingStatus(sourceKey, binding, catalog)))
                if (showUrls) {
                    SourceRepositoryLocation(stringResource(Res.string.source_repository_index_url), binding.indexUrl)
                    SourceRepositoryLocation(stringResource(Res.string.source_repository_script_url), binding.scriptUrl)
                }
            }
        }
    }
}

/**
 * What a source's row needs to say about its binding: the repository when pinned, plus the status
 * only when something is wrong. Null when the source is not bound.
 */
@Composable
internal fun sourceBindingNote(
    sourceKey: String,
    state: SourceBindingState?,
    catalogs: List<RepositoryCatalog>,
): String? =
    when (state) {
        null, SourceBindingState.Unbound -> {
            null
        }

        SourceBindingState.Invalid -> {
            stringResource(Res.string.source_binding_invalid)
        }

        is SourceBindingState.Bound -> {
            val binding = state.binding
            val catalog = catalogs.singleOrNull { it.repository.id == binding.repositoryId }
            val status = sourceBindingStatus(sourceKey, binding, catalog)
            val name = catalog?.repository?.name ?: binding.repositoryId
            if (status == Res.string.source_binding_bound || status == Res.string.loading_comic_source_list) {
                name
            } else {
                "$name · ${stringResource(status)}"
            }
        }
    }

private fun sourceBindingStatus(
    sourceKey: String,
    binding: SourceBinding,
    catalog: RepositoryCatalog?,
): StringResource {
    val repository = catalog?.repository
    val repositoryMatches = repository?.let { canonicalSourceUrl(it.url) == binding.indexUrl } == true
    val pinnedScriptPresent =
        catalog?.entries?.any { candidate ->
            candidate.entry.key == sourceKey && candidate.scriptUrl == binding.scriptUrl
        } == true
    return when {
        !repositoryMatches -> Res.string.source_binding_disconnected
        !repository.enabled -> Res.string.disabled
        catalog.error != null -> Res.string.source_binding_offline
        catalog.loading -> Res.string.loading_comic_source_list
        !catalog.loaded -> Res.string.source_binding_not_checked
        !pinnedScriptPresent -> Res.string.source_binding_missing
        else -> Res.string.source_binding_bound
    }
}

@Composable
internal fun SourceRepositoryCard(
    catalog: RepositoryCatalog,
    busy: Boolean,
    canEdit: Boolean,
    canRemove: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
) {
    val repository = catalog.repository
    val enableLabel = stringResource(Res.string.source_repository_enable, repository.name)
    Card(modifier = Modifier.fillMaxWidth()) {
        BasicComponent(
            title = repository.name,
            summary = repository.url,
            endActions = {
                Switch(
                    checked = repository.enabled,
                    enabled = !busy && canEdit,
                    modifier = Modifier.semantics { contentDescription = enableLabel },
                    onCheckedChange = onEnabledChange,
                )
            },
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RepositorySummaryText(
                when {
                    !repository.enabled -> stringResource(Res.string.disabled)
                    catalog.loading -> stringResource(Res.string.loading_comic_source_list)
                    catalog.error != null -> catalog.error
                    else -> stringResource(Res.string.source_repository_sources_count, catalog.entries.size)
                },
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SourceActionButton(
                    MiuixIcons.Symbol.Edit.vector,
                    stringResource(Res.string.edit),
                    enabled = !busy && canEdit,
                    onClick = onEdit,
                )
                SourceActionButton(
                    MiuixIcons.Symbol.Delete.vector,
                    stringResource(Res.string.remove),
                    enabled = !busy && canRemove,
                    destructive = true,
                    onClick = onRemove,
                )
            }
        }
    }
}

@Composable
internal fun SourceRepositoryEditorDialog(
    repository: SourceRepository?,
    onDismissRequest: () -> Unit,
    onSave: suspend (name: String, url: String) -> AppResult<SourceRepository>,
) {
    var name by remember(repository?.id) { mutableStateOf(repository?.name.orEmpty()) }
    var url by remember(repository?.id) { mutableStateOf(repository?.url.orEmpty()) }
    var confirmUrlChange by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun save() {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                when (val result = onSave(name.trim(), url.trim())) {
                    is AppResult.Success -> {
                        onDismissRequest()
                    }

                    is AppResult.Failure -> {
                        error = result.message
                        confirmUrlChange = false
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                currentCoroutineContext().ensureActive()
                error = throwable.message ?: getString(Res.string.operation_failed)
                confirmUrlChange = false
            } finally {
                busy = false
            }
        }
    }
    val title =
        when {
            confirmUrlChange -> Res.string.source_repository_change_url
            repository == null -> Res.string.source_repository_add
            else -> Res.string.source_repository_edit
        }
    val urlChanged = repository != null && canonicalSourceUrl(repository.url) != canonicalSourceUrl(url)
    AppDialog(
        show = true,
        title = stringResource(title),
        onDismissRequest = { if (!busy) onDismissRequest() },
        dismissText = stringResource(Res.string.cancel),
        dismissEnabled = !busy,
        confirmText = stringResource(Res.string.save),
        confirmEnabled = !busy && name.isNotBlank() && url.isNotBlank(),
        onConfirm = {
            if (urlChanged && !confirmUrlChange) {
                confirmUrlChange = true
            } else {
                save()
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (confirmUrlChange) {
                Text(
                    stringResource(Res.string.source_repository_change_url_warning),
                    color = MiuixTheme.colorScheme.onSurface,
                )
                SourceRepositoryLocation(stringResource(Res.string.source_repository_index_url), url.trim())
            } else {
                TextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    enabled = !busy,
                    singleLine = true,
                    label = stringResource(Res.string.source_repository_name),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextField(
                    value = url,
                    onValueChange = {
                        url = it
                        error = null
                    },
                    enabled = !busy,
                    singleLine = true,
                    label = stringResource(Res.string.source_repository_index_url),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            error?.let { Text(it, color = MiuixTheme.colorScheme.error) }
        }
    }
}

@Composable
internal fun SourceRepositoryRemoveDialog(
    repository: SourceRepository,
    onDismissRequest: () -> Unit,
    onRemove: suspend () -> AppResult<Unit>,
) {
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AppDialog(
        show = true,
        title = stringResource(Res.string.source_repository_remove),
        onDismissRequest = { if (!busy) onDismissRequest() },
        dismissText = stringResource(Res.string.cancel),
        dismissEnabled = !busy,
        confirmText = stringResource(Res.string.confirm),
        confirmEnabled = !busy,
        destructive = true,
        onConfirm = {
            if (!busy) {
                busy = true
                error = null
                scope.launch {
                    try {
                        when (val result = onRemove()) {
                            is AppResult.Success -> onDismissRequest()
                            is AppResult.Failure -> error = result.message
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (throwable: Throwable) {
                        currentCoroutineContext().ensureActive()
                        error = throwable.message ?: getString(Res.string.operation_failed)
                    } finally {
                        busy = false
                    }
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(Res.string.source_repository_remove_warning, repository.name),
                color = MiuixTheme.colorScheme.onSurface,
            )
            SourceRepositoryLocation(stringResource(Res.string.source_repository_index_url), repository.url)
            error?.let { Text(it, color = MiuixTheme.colorScheme.error) }
        }
    }
}

@Composable
internal fun SourceBindingDialog(
    container: AppContainer,
    sourceKey: String,
    sourceName: String,
    initialCandidate: SourceCatalogEntry? = null,
    onDismissRequest: () -> Unit,
) {
    val catalogs by container.sourceService.repositoryCatalogs.collectAsState()
    val bindings by container.sourceService.sourceBindings.collectAsState()
    var selected by remember(sourceKey, initialCandidate?.id) { mutableStateOf(initialCandidate) }
    var busy by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val candidate = selected
    val candidates =
        catalogs
            .filter { it.repository.enabled && it.error == null && !it.loading }
            .flatMap { it.entries }
            .filter { it.entry.key == sourceKey }
    val currentBinding = bindings[sourceKey]
    val candidateIsCurrent = candidate != null && sourceCandidateIsCurrent(candidate, catalogs)

    fun refresh() {
        if (refreshing || busy) return
        refreshing = true
        scope.launch {
            try {
                container.sourceService.refreshRepositories()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                currentCoroutineContext().ensureActive()
                error = throwable.message ?: getString(Res.string.operation_failed)
            } finally {
                refreshing = false
            }
        }
    }
    LaunchedEffect(sourceKey) { if (initialCandidate == null) refresh() }
    val title = if (candidate == null) Res.string.source_binding_choose else Res.string.source_binding_confirm
    AppDialog(
        show = true,
        title = stringResource(title, sourceName),
        onDismissRequest = { if (!busy) onDismissRequest() },
        dismissText = stringResource(Res.string.cancel),
        dismissEnabled = !busy,
        confirmText = if (candidate == null) null else stringResource(Res.string.source_binding_pin),
        confirmEnabled = !busy && candidateIsCurrent,
        onConfirm = {
            if (candidate != null && candidateIsCurrent && !busy) {
                busy = true
                error = null
                scope.launch {
                    try {
                        when (val result = container.sourceService.bindSource(sourceKey, candidate)) {
                            is AppResult.Success -> onDismissRequest()
                            is AppResult.Failure -> error = result.message
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (throwable: Throwable) {
                        currentCoroutineContext().ensureActive()
                        error = throwable.message ?: getString(Res.string.operation_failed)
                    } finally {
                        busy = false
                    }
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SourceBindingSummary(sourceKey, currentBinding, catalogs, showUrls = true)
            if (candidate == null) {
                SourceActionButton(
                    MiuixIcons.Symbol.Refresh.vector,
                    stringResource(Res.string.refresh),
                    busy = refreshing,
                    onClick = ::refresh,
                )
                if (catalogs.isEmpty()) RepositorySummaryText(stringResource(Res.string.source_repositories_empty))
                catalogs.filter { it.repository.enabled && (it.loading || it.error != null) }.forEach { catalog ->
                    val status = catalog.error ?: stringResource(Res.string.loading_comic_source_list)
                    RepositorySummaryText("${catalog.repository.name}: $status")
                }
                if (!refreshing && candidates.isEmpty()) {
                    RepositorySummaryText(stringResource(Res.string.source_binding_no_candidates))
                }
                candidates.forEach { item ->
                    key(item.id) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                selected = item
                                error = null
                            },
                        ) {
                            BasicComponent(
                                title = item.repository.name,
                                summary = "${item.entry.name} · ${item.entry.version}",
                            )
                            Column(
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (sourceCandidateIsBound(item, currentBinding)) {
                                    RepositorySummaryText(stringResource(Res.string.source_binding_current))
                                }
                                SourceRepositoryLocation(
                                    stringResource(Res.string.source_repository_index_url),
                                    item.repository.url,
                                )
                                SourceRepositoryLocation(
                                    stringResource(Res.string.source_repository_script_url),
                                    item.scriptUrl,
                                )
                            }
                        }
                    }
                }
            } else {
                Text(stringResource(Res.string.source_binding_warning), color = MiuixTheme.colorScheme.onSurface)
                Text(candidate.repository.name, style = MiuixTheme.textStyles.subtitle)
                SourceRepositoryLocation(
                    stringResource(Res.string.source_repository_index_url),
                    candidate.repository.url,
                )
                SourceRepositoryLocation(
                    stringResource(Res.string.source_repository_script_url),
                    candidate.scriptUrl,
                )
                if (!candidateIsCurrent) {
                    Text(stringResource(Res.string.source_binding_stale), color = MiuixTheme.colorScheme.error)
                }
                AppInlineAction(
                    text = stringResource(Res.string.source_binding_choose_another),
                    onClick = {
                        selected = null
                        error = null
                    },
                    enabled = !busy,
                )
            }
            error?.let { Text(it, color = MiuixTheme.colorScheme.error) }
        }
    }
}

@Composable
internal fun SourceRepositoryLocation(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        RepositorySummaryText(label)
        Text(value, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurface)
    }
}

@Composable
private fun RepositorySummaryText(text: String) {
    Text(text, style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
}
