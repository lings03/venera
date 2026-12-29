package com.lings.venera.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppResult
import com.lings.venera.core.getOrNull
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.added_to_download_queue
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.close
import com.lings.venera.generated.resources.collection_add_member
import com.lings.venera.generated.resources.collection_add_to
import com.lings.venera.generated.resources.collection_already_member
import com.lings.venera.generated.resources.collection_available
import com.lings.venera.generated.resources.collection_conflict
import com.lings.venera.generated.resources.collection_create
import com.lings.venera.generated.resources.collection_delete
import com.lings.venera.generated.resources.collection_delete_hint
import com.lings.venera.generated.resources.collection_download_hint
import com.lings.venera.generated.resources.collection_download_result
import com.lings.venera.generated.resources.collection_download_title
import com.lings.venera.generated.resources.collection_edit
import com.lings.venera.generated.resources.collection_empty
import com.lings.venera.generated.resources.collection_local_members
import com.lings.venera.generated.resources.collection_member_label
import com.lings.venera.generated.resources.collection_member_loading
import com.lings.venera.generated.resources.collection_member_unavailable
import com.lings.venera.generated.resources.collection_members
import com.lings.venera.generated.resources.collection_move_down
import com.lings.venera.generated.resources.collection_move_up
import com.lings.venera.generated.resources.collection_name
import com.lings.venera.generated.resources.collection_offline
import com.lings.venera.generated.resources.collection_original
import com.lings.venera.generated.resources.collection_remove
import com.lings.venera.generated.resources.collection_remove_hint
import com.lings.venera.generated.resources.collection_save_failed
import com.lings.venera.generated.resources.collection_unavailable
import com.lings.venera.generated.resources.collections_empty
import com.lings.venera.generated.resources.collections_title
import com.lings.venera.generated.resources.delete
import com.lings.venera.generated.resources.details
import com.lings.venera.generated.resources.download
import com.lings.venera.generated.resources.same_work_more
import com.lings.venera.generated.resources.save
import com.lings.venera.model.COLLECTION_SOURCE_KEY
import com.lings.venera.model.CollectionMember
import com.lings.venera.model.CollectionMemberState
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicCollection
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.model.comicReferenceKey
import com.lings.venera.model.newCollectionMember
import com.lings.venera.model.toReference
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppBackHandler
import com.lings.venera.ui.components.AppBottomSheet
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppImage
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppMoveIcon
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.SectionHeader
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Album1
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.lings.venera.ui.components.VeneraIconButton as IconButton

internal fun ComicCollection.toCollectionComic(): Comic = Comic(id, COLLECTION_SOURCE_KEY, name, "")

