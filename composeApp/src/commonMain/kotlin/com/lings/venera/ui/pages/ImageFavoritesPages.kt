package com.lings.venera.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.getOrNull
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.all
import com.lings.venera.generated.resources.cancelled
import com.lings.venera.generated.resources.copy_the_title_successfully
import com.lings.venera.generated.resources.copy_title
import com.lings.venera.generated.resources.count_favorite_images
import com.lings.venera.generated.resources.cover
import com.lings.venera.generated.resources.delete
import com.lings.venera.generated.resources.delete_a_images
import com.lings.venera.generated.resources.delete_count_selected_images
import com.lings.venera.generated.resources.delete_this_favorite_image
import com.lings.venera.generated.resources.details
import com.lings.venera.generated.resources.end_time
import com.lings.venera.generated.resources.filter
import com.lings.venera.generated.resources.gallery_view
import com.lings.venera.generated.resources.image_favorites
import com.lings.venera.generated.resources.image_favorites_greater_than
import com.lings.venera.generated.resources.more_4bab2d
import com.lings.venera.generated.resources.multi_select
import com.lings.venera.generated.resources.no_image_favorites
import com.lings.venera.generated.resources.no_results
import com.lings.venera.generated.resources.photo_view
import com.lings.venera.generated.resources.read
import com.lings.venera.generated.resources.save_image
import com.lings.venera.generated.resources.saved_to_path
import com.lings.venera.generated.resources.search
import com.lings.venera.generated.resources.select_all
import com.lings.venera.generated.resources.share
import com.lings.venera.generated.resources.sort
import com.lings.venera.generated.resources.start_time
import com.lings.venera.generated.resources.time_filter
import com.lings.venera.generated.resources.unable_to_load_image
import com.lings.venera.i18n.ChineseConverter
import com.lings.venera.i18n.getLocalizedString
import com.lings.venera.i18n.localizedString
import com.lings.venera.i18n.tagTr
import com.lings.venera.model.Comic
import com.lings.venera.model.ImageFavorite
import com.lings.venera.platform.FilePickerFilter
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.components.AppBackHandler
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppDropdownPreference
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.AppImage
import com.lings.venera.ui.components.AppMenuPopup
import com.lings.venera.ui.components.AppSearchField
import com.lings.venera.ui.components.AppTopBarActions
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.TopBarNavigation
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okio.Path
import okio.Path.Companion.toPath
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.SelectAll
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Clock
import kotlin.time.Instant
import com.lings.venera.ui.components.VeneraIconButton as IconButton

