package com.lings.venera.ui.pages

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.add
import com.lings.venera.generated.resources.add_blocked_tag
import com.lings.venera.generated.resources.add_keyword
import com.lings.venera.generated.resources.aggregated
import com.lings.venera.generated.resources.aggregated_search_sources
import com.lings.venera.generated.resources.all
import com.lings.venera.generated.resources.also_save_the_first_image_of_a_chapter
import com.lings.venera.generated.resources.authors
import com.lings.venera.generated.resources.auto_close_favorite_panel
import com.lings.venera.generated.resources.auto_favorite_cover
import com.lings.venera.generated.resources.auto_language_filters
import com.lings.venera.generated.resources.blocked_tag_label
import com.lings.venera.generated.resources.blocked_tags
import com.lings.venera.generated.resources.blocked_tags_empty
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.category_pages
import com.lings.venera.generated.resources.click_favorite_item
import com.lings.venera.generated.resources.close_folder_selection_after_a_change
import com.lings.venera.generated.resources.comics
import com.lings.venera.generated.resources.comment_keyword_blocking
import com.lings.venera.generated.resources.content
import com.lings.venera.generated.resources.content_and_favorites
import com.lings.venera.generated.resources.default_search_target
import com.lings.venera.generated.resources.delete
import com.lings.venera.generated.resources.delete_all_unavailable_local_favorite_items_584576
import com.lings.venera.generated.resources.delete_all_unavailable_local_favorite_items_ea78e5
import com.lings.venera.generated.resources.delete_unavailable_favorites
import com.lings.venera.generated.resources.deleted_a_favorite_items_2b3086
import com.lings.venera.generated.resources.down
import com.lings.venera.generated.resources.end
import com.lings.venera.generated.resources.explore_pages
import com.lings.venera.generated.resources.filters
import com.lings.venera.generated.resources.image_favorites
import com.lings.venera.generated.resources.image_favorites_statistics_type
import com.lings.venera.generated.resources.keyword
import com.lings.venera.generated.resources.keyword_blocking
import com.lings.venera.generated.resources.local_favorites
import com.lings.venera.generated.resources.move_favorite_after_read
import com.lings.venera.generated.resources.network_favorite_pages
import com.lings.venera.generated.resources.new_favorite_position
import com.lings.venera.generated.resources.none
import com.lings.venera.generated.resources.place_local_folders_before_network_favorites
import com.lings.venera.generated.resources.quick_favorite
import com.lings.venera.generated.resources.read
import com.lings.venera.generated.resources.remove
import com.lings.venera.generated.resources.saved_failed
import com.lings.venera.generated.resources.search_sources
import com.lings.venera.generated.resources.show_image_favorites_statistics
import com.lings.venera.generated.resources.show_local_favorites_first
import com.lings.venera.generated.resources.show_the_statistics_card_above_image_favorites
import com.lings.venera.generated.resources.start
import com.lings.venera.generated.resources.tags_848eed
import com.lings.venera.generated.resources.up
import com.lings.venera.generated.resources.view_detail
import com.lings.venera.i18n.localizedString
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.BlockedTags
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppDropdownPreference
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.AppMoveIcon
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.SectionTitle
import com.lings.venera.ui.components.SettingsSwitch
import com.lings.venera.ui.components.rememberSettingsCoroutineScope
import com.lings.venera.ui.components.rememberSettingsListState
import com.lings.venera.ui.vector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.preference.ArrowPreference
import kotlin.math.abs
import com.lings.venera.ui.components.VeneraIconButton as IconButton