@Composable
fun CollectionsPage(
    container: AppContainer,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
) {
    val collections by container.collectionRepository.collections.collectAsState()
    var creating by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    PageScaffold(
        title = stringResource(Res.string.collections_title),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
        actions = {
            IconButton(onClick = { creating = true }) {
                Icon(MiuixIcons.Symbol.Add.vector, contentDescription = stringResource(Res.string.collection_create))
            }
        },
    ) { padding ->
        if (collections.isEmpty()) {
            MessageState(
                title = stringResource(Res.string.collections_empty),
                modifier = Modifier.padding(top = padding.calculateTopPadding()),
                action = {
                    AppInlineAction(
                        text = stringResource(Res.string.collection_create),
                        tone = AppActionTone.Primary,
                        onClick = { creating = true },
                    )
                },
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        start = 16.dp,
                        top = padding.calculateTopPadding() + 8.dp,
                        end = 16.dp,
                        bottom = 24.dp,
                    ),
            ) {
                item(key = "collections") {
                    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                        collections.forEach { collection ->
                            key(collection.id) {
                                CollectionRow(
                                    collection = collection,
                                    onOpen = { navigate(AppRoute.Details(collection.toCollectionComic())) },
                                    onEdit = { navigate(AppRoute.CollectionEdit(collection.id)) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (creating) {
        CollectionNameDialog(
            onDismissRequest = { creating = false },
            onCreate = { name ->
                when (val result = container.collectionRepository.create(name)) {
                    is AppResult.Success -> {
                        creating = false
                        navigate(AppRoute.CollectionEdit(result.value.id))
                        AppResult.Success(Unit)
                    }

                    is AppResult.Failure -> {
                        result
                    }
                }
            },
        )
    }
}

@Composable
private fun CollectionRow(
    collection: ComicCollection,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
) {
    BasicComponent(
        title = collection.name,
        summary = stringResource(Res.string.collection_members, collection.members.size),
        startAction = {
            val cover = collection.members.firstOrNull()?.reference
            Box(
                modifier =
                    Modifier
                        .padding(end = 12.dp)
                        .size(width = 44.dp, height = 62.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (cover != null && cover.cover.isNotBlank()) {
                    AppImage(
                        model = cover.cover,
                        sourceKey = cover.key.sourceKey,
                        comicId = cover.key.id,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(
                        MiuixIcons.Symbol.Album1.vector,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        },
        endActions = {
            IconButton(onClick = onEdit) {
                Icon(MiuixIcons.Symbol.Edit.vector, contentDescription = stringResource(Res.string.collection_edit))
            }
        },
        onClick = onOpen,
    )
}

@Composable
internal fun CollectionNameDialog(
    onDismissRequest: () -> Unit,
    onCreate: suspend (String) -> AppResult<Unit>,
) {
    val name = remember { TextFieldState() }
    CollectionMutationDialog(
        title = stringResource(Res.string.collection_create),
        confirmLabel = stringResource(Res.string.collection_create),
        valid = name.text.isNotBlank(),
        onDismissRequest = onDismissRequest,
        onConfirm = { onCreate(name.text.toString().trim()) },
    ) { busy ->
        TextField(
            state = name,
            enabled = !busy,
            label = stringResource(Res.string.collection_name),
            modifier = Modifier.fillMaxWidth().testTag("collection-name"),
        )
    }
}

@Composable
fun CollectionEditPage(
    container: AppContainer,
    collectionId: String,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
) {
    val collections by container.collectionRepository.collections.collectAsState()
    val collection = collections.firstOrNull { it.id == collectionId }
    if (collection == null) {
        PageScaffold(title = stringResource(Res.string.collection_edit), onBack = onBack) { padding ->
            MessageState(
                title = stringResource(Res.string.collection_unavailable),
                modifier = Modifier.padding(top = padding.calculateTopPadding()),
            )
        }
        return
    }
    CollectionEditor(
        collection = collection,
        onBack = onBack,
        onSave = { name, members, revision ->
            when (val result = container.collectionRepository.update(collectionId, name, members, revision)) {
                is AppResult.Success -> AppResult.Success(Unit)
                is AppResult.Failure -> result
            }
        },
        onDelete = { revision -> container.collectionRepository.delete(collectionId, revision) },
        memberPicker = { excluded, dismiss, choose ->
            CollectionMemberPicker(container, excluded, dismiss, onChoose = choose)
        },
    )
}

@Composable
internal fun CollectionEditor(
    collection: ComicCollection,
    onBack: () -> Unit,
    onSave: suspend (String, List<CollectionMember>, Long) -> AppResult<Unit>,
    onDelete: suspend (Long) -> AppResult<Unit>,
    memberPicker: @Composable (Set<ComicKey>, () -> Unit, (ComicReference) -> Unit) -> Unit,
) {
    // Cache refreshes and concurrent edits must not silently overwrite a user's draft.
    val original = remember(collection.id) { collection }
    val name = remember(collection.id) { TextFieldState(collection.name) }
    var members by remember(collection.id) { mutableStateOf(collection.members) }
    val labels =
        remember(collection.id) {
            collection.members.associateTo(mutableMapOf()) { it.id to TextFieldState(it.label) }
        }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<CollectionMember?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val conflict = collection.revision != original.revision
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    AppBackHandler(enabled = true) { if (!busy) onBack() }
    PageScaffold(
        title = stringResource(Res.string.collection_edit),
        onBack = { if (!busy) onBack() },
        isContentScrolled = listState.canScrollBackward,
        actions = {
            IconButton(
                enabled = !busy && !conflict && name.text.isNotBlank(),
                onClick = {
                    if (!busy && !conflict && name.text.isNotBlank()) {
                        busy = true
                        failed = false
                        scope.launch {
                            try {
                                val draft = members.map { it.copy(label = labels.getValue(it.id).text.toString()) }
                                when (onSave(name.text.toString().trim(), draft, original.revision)) {
                                    is AppResult.Success -> onBack()
                                    is AppResult.Failure -> failed = true
                                }
                            } catch (error: CancellationException) {
                                throw error
                            } catch (_: Exception) {
                                failed = true
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
            ) {
                Icon(MiuixIcons.Symbol.Save.vector, contentDescription = stringResource(Res.string.save))
            }
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().testTag("collection-editor"),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "name") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(
                        state = name,
                        enabled = !busy,
                        label = stringResource(Res.string.collection_name),
                        modifier = Modifier.fillMaxWidth().testTag("collection-name"),
                    )
                    if (conflict) {
                        Text(
                            stringResource(Res.string.collection_conflict),
                            color = MiuixTheme.colorScheme.error,
                            style = MiuixTheme.textStyles.body2,
                        )
                    }
                    if (failed) {
                        Text(
                            stringResource(Res.string.collection_save_failed),
                            color = MiuixTheme.colorScheme.error,
                            style = MiuixTheme.textStyles.body2,
                        )
                    }
                    SectionHeader(
                        title = stringResource(Res.string.collection_members, members.size),
                        modifier = Modifier.padding(top = 8.dp),
                        trailing = {
                            IconButton(
                                enabled = !busy && !conflict,
                                onClick = { picking = true },
                            ) {
                                Icon(
                                    MiuixIcons.Symbol.Add.vector,
                                    contentDescription = stringResource(Res.string.collection_add_member),
                                )
                            }
                        },
                    )
                    if (members.isEmpty()) {
                        Text(
                            stringResource(Res.string.collection_empty),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            style = MiuixTheme.textStyles.body2,
                        )
                    }
                }
            }
            items(members, key = CollectionMember::id) { member ->
                val index = members.indexOfFirst { it.id == member.id }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1F)) {
                            Text(
                                member.reference.title,
                                style = MiuixTheme.textStyles.body2,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                member.reference.sourceName.ifBlank { member.reference.key.sourceKey },
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            enabled = !busy && index > 0,
                            onClick = { members = moveCollectionMember(members, member.id, -1) },
                        ) {
                            AppMoveIcon(up = true, contentDescription = stringResource(Res.string.collection_move_up))
                        }
                        IconButton(
                            enabled = !busy && index < members.lastIndex,
                            onClick = { members = moveCollectionMember(members, member.id, 1) },
                        ) {
                            AppMoveIcon(
                                up = false,
                                contentDescription = stringResource(Res.string.collection_move_down),
                            )
                        }
                        IconButton(enabled = !busy, onClick = { removing = member }) {
                            Icon(
                                MiuixIcons.Symbol.Delete.vector,
                                contentDescription = stringResource(Res.string.collection_remove),
                                tint = MiuixTheme.colorScheme.error,
                            )
                        }
                    }
                    TextField(
                        state = labels.getValue(member.id),
                        enabled = !busy,
                        label = stringResource(Res.string.collection_member_label),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, end = 10.dp)
                                .testTag("collection-label:${member.id}"),
                    )
                }
            }
            item(key = "delete") {
                Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                    AppInlineAction(
                        text = stringResource(Res.string.collection_delete),
                        enabled = !busy && !conflict,
                        tone = AppActionTone.Destructive,
                        onClick = { deleting = true },
                    )
                }
            }
        }
    }
    if (picking) {
        memberPicker(members.map { it.reference.key }.toSet(), { picking = false }) { reference ->
            val original = reference.key.sourceKey != COLLECTION_SOURCE_KEY
            val duplicate = members.any { it.reference.key == reference.key }
            if (original && !duplicate) {
                val member = newCollectionMember(reference)
                labels[member.id] = TextFieldState(member.label)
                members = members + member
            }
            picking = false
        }
    }
    removing?.let { member ->
        CollectionMutationDialog(
            title = stringResource(Res.string.collection_remove),
            confirmLabel = stringResource(Res.string.collection_remove),
            destructive = true,
            onDismissRequest = { removing = null },
            onConfirm = {
                members = members.filterNot { it.id == member.id }
                labels.remove(member.id)
                removing = null
                AppResult.Success(Unit)
            },
        ) { Text(stringResource(Res.string.collection_remove_hint)) }
    }
    if (deleting) {
        CollectionMutationDialog(
            title = stringResource(Res.string.collection_delete),
            confirmLabel = stringResource(Res.string.delete),
            destructive = true,
            valid = !conflict,
            onDismissRequest = { deleting = false },
            onConfirm = {
                onDelete(original.revision).also { if (it is AppResult.Success) onBack() }
            },
        ) { Text(stringResource(Res.string.collection_delete_hint)) }
    }
}

internal fun moveCollectionMember(
    members: List<CollectionMember>,
    memberId: String,
    delta: Int,
): List<CollectionMember> {
    val index = members.indexOfFirst { it.id == memberId }
    val next = index + delta
    if (index !in members.indices || next !in members.indices) return members
    return members.toMutableList().apply { add(next, removeAt(index)) }
}

@Composable
internal fun CollectionMutationDialog(
    title: String,
    confirmLabel: String,
    onDismissRequest: () -> Unit,
    onConfirm: suspend () -> AppResult<Unit>,
    valid: Boolean = true,
    destructive: Boolean = false,
    content: @Composable (Boolean) -> Unit,
) {
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AppDialog(
        show = true,
        title = title,
        onDismissRequest = { if (!busy) onDismissRequest() },
        dismissText = stringResource(Res.string.cancel),
        confirmText = confirmLabel,
        dismissEnabled = !busy,
        confirmEnabled = !busy && valid,
        destructive = destructive,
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
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        busy = false
                    }
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            content(busy)
            if (failed) Text(stringResource(Res.string.collection_save_failed), color = MiuixTheme.colorScheme.error)
        }
    }
}

@Composable
internal fun CollectionMemberPicker(
    container: AppContainer,
    excluded: Set<ComicKey>,
    onDismissRequest: () -> Unit,
    show: Boolean = true,
    onChoose: (ComicReference) -> Unit,
) {
    val sources by container.sourceService.sources.collectAsState()
    val locals by container.database.localComics.items
        .collectAsState(emptyList())
    val available = sources.filter { !it.isBuiltIn && it.enabled && it.hasSearch }
    var selectedKey by remember { mutableStateOf(available.firstOrNull()?.key) }
    var query by remember { mutableStateOf("") }
    val selected = available.firstOrNull { it.key == selectedKey }
    val scope = rememberCoroutineScope()
    val controller =
        remember(container) {
            RelatedSourcesSearch(
                scope,
                container.sourceService::searchOptions,
            ) { source, keyword, options, page, next ->
                container.sourceService.search(source, keyword, options, page, next)
            }
        }
    val state by controller.state.collectAsState()
    LaunchedEffect(available) {
        if (available.none { it.key == selectedKey }) selectedKey = available.firstOrNull()?.key
    }
    LaunchedEffect(selected, query) { controller.configure(selected, query) }
    LaunchedEffect(selected?.key) {
        controller.configure(selected, query)
        controller.run()
    }
    DisposableEffect(controller) { onDispose { controller.invalidate() } }
    AppBottomSheet(
        show = show,
        title = stringResource(Res.string.collection_add_member),
        onDismissRequest = onDismissRequest,
        dismissText = stringResource(Res.string.close),
    ) {
        if (available.isNotEmpty()) {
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
        }
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = SEARCH_RESULTS_MIN_HEIGHT)
                    .weight(1f, fill = false)
                    .testTag("collection-candidates"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "status") { RelatedSearchStatus(state) }
            items(state.comics, key = { "online:${comicReferenceKey(it.key)}" }) { comic ->
                CollectionCandidate(
                    comic.toReference(selected?.name.orEmpty()),
                    enabled = comic.key !in excluded && !state.loading,
                    onChoose = onChoose,
                )
            }
            if (state.canLoadMore) {
                item(key = "more") {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        AppInlineAction(
                            text = stringResource(Res.string.same_work_more),
                            enabled = !state.loading,
                            onClick = { controller.run(true) },
                        )
                    }
                }
            }
            val matchingLocals = locals.filter { it.title.contains(query, ignoreCase = true) }
            if (matchingLocals.isNotEmpty()) {
                item(key = "local-header") { SectionHeader(stringResource(Res.string.collection_local_members)) }
            }
            items(matchingLocals, key = { "local:${comicReferenceKey(it.key)}" }) { comic ->
                CollectionCandidate(
                    ComicReference(comic.key, comic.title, "", comic.subtitle, comic.sourceKey),
                    enabled = comic.key !in excluded && comic.sourceKey != COLLECTION_SOURCE_KEY,
                    onChoose = onChoose,
                )
            }
        }
    }
}

@Composable
private fun CollectionCandidate(
    reference: ComicReference,
    enabled: Boolean,
    onChoose: (ComicReference) -> Unit,
) {
    ComicResultRow(
        reference = reference,
        enabled = enabled,
        status = if (enabled) null else stringResource(Res.string.collection_already_member),
        onClick = { onChoose(reference) },
    )
}

@Composable
internal fun AddToCollectionAction(
    container: AppContainer,
    current: ComicReference,
) {
    if (current.key.sourceKey == COLLECTION_SOURCE_KEY) return
    var choosing by remember(current.key) { mutableStateOf(false) }
    ArrowPreference(
        title = stringResource(Res.string.collection_add_to),
        onClick = { choosing = true },
    )
    if (choosing) AddToCollectionDialog(container, current) { choosing = false }
}

@Composable
internal fun AddToCollectionDialog(
    container: AppContainer,
    current: ComicReference,
    onDismissRequest: () -> Unit,
) {
    val collections by container.collectionRepository.collections.collectAsState()
    var selected by remember { mutableStateOf<ComicCollection?>(null) }
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        CollectionNameDialog(onDismissRequest = { creating = false }) { name ->
            when (val result = container.collectionRepository.create(name, listOf(newCollectionMember(current)))) {
                is AppResult.Success -> {
                    onDismissRequest()
                    AppResult.Success(Unit)
                }

                is AppResult.Failure -> {
                    result
                }
            }
        }
        return
    }
    selected?.let { collection ->
        CollectionMutationDialog(
            title = collection.name,
            confirmLabel = stringResource(Res.string.collection_add_to),
            onDismissRequest = { selected = null },
            onConfirm = {
                when (
                    val result =
                        container.collectionRepository.update(
                            collection.id,
                            collection.name,
                            collection.members + newCollectionMember(current),
                            collection.revision,
                        )
                ) {
                    is AppResult.Success -> {
                        onDismissRequest()
                        AppResult.Success(Unit)
                    }

                    is AppResult.Failure -> {
                        result
                    }
                }
            },
        ) { Text(current.title) }
        return
    }
    AppDialog(
        show = true,
        title = stringResource(Res.string.collection_add_to),
        onDismissRequest = onDismissRequest,
        dismissText = stringResource(Res.string.cancel),
        confirmText = stringResource(Res.string.collection_create),
        onConfirm = { creating = true },
        scrollable = false,
    ) {
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
            if (collections.isEmpty()) {
                item {
                    Text(
                        stringResource(Res.string.collections_empty),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }
            items(collections, key = ComicCollection::id) { collection ->
                val duplicate = collection.members.any { it.reference.key == current.key }
                BasicComponent(
                    title = collection.name,
                    summary =
                        if (duplicate) {
                            stringResource(Res.string.collection_already_member)
                        } else {
                            stringResource(Res.string.collection_members, collection.members.size)
                        },
                    enabled = !duplicate,
                    insideMargin = PaddingValues(vertical = 10.dp),
                    onClick = { selected = collection },
                )
            }
        }
    }
}

@Composable
internal fun CollectionMembersSection(
    container: AppContainer,
    collection: ComicCollection,
    states: List<CollectionMemberState>,
    navigate: (AppRoute) -> Unit,
) {
    val sources by container.sourceService.sources.collectAsState()
    val locals by container.database.localComics.items
        .collectAsState(emptyList())
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionHeader(
            title = stringResource(Res.string.collection_members, collection.members.size),
            trailing = {
                IconButton(onClick = { navigate(AppRoute.CollectionEdit(collection.id)) }) {
                    Icon(
                        MiuixIcons.Symbol.Edit.vector,
                        contentDescription = stringResource(Res.string.collection_edit),
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
        )
        if (collection.members.isEmpty()) {
            Text(
                stringResource(Res.string.collection_empty),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
            )
        } else {
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                collection.members.forEach { member ->
                    key(member.id) {
                        val status = states.firstOrNull { it.memberId == member.id }
                        val destination = relatedWorkRoute(member.reference, sources, locals)
                        BasicComponent(
                            title = member.displayName,
                            summary =
                                stringResource(
                                    when {
                                        status?.locallyAvailable == true -> Res.string.collection_offline
                                        status?.available == true -> Res.string.collection_available
                                        status == null -> Res.string.collection_member_loading
                                        else -> Res.string.collection_member_unavailable
                                    },
                                ),
                            enabled = destination != null,
                            onClick = { destination?.let(navigate) },
                            endActions = {
                                Text(
                                    stringResource(Res.string.collection_original),
                                    color =
                                        if (destination != null) {
                                            MiuixTheme.colorScheme.primary
                                        } else {
                                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        },
                                    style = MiuixTheme.textStyles.footnote1,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Only user-owned definition fields trigger a refresh; snapshot writes must never create a loop. */
internal fun ComicCollection.definitionStamp(): List<Any> =
    listOf(id, name, revision, members.map { listOf(it.id, it.reference.key, it.label) })

@Composable
internal fun CollectionDownloadDialog(
    container: AppContainer,
    collectionId: String,
    chapterIds: List<String>,
    selections: List<Pair<String, List<String>>> = listOf(collectionId to chapterIds),
    onDismissRequest: () -> Unit,
) {
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var report by remember { mutableStateOf<com.lings.venera.data.CollectionDownloadReport?>(null) }
    val scope = rememberCoroutineScope()
    AppDialog(
        show = true,
        title = stringResource(Res.string.collection_download_title),
        onDismissRequest = { if (!busy) onDismissRequest() },
        dismissText = stringResource(if (report == null) Res.string.cancel else Res.string.close),
        dismissEnabled = !busy,
        confirmText = if (report == null) stringResource(Res.string.download) else null,
        confirmEnabled = !busy && chapterIds.isNotEmpty(),
        scrollable = false,
        onConfirm = {
            if (!busy && report == null) {
                busy = true
                error = null
                scope.launch {
                    try {
                        val results =
                            selections.map { (id, chapters) ->
                                container.collectionDownloads.enqueue(id, chapters)
                            }
                        val successful = results.mapNotNull { it.getOrNull() }
                        val failures = results.filterIsInstance<AppResult.Failure>()
                        if (successful.isEmpty()) {
                            error = failures.joinToString("\n") { it.message }
                        } else {
                            report =
                                com.lings.venera.data.CollectionDownloadReport(
                                    queued = successful.flatMap { it.queued },
                                    skipped = successful.flatMap { it.skipped },
                                    failures =
                                        successful.flatMap { it.failures } +
                                            failures.map {
                                                com.lings.venera.data
                                                    .CollectionDownloadFailure(null, it.message)
                                            },
                                )
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = failure.message
                    } finally {
                        busy = false
                    }
                }
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    stringResource(Res.string.collection_download_hint),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                )
            }
            error?.let { message -> item { Text(message, color = MiuixTheme.colorScheme.error) } }
            report?.let { value ->
                item {
                    Text(
                        stringResource(
                            Res.string.collection_download_result,
                            value.queued.size,
                            value.skipped.size,
                            value.failures.size,
                        ),
                    )
                }
                items(value.queued) { queued ->
                    val status = stringResource(Res.string.added_to_download_queue)
                    Text("${queued.reference.title} · $status")
                }
                items(value.skipped) { skipped ->
                    val status = stringResource(Res.string.collection_offline)
                    Text("${skipped.reference.title} · $status")
                }
                items(value.failures) { failure ->
                    val title = failure.reference?.title.orEmpty()
                    Text("$title · ${failure.message}", color = MiuixTheme.colorScheme.error)
                }
            }
        }
    }
}