@Composable
fun ImageFavoritesPage(
    container: AppContainer,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
) {
    val items by container.database.imageFavorites.items
        .collectAsState(emptyList())
    val settings by container.settingsStore.settings.collectAsState()
    val implicitData by container.implicitDataStore.data.collectAsState()
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var actionItem by remember { mutableStateOf<ImageFavorite?>(null) }
    var showFilterOptions by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<FavoritePageKey>>(emptySet()) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    var galleryKey by remember { mutableStateOf<Pair<String, String>?>(null) }
    var photoKey by remember { mutableStateOf<FavoritePageKey?>(null) }
    AppBackHandler(enabled = photoKey != null || galleryKey != null || selecting) {
        when {
            photoKey != null -> {
                photoKey = null
            }

            galleryKey != null -> {
                galleryKey = null
            }

            else -> {
                selecting = false
                selectedKeys = emptySet()
            }
        }
    }
    var sortType by
        remember {
            mutableStateOf(
                (implicitData[IMAGE_FAVORITES_SORT_KEY] as? JsonPrimitive)
                    ?.contentOrNull
                    ?.takeIf(IMAGE_FAVORITE_SORTS::contains)
                    ?: IMAGE_FAVORITE_SORTS.first(),
            )
        }
    val initialTimeFilter = remember { parseTimeFilter(implicitData[IMAGE_FAVORITES_TIME_FILTER_KEY]) }
    var timeMode by remember { mutableStateOf(initialTimeFilter.mode) }
    var startDate by remember { mutableStateOf(initialTimeFilter.startDate) }
    var endDate by remember { mutableStateOf(initialTimeFilter.endDate) }
    var numberFilter by
        remember {
            mutableIntStateOf(
                (implicitData[IMAGE_FAVORITES_NUMBER_FILTER_KEY] as? JsonPrimitive)
                    ?.longOrNull
                    ?.toInt()
                    ?.takeIf(IMAGE_FAVORITE_NUMBER_FILTERS::contains)
                    ?: 0,
            )
        }
    val deletedSelectedMessage = stringResource(Res.string.delete_a_images, selectedKeys.size)
    AppFeedbackEffect(message) { message = null }
    AppConfirmDialog(
        show = confirmDeleteSelected,
        title = stringResource(Res.string.delete),
        message = stringResource(Res.string.delete_count_selected_images, selectedKeys.size),
        destructive = true,
        onDismissRequest = {
            confirmDeleteSelected = false
            if (!selecting) selectedKeys = emptySet()
        },
        onConfirm = {
            deleteFavoritePages(container, selectedKeys)
            message = deletedSelectedMessage
            selectedKeys = emptySet()
            selecting = false
            confirmDeleteSelected = false
        },
    )

    suspend fun openPage(
        item: ImageFavorite,
        page: FavoritePage,
    ) {
        val local = container.database.localComics.get(item.comicId, item.sourceKey)
        if (local != null) {
            navigate(AppRoute.LocalReader(local, page.chapterId.ifBlank { null }, page.page - 1))
            return
        }
        when (val result = container.sourceService.loadDetails(item.sourceKey, item.comicId)) {
            is AppResult.Success -> navigate(AppRoute.Reader(result.value, page.chapterId, page.page - 1))
            is AppResult.Failure -> message = result.message
        }
    }

    val currentPhotoKey = photoKey
    if (currentPhotoKey != null) {
        val item =
            items.firstOrNull {
                it.comicId == currentPhotoKey.comicId &&
                    it.sourceKey == currentPhotoKey.sourceKey
            }
        if (item == null || item.favoritePages().isEmpty()) {
            LaunchedEffect(currentPhotoKey) { photoKey = null }
        } else {
            ImageFavoritePhotoView(
                container = container,
                item = item,
                initialKey = currentPhotoKey,
                onBack = { photoKey = null },
                onRead = { page -> scope.launch { openPage(item, page) } },
                onDelete = { page ->
                    val pages = item.favoritePages()
                    deleteFavoritePages(container, setOf(page.key(item)))
                    if (pages.size <= 1) photoKey = null
                },
            )
            return
        }
    }

    val currentGalleryKey = galleryKey
    if (currentGalleryKey != null) {
        val item =
            items.firstOrNull {
                it.comicId == currentGalleryKey.first && it.sourceKey == currentGalleryKey.second
            }
        if (item == null) {
            LaunchedEffect(currentGalleryKey) { galleryKey = null }
        } else {
            ImageFavoriteGalleryPage(
                container = container,
                item = item,
                onBack = { galleryKey = null },
                onPhoto = { page -> photoKey = page.key(item) },
            )
            return
        }
    }

    val preparedItems = remember(items) { items.map { item -> PreparedImageFavorite(item) } }
    val queryVariants = remember(query) { ChineseConverter.searchVariants(query) }
    val customStart =
        remember(timeMode, startDate) {
            if (timeMode == "custom") parseDateMillis(startDate) else null
        }
    val customEnd =
        remember(timeMode, endDate) {
            if (timeMode == "custom") parseDateMillis(endDate)?.plus(DAY_MILLIS - 1) else null
        }
    val cutoff =
        timeMode
            .timeDays()
            .takeIf { days -> timeMode != "custom" && days > 0L }
            ?.let { days -> Clock.System.now().toEpochMilliseconds() - days * DAY_MILLIS }
    val filteredItems =
        remember(preparedItems, queryVariants, timeMode, customStart, customEnd, cutoff, numberFilter, sortType) {
            preparedItems
                .filter { prepared ->
                    val item = prepared.item
                    val matchesQuery =
                        query.isBlank() ||
                            queryVariants.any { variant ->
                                item.title.contains(variant, ignoreCase = true) ||
                                    item.subtitle.orEmpty().contains(variant, ignoreCase = true) ||
                                    item.author.orEmpty().contains(variant, ignoreCase = true) ||
                                    item.tags.any { tag -> tag.contains(variant, ignoreCase = true) }
                            }
                    val matchesTime =
                        if (timeMode == "custom") {
                            customStart == null || customEnd == null || item.createdAt in customStart..customEnd
                        } else {
                            cutoff == null || item.createdAt >= cutoff
                        }
                    matchesQuery && matchesTime && (numberFilter == 0 || prepared.pages.size > numberFilter)
                }.let { filtered ->
                    when (sortType) {
                        "Time Asc" -> {
                            filtered.sortedBy { prepared -> prepared.item.createdAt }
                        }

                        "Time Desc" -> {
                            filtered.sortedByDescending { prepared -> prepared.item.createdAt }
                        }

                        "Favorite Num" -> {
                            filtered.sortedByDescending { prepared -> prepared.pages.size }
                        }

                        "Favorite Num Compare Comic Pages" -> {
                            filtered.sortedByDescending { prepared ->
                                prepared.pages.size.toDouble() /
                                    (prepared.item.maxPage ?: 0).coerceAtLeast(1)
                            }
                        }

                        else -> {
                            filtered.sortedBy(PreparedImageFavorite::titleSortKey)
                        }
                    }
                }
        }
    val visibleKeys =
        remember(filteredItems) {
            filteredItems
                .flatMap { prepared -> prepared.pages.map { page -> page.key(prepared.item) } }
                .toSet()
        }
    LaunchedEffect(visibleKeys) {
        selectedKeys = selectedKeys.intersect(visibleKeys)
    }

    val imageMenuEntries: @Composable (ImageFavorite) -> List<DropdownEntry> = { item ->
        val pages = item.favoritePages()
        listOf(
            DropdownEntry(
                items =
                    buildList {
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.GridView.vector,
                                text = stringResource(Res.string.gallery_view),
                                onClick = {
                                    actionItem = null
                                    galleryKey = item.comicId to item.sourceKey
                                },
                            ),
                        )
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.Image.vector,
                                text = stringResource(Res.string.photo_view),
                                enabled = pages.isNotEmpty(),
                                onClick = {
                                    actionItem = null
                                    photoKey = pages.firstOrNull()?.key(item)
                                },
                            ),
                        )
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.Info.vector,
                                text = stringResource(Res.string.details),
                                onClick = {
                                    actionItem = null
                                    navigate(AppRoute.Details(item.toComic(pages.firstOrNull()?.imageKey.orEmpty())))
                                },
                            ),
                        )
                    },
            ),
            DropdownEntry(
                items =
                    buildList {
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.Copy.vector,
                                text = stringResource(Res.string.copy_title),
                                onClick = {
                                    actionItem = null
                                    scope.launch {
                                        container.platformServices.writeClipboardText(item.title)
                                        message = getString(Res.string.copy_the_title_successfully)
                                    }
                                },
                            ),
                        )
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.SelectAll.vector,
                                text = stringResource(Res.string.select_all),
                                onClick = {
                                    actionItem = null
                                    selecting = true
                                    selectedKeys += pages.map { page -> page.key(item) }
                                },
                            ),
                        )
                    },
            ),
            DropdownEntry(
                items =
                    buildList {
                        add(
                            appMenuItem(
                                destructive = true,
                                icon = MiuixIcons.Symbol.Delete.vector,
                                text = stringResource(Res.string.delete),
                                onClick = {
                                    actionItem = null
                                    selectedKeys =
                                        pages
                                            .map { page -> page.key(item) }
                                            .toSet()
                                    confirmDeleteSelected = true
                                },
                            ),
                        )
                    },
            ),
        )
    }

    if (showFilterOptions) {
        AppDialog(
            show = true,
            title = stringResource(Res.string.filter),
            onDismissRequest = { showFilterOptions = false },
            scrollable = false,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().weight(1F, fill = false).verticalScroll(rememberScrollState()),
            ) {
                AppDropdownPreference(
                    items = IMAGE_FAVORITE_SORTS.map { option -> localizedString(option) },
                    selectedIndex = IMAGE_FAVORITE_SORTS.indexOf(sortType).coerceAtLeast(0),
                    title = stringResource(Res.string.sort),
                    onSelectedIndexChange = { index ->
                        sortType = IMAGE_FAVORITE_SORTS[index]
                        scope.launch {
                            container.implicitDataStore.put(
                                IMAGE_FAVORITES_SORT_KEY,
                                JsonPrimitive(sortType),
                            )
                        }
                    },
                )
                AppDropdownPreference(
                    items = IMAGE_FAVORITE_TIME_MODES.map { mode -> localizedString(mode.labelKey()) },
                    selectedIndex = IMAGE_FAVORITE_TIME_MODES.indexOf(timeMode).coerceAtLeast(0),
                    title = stringResource(Res.string.time_filter),
                    onSelectedIndexChange = { index ->
                        timeMode = IMAGE_FAVORITE_TIME_MODES[index]
                        scope.launch { persistTimeFilter(container, timeMode, startDate, endDate) }
                    },
                )
                AppDropdownPreference(
                    items =
                        IMAGE_FAVORITE_NUMBER_FILTERS.map { value ->
                            if (value ==
                                0
                            ) {
                                stringResource(Res.string.all)
                            } else {
                                "> $value"
                            }
                        },
                    selectedIndex = IMAGE_FAVORITE_NUMBER_FILTERS.indexOf(numberFilter).coerceAtLeast(0),
                    title = stringResource(Res.string.image_favorites_greater_than),
                    onSelectedIndexChange = { index ->
                        numberFilter = IMAGE_FAVORITE_NUMBER_FILTERS[index]
                        scope.launch {
                            container.implicitDataStore.put(
                                IMAGE_FAVORITES_NUMBER_FILTER_KEY,
                                JsonPrimitive(numberFilter),
                            )
                        }
                    },
                )
                if (timeMode == "custom") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextField(
                            value = startDate,
                            onValueChange = { value ->
                                startDate = value
                                scope.launch { persistTimeFilter(container, timeMode, startDate, endDate) }
                            },
                            label = stringResource(Res.string.start_time) + " (yyyy-MM-dd)",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextField(
                            value = endDate,
                            onValueChange = { value ->
                                endDate = value
                                scope.launch { persistTimeFilter(container, timeMode, startDate, endDate) }
                            },
                            label = stringResource(Res.string.end_time) + " (yyyy-MM-dd)",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    val filterActive =
        sortType != IMAGE_FAVORITE_SORTS.first() ||
            timeMode != IMAGE_FAVORITE_TIME_MODES.first() ||
            numberFilter != 0
    val listState = rememberLazyListState()
    PageScaffold(
        isContentScrolled = filteredItems.isNotEmpty() && listState.canScrollBackward,
        title = if (selecting) selectedKeys.size.toString() else stringResource(Res.string.image_favorites),
        onBack = {
            if (selecting) {
                selecting = false
                selectedKeys = emptySet()
            } else {
                onBack()
            }
        },
        navigation = if (selecting) TopBarNavigation.Close else TopBarNavigation.Back,
        actions = {
            if (selecting) {
                IconButton(onClick = { selectedKeys = visibleKeys }) {
                    Icon(
                        MiuixIcons.Symbol.SelectAll.vector,
                        contentDescription = stringResource(Res.string.select_all),
                    )
                }
                IconButton(
                    enabled = selectedKeys.isNotEmpty(),
                    onClick = { confirmDeleteSelected = true },
                ) {
                    Icon(
                        MiuixIcons.Symbol.Delete.vector,
                        contentDescription = stringResource(Res.string.delete),
                    )
                }
            } else {
                IconButton(
                    onClick = { showFilterOptions = true },
                    holdDownState = filterActive,
                ) {
                    Icon(
                        MiuixIcons.Symbol.Filter.vector,
                        contentDescription = stringResource(Res.string.filter),
                    )
                }
                IconButton(onClick = { selecting = true }) {
                    Icon(
                        MiuixIcons.Symbol.SelectAll.vector,
                        contentDescription = stringResource(Res.string.multi_select),
                    )
                }
            }
        },
        bottomContent = {
            AppSearchField(
                query = query,
                onQueryChange = { query = it },
                onSearch = {
                    focusManager.clearFocus()
                    searchExpanded = false
                },
                expanded = searchExpanded,
                onExpandedChange = { searchExpanded = it },
                label = stringResource(Res.string.search),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            if (filteredItems.isEmpty()) {
                MessageState(
                    title =
                        if (items.isEmpty()) {
                            stringResource(
                                Res.string.no_image_favorites,
                            )
                        } else {
                            stringResource(Res.string.no_results)
                        },
                    modifier = Modifier.weight(1F).padding(padding),
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1F),
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            top = padding.calculateTopPadding() + 4.dp,
                            end = 16.dp,
                            bottom = padding.calculateBottomPadding() + 16.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (settings.showImageFavoritesChart) {
                        item {
                            ImageFavoriteStatisticsCard(filteredItems, settings.imageFavoritesDisplayType)
                        }
                    }
                    items(
                        filteredItems,
                        key = { prepared -> "${prepared.item.sourceKey}:${prepared.item.comicId}" },
                    ) { prepared ->
                        val item = prepared.item
                        val pages = prepared.pages
                        val pageKeys =
                            pages
                                .map { page -> page.key(item) }
                                .toSet()
                        val selectedCount = pageKeys.count(selectedKeys::contains)
                        val toggleSelection = {
                            selectedKeys =
                                if (selectedCount == pageKeys.size) {
                                    selectedKeys - pageKeys
                                } else {
                                    selectedKeys + pageKeys
                                }
                        }
                        Card(modifier = Modifier.fillMaxWidth()) {
                            BasicComponent(
                                onClick = {
                                    if (selecting) {
                                        toggleSelection()
                                    } else {
                                        galleryKey = item.comicId to item.sourceKey
                                    }
                                },
                                endActions = {
                                    if (selecting) {
                                        Checkbox(
                                            state =
                                                when (selectedCount) {
                                                    0 -> {
                                                        ToggleableState.Off
                                                    }

                                                    pageKeys.size -> {
                                                        ToggleableState.On
                                                    }

                                                    else -> {
                                                        ToggleableState.Indeterminate
                                                    }
                                                },
                                            onClick = toggleSelection,
                                        )
                                    } else {
                                        Box {
                                            IconButton(onClick = { actionItem = item }) {
                                                Icon(
                                                    MiuixIcons.Symbol.More.vector,
                                                    contentDescription = stringResource(Res.string.more_4bab2d),
                                                )
                                            }
                                            AppMenuPopup(
                                                entries = imageMenuEntries(item),
                                                show =
                                                    actionItem?.comicId == item.comicId &&
                                                        actionItem?.sourceKey == item.sourceKey,
                                                onDismiss = { actionItem = null },
                                                collapseOnSelection = true,
                                            )
                                        }
                                    }
                                },
                            ) {
                                Text(
                                    text = item.title,
                                    style = MiuixTheme.textStyles.headline1,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text =
                                        listOfNotNull(
                                            item.author?.takeIf(String::isNotBlank),
                                            "${pages.size}/${item.maxPage ?: "?"}",
                                        ).joinToString(" · "),
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            LazyRow(
                                modifier = Modifier.fillMaxWidth().height(176.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(pages, key = { page -> "${page.chapterId}:${page.page}" }) { page ->
                                    FavoritePageThumbnail(
                                        container = container,
                                        item = item,
                                        page = page,
                                        selected = page.key(item) in selectedKeys,
                                        selecting = selecting,
                                        onClick = {
                                            if (selecting) {
                                                val key = page.key(item)
                                                selectedKeys =
                                                    if (key in selectedKeys) {
                                                        selectedKeys - key
                                                    } else {
                                                        selectedKeys + key
                                                    }
                                            } else {
                                                photoKey = page.key(item)
                                            }
                                        },
                                    )
                                }
                            }
                            if (item.tags.isNotEmpty()) {
                                val translatedTags =
                                    item.tags.take(5).map { rawTag ->
                                        val namespace = rawTag.substringBefore(':', "")
                                        val tag = rawTag.substringAfter(':')
                                        tagTr(namespace, tag)
                                    }
                                Text(
                                    translatedTags.joinToString(" · "),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageFavoriteStatisticsCard(
    items: List<PreparedImageFavorite>,
    displayType: Int,
    onClick: (() -> Unit)? = null,
) {
    val statistics =
        remember(items, displayType) {
            when (displayType) {
                1 -> {
                    items
                        .mapNotNull { prepared -> prepared.item.author }
                        .filter(String::isNotBlank)
                        .groupingBy(String::lowercase)
                        .eachCount()
                }

                2 -> {
                    items
                        .groupingBy { prepared -> prepared.item.title }
                        .fold(0) { total, prepared -> total + prepared.pages.size }
                }

                else -> {
                    items
                        .flatMap { prepared -> prepared.item.tags }
                        .groupingBy(String::lowercase)
                        .eachCount()
                }
            }
        }
    val favoritePageCount = remember(items) { items.sumOf { prepared -> prepared.pages.size } }
    val summary =
        remember(statistics) {
            statistics.entries
                .sortedByDescending { entry -> entry.value }
                .take(4)
                .joinToString(" · ") { entry -> "${entry.key.substringAfter(':')} ${entry.value}" }
        }
    Card(modifier = Modifier.fillMaxWidth()) {
        BasicComponent(onClick = onClick) {
            Text(
                text = stringResource(Res.string.count_favorite_images, favoritePageCount),
                style = MiuixTheme.textStyles.headline1,
            )
            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ImageFavoriteGalleryPage(
    container: AppContainer,
    item: ImageFavorite,
    onBack: () -> Unit,
    onPhoto: (FavoritePage) -> Unit,
) {
    val pages = remember(item) { item.favoritePages() }
    var selecting by remember(item.comicId, item.sourceKey) { mutableStateOf(false) }
    var selected by remember(item.comicId, item.sourceKey) { mutableStateOf<Set<FavoritePageKey>>(emptySet()) }
    var confirmDelete by remember { mutableStateOf(false) }
    AppBackHandler(enabled = selecting) {
        selecting = false
        selected = emptySet()
    }
    LaunchedEffect(pages) {
        selected = selected.intersect(pages.map { page -> page.key(item) }.toSet())
    }
    AppConfirmDialog(
        show = confirmDelete,
        title = stringResource(Res.string.delete),
        message = stringResource(Res.string.delete_count_selected_images, selected.size),
        destructive = true,
        onDismissRequest = { confirmDelete = false },
        onConfirm = {
            deleteFavoritePages(container, selected)
            selected = emptySet()
            selecting = false
            confirmDelete = false
        },
    )
    val gridState = rememberLazyGridState()
    PageScaffold(
        isContentScrolled = pages.isNotEmpty() && gridState.canScrollBackward,
        title = if (selecting) selected.size.toString() else item.title,
        onBack = {
            if (selecting) {
                selecting = false
                selected = emptySet()
            } else {
                onBack()
            }
        },
        navigation = if (selecting) TopBarNavigation.Close else TopBarNavigation.Back,
        actions = {
            AppTopBarActions(
                actions =
                    listOf(
                        appMenuItem(
                            text = stringResource(if (selecting) Res.string.select_all else Res.string.multi_select),
                            icon = MiuixIcons.Symbol.SelectAll.vector,
                            onClick = {
                                if (selecting) {
                                    selected = pages.map { page -> page.key(item) }.toSet()
                                } else {
                                    selecting = true
                                }
                            },
                        ),
                    ),
                menuEntries =
                    if (selecting) {
                        listOf(
                            DropdownEntry(
                                items =
                                    listOf(
                                        appMenuItem(
                                            text = stringResource(Res.string.photo_view),
                                            icon = MiuixIcons.Symbol.Image.vector,
                                            enabled = selected.size == 1,
                                            onClick = {
                                                pages.firstOrNull { page -> page.key(item) in selected }?.let(onPhoto)
                                            },
                                        ),
                                        appMenuItem(
                                            text = stringResource(Res.string.delete),
                                            icon = MiuixIcons.Symbol.Delete.vector,
                                            enabled = selected.isNotEmpty(),
                                            destructive = true,
                                            onClick = { confirmDelete = true },
                                        ),
                                    ),
                            ),
                        )
                    } else {
                        emptyList()
                    },
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(120.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 16.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(pages, key = { page -> "${page.chapterId}:${page.page}" }) { page ->
                val isSelected = page.key(item) in selected
                Card(
                    modifier = Modifier.fillMaxWidth().aspectRatio(0.75F),
                    onClick = {
                        if (selecting) {
                            val key = page.key(item)
                            selected = if (key in selected) selected - key else selected + key
                        } else {
                            onPhoto(page)
                        }
                    },
                    insideMargin = PaddingValues(0.dp),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        FavoriteImage(
                            container = container,
                            item = item,
                            page = page,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                        Text(
                            page.displayLabel(stringResource(Res.string.cover)),
                            modifier =
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.58F))
                                    .padding(4.dp),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (selecting) {
                            Checkbox(
                                state = if (isSelected) ToggleableState.On else ToggleableState.Off,
                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                                onClick = {
                                    val key = page.key(item)
                                    selected = if (isSelected) selected - key else selected + key
                                },
                            )
                        } else {
                            IconButton(
                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                                backgroundColor = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.9F),
                                onClick = { onPhoto(page) },
                            ) {
                                Icon(
                                    MiuixIcons.Symbol.Image.vector,
                                    contentDescription = stringResource(Res.string.photo_view),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun shareFavoriteImage(
    container: AppContainer,
    item: ImageFavorite,
    page: FavoritePage,
): String {
    val shared =
        try {
            val path = resolveFavoriteImage(container, item, page)
            path != null && container.platformServices.shareFile(path, path.imageMimeType())
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            AppLogger.warning("ImageFavorites", "Could not share favorite image", throwable)
            false
        }
    return getLocalizedString(if (shared) "Share sheet opened" else "Unable to share image")
}

@Composable
private fun ImageFavoritePhotoView(
    container: AppContainer,
    item: ImageFavorite,
    initialKey: FavoritePageKey,
    onBack: () -> Unit,
    onRead: (FavoritePage) -> Unit,
    onDelete: (FavoritePage) -> Unit,
) {
    val pages = remember(item) { item.favoritePages() }
    val initialPage = pages.indexOfFirst { page -> page.key(item) == initialKey }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage) { pages.size }
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }
    val currentPage = pages.getOrNull(pagerState.currentPage) ?: pages.firstOrNull() ?: return
    AppFeedbackEffect(message) { message = null }
    AppConfirmDialog(
        show = confirmDelete,
        title = stringResource(Res.string.delete),
        message = stringResource(Res.string.delete_this_favorite_image),
        destructive = true,
        onDismissRequest = { confirmDelete = false },
        onConfirm = {
            onDelete(currentPage)
            confirmDelete = false
        },
    )
    PageScaffold(
        title = item.title,
        onBack = onBack,
        actions = {
            IconButton(
                onClick = {
                    scope.launch {
                        message =
                            runCatching {
                                saveFavoriteImage(container, item, currentPage)
                            }.getOrElse { throwable ->
                                if (throwable is CancellationException) throw throwable
                                AppLogger.warning("ImageFavorites", "Could not save favorite image", throwable)
                                getString(Res.string.unable_to_load_image)
                            }
                    }
                },
            ) {
                Icon(
                    MiuixIcons.Symbol.Download.vector,
                    contentDescription = stringResource(Res.string.save_image),
                )
            }
            Box {
                IconButton(onClick = { showActions = true }, holdDownState = showActions) {
                    Icon(
                        MiuixIcons.Symbol.More.vector,
                        contentDescription = stringResource(Res.string.more_4bab2d),
                    )
                }
                AppMenuPopup(
                    entries =
                        listOf(
                            DropdownEntry(
                                items =
                                    listOf(
                                        appMenuItem(
                                            text = stringResource(Res.string.share),
                                            onClick = {
                                                scope.launch {
                                                    message = shareFavoriteImage(container, item, currentPage)
                                                }
                                            },
                                            icon = MiuixIcons.Symbol.Share.vector,
                                        ),
                                        appMenuItem(
                                            text = stringResource(Res.string.read),
                                            onClick = { onRead(currentPage) },
                                            icon = MiuixIcons.Symbol.Play.vector,
                                        ),
                                        appMenuItem(
                                            destructive = true,
                                            text = stringResource(Res.string.delete),
                                            onClick = { confirmDelete = true },
                                            icon = MiuixIcons.Symbol.Delete.vector,
                                        ),
                                    ),
                            ),
                        ),
                    show = showActions,
                    onDismiss = { showActions = false },
                )
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                key = { index -> "${pages[index].chapterId}:${pages[index].page}" },
            ) { index ->
                ZoomableFavoriteImage(
                    container = container,
                    item = item,
                    page = pages[index],
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Card(
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text =
                        "${pagerState.currentPage + 1}/${pages.size} · " +
                            currentPage.displayLabel(stringResource(Res.string.cover)),
                    style = MiuixTheme.textStyles.footnote1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ZoomableFavoriteImage(
    container: AppContainer,
    item: ImageFavorite,
    page: FavoritePage,
    modifier: Modifier = Modifier,
) {
    var scale by remember(page) { mutableFloatStateOf(1F) }
    var offset by remember(page) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var imageSize by remember(page) { mutableStateOf(IntSize.Zero) }
    val transformableState =
        rememberTransformableState { _, zoomChange, offsetChange, _ ->
            scale = (scale * zoomChange).takeIf { it.isFinite() }?.coerceIn(1F, 10F) ?: scale
            offset = clampFavoriteImageOffset(offset + offsetChange, viewportSize, scale, imageSize)
        }
    Box(
        modifier =
            modifier
                .clipToBounds()
                .onSizeChanged { size ->
                    viewportSize = size
                    offset = clampFavoriteImageOffset(offset, size, scale, imageSize)
                }.pointerInput(page) {
                    detectTapGestures(
                        onDoubleTap = { position ->
                            scale = if (scale > 1F) 1F else 2.5F
                            offset =
                                clampFavoriteImageOffset(
                                    Offset(
                                        (viewportSize.width / 2F - position.x) * (scale - 1F),
                                        (viewportSize.height / 2F - position.y) * (scale - 1F),
                                    ),
                                    viewportSize,
                                    scale,
                                    imageSize,
                                )
                        },
                    )
                }.transformable(state = transformableState, canPan = { scale > 1.01F }),
        contentAlignment = Alignment.Center,
    ) {
        FavoriteImage(
            container = container,
            item = item,
            page = page,
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            contentScale = ContentScale.Fit,
            onIntrinsicSizeAvailable = { width, height ->
                imageSize = IntSize(width, height)
                offset = clampFavoriteImageOffset(offset, viewportSize, scale, imageSize)
            },
        )
    }
}

@Composable
private fun FavoritePageThumbnail(
    container: AppContainer,
    item: ImageFavorite,
    page: FavoritePage,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
) {
    Card(modifier = Modifier.width(108.dp), onClick = onClick, insideMargin = PaddingValues(0.dp)) {
        Box(modifier = Modifier.fillMaxSize()) {
            FavoriteImage(
                container = container,
                item = item,
                page = page,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Text(
                page.displayLabel(stringResource(Res.string.cover)),
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.58F))
                        .padding(4.dp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (selecting) {
                Checkbox(
                    state = if (selected) ToggleableState.On else ToggleableState.Off,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                    onClick = onClick,
                )
            }
        }
    }
}

@Composable
private fun FavoriteImage(
    container: AppContainer,
    item: ImageFavorite,
    page: FavoritePage,
    modifier: Modifier,
    contentScale: ContentScale,
    onIntrinsicSizeAvailable: ((Int, Int) -> Unit)? = null,
) {
    var model by remember(item.comicId, item.sourceKey, page) { mutableStateOf(page.imageKey) }
    LaunchedEffect(item.comicId, item.sourceKey, page) {
        if (model.isBlank()) {
            model =
                container.sourceService
                    .loadPages(item.sourceKey, item.comicId, page.chapterId)
                    .getOrNull()
                    ?.getOrNull(page.page - 1)
                    .orEmpty()
        }
    }
    AppImage(
        model = model,
        sourceKey = item.sourceKey,
        comicId = item.comicId,
        chapterId = page.chapterId,
        page = page.page,
        contentDescription = "${item.title}, ${page.displayLabel(stringResource(Res.string.cover))}",
        modifier = modifier,
        contentScale = contentScale,
        onIntrinsicSizeAvailable = onIntrinsicSizeAvailable,
    )
}

internal fun clampFavoriteImageOffset(
    offset: Offset,
    viewportSize: IntSize,
    scale: Float,
    imageSize: IntSize = viewportSize,
): Offset {
    if (!scale.isFinite() || scale <= 1.01F || viewportSize.width <= 0 || viewportSize.height <= 0) return Offset.Zero
    val contentSize = imageSize.takeIf { it.width > 0 && it.height > 0 } ?: viewportSize
    val fit =
        minOf(viewportSize.width.toFloat() / contentSize.width, viewportSize.height.toFloat() / contentSize.height)
    val horizontalLimit = ((contentSize.width * fit * scale - viewportSize.width) / 2F).coerceAtLeast(0F)
    val verticalLimit = ((contentSize.height * fit * scale - viewportSize.height) / 2F).coerceAtLeast(0F)
    return Offset(
        x = offset.x.takeIf { it.isFinite() }?.coerceIn(-horizontalLimit, horizontalLimit) ?: 0F,
        y = offset.y.takeIf { it.isFinite() }?.coerceIn(-verticalLimit, verticalLimit) ?: 0F,
    )
}

private fun deleteFavoritePages(
    container: AppContainer,
    keys: Set<FavoritePageKey>,
) {
    keys.groupBy { key -> key.comicId to key.sourceKey }.forEach { (comicKey, pageKeys) ->
        val item = container.database.imageFavorites.get(comicKey.first, comicKey.second) ?: return@forEach
        val deleting =
            pageKeys
                .map { key -> key.chapterId to key.page }
                .toSet()
        val chapters =
            buildJsonArray {
                item.chapters.forEach { element ->
                    val chapter = element as? JsonObject ?: return@forEach
                    val chapterId = chapter.stringValue("eid")
                    val remaining =
                        (chapter["imageFavorites"] as? JsonArray)
                            .orEmpty()
                            .filterIsInstance<JsonObject>()
                            .filterNot { page -> chapterId to (page.intValue("page") ?: -1) in deleting }
                    val cleaned =
                        if (remaining.any { page -> page.booleanValue("isAutoFavorite") != true }) {
                            remaining
                        } else {
                            remaining.filterNot { page -> page.booleanValue("isAutoFavorite") == true }
                        }
                    if (cleaned.isNotEmpty()) {
                        add(JsonObject(chapter + ("imageFavorites" to JsonArray(cleaned))))
                    }
                }
            }
        if (chapters.isEmpty()) {
            container.database.imageFavorites.remove(item.comicId, item.sourceKey)
        } else {
            val maxPage = chapters.sumOf { element -> (element as? JsonObject)?.intValue("maxPage") ?: 0 }
            container.database.imageFavorites.put(
                item.copy(chapters = chapters, maxPage = maxPage),
            )
        }
    }
}

private suspend fun saveFavoriteImage(
    container: AppContainer,
    item: ImageFavorite,
    page: FavoritePage,
): String {
    val path =
        resolveFavoriteImage(container, item, page)
            ?: return getString(Res.string.unable_to_load_image)
    val extension =
        path.name
            .substringAfterLast('.', "jpg")
            .lowercase()
            .takeIf(IMAGE_EXTENSIONS::contains) ?: "jpg"
    val saved =
        container.platformServices.saveFile(
            suggestedName = "${item.title.safeImageFileName()}_${page.chapterIndex}_${page.page}.$extension",
            bytes = container.fileSystem.read(path) { readByteArray() },
            filter =
                FilePickerFilter(
                    description = extension.uppercase(),
                    extensions = listOf(extension),
                    mimeTypes = listOf(path.imageMimeType()),
                ),
        )
    return if (saved == null) {
        getString(Res.string.cancelled)
    } else {
        getString(Res.string.saved_to_path, saved)
    }
}

private suspend fun resolveFavoriteImage(
    container: AppContainer,
    item: ImageFavorite,
    page: FavoritePage,
): Path? {
    val direct =
        runCatching { page.imageKey.toPath() }
            .getOrNull()
            ?.takeIf(container.fileSystem::exists)
    if (direct != null) return direct
    val imageKey =
        page.imageKey.ifBlank {
            container.sourceService
                .loadPages(item.sourceKey, item.comicId, page.chapterId)
                .getOrNull()
                ?.getOrNull(page.page - 1)
                .orEmpty()
        }
    if (imageKey.isBlank()) return null
    return container.imageRepository
        .loadReaderImage(item.sourceKey, imageKey, item.comicId, page.chapterId, page.page)
        .getOrNull()
        ?.toPath()
}

private fun ImageFavorite.favoritePages(): List<FavoritePage> =
    chapters.flatMap { chapterElement ->
        val chapter = chapterElement as? JsonObject ?: return@flatMap emptyList()
        val chapterId = chapter.stringValue("eid")
        val chapterIndex = chapter.intValue("ep") ?: 1
        val chapterName = chapter.stringValue("epName").ifBlank { chapterIndex.toString() }
        val maxPage = chapter.intValue("maxPage") ?: 1
        (chapter["imageFavorites"] as? JsonArray).orEmpty().mapNotNull { element ->
            val favorite = element as? JsonObject ?: return@mapNotNull null
            FavoritePage(
                chapterId = chapterId,
                chapterIndex = chapterIndex,
                chapterName = chapterName,
                maxPage = maxPage,
                page = favorite.intValue("page") ?: return@mapNotNull null,
                imageKey = favorite.stringValue("imageKey"),
                isAutoFavorite = favorite.booleanValue("isAutoFavorite"),
            )
        }
    }

private fun ImageFavorite.toComic(cover: String): Comic =
    Comic(
        id = comicId,
        sourceKey = sourceKey,
        title = title,
        cover = cover,
        subtitle = subtitle.orEmpty(),
        tags = tags,
        maxPage = maxPage,
    )

private fun FavoritePage.key(item: ImageFavorite): FavoritePageKey =
    FavoritePageKey(item.comicId, item.sourceKey, chapterId, page)

private fun FavoritePage.displayLabel(coverLabel: String): String =
    if (page == 1) "$chapterName · $coverLabel" else "$chapterName · $page"

private fun JsonObject.stringValue(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonObject.intValue(key: String): Int? = (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

private fun JsonObject.booleanValue(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

private fun parseTimeFilter(element: kotlinx.serialization.json.JsonElement?): InitialTimeFilter {
    val value = (element as? JsonPrimitive)?.contentOrNull.orEmpty()
    val parts = value.split(':')
    if (parts.size != 2) return InitialTimeFilter("all", "", "")
    val duration = parts[1].toLongOrNull() ?: return InitialTimeFilter("all", "", "")
    val end = parts[0].takeUnless { it == "null" }?.toLongOrNull()
    if (end != null && duration > 0) {
        val startDate =
            Instant
                .fromEpochMilliseconds(
                    end - duration,
                ).toLocalDateTime(TimeZone.currentSystemDefault())
                .date
        val endDate = Instant.fromEpochMilliseconds(end).toLocalDateTime(TimeZone.currentSystemDefault()).date
        return InitialTimeFilter("custom", startDate.toString(), endDate.toString())
    }
    val mode =
        when (duration / DAY_MILLIS) {
            7L -> "week"
            30L -> "month"
            180L -> "halfYear"
            365L -> "year"
            else -> "all"
        }
    return InitialTimeFilter(mode, "", "")
}

private suspend fun persistTimeFilter(
    container: AppContainer,
    mode: String,
    startDate: String,
    endDate: String,
) {
    val value =
        if (mode == "custom") {
            val start = parseDateMillis(startDate) ?: return
            val end = parseDateMillis(endDate)?.plus(DAY_MILLIS - 1) ?: return
            if (end < start) return
            "$end:${end - start}"
        } else {
            val days = mode.timeDays()
            "null:${days * DAY_MILLIS}"
        }
    container.implicitDataStore.put(
        IMAGE_FAVORITES_TIME_FILTER_KEY,
        JsonPrimitive(value),
    )
}

private fun parseDateMillis(value: String): Long? =
    runCatching {
        LocalDate.parse(value).atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    }.getOrNull()

private fun String.timeDays(): Long =
    when (this) {
        "week" -> 7L
        "month" -> 30L
        "halfYear" -> 180L
        "year" -> 365L
        else -> 0L
    }

private fun String.labelKey(): String =
    when (this) {
        "week" -> "Last Week"
        "month" -> "Last Month"
        "halfYear" -> "Last Half Year"
        "year" -> "Last Year"
        "custom" -> "Custom"
        else -> "All"
    }

private fun Path.imageMimeType(): String =
    when (name.substringAfterLast('.', "jpg").lowercase()) {
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "avif" -> "image/avif"
        "bmp" -> "image/bmp"
        else -> "image/jpeg"
    }

private fun String.safeImageFileName(): String =
    replace(Regex("""[\\/:*?"<>|\p{Cc}]"""), "_").trim().take(80).ifBlank { "image" }

private data class FavoritePage(
    val chapterId: String,
    val chapterIndex: Int,
    val chapterName: String,
    val maxPage: Int,
    val page: Int,
    val imageKey: String,
    val isAutoFavorite: Boolean? = null,
)

private data class PreparedImageFavorite(
    val item: ImageFavorite,
    val pages: List<FavoritePage> = item.favoritePages(),
    val titleSortKey: String = item.title.lowercase(),
)

private data class FavoritePageKey(
    val comicId: String,
    val sourceKey: String,
    val chapterId: String,
    val page: Int,
)

private data class InitialTimeFilter(
    val mode: String,
    val startDate: String,
    val endDate: String,
)

private const val IMAGE_FAVORITES_SORT_KEY = "image_favorites_sort"
private const val IMAGE_FAVORITES_TIME_FILTER_KEY = "image_favorites_time_filter"
private const val IMAGE_FAVORITES_NUMBER_FILTER_KEY = "image_favorites_number_filter"
private const val DAY_MILLIS = 24L * 60L * 60L * 1_000L
private val IMAGE_FAVORITE_SORTS =
    listOf("Title", "Time Asc", "Time Desc", "Favorite Num", "Favorite Num Compare Comic Pages")
private val IMAGE_FAVORITE_TIME_MODES = listOf("all", "week", "month", "halfYear", "year", "custom")
private val IMAGE_FAVORITE_NUMBER_FILTERS = listOf(0, 1, 2, 5, 10, 20, 50, 100)
private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "avif", "bmp")