@Composable
fun ContentSettingsPage(
    container: AppContainer,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
    destination: AppRoute.ContentSettingsDestination? = null,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val sources by container.sourceService.sources.collectAsState()
    val favoriteFolders by container.database.favorites.folders
        .collectAsState(emptyList())
    val enabledSources = sources.filter { source -> source.enabled }
    val searchableSources = enabledSources.filter { source -> source.hasSearch }
    val exploreChoices =
        enabledSources.flatMap { source ->
            source.explorePages.map { page ->
                ContentPageChoice(
                    key = "${source.key}:${page.index}",
                    title = page.title,
                    summary = source.name,
                    legacyKey = page.title,
                )
            }
        }
    val categoryChoices =
        enabledSources
            .filter { source -> source.hasCategories }
            .map { source -> ContentPageChoice(source.key, source.name, legacyKey = source.key) }
    val favoriteChoices =
        enabledSources
            .filter { source -> source.hasFavorites }
            .map { source -> ContentPageChoice(source.key, source.name, legacyKey = source.key) }
    val searchSourceChoices =
        searchableSources.map { source -> ContentPageChoice(source.key, source.name, legacyKey = source.key) }
    val selectedExplore = selectedContentKeys(settings.explorePages, exploreChoices)
    val selectedCategories = selectedContentKeys(settings.categories, categoryChoices)
    val selectedFavorites = selectedContentKeys(settings.favorites, favoriteChoices)
    val selectedSearchSources = selectedSearchSourceKeys(settings.searchSources, searchSourceChoices)
    var message by remember { mutableStateOf<String?>(null) }
    var confirmDeleteUnavailable by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        scope.launch {
            runCatching { container.settingsStore.update(transform) }
                .onFailure { throwable ->
                    currentCoroutineContext().ensureActive()
                    AppLogger.warning("ContentSettingsPage", "Failed to persist content settings", throwable)
                    message = getString(Res.string.saved_failed)
                }
        }
    }

    AppFeedbackEffect(message) { message = null }
    AppConfirmDialog(
        show = confirmDeleteUnavailable,
        title = stringResource(Res.string.delete_unavailable_favorites),
        message = stringResource(Res.string.delete_all_unavailable_local_favorite_items_ea78e5),
        destructive = true,
        onDismissRequest = { confirmDeleteUnavailable = false },
        onConfirm = {
            confirmDeleteUnavailable = false
            scope.launch {
                runCatching {
                    val sourceKeys =
                        sources
                            .map { source -> source.key }
                            .toSet()
                    withContext(Dispatchers.Default) {
                        val invalid =
                            container.database.favorites.allItemsNow().filter { item ->
                                if (item.sourceKey == "local") {
                                    container.database.localComics.get(item.comicId, item.sourceKey) == null
                                } else {
                                    item.sourceKey !in sourceKeys
                                }
                            }
                        invalid.forEach { item ->
                            container.database.favorites.remove(
                                item.folderName,
                                item.comicId,
                                item.sourceKey,
                            )
                        }
                        invalid.size
                    }
                }.onSuccess { deleted ->
                    message = getString(Res.string.deleted_a_favorite_items_2b3086, deleted)
                }.onFailure { throwable ->
                    AppLogger.warning("ContentSettingsPage", "Failed to delete unavailable favorites", throwable)
                    message = throwable.message ?: getString(Res.string.saved_failed)
                }
            }
        },
    )

    if (destination != null) {
        when (destination) {
            AppRoute.ContentSettingsDestination.ExplorePages -> {
                ContentPageSelectionPage(
                    title = stringResource(Res.string.explore_pages),
                    choices = exploreChoices,
                    selectedKeys = selectedExplore,
                    onSelectedKeysChange = { selected ->
                        container.settingsStore.update { it.copy(explorePages = selected.toStoredContentList()) }
                    },
                    onBack = onBack,
                )
            }

            AppRoute.ContentSettingsDestination.CategoryPages -> {
                ContentPageSelectionPage(
                    title = stringResource(Res.string.category_pages),
                    choices = categoryChoices,
                    selectedKeys = selectedCategories,
                    onSelectedKeysChange = { selected ->
                        container.settingsStore.update { it.copy(categories = selected.toStoredContentList()) }
                    },
                    onBack = onBack,
                )
            }

            AppRoute.ContentSettingsDestination.FavoritePages -> {
                ContentPageSelectionPage(
                    title = stringResource(Res.string.network_favorite_pages),
                    choices = favoriteChoices,
                    selectedKeys = selectedFavorites,
                    onSelectedKeysChange = { selected ->
                        container.settingsStore.update { it.copy(favorites = selected.toStoredContentList()) }
                    },
                    onBack = onBack,
                )
            }

            AppRoute.ContentSettingsDestination.SearchSources -> {
                ContentPageSelectionPage(
                    title = stringResource(Res.string.search_sources),
                    choices = searchSourceChoices,
                    selectedKeys = selectedSearchSources,
                    onSelectedKeysChange = { selected ->
                        container.settingsStore.update { it.copy(searchSources = selected) }
                    },
                    onBack = onBack,
                )
            }

            AppRoute.ContentSettingsDestination.BlockedWords -> {
                KeywordSettingsPage(
                    title = stringResource(Res.string.keyword_blocking),
                    keywords = settings.blockedWords,
                    onKeywordsChange = { words -> updateSettings { it.copy(blockedWords = words) } },
                    onBack = onBack,
                )
            }

            AppRoute.ContentSettingsDestination.BlockedTags -> {
                KeywordSettingsPage(
                    title = stringResource(Res.string.blocked_tags),
                    keywords = settings.blockedTags,
                    onKeywordsChange = { tags -> updateSettings { it.copy(blockedTags = tags) } },
                    onBack = onBack,
                    addTitle = stringResource(Res.string.add_blocked_tag),
                    fieldLabel = stringResource(Res.string.blocked_tag_label),
                    emptyTitle = stringResource(Res.string.blocked_tags_empty),
                    normalize = BlockedTags::normalize,
                )
            }

            AppRoute.ContentSettingsDestination.BlockedCommentWords -> {
                KeywordSettingsPage(
                    title = stringResource(Res.string.comment_keyword_blocking),
                    keywords = settings.blockedCommentWords,
                    onKeywordsChange = { words -> updateSettings { it.copy(blockedCommentWords = words) } },
                    onBack = onBack,
                )
            }
        }
        return
    }

    val listState = rememberSettingsListState()
    PageScaffold(
        title = stringResource(Res.string.content_and_favorites),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
        ) {
            item { SectionTitle(stringResource(Res.string.content)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(Res.string.explore_pages),
                        summary = selectionSummary(selectedExplore, exploreChoices),
                        onClick = {
                            navigate(
                                AppRoute.ContentSettingsDetail(
                                    AppRoute.ContentSettingsDestination.ExplorePages,
                                ),
                            )
                        },
                    )
                    ArrowPreference(
                        title = stringResource(Res.string.category_pages),
                        summary = selectionSummary(selectedCategories, categoryChoices),
                        onClick = {
                            navigate(
                                AppRoute.ContentSettingsDetail(
                                    AppRoute.ContentSettingsDestination.CategoryPages,
                                ),
                            )
                        },
                    )
                    ArrowPreference(
                        title = stringResource(Res.string.network_favorite_pages),
                        summary = selectionSummary(selectedFavorites, favoriteChoices),
                        onClick = {
                            navigate(
                                AppRoute.ContentSettingsDetail(
                                    AppRoute.ContentSettingsDestination.FavoritePages,
                                ),
                            )
                        },
                    )
                }
            }
            item { SectionTitle(stringResource(Res.string.aggregated_search_sources)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(Res.string.search_sources),
                        summary = selectionSummary(selectedSearchSources, searchSourceChoices),
                        onClick = {
                            navigate(
                                AppRoute.ContentSettingsDetail(
                                    AppRoute.ContentSettingsDestination.SearchSources,
                                ),
                            )
                        },
                    )
                    val searchTargets = listOf("_aggregated_") + searchableSources.map { source -> source.key }
                    val searchTargetLabels =
                        listOf(stringResource(Res.string.aggregated)) + searchableSources.map { source -> source.name }
                    val currentTarget = settings.defaultSearchTarget ?: "_aggregated_"
                    AppDropdownPreference(
                        items = searchTargetLabels,
                        selectedIndex = searchTargets.indexOf(currentTarget).coerceAtLeast(0),
                        title = stringResource(Res.string.default_search_target),
                        onSelectedIndexChange = { index ->
                            updateSettings { it.copy(defaultSearchTarget = searchTargets[index]) }
                        },
                    )
                    val languageFilterValues = listOf("none", "chinese", "english", "japanese")
                    AppDropdownPreference(
                        items =
                            languageFilterValues.map { value ->
                                localizedString(value.replaceFirstChar(Char::uppercase))
                            },
                        selectedIndex =
                            languageFilterValues.indexOf(settings.autoAddLanguageFilter).coerceAtLeast(0),
                        title = stringResource(Res.string.auto_language_filters),
                        onSelectedIndexChange = { index ->
                            updateSettings { it.copy(autoAddLanguageFilter = languageFilterValues[index]) }
                        },
                    )
                }
            }
            item { SectionTitle(stringResource(Res.string.local_favorites)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SettingsSwitch(
                        title = stringResource(Res.string.show_local_favorites_first),
                        summary = stringResource(Res.string.place_local_folders_before_network_favorites),
                        checked = settings.localFavoritesFirst,
                    ) { checked -> updateSettings { it.copy(localFavoritesFirst = checked) } }
                    SettingsSwitch(
                        title = stringResource(Res.string.auto_close_favorite_panel),
                        summary = stringResource(Res.string.close_folder_selection_after_a_change),
                        checked = settings.autoCloseFavoritePanel,
                    ) { checked -> updateSettings { it.copy(autoCloseFavoritePanel = checked) } }
                    SettingsSwitch(
                        title = stringResource(Res.string.auto_favorite_cover),
                        summary = stringResource(Res.string.also_save_the_first_image_of_a_chapter),
                        checked = settings.autoFavoriteCover,
                    ) { checked -> updateSettings { it.copy(autoFavoriteCover = checked) } }
                    val favoritePositionValues = listOf("start", "end")
                    AppDropdownPreference(
                        items = listOf(stringResource(Res.string.start), stringResource(Res.string.end)),
                        selectedIndex = favoritePositionValues.indexOf(settings.newFavoriteAddTo).coerceAtLeast(0),
                        title = stringResource(Res.string.new_favorite_position),
                        onSelectedIndexChange = { index ->
                            updateSettings { it.copy(newFavoriteAddTo = favoritePositionValues[index]) }
                        },
                    )
                    val moveAfterReadValues = listOf("none", "start", "end")
                    AppDropdownPreference(
                        items =
                            moveAfterReadValues.map { value ->
                                localizedString(value.replaceFirstChar(Char::uppercase))
                            },
                        selectedIndex =
                            moveAfterReadValues.indexOf(settings.moveFavoriteAfterRead).coerceAtLeast(0),
                        title = stringResource(Res.string.move_favorite_after_read),
                        onSelectedIndexChange = { index ->
                            updateSettings { it.copy(moveFavoriteAfterRead = moveAfterReadValues[index]) }
                        },
                    )
                    val quickFavoriteValues = listOf<String?>(null) + favoriteFolders.map { folder -> folder.name }
                    AppDropdownPreference(
                        items = listOf(stringResource(Res.string.none)) + favoriteFolders.map { folder -> folder.name },
                        selectedIndex = quickFavoriteValues.indexOf(settings.quickFavorite).coerceAtLeast(0),
                        title = stringResource(Res.string.quick_favorite),
                        onSelectedIndexChange = { index ->
                            updateSettings { it.copy(quickFavorite = quickFavoriteValues[index]) }
                        },
                    )
                    val favoriteClickValues = listOf("read", "viewDetail")
                    AppDropdownPreference(
                        items = listOf(stringResource(Res.string.read), stringResource(Res.string.view_detail)),
                        selectedIndex = favoriteClickValues.indexOf(settings.onClickFavorite).coerceAtLeast(0),
                        title = stringResource(Res.string.click_favorite_item),
                        onSelectedIndexChange = { index ->
                            updateSettings { it.copy(onClickFavorite = favoriteClickValues[index]) }
                        },
                    )
                    BasicComponent(
                        title = stringResource(Res.string.delete_all_unavailable_local_favorite_items_584576),
                        endActions = {
                            IconButton(onClick = { confirmDeleteUnavailable = true }) {
                                Icon(
                                    MiuixIcons.Symbol.Delete.vector,
                                    contentDescription = stringResource(Res.string.delete),
                                )
                            }
                        },
                        onClick = { confirmDeleteUnavailable = true },
                    )
                }
            }
            item { SectionTitle(stringResource(Res.string.image_favorites)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SettingsSwitch(
                        title = stringResource(Res.string.show_image_favorites_statistics),
                        summary = stringResource(Res.string.show_the_statistics_card_above_image_favorites),
                        checked = settings.showImageFavoritesChart,
                    ) { checked -> updateSettings { it.copy(showImageFavoritesChart = checked) } }
                    val statisticsValues = listOf(0, 1, 2)
                    AppDropdownPreference(
                        items =
                            listOf(
                                stringResource(Res.string.tags_848eed),
                                stringResource(Res.string.authors),
                                stringResource(Res.string.comics),
                            ),
                        selectedIndex = statisticsValues.indexOf(settings.imageFavoritesDisplayType).coerceAtLeast(0),
                        title = stringResource(Res.string.image_favorites_statistics_type),
                        onSelectedIndexChange = { index ->
                            updateSettings { it.copy(imageFavoritesDisplayType = statisticsValues[index]) }
                        },
                    )
                }
            }
            item { SectionTitle(stringResource(Res.string.filters)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(Res.string.keyword_blocking),
                        summary = keywordSummary(settings.blockedWords),
                        onClick = {
                            navigate(
                                AppRoute.ContentSettingsDetail(
                                    AppRoute.ContentSettingsDestination.BlockedWords,
                                ),
                            )
                        },
                    )
                    ArrowPreference(
                        title = stringResource(Res.string.blocked_tags),
                        summary = keywordSummary(settings.blockedTags),
                        onClick = {
                            navigate(
                                AppRoute.ContentSettingsDetail(
                                    AppRoute.ContentSettingsDestination.BlockedTags,
                                ),
                            )
                        },
                    )
                    ArrowPreference(
                        title = stringResource(Res.string.comment_keyword_blocking),
                        summary = keywordSummary(settings.blockedCommentWords),
                        onClick = {
                            navigate(
                                AppRoute.ContentSettingsDetail(
                                    AppRoute.ContentSettingsDestination.BlockedCommentWords,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ContentPageSelectionPage(
    title: String,
    choices: List<ContentPageChoice>,
    selectedKeys: List<String>,
    onSelectedKeysChange: suspend (List<String>) -> Unit,
    onBack: () -> Unit,
) {
    val choicesByKey = remember(choices) { choices.associateBy(ContentPageChoice::key) }
    val validSelectedKeys = selectedKeys.filter(choicesByKey::containsKey).distinct()
    val orderedKeys = remember { validSelectedKeys.toMutableStateList() }
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val latestSelectedKeys by rememberUpdatedState(validSelectedKeys)
    val latestOnSelectedKeysChange by rememberUpdatedState(onSelectedKeysChange)
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragStartingKeys by remember { mutableStateOf<List<String>?>(null) }
    var draggedOffset by remember { mutableFloatStateOf(0F) }
    var confirmedKeys by remember { mutableStateOf(validSelectedKeys) }
    var pendingSaves by remember { mutableIntStateOf(0) }
    val saveMutex = remember { Mutex() }
    val scope = rememberSettingsCoroutineScope()

    fun replaceOrderedKeys(keys: List<String>) {
        orderedKeys.replaceWith(keys.filter(choicesByKey::containsKey).distinct())
    }

    fun saveKeys(keys: List<String>) {
        pendingSaves++
        scope.launch {
            try {
                saveMutex.withLock {
                    latestOnSelectedKeysChange(keys)
                    confirmedKeys = keys
                }
            } finally {
                pendingSaves--
                if (pendingSaves == 0 && draggingKey == null) replaceOrderedKeys(confirmedKeys)
            }
        }
    }

    fun submitKeys(keys: List<String>) {
        val normalized = keys.filter(choicesByKey::containsKey).distinct()
        val previous = orderedKeys.toList()
        replaceOrderedKeys(normalized)
        if (normalized != previous) saveKeys(normalized)
    }

    fun moveSelected(
        key: String,
        direction: Int,
    ) {
        val currentKeys = orderedKeys.toList()
        val fromIndex = currentKeys.indexOf(key)
        val toIndex = fromIndex + direction
        if (fromIndex >= 0 && toIndex in currentKeys.indices) {
            submitKeys(currentKeys.moved(fromIndex, toIndex))
        }
    }

    fun finishDrag() {
        val changed = orderedKeys.toList()
        val original = dragStartingKeys
        draggingKey = null
        dragStartingKeys = null
        draggedOffset = 0F
        if (changed != original) {
            saveKeys(changed)
        } else if (pendingSaves == 0) {
            replaceOrderedKeys(confirmedKeys)
        }
    }

    fun moveDraggedItemIfNeeded() {
        val currentKey = draggingKey ?: return
        val fromIndex = orderedKeys.indexOf(currentKey)
        if (fromIndex < 0) return
        val layoutInfo = listState.layoutInfo
        val draggedInfo =
            layoutInfo.visibleItemsInfo.firstOrNull { item ->
                item.key == selectedContentItemKey(currentKey)
            } ?: return
        val draggedCenter = draggedInfo.offset + draggedInfo.size / 2F + draggedOffset
        val target =
            layoutInfo.visibleItemsInfo
                .mapNotNull { item ->
                    val key =
                        orderedKeys.firstOrNull { candidate ->
                            item.key == selectedContentItemKey(candidate)
                        } ?: return@mapNotNull null
                    val index = orderedKeys.indexOf(key)
                    if (index == fromIndex) return@mapNotNull null
                    val center = item.offset + item.size / 2F
                    if (
                        (index > fromIndex && draggedCenter > center) ||
                        (index < fromIndex && draggedCenter < center)
                    ) {
                        Triple(item, index, abs(draggedCenter - center))
                    } else {
                        null
                    }
                }.minByOrNull { candidate -> candidate.third }
                ?: return
        val targetInfo = target.first
        val targetIndex = target.second
        val newItemOffset =
            if (targetIndex > fromIndex) {
                targetInfo.offset + targetInfo.size - draggedInfo.size
            } else {
                targetInfo.offset
            }
        orderedKeys.add(targetIndex, orderedKeys.removeAt(fromIndex))
        draggedOffset += draggedInfo.offset - newItemOffset
    }

    LaunchedEffect(validSelectedKeys) {
        if (pendingSaves == 0) {
            confirmedKeys = validSelectedKeys
            if (draggingKey == null) replaceOrderedKeys(validSelectedKeys)
        }
    }

    val autoScrollEdge = with(density) { 72.dp.toPx() }
    val maxAutoScrollStep = with(density) { 24.dp.toPx() }
    LaunchedEffect(draggingKey) {
        while (draggingKey != null) {
            withFrameNanos {}
            val currentKey = draggingKey ?: break
            val layoutInfo = listState.layoutInfo
            val draggedInfo =
                layoutInfo.visibleItemsInfo.firstOrNull { item ->
                    item.key == selectedContentItemKey(currentKey)
                } ?: continue
            val draggedCenter = draggedInfo.offset + draggedInfo.size / 2F + draggedOffset
            val startEdge = layoutInfo.viewportStartOffset + autoScrollEdge
            val endEdge = layoutInfo.viewportEndOffset - autoScrollEdge
            val scrollDistance =
                when {
                    draggedCenter < startEdge -> {
                        (draggedCenter - startEdge).coerceAtLeast(-maxAutoScrollStep)
                    }

                    draggedCenter > endEdge -> {
                        (draggedCenter - endEdge).coerceAtMost(maxAutoScrollStep)
                    }

                    else -> {
                        0F
                    }
                }
            if (scrollDistance != 0F) {
                val consumed = listState.scrollBy(scrollDistance)
                if (consumed != 0F) {
                    draggedOffset += consumed
                    moveDraggedItemIfNeeded()
                }
            }
        }
    }

    val selectedChoices = orderedKeys.mapNotNull(choicesByKey::get)
    val selectedKeySet = orderedKeys.toSet()
    val availableChoices = choices.filterNot { choice -> choice.key in selectedKeySet }

    PageScaffold(
        title = title,
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            state = listState,
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
        ) {
            item(key = "selected-content-title") { SectionTitle(title) }
            if (selectedChoices.isEmpty()) {
                item(key = "selected-content-empty") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        BasicComponent(title = stringResource(Res.string.none))
                    }
                }
            } else {
                itemsIndexed(
                    items = selectedChoices,
                    key = { _, choice -> selectedContentItemKey(choice.key) },
                ) { index, choice ->
                    val isDragging = draggingKey == choice.key
                    Card(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp)
                                .then(if (isDragging) Modifier else Modifier.animateItem())
                                .zIndex(if (isDragging) 1F else 0F)
                                .then(
                                    if (isDragging) {
                                        Modifier.graphicsLayer { translationY = draggedOffset }
                                    } else {
                                        Modifier
                                    },
                                ).pointerInput(choice.key) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            dragStartingKeys = orderedKeys.toList()
                                            draggingKey = choice.key
                                            draggedOffset = 0F
                                        },
                                        onDragCancel = {
                                            // Item disposal also cancels this detector before any drag starts.
                                            if (draggingKey == choice.key && dragStartingKeys != null) {
                                                draggingKey = null
                                                draggedOffset = 0F
                                                replaceOrderedKeys(
                                                    if (pendingSaves == 0) {
                                                        confirmedKeys
                                                    } else {
                                                        dragStartingKeys ?: latestSelectedKeys
                                                    },
                                                )
                                                dragStartingKeys = null
                                            }
                                        },
                                        onDragEnd = {
                                            if (draggingKey == choice.key) finishDrag()
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            draggedOffset += dragAmount.y
                                            moveDraggedItemIfNeeded()
                                        },
                                    )
                                },
                    ) {
                        BasicComponent(
                            title = choice.title,
                            summary = choice.summary,
                            endActions = {
                                IconButton(
                                    enabled = index > 0,
                                    onClick = { moveSelected(choice.key, -1) },
                                ) {
                                    AppMoveIcon(up = true, contentDescription = stringResource(Res.string.up))
                                }
                                IconButton(
                                    enabled = index < selectedChoices.lastIndex,
                                    onClick = { moveSelected(choice.key, 1) },
                                ) {
                                    AppMoveIcon(up = false, contentDescription = stringResource(Res.string.down))
                                }
                                IconButton(onClick = { submitKeys(orderedKeys.filterNot { it == choice.key }) }) {
                                    Icon(
                                        MiuixIcons.Symbol.Delete.vector,
                                        contentDescription = stringResource(Res.string.remove),
                                    )
                                }
                            },
                        )
                    }
                }
            }
            if (availableChoices.isNotEmpty()) {
                item(key = "available-content-title") { SectionTitle(stringResource(Res.string.add)) }
                item(key = "available-content-card") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        availableChoices.forEach { choice ->
                            BasicComponent(
                                title = choice.title,
                                summary = choice.summary,
                                endActions = {
                                    IconButton(
                                        onClick = { submitKeys(orderedKeys.toList() + choice.key) },
                                    ) {
                                        Icon(
                                            MiuixIcons.Symbol.Add.vector,
                                            contentDescription = stringResource(Res.string.add),
                                        )
                                    }
                                },
                                onClick = { submitKeys(orderedKeys.toList() + choice.key) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeywordSettingsPage(
    title: String,
    keywords: List<String>,
    onKeywordsChange: (List<String>) -> Unit,
    onBack: () -> Unit,
    addTitle: String = stringResource(Res.string.add_keyword),
    fieldLabel: String = stringResource(Res.string.keyword),
    emptyTitle: String = stringResource(Res.string.none),
    normalize: (String) -> String = String::trim,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    val draft = remember { TextFieldState() }
    val normalizedDraft = normalize(draft.text.toString())

    AppDialog(
        show = showAddDialog,
        title = addTitle,
        onDismissRequest = { showAddDialog = false },
        dismissText = stringResource(Res.string.cancel),
        confirmText = stringResource(Res.string.add),
        confirmEnabled = normalizedDraft.isNotEmpty() && normalizedDraft !in keywords,
        onConfirm = {
            onKeywordsChange(keywords + normalizedDraft)
            showAddDialog = false
            draft.clearText()
        },
    ) {
        TextField(
            state = draft,
            modifier = Modifier.fillMaxWidth(),
            label = fieldLabel,
            lineLimits = TextFieldLineLimits.SingleLine,
        )
    }
    val listState = rememberLazyListState()
    PageScaffold(
        isContentScrolled = listState.canScrollBackward,
        title = title,
        onBack = onBack,
        actions = {
            IconButton(
                onClick = {
                    draft.clearText()
                    showAddDialog = true
                },
            ) {
                Icon(
                    MiuixIcons.Symbol.Add.vector,
                    contentDescription = stringResource(Res.string.add),
                )
            }
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    if (keywords.isEmpty()) {
                        BasicComponent(title = emptyTitle)
                    } else {
                        keywords.forEach { value ->
                            BasicComponent(
                                title = value,
                                endActions = {
                                    IconButton(
                                        onClick = {
                                            onKeywordsChange(keywords.filterNot { keyword -> keyword == value })
                                        },
                                    ) {
                                        Icon(
                                            MiuixIcons.Symbol.Delete.vector,
                                            contentDescription = stringResource(Res.string.delete),
                                        )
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

internal data class ContentPageChoice(
    val key: String,
    val title: String,
    val summary: String? = null,
    val legacyKey: String,
)

internal fun selectedContentKeys(
    stored: List<JsonElement>,
    choices: List<ContentPageChoice>,
): List<String> {
    val values = stored.mapNotNull { value -> (value as? JsonPrimitive)?.contentOrNull }
    if (values.isEmpty()) return choices.map(ContentPageChoice::key)
    if (CONTENT_SELECTION_NONE in values) return emptyList()
    return values
        .flatMap { value ->
            choices.filter { choice -> choice.key == value || choice.legacyKey == value }
        }.map(ContentPageChoice::key)
        .distinct()
}

internal fun List<String>.toStoredContentList(): List<JsonElement> =
    (if (isEmpty()) listOf(CONTENT_SELECTION_NONE) else distinct()).map(::JsonPrimitive)

private fun selectedSearchSourceKeys(
    stored: List<String>?,
    choices: List<ContentPageChoice>,
): List<String> {
    val available = choices.map(ContentPageChoice::key).toSet()
    return (stored ?: choices.map(ContentPageChoice::key)).filter { key -> key in available }.distinct()
}

@Composable
private fun selectionSummary(
    selectedKeys: List<String>,
    choices: List<ContentPageChoice>,
): String {
    if (selectedKeys.isEmpty() || choices.isEmpty()) return stringResource(Res.string.none)
    if (selectedKeys.size == choices.size) return stringResource(Res.string.all)
    val choicesByKey = choices.associateBy(ContentPageChoice::key)
    val labels =
        selectedKeys.mapNotNull { key ->
            choicesByKey[key]?.let { choice ->
                listOfNotNull(choice.summary, choice.title).joinToString(" · ")
            }
        }
    return labels.take(3).joinToString(" · ") + if (labels.size > 3) " · +${labels.size - 3}" else ""
}

@Composable
private fun keywordSummary(keywords: List<String>): String =
    if (keywords.isEmpty()) {
        stringResource(Res.string.none)
    } else {
        keywords.take(3).joinToString(" · ") + if (keywords.size > 3) " · +${keywords.size - 3}" else ""
    }

private fun List<String>.moved(
    fromIndex: Int,
    toIndex: Int,
): List<String> =
    toMutableList().apply {
        add(toIndex, removeAt(fromIndex))
    }

private fun selectedContentItemKey(key: String): String = "selected-content:$key"

private fun <T> SnapshotStateList<T>.replaceWith(values: List<T>) {
    if (toList() == values) return
    clear()
    addAll(values)
}

private const val CONTENT_SELECTION_NONE = "__none__"
