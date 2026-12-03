@file:Suppress("ktlint:standard:max-line-length")

package com.lings.venera.ui.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalPointerSlopOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalPointerSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.getOrNull
import com.lings.venera.data.ImageRepository
import com.lings.venera.data.resolveReaderImageFile
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.add_to_default_favorite_folder
import com.lings.venera.generated.resources.added_to_download_queue
import com.lings.venera.generated.resources.added_to_folder
import com.lings.venera.generated.resources.archives
import com.lings.venera.generated.resources.author_5fda23
import com.lings.venera.generated.resources.back
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.cancelled
import com.lings.venera.generated.resources.chapter_chapter
import com.lings.venera.generated.resources.chapter_comments
import com.lings.venera.generated.resources.chapter_order_title
import com.lings.venera.generated.resources.chapter_order_unavailable_history
import com.lings.venera.generated.resources.chapters
import com.lings.venera.generated.resources.choose_folder
import com.lings.venera.generated.resources.collapse
import com.lings.venera.generated.resources.collection_add_to
import com.lings.venera.generated.resources.collection_choose_chapter
import com.lings.venera.generated.resources.collection_edit
import com.lings.venera.generated.resources.collection_empty
import com.lings.venera.generated.resources.collection_missing_chapter
import com.lings.venera.generated.resources.collections_title
import com.lings.venera.generated.resources.comic_information
import com.lings.venera.generated.resources.comic_source
import com.lings.venera.generated.resources.comments
import com.lings.venera.generated.resources.comments_count
import com.lings.venera.generated.resources.continue_reading
import com.lings.venera.generated.resources.copied
import com.lings.venera.generated.resources.copy_image
import com.lings.venera.generated.resources.copy_title
import com.lings.venera.generated.resources.copy_url
import com.lings.venera.generated.resources.could_not_start_download
import com.lings.venera.generated.resources.count_comics
import com.lings.venera.generated.resources.default
import com.lings.venera.generated.resources.description
import com.lings.venera.generated.resources.details
import com.lings.venera.generated.resources.done
import com.lings.venera.generated.resources.download
import com.lings.venera.generated.resources.download_selected
import com.lings.venera.generated.resources.expand_description
import com.lings.venera.generated.resources.failed_to_load_chapter
import com.lings.venera.generated.resources.failed_to_load_details
import com.lings.venera.generated.resources.favorites
import com.lings.venera.generated.resources.full_screen
import com.lings.venera.generated.resources.full_screen_is_not_available
import com.lings.venera.generated.resources.likes
import com.lings.venera.generated.resources.load_more
import com.lings.venera.generated.resources.loading_chapter
import com.lings.venera.generated.resources.multi_select
import com.lings.venera.generated.resources.network_favorites
import com.lings.venera.generated.resources.next_chapter
import com.lings.venera.generated.resources.open_in_browser
import com.lings.venera.generated.resources.page
import com.lings.venera.generated.resources.page_page
import com.lings.venera.generated.resources.previous_chapter
import com.lings.venera.generated.resources.rate_rating
import com.lings.venera.generated.resources.rating
import com.lings.venera.generated.resources.read_later
import com.lings.venera.generated.resources.reader_image_save_failed
import com.lings.venera.generated.resources.reader_image_save_once
import com.lings.venera.generated.resources.recommendations
import com.lings.venera.generated.resources.removed_from_folder
import com.lings.venera.generated.resources.retry
import com.lings.venera.generated.resources.same_work_title
import com.lings.venera.generated.resources.save_image
import com.lings.venera.generated.resources.saved_to_path
import com.lings.venera.generated.resources.screen_rotation
import com.lings.venera.generated.resources.screen_rotation_is_not_available
import com.lings.venera.generated.resources.select_all
import com.lings.venera.generated.resources.selected_c_chapters
import com.lings.venera.generated.resources.settings
import com.lings.venera.generated.resources.share
import com.lings.venera.generated.resources.single_chapter
import com.lings.venera.generated.resources.single_chapter_comic
import com.lings.venera.generated.resources.start_reading
import com.lings.venera.generated.resources.tag_blocked
import com.lings.venera.generated.resources.tags_848eed
import com.lings.venera.generated.resources.the_source_handled_the_download_request
import com.lings.venera.generated.resources.this_chapter_has_no_images
import com.lings.venera.generated.resources.unable_to_copy_image
import com.lings.venera.generated.resources.unable_to_load_image
import com.lings.venera.generated.resources.unable_to_share_image
import com.lings.venera.generated.resources.updated
import com.lings.venera.generated.resources.uploaded
import com.lings.venera.generated.resources.uploader
import com.lings.venera.i18n.localizedString
import com.lings.venera.i18n.tagNamespaceTr
import com.lings.venera.i18n.tagTr
import com.lings.venera.model.ArchiveInfo
import com.lings.venera.model.COLLECTION_SOURCE_KEY
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.ImageFavorite
import com.lings.venera.model.LocalComic
import com.lings.venera.model.ReadLaterItem
import com.lings.venera.model.ReaderMode
import com.lings.venera.model.ReaderPreloadScope
import com.lings.venera.model.toReference
import com.lings.venera.platform.AppPlatform
import com.lings.venera.platform.FilePickerFilter
import com.lings.venera.platform.VolumeKeyEvent
import com.lings.venera.settings.BlockedTags
import com.lings.venera.settings.MAX_READER_PAGE_MARGIN
import com.lings.venera.settings.ReaderKeyAction
import com.lings.venera.settings.ReaderTapResult
import com.lings.venera.settings.availableChapterGroups
import com.lings.venera.settings.blockedTagRule
import com.lings.venera.settings.chapterOrderFor
import com.lings.venera.settings.chapterReadingStart
import com.lings.venera.settings.effectiveReaderSettings
import com.lings.venera.settings.orderedDownloadChapterIds
import com.lings.venera.settings.readerKeyActionFor
import com.lings.venera.settings.readerKeyBindings
import com.lings.venera.settings.readerKeyPageDirectionIsForward
import com.lings.venera.settings.readerPairingShift
import com.lings.venera.settings.readerTapLayout
import com.lings.venera.settings.readerTapResult
import com.lings.venera.settings.resolveChapterGroups
import com.lings.venera.settings.withChapterOrder
import com.lings.venera.settings.withReaderPairingShift
import com.lings.venera.settings.withReaderSetting
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.LocalNavigationPageVisible
import com.lings.venera.ui.LocalVeneraPageBackdrop
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.VeneraIcons
import com.lings.venera.ui.captureVeneraBackdrop
import com.lings.venera.ui.comicCoverSharedKey
import com.lings.venera.ui.comicTitleSharedKey
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.AppImage
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppMenuPopup
import com.lings.venera.ui.components.AppOverlayPresence
import com.lings.venera.ui.components.AppTabRow
import com.lings.venera.ui.components.AppTopBarActions
import com.lings.venera.ui.components.ComicCard
import com.lings.venera.ui.components.ComicDetailsSkeleton
import com.lings.venera.ui.components.CommentBody
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.SectionHeader
import com.lings.venera.ui.components.SectionTitle
import com.lings.venera.ui.components.TopBarNavigation
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.components.comicCardCompactWidth
import com.lings.venera.ui.components.onSecondaryClick
import com.lings.venera.ui.handleContentLink
import com.lings.venera.ui.rememberVeneraBackdrop
import com.lings.venera.ui.sharedComicCoverContentScale
import com.lings.venera.ui.sharedComicCoverElement
import com.lings.venera.ui.sharedComicElement
import com.lings.venera.ui.toAppRoute
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import okio.Path
import okio.Path.Companion.toPath
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.glass.glassSurface
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Promotions
import top.yukonga.miuix.kmp.icon.symbol.RotateLeft
import top.yukonga.miuix.kmp.icon.symbol.ScreenMirroring
import top.yukonga.miuix.kmp.icon.symbol.SelectAll
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.icon.symbol.Starred
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import com.lings.venera.ui.components.VeneraIconButton as IconButton
import com.lings.venera.ui.components.VeneraTopAppBar as TopAppBar

@Composable
fun ComicDetailsPage(
    container: AppContainer,
    comic: Comic,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
) {
    val addedToDownloadQueueMessage = stringResource(Res.string.added_to_download_queue)
    val unavailableChapterMessage = stringResource(Res.string.chapter_order_unavailable_history)
    val copiedMessage = stringResource(Res.string.copied)
    val defaultFolderName = stringResource(Res.string.default)
    val addedToDefaultFolderMessage = stringResource(Res.string.added_to_folder, defaultFolderName)
    var details by remember(comic.key) { mutableStateOf<ComicDetails?>(null) }
    var error by remember(comic.key) { mutableStateOf<String?>(null) }
    var detailRequestRevision by remember(comic.key) { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var thumbnails by remember(comic.key) { mutableStateOf<List<String>>(emptyList()) }
    var thumbnailNext by remember(comic.key) { mutableStateOf<String?>(null) }
    var archives by remember(comic.key) { mutableStateOf<List<ArchiveInfo>>(emptyList()) }
    var showFavoriteFolders by remember(comic.key) { mutableStateOf(false) }
    var selectingChapters by remember(comic.key) { mutableStateOf(false) }
    var selectedChapterIds by remember(comic.key) { mutableStateOf<Set<String>>(emptySet()) }
    var showChapterOrderEditor by remember(comic.key) { mutableStateOf(false) }
    var chapterOrderEditorGroup by remember(comic.key) { mutableIntStateOf(0) }
    val relatedSources = remember(comic.key) { RelatedSourcesState() }
    var addingToCollection by remember(comic.key) { mutableStateOf(false) }
    var tagGateBypassed by remember(comic.key) { mutableStateOf(false) }
    val detailsListState = rememberLazyListState()
    val folders by container.database.favorites.folders
        .collectAsState(emptyList())
    val readLater by container.database.readLater.items
        .collectAsState(emptyList())
    val histories by container.database.history.items
        .collectAsState(emptyList())
    val appSettings by container.settingsStore.settings.collectAsState()
    val isCollection = comic.sourceKey == COLLECTION_SOURCE_KEY
    val collection = appSettings.comicCollections.firstOrNull { it.id == comic.id }.takeIf { isCollection }
    val collectionStamp = collection?.definitionStamp()
    val memberOrders =
        collection?.members?.map {
            appSettings.chapterOrderFor(it.reference.key.id, it.reference.key.sourceKey)
        }
    var pendingCollectionDownload by remember(comic.key) { mutableStateOf<List<String>?>(null) }
    val sources by container.sourceService.sources.collectAsState()
    val scope = rememberCoroutineScope()
    val chapterSelectionBackState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    AppFeedbackEffect(message) { message = null }

    fun exitChapterSelection() {
        selectingChapters = false
        selectedChapterIds = emptySet()
    }

    LaunchedEffect(comic.key, detailRequestRevision, collectionStamp, memberOrders) {
        if (isCollection) details = null
        error = null
        when (val result = container.sourceService.loadDetails(comic.sourceKey, comic.id)) {
            is AppResult.Success -> {
                details = result.value
                thumbnails = result.value.thumbnails
                val source = sources.firstOrNull { it.key == comic.sourceKey }
                if (source?.hasThumbnails == true) {
                    when (val page = container.sourceService.loadThumbnails(comic.sourceKey, comic.id)) {
                        is AppResult.Success -> {
                            thumbnails = (thumbnails + page.value.images).distinct()
                            thumbnailNext = page.value.next
                        }

                        is AppResult.Failure -> {
                            AppLogger.warning("ComicDetails", page.message, page.throwable)
                        }
                    }
                }
                if (!isCollection && source?.hasArchiveDownload == true) {
                    when (val result = container.sourceService.archives(comic.sourceKey, comic.id)) {
                        is AppResult.Success -> archives = result.value
                        is AppResult.Failure -> AppLogger.warning("ComicDetails", result.message, result.throwable)
                    }
                }
                val old = container.database.history.get(comic.id, comic.sourceKey)
                if (old != null) {
                    container.database.history.put(
                        old.copy(
                            title = result.value.title,
                            subtitle = result.value.subtitle,
                            cover = result.value.cover,
                        ),
                    )
                }
            }

            is AppResult.Failure -> {
                error = result.message
            }
        }
    }

    NavigationBackHandler(
        state = chapterSelectionBackState,
        isBackEnabled = selectingChapters,
        onBackCancelled = {},
        onBackCompleted = { exitChapterSelection() },
    )

    val favoriteFolderMenu: @Composable () -> Unit = {
        details?.let { value ->
            val containingFolders =
                container.database.favorites
                    .foldersContaining(value.comicId, value.sourceKey)
                    .toSet()
            val source = sources.firstOrNull { it.key == value.sourceKey }
            AppMenuPopup(
                entries =
                    buildList {
                        if (source?.hasFavorites == true) {
                            add(
                                DropdownEntry(
                                    items =
                                        listOf(
                                            appMenuItem(
                                                text = stringResource(Res.string.network_favorites),
                                                icon = VeneraIcons.Cloud.outlined,
                                                onClick = {
                                                    showFavoriteFolders = false
                                                    navigate(AppRoute.NetworkFavoriteEdit(value))
                                                },
                                            ),
                                        ),
                                ),
                            )
                        }
                        add(
                            DropdownEntry(
                                items =
                                    if (folders.isEmpty()) {
                                        listOf(
                                            appMenuItem(
                                                text = defaultFolderName,
                                                icon = MiuixIcons.Symbol.Folder.vector,
                                                summary = stringResource(Res.string.add_to_default_favorite_folder),
                                                onClick = {
                                                    container.database.favorites.createFolder(defaultFolderName)
                                                    container.database.favorites.addAt(
                                                        value.toFavoriteItem(
                                                            defaultFolderName,
                                                            container.contentLocalization.authorNamespaces(),
                                                        ),
                                                        appSettings.newFavoriteAddTo,
                                                    )
                                                    message = addedToDefaultFolderMessage
                                                    if (appSettings.autoCloseFavoritePanel) showFavoriteFolders = false
                                                },
                                            ),
                                        )
                                    } else {
                                        folders.map { folder ->
                                            val selected = folder.name in containingFolders
                                            val added = stringResource(Res.string.added_to_folder, folder.name)
                                            val removed = stringResource(Res.string.removed_from_folder, folder.name)
                                            appMenuItem(
                                                text = folder.name,
                                                icon = MiuixIcons.Symbol.Folder.vector,
                                                summary = stringResource(Res.string.count_comics, folder.itemCount),
                                                selected = selected,
                                                onClick = {
                                                    if (selected) {
                                                        container.database.favorites.remove(
                                                            folder.name,
                                                            value.comicId,
                                                            value.sourceKey,
                                                        )
                                                        message = removed
                                                    } else {
                                                        container.database.favorites.addAt(
                                                            value.toFavoriteItem(
                                                                folder.name,
                                                                container.contentLocalization.authorNamespaces(),
                                                            ),
                                                            appSettings.newFavoriteAddTo,
                                                        )
                                                        message = added
                                                    }
                                                    if (appSettings.autoCloseFavoritePanel) showFavoriteFolders = false
                                                },
                                            )
                                        }
                                    },
                            ),
                        )
                    },
                show = showFavoriteFolders,
                onDismiss = { showFavoriteFolders = false },
                collapseOnSelection = false,
            )
        }
    }

    pendingCollectionDownload?.let { chapterIds ->
        CollectionDownloadDialog(container, comic.id, chapterIds) { pendingCollectionDownload = null }
    }

    fun enqueueChapters(value: ComicDetails, chapterIds: List<String>) {
        if (isCollection) {
            if (chapterIds.isNotEmpty()) pendingCollectionDownload = chapterIds
        } else {
            container.downloadManager.enqueue(value, chapterIds)
            message = addedToDownloadQueueMessage
        }
    }

    AppOverlayPresence(show = showChapterOrderEditor) { visible ->
        details?.let { value ->
            ChapterOrderEditor(
                sourceGroups = value.chapters?.groups.orEmpty(),
                initialPreference = appSettings.chapterOrderFor(value.comicId, value.sourceKey),
                initialGroupIndex = chapterOrderEditorGroup,
                show = visible,
                onDismissRequest = { showChapterOrderEditor = false },
                onSave = { preference ->
                    container.settingsStore.update { it.withChapterOrder(value.comicId, value.sourceKey, preference) }
                },
            )
        }
    }

    val detailsHistory =
        details?.let { value ->
            histories.firstOrNull { item ->
                item.comicId == value.comicId && item.sourceKey == value.sourceKey
            }
        }
    val openReader: () -> Unit = {
        details?.let { value ->
            val start =
                if (isCollection) {
                    collectionReadingStart(value.chapters?.all.orEmpty(), detailsHistory)
                } else {
                    chapterReadingStart(
                        value.chapters?.groups.orEmpty(),
                        appSettings.chapterOrderFor(value.comicId, value.sourceKey),
                        detailsHistory,
                    )
                }
            if (start.unavailableHistory) {
                message = unavailableChapterMessage
            } else {
                navigate(
                    AppRoute.Reader(
                        value,
                        start.chapterId.orEmpty(),
                        start.pageIndex,
                        showEntryLoadingHero = true,
                    ),
                )
            }
        }
    }
    // Comics saved or read on purpose (favorites, history, local) are never gated.
    val blockedTagRule =
        details
            ?.takeIf { value ->
                !tagGateBypassed && !isCollection && value.sourceKey != "local" && detailsHistory == null
            }?.takeIf { value ->
                container.database.favorites
                    .foldersContaining(value.comicId, value.sourceKey)
                    .isEmpty()
            }?.blockedTagRule(appSettings.blockedTags)
    val scrolledPastOverview by remember { derivedStateOf { detailsListState.firstVisibleItemIndex > 0 } }
    val readLabel =
        stringResource(if (detailsHistory == null) Res.string.start_reading else Res.string.continue_reading)
    PageScaffold(
        isContentScrolled = detailsListState.canScrollBackward,
        title =
            when {
                selectingChapters -> stringResource(Res.string.selected_c_chapters, selectedChapterIds.size)
                scrolledPastOverview -> details?.title.orEmpty()
                else -> ""
            },
        onBack = {
            if (selectingChapters) {
                exitChapterSelection()
            } else {
                onBack()
            }
        },
        navigation = if (selectingChapters) TopBarNavigation.Close else TopBarNavigation.Back,
        actions = {
            if (selectingChapters) {
                IconButton(
                    onClick = {
                        selectedChapterIds =
                            details
                                ?.chapters
                                ?.all
                                .orEmpty()
                                .map { it.id }
                                .toSet()
                    },
                ) {
                    Icon(MiuixIcons.Symbol.SelectAll.vector, contentDescription = stringResource(Res.string.select_all))
                }
                IconButton(
                    enabled = selectedChapterIds.isNotEmpty(),
                    onClick = {
                        val value = details ?: return@IconButton
                        val chapterIds =
                            if (isCollection) {
                                value.chapters
                                    ?.all
                                    .orEmpty()
                                    .filter { it.id in selectedChapterIds }
                                    .map { it.id }
                            } else {
                                orderedDownloadChapterIds(
                                    value.chapters?.groups.orEmpty(),
                                    appSettings.chapterOrderFor(value.comicId, value.sourceKey),
                                    selectedChapterIds,
                                )
                            }
                        if (chapterIds.isNotEmpty()) {
                            enqueueChapters(value, chapterIds)
                        }
                        selectedChapterIds = emptySet()
                        selectingChapters = false
                    },
                ) {
                    Icon(
                        MiuixIcons.Symbol.Download.vector,
                        contentDescription = stringResource(Res.string.download_selected),
                    )
                }
            } else {
                details?.let { value ->
                    AppTopBarActions(
                        actions =
                            listOf(
                                appMenuItem(
                                    text = stringResource(Res.string.share),
                                    icon = MiuixIcons.Symbol.Share.vector,
                                    onClick = {
                                        container.platformServices.shareText(
                                            value.url ?: "${value.title}\n${value.comicId}",
                                        )
                                    },
                                ),
                            ),
                        menuEntries =
                            listOf(
                                DropdownEntry(
                                    items =
                                        if (isCollection) {
                                            emptyList()
                                        } else {
                                            listOf(
                                                appMenuItem(
                                                    text = stringResource(Res.string.collection_add_to),
                                                    icon = MiuixIcons.Symbol.Layers.vector,
                                                    onClick = { addingToCollection = true },
                                                ),
                                                appMenuItem(
                                                    text = stringResource(Res.string.same_work_title),
                                                    icon = MiuixIcons.Symbol.Link.vector,
                                                    onClick = {
                                                        relatedSources.open(
                                                            appSettings.sameWorkLinksFor(value.key).isNotEmpty(),
                                                        )
                                                    },
                                                ),
                                            )
                                        },
                                ),
                                DropdownEntry(
                                    items =
                                        buildList {
                                            value.url?.let { url ->
                                                add(
                                                    appMenuItem(
                                                        text = stringResource(Res.string.open_in_browser),
                                                        icon = MiuixIcons.Symbol.Link.vector,
                                                        onClick = { container.platformServices.openUrl(url) },
                                                    ),
                                                )
                                                add(
                                                    appMenuItem(
                                                        text = stringResource(Res.string.copy_url),
                                                        icon = MiuixIcons.Symbol.Copy.vector,
                                                        onClick = {
                                                            scope.launch {
                                                                container.platformServices.writeClipboardText(url)
                                                            }
                                                            message = copiedMessage
                                                        },
                                                    ),
                                                )
                                            }
                                            add(
                                                appMenuItem(
                                                    text = stringResource(Res.string.copy_title),
                                                    icon = MiuixIcons.Symbol.Copy.vector,
                                                    onClick = {
                                                        scope.launch {
                                                            container.platformServices.writeClipboardText(value.title)
                                                        }
                                                        message = copiedMessage
                                                    },
                                                ),
                                            )
                                        },
                                ),
                            ),
                    )
                }
            }
        },
        // The read button scrolls away with the overview; this keeps the page's main action in reach.
        bottomBar = {
            AnimatedVisibility(
                visible = details != null && scrolledPastOverview && !selectingChapters,
                enter = slideInVertically { height -> height } + fadeIn(),
                exit = slideOutVertically { height -> height } + fadeOut(),
            ) {
                ComicFloatingReadButton(label = readLabel, onClick = openReader)
            }
        },
    ) { padding ->
        if (error == null) {
            ComicDetailsAmbient(
                cover = details?.cover ?: comic.cover,
                sourceKey = comic.sourceKey,
                listState = detailsListState,
                height = padding.calculateTopPadding() + COMIC_DETAILS_AMBIENT_HEIGHT,
            )
        }
        when {
            error != null -> {
                ComicDetailsList(
                    state = detailsListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = padding,
                ) {
                    item(key = "details-error") {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(Res.string.failed_to_load_details))
                                Text(error.orEmpty(), style = MiuixTheme.textStyles.body2)
                                AppInlineAction(
                                    text = stringResource(Res.string.retry),
                                    tone = AppActionTone.Primary,
                                    onClick = { detailRequestRevision++ },
                                )
                            }
                        }
                    }
                    if (!isCollection) {
                        item(key = "details-extras") {
                            ComicExtrasCard(
                                container = container,
                                current =
                                    comic.toReference(
                                        sources.firstOrNull { it.key == comic.sourceKey }?.name.orEmpty(),
                                    ),
                                navigate = navigate,
                            )
                        }
                    } else {
                        item {
                            AppInlineAction(
                                text = stringResource(Res.string.collections_title),
                                onClick = { navigate(AppRoute.Collections) },
                            )
                        }
                    }
                }
            }

            blockedTagRule != null -> {
                BlockedTagGate(
                    title = details?.title?.takeIf(String::isNotBlank) ?: comic.title,
                    rule = blockedTagRule,
                    onProceed = { tagGateBypassed = true },
                    modifier = Modifier.padding(padding),
                )
            }

            details == null -> {
                val source = sources.firstOrNull { value -> value.key == comic.sourceKey }
                ComicDetailsSkeleton(
                    modifier = Modifier.padding(padding),
                    header = {
                        ComicDetailsHero(
                            key = comic.key,
                            title = comic.title,
                            cover = comic.cover,
                            sourceKey = comic.sourceKey,
                            sourceName = source?.name ?: comic.sourceKey,
                            author = comic.firstAuthor(container.contentLocalization.authorNamespaces()),
                            subtitle = comic.subtitle,
                            stats = "",
                            onCoverClick = null,
                            onCopyTitle = {
                                scope.launch { container.platformServices.writeClipboardText(comic.title) }
                                message = copiedMessage
                            },
                        )
                    },
                )
            }

            else -> {
                val value = details!!
                val source = sources.firstOrNull { it.key == value.sourceKey }
                val reference = value.toReference(source?.name.orEmpty())
                val hasOrganizedRows =
                    !isCollection &&
                        (
                            appSettings.sameWorkLinksFor(reference.key).isNotEmpty() ||
                                appSettings.collectionsContaining(reference.key).isNotEmpty()
                        )
                val hasExtraSection = if (isCollection) collection != null else hasOrganizedRows
                if (!isCollection) {
                    RelatedSourcesOverlays(container, reference, relatedSources, navigate)
                    if (addingToCollection) {
                        AddToCollectionDialog(container, reference) { addingToCollection = false }
                    }
                }
                val readerSettings = appSettings.effectiveReaderSettings(value.comicId, value.sourceKey)
                val history = detailsHistory
                val naturalChapters = value.chapters?.all.orEmpty()
                val containingFolders =
                    container.database.favorites
                        .foldersContaining(value.comicId, value.sourceKey)
                        .toSet()
                val queuedForLater =
                    readLater.any { item ->
                        item.comicId == value.comicId && item.sourceKey == value.sourceKey
                    }
                val chapterGroups = value.chapters?.groups.orEmpty()
                val allChapters = value.chapters?.all.orEmpty()
                val chapterOrder = appSettings.chapterOrderFor(value.comicId, value.sourceKey)
                val displayChapterGroups =
                    remember(chapterGroups, chapterOrder, readerSettings.reverseChapterOrder) {
                        (
                            if (isCollection) {
                                chapterGroups
                            } else {
                                resolveChapterGroups(
                                    chapterGroups,
                                    chapterOrder,
                                    readerSettings.reverseChapterOrder,
                                )
                            }
                        ).map { it.chapters }
                    }
                val chapterGroupPagerState = rememberPagerState(pageCount = displayChapterGroups::size)
                val defaultChapterGroupTitle = stringResource(Res.string.default)
                val chapterGroupTitles =
                    chapterGroups.map { group -> group.title.ifBlank { defaultChapterGroupTitle } }
                val showChapterGroupTabs = chapterGroups.size > 1
                val chapterGroupIndex =
                    chapterGroupPagerState.currentPage.coerceIn(0, displayChapterGroups.lastIndex.coerceAtLeast(0))
                var visibleChapterCount by
                    remember(comic.key, chapterGroupIndex) {
                        mutableIntStateOf(CHAPTER_PAGE_SIZE)
                    }
                val chapters = displayChapterGroups.getOrNull(chapterGroupIndex).orEmpty()
                val visibleChapters = chapters.take(visibleChapterCount)
                val quickFolder =
                    appSettings.quickFavorite
                        ?: folders.firstOrNull()?.name
                        ?: defaultFolderName
                val addedToQuickFolderMessage = stringResource(Res.string.added_to_folder, quickFolder)
                val removedFromQuickFolderMessage = stringResource(Res.string.removed_from_folder, quickFolder)
                val toggleQuickFavorite = {
                    if (quickFolder !in folders.map { folder -> folder.name }) {
                        container.database.favorites.createFolder(quickFolder)
                    }
                    if (quickFolder in containingFolders) {
                        container.database.favorites.remove(
                            quickFolder,
                            value.comicId,
                            value.sourceKey,
                        )
                        message = removedFromQuickFolderMessage
                    } else {
                        container.database.favorites.addAt(
                            value.toFavoriteItem(
                                quickFolder,
                                container.contentLocalization.authorNamespaces(),
                            ),
                            appSettings.newFavoriteAddTo,
                        )
                        message = addedToQuickFolderMessage
                    }
                }
                val detailActions =
                    buildList {
                        add(
                            ComicDetailAction(
                                key = "favorites",
                                icon = VeneraIcons.Favorites.forState(containingFolders.isNotEmpty()),
                                label = stringResource(Res.string.favorites),
                                selected = containingFolders.isNotEmpty(),
                                onClick = {
                                    if (folders.size > 1) showFavoriteFolders = true else toggleQuickFavorite()
                                },
                                onLongPress = { showFavoriteFolders = true },
                                popup = favoriteFolderMenu,
                            ),
                        )
                        add(
                            ComicDetailAction(
                                key = "download",
                                icon = MiuixIcons.Symbol.Download.vector,
                                label = stringResource(Res.string.download),
                                enabled = !isCollection || allChapters.isNotEmpty(),
                                onClick = {
                                    if (allChapters.isEmpty()) {
                                        if (!isCollection) enqueueChapters(value, listOf(""))
                                    } else {
                                        selectingChapters = true
                                        selectedChapterIds = emptySet()
                                        scope.launch {
                                            detailsListState.animateScrollToItem(
                                                comicDetailsChapterHeaderIndex(
                                                    hasDescription = value.description.isNotBlank(),
                                                    hasTags = value.tags.isNotEmpty(),
                                                    hasMetadata =
                                                        value.uploader != null ||
                                                            value.updateTime != null || value.uploadTime != null,
                                                    hasThumbnails = thumbnails.isNotEmpty(),
                                                    hasMoreThumbnails = thumbnailNext != null,
                                                    archiveCount = if (isCollection) 0 else archives.size,
                                                    extraSectionCount = if (hasExtraSection) 1 else 0,
                                                ),
                                            )
                                        }
                                    }
                                },
                            ),
                        )
                        add(
                            ComicDetailAction(
                                key = "read-later",
                                icon = VeneraIcons.ReadLater.forState(queuedForLater),
                                label = stringResource(Res.string.read_later),
                                selected = queuedForLater,
                                onClick = {
                                    if (queuedForLater) {
                                        container.database.readLater.remove(value.comicId, value.sourceKey)
                                    } else {
                                        container.database.readLater.put(
                                            ReadLaterItem(
                                                comicId = value.comicId,
                                                sourceKey = value.sourceKey,
                                                title = value.title,
                                                subtitle = value.subtitle,
                                                cover = value.cover,
                                                addedAt = now(),
                                            ),
                                        )
                                    }
                                },
                            ),
                        )
                        if (source?.hasComments == true || value.comments.isNotEmpty()) {
                            add(
                                ComicDetailAction(
                                    key = "comments",
                                    icon = VeneraIcons.Comments,
                                    label =
                                        value.commentCount?.let { count ->
                                            stringResource(Res.string.comments_count, count)
                                        } ?: stringResource(Res.string.comments),
                                    onClick = { navigate(AppRoute.Comments(value)) },
                                ),
                            )
                        }
                        if (source?.hasComicLike == true) {
                            add(
                                ComicDetailAction(
                                    key = "like",
                                    icon = MiuixIcons.Symbol.Starred.vector,
                                    label =
                                        localizedString(if (value.isLiked == true) "Unlike" else "Like") +
                                            value.likesCount?.let { count -> " $count" }.orEmpty(),
                                    selected = value.isLiked == true,
                                    onClick = {
                                        scope.launch {
                                            val liking = value.isLiked != true
                                            when (
                                                val result =
                                                    container.sourceService.likeComic(
                                                        value.sourceKey,
                                                        value.comicId,
                                                        liking,
                                                    )
                                            ) {
                                                is AppResult.Success -> {
                                                    details =
                                                        value.copy(
                                                            isLiked = liking,
                                                            likesCount =
                                                                value.likesCount?.let { count ->
                                                                    (count + if (liking) 1 else -1)
                                                                        .coerceAtLeast(0)
                                                                },
                                                        )
                                                }

                                                is AppResult.Failure -> {
                                                    message = result.message
                                                }
                                            }
                                        }
                                    },
                                ),
                            )
                        }
                        if (source?.hasStarRating == true) {
                            add(
                                ComicDetailAction(
                                    key = "rating",
                                    icon = MiuixIcons.Symbol.Promotions.vector,
                                    label = stringResource(Res.string.rate_rating, (value.stars ?: "-")),
                                    onClick = {
                                        scope.launch {
                                            val rating = ((value.stars?.toInt() ?: 0) % 5) + 1
                                            when (
                                                val result =
                                                    container.sourceService.rateComic(
                                                        value.sourceKey,
                                                        value.comicId,
                                                        rating,
                                                    )
                                            ) {
                                                is AppResult.Success -> details = value.copy(stars = rating.toDouble())
                                                is AppResult.Failure -> message = result.message
                                            }
                                        }
                                    },
                                ),
                            )
                        }
                    }
                LaunchedEffect(detailsListState, value.key, chapterGroupIndex, chapters.size) {
                    snapshotFlow {
                        val layoutInfo = detailsListState.layoutInfo
                        val chapterItem =
                            layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                item.key == chapterContentKey(value.key)
                            }
                        val preloadDistance =
                            (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset) / 2
                        val nearChapterEnd =
                            chapterItem != null &&
                                chapterItem.offset + chapterItem.size <=
                                layoutInfo.viewportEndOffset + preloadDistance
                        nearChapterEnd to visibleChapterCount
                    }.collect { (nearChapterEnd, currentCount) ->
                        if (nearChapterEnd && currentCount < chapters.size) {
                            visibleChapterCount =
                                (currentCount + CHAPTER_PAGE_SIZE).coerceAtMost(chapters.size)
                        }
                    }
                }
                ComicDetailsList(
                    state = detailsListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding =
                        PaddingValues(
                            top = padding.calculateTopPadding(),
                            bottom = COMIC_DETAILS_FLOATING_ACTION_CLEARANCE,
                        ),
                ) {
                    item(key = "details-overview") {
                        ComicDetailsOverview(
                            key = value.key,
                            title = value.title,
                            cover = value.cover,
                            sourceKey = value.sourceKey,
                            sourceName =
                                if (isCollection) {
                                    stringResource(Res.string.collections_title)
                                } else {
                                    source?.name ?: value.sourceKey
                                },
                            author = value.firstAuthor(container.contentLocalization.authorNamespaces()),
                            subtitle = if (isCollection) "" else value.subtitle,
                            stats =
                                listOfNotNull(
                                    value.stars?.let { stars -> "★ ${stars.toString().removeSuffix(".0")}" },
                                    value.maxPage?.takeIf { it > 0 }?.let { pages -> "${pages}P" },
                                    value.likesCount?.let { likes -> "♥ $likes" },
                                ).joinToString(" · "),
                            onCoverClick = { navigate(AppRoute.ComicCover(value)) },
                            onCopyTitle = {
                                scope.launch { container.platformServices.writeClipboardText(value.title) }
                                message = copiedMessage
                            },
                            readAction = { actionModifier ->
                                val chapterTitle =
                                    history?.chapterId?.let { id ->
                                        naturalChapters.firstOrNull { chapter -> chapter.id == id }?.title
                                    }
                                        ?: history
                                            ?.chapterIndex
                                            ?.takeUnless { isCollection }
                                            ?.let(
                                                naturalChapters::getOrNull,
                                            )?.title
                                Button(
                                    onClick = openReader,
                                    enabled = !isCollection || allChapters.isNotEmpty(),
                                    modifier = actionModifier,
                                    minHeight = COMIC_DETAILS_READ_ACTION_HEIGHT,
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                ) {
                                    Icon(
                                        MiuixIcons.Symbol.Play.vector,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = MiuixTheme.colorScheme.onPrimary,
                                    )
                                    Text(
                                        text = readLabel,
                                        modifier = Modifier.padding(start = 6.dp),
                                        color = MiuixTheme.colorScheme.onPrimary,
                                        style = MiuixTheme.textStyles.button,
                                        maxLines = 1,
                                    )
                                    history?.let {
                                        Text(
                                            text =
                                                listOfNotNull(
                                                    chapterTitle,
                                                    stringResource(Res.string.page_page, it.pageIndex + 1),
                                                ).joinToString(" · "),
                                            modifier = Modifier.weight(1F, fill = false).padding(start = 8.dp),
                                            color = MiuixTheme.colorScheme.onPrimary.copy(alpha = 0.8F),
                                            style = MiuixTheme.textStyles.footnote1,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            },
                            secondaryActions = { ComicDetailActionToolbar(actions = detailActions) },
                        )
                    }
                    if (isCollection) {
                        collection?.let { definition ->
                            item(key = "collection-members") {
                                CollectionMembersSection(container, definition, value.collectionMemberStates, navigate)
                            }
                        }
                    }
                    if (value.description.isNotBlank()) {
                        item(key = "details-description") {
                            ComicDescriptionCard(description = value.description)
                        }
                    }
                    if (value.tags.isNotEmpty()) {
                        item(key = "comic-tags") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                value.tags.entries.forEach { (namespace, tags) ->
                                    ComicTagGroup(
                                        namespace =
                                            if (source?.enableTagsTranslate == true) {
                                                tagNamespaceTr(namespace.ifBlank { "Tags" })
                                            } else {
                                                namespace.ifBlank { stringResource(Res.string.tags_848eed) }
                                            },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        tags.forEach { tag ->
                                            val blockedMessage = stringResource(Res.string.tag_blocked, tag)
                                            BlockableTagChip(
                                                canBlock =
                                                    BlockedTags.matchedRule(listOf(tag), appSettings.blockedTags) ==
                                                        null,
                                                onBlock = {
                                                    tagGateBypassed = true
                                                    scope.launch {
                                                        container.settingsStore.update {
                                                            it.copy(blockedTags = (it.blockedTags + tag).distinct())
                                                        }
                                                    }
                                                    message = blockedMessage
                                                },
                                                label =
                                                    if (source?.enableTagsTranslate == true) {
                                                        tagTr(namespace, tag)
                                                    } else {
                                                        tag
                                                    },
                                                onClick = {
                                                    scope.launch {
                                                        when (
                                                            val result =
                                                                container.sourceService.clickTag(
                                                                    value.sourceKey,
                                                                    namespace,
                                                                    tag,
                                                                )
                                                        ) {
                                                            is AppResult.Success -> {
                                                                val target = result.value
                                                                if (target == null) {
                                                                    navigate(
                                                                        AppRoute.Search(
                                                                            value.sourceKey,
                                                                            "$namespace:$tag".trimStart(':'),
                                                                        ),
                                                                    )
                                                                } else {
                                                                    target.toAppRoute()?.let(navigate)
                                                                }
                                                            }

                                                            is AppResult.Failure -> {
                                                                message = result.message
                                                            }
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
                    if (hasOrganizedRows) {
                        item(key = "comic-organized") {
                            ComicOrganizedRows(container, reference, relatedSources, navigate)
                        }
                    }
                    if (value.uploader != null || value.updateTime != null || value.uploadTime != null) {
                        item {
                            val uploaderLabel = stringResource(Res.string.uploader)
                            val uploadedLabel = stringResource(Res.string.uploaded)
                            val updatedLabel = stringResource(Res.string.updated)
                            Text(
                                text =
                                    listOfNotNull(
                                        value.uploader?.let { "$uploaderLabel $it" },
                                        value.uploadTime?.let { "$uploadedLabel $it" },
                                        value.updateTime?.let { "$updatedLabel $it" },
                                    ).joinToString(" · "),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                style = MiuixTheme.textStyles.footnote1,
                            )
                        }
                    }
                    if (thumbnails.isNotEmpty()) {
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(
                                    thumbnails,
                                    key = { index, thumbnail -> "thumbnail:$index:$thumbnail" },
                                ) { index, thumbnail ->
                                    Card(
                                        modifier = Modifier.width(108.dp).height(152.dp),
                                        cornerRadius = 12.dp,
                                        onClick = {
                                            navigate(
                                                AppRoute.Reader(
                                                    value,
                                                    naturalChapters.firstOrNull()?.id.orEmpty(),
                                                    index,
                                                    showEntryLoadingHero = true,
                                                ),
                                            )
                                        },
                                        insideMargin = PaddingValues(0.dp),
                                    ) {
                                        AppImage(
                                            model = thumbnail,
                                            sourceKey = value.sourceKey,
                                            contentDescription = value.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    }
                                }
                            }
                        }
                        if (thumbnailNext != null) {
                            item {
                                AppInlineAction(
                                    text = stringResource(Res.string.load_more),
                                    onClick = {
                                        scope.launch {
                                            when (
                                                val result =
                                                    container.sourceService.loadThumbnails(
                                                        value.sourceKey,
                                                        value.comicId,
                                                        thumbnailNext,
                                                    )
                                            ) {
                                                is AppResult.Success -> {
                                                    thumbnails = (thumbnails + result.value.images).distinct()
                                                    thumbnailNext = result.value.next
                                                }

                                                is AppResult.Failure -> {
                                                    message = result.message
                                                }
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                    if (!isCollection && archives.isNotEmpty()) {
                        item {
                            SectionHeader(stringResource(Res.string.archives))
                        }
                        items(archives, key = ArchiveInfo::id) { archive ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                BasicComponent(
                                    title = archive.title,
                                    summary = archive.description,
                                    endActions = {
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    when (
                                                        val result =
                                                            container.sourceService.archiveDownloadUrl(
                                                                value.sourceKey,
                                                                value.comicId,
                                                                archive.id,
                                                            )
                                                    ) {
                                                        is AppResult.Success -> {
                                                            if (result.value.isBlank()) {
                                                                message =
                                                                    getString(
                                                                        Res.string.the_source_handled_the_download_request,
                                                                    )
                                                            } else {
                                                                runCatching {
                                                                    container.downloadManager.enqueueArchive(
                                                                        value,
                                                                        result.value,
                                                                    )
                                                                }.onSuccess {
                                                                    message =
                                                                        getString(Res.string.added_to_download_queue)
                                                                }.onFailure { error ->
                                                                    message =
                                                                        error.message
                                                                            ?: getString(
                                                                                Res.string.could_not_start_download,
                                                                            )
                                                                }
                                                            }
                                                        }

                                                        is AppResult.Failure -> {
                                                            message = result.message
                                                        }
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(
                                                MiuixIcons.Symbol.Download.vector,
                                                contentDescription = stringResource(Res.string.download),
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                    item(key = "chapter-header") {
                        SectionHeader(
                            title = stringResource(Res.string.chapters),
                            trailing = {
                                if (chapters.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            if (isCollection) {
                                                navigate(AppRoute.CollectionEdit(value.comicId))
                                            } else {
                                                chapterOrderEditorGroup = chapterGroupIndex
                                                showChapterOrderEditor = true
                                            }
                                        },
                                    ) {
                                        Icon(
                                            MiuixIcons.Symbol.Sort1.vector,
                                            contentDescription =
                                                stringResource(
                                                    if (isCollection) Res.string.collection_edit else Res.string.chapter_order_title,
                                                ),
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            selectingChapters = true
                                            selectedChapterIds = emptySet()
                                        },
                                    ) {
                                        Icon(
                                            MiuixIcons.Symbol.SelectAll.vector,
                                            contentDescription = stringResource(Res.string.multi_select),
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            },
                        )
                    }
                    if (showChapterGroupTabs) {
                        item {
                            CompositionLocalProvider(LocalVeneraPageBackdrop provides null) {
                                AppTabRow(
                                    tabs = chapterGroupTitles,
                                    selectedTabIndex = chapterGroupIndex,
                                    onTabSelected = { index ->
                                        scope.launch {
                                            chapterGroupPagerState.animateScrollToPage(index)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    if (allChapters.isEmpty() && isCollection) {
                        item { Text(stringResource(Res.string.collection_empty)) }
                    } else if (allChapters.isEmpty()) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                BasicComponent(
                                    title = stringResource(Res.string.single_chapter),
                                    summary = stringResource(Res.string.single_chapter_comic),
                                    endActions = {
                                        IconButton(
                                            onClick = {
                                                enqueueChapters(value, listOf(""))
                                            },
                                        ) {
                                            Icon(
                                                MiuixIcons.Symbol.Download.vector,
                                                contentDescription = stringResource(Res.string.download),
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    } else {
                        item(key = chapterContentKey(value.key)) {
                            val chapterGrid: @Composable (List<ComicChapter>) -> Unit = { gridChapters ->
                                ChapterGrid(
                                    chapters = gridChapters,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { chapter, chipModifier ->
                                    val selected = chapter.id in selectedChapterIds
                                    ComicChapterChip(
                                        title = chapter.title,
                                        selected = selected,
                                        current = chapter.id == history?.chapterId,
                                        isRead = chapter.id in history?.readChapterIds.orEmpty(),
                                        modifier = chipModifier,
                                        onClick = {
                                            if (selectingChapters) {
                                                selectedChapterIds =
                                                    if (selected) {
                                                        selectedChapterIds - chapter.id
                                                    } else {
                                                        selectedChapterIds + chapter.id
                                                    }
                                            } else {
                                                navigate(
                                                    AppRoute.Reader(
                                                        value,
                                                        chapter.id,
                                                        showEntryLoadingHero = true,
                                                    ),
                                                )
                                            }
                                        },
                                        onLongPress = {
                                            selectingChapters = true
                                            selectedChapterIds += chapter.id
                                        },
                                    )
                                }
                            }
                            if (displayChapterGroups.size > 1) {
                                HorizontalPager(
                                    state = chapterGroupPagerState,
                                    modifier = Modifier.fillMaxWidth(),
                                    key = { index -> chapterPageKey(value.key, index) },
                                    verticalAlignment = Alignment.Top,
                                ) { index ->
                                    chapterGrid(displayChapterGroups[index].take(visibleChapterCount))
                                }
                            } else {
                                chapterGrid(visibleChapters)
                            }
                        }
                    }
                    if (value.recommendations.isNotEmpty()) {
                        item {
                            SectionHeader(stringResource(Res.string.recommendations))
                        }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                itemsIndexed(
                                    value.recommendations,
                                    key = { index, recommendation ->
                                        "recommendation:$index:${recommendation.sourceKey}:${recommendation.id}"
                                    },
                                ) { _, recommendation ->
                                    ComicCard(
                                        comic = recommendation,
                                        onClick = { navigate(AppRoute.Details(recommendation)) },
                                        modifier = Modifier.width(comicCardCompactWidth(appSettings.comicTileScale)),
                                        scale = appSettings.comicTileScale,
                                    )
                                }
                            }
                        }
                    }
                    if (value.comments.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = stringResource(Res.string.comments),
                                onClick = { navigate(AppRoute.Comments(value)) },
                            )
                        }
                        items(value.comments) { comment ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                CommentBody(
                                    comment = comment,
                                    sourceKey = value.sourceKey,
                                    fontSize = appSettings.commentFontSize.sp,
                                    onOpenLink = { link ->
                                        scope.launch { handleContentLink(container, link, navigate) }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Equal cells keep a long chapter list scannable; a cell's title may wrap to two lines. */
@Composable
private fun ChapterGrid(
    chapters: List<ComicChapter>,
    modifier: Modifier = Modifier,
    itemContent: @Composable (ComicChapter, Modifier) -> Unit,
) {
    if (chapters.isEmpty()) return
    BoxWithConstraints(modifier = modifier) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1F)
        val columns =
            (
                (maxWidth.value + CHAPTER_ITEM_SPACING.value) /
                    (CHAPTER_ITEM_MIN_WIDTH.value * fontScale + CHAPTER_ITEM_SPACING.value)
            ).toInt()
                .coerceAtLeast(1)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(CHAPTER_ITEM_SPACING),
        ) {
            chapters.chunked(columns).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(CHAPTER_ITEM_SPACING),
                ) {
                    row.forEach { chapter ->
                        key(chapter.id) {
                            itemContent(chapter, Modifier.weight(1F).fillMaxHeight())
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1F)) }
                }
            }
        }
    }
}

@Composable
private fun ComicChapterChip(
    title: String,
    selected: Boolean,
    isRead: Boolean,
    modifier: Modifier = Modifier,
    current: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val contentColor =
        when {
            selected -> MiuixTheme.colorScheme.onPrimary
            current -> MiuixTheme.colorScheme.primary
            isRead -> MiuixTheme.colorScheme.onSurfaceVariantSummary
            else -> MiuixTheme.colorScheme.onSurface
        }
    Card(
        modifier = modifier.heightIn(min = 44.dp).semantics { this.selected = selected },
        cornerRadius = 12.dp,
        insideMargin =
            PaddingValues(
                horizontal = CHAPTER_ITEM_HORIZONTAL_PADDING,
                vertical = 10.dp,
            ),
        colors =
            CardDefaults.defaultColors(
                color =
                    if (selected) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.surfaceContainer
                    },
                contentColor = contentColor,
            ),
        onClick = onClick,
        onLongPress = onLongPress,
        showIndication = true,
    ) {
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth(),
            color = contentColor,
            style = MiuixTheme.textStyles.body2,
            fontWeight = if (current) FontWeight.Medium else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal data class ComicDetailAction(
    val key: String,
    val icon: ImageVector,
    val label: String,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val tint: Color? = null,
    val onClick: () -> Unit,
    val onLongPress: (() -> Unit)? = null,
    val popup: (@Composable () -> Unit)? = null,
)

@Composable
internal fun ComicDetailsList(
    state: LazyListState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    content: LazyListScope.() -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val horizontalContentPadding =
            maxOf(16.dp, (maxWidth - COMIC_DETAILS_CONTENT_MAX_WIDTH) / 2F)
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = horizontalContentPadding,
                    top = contentPadding.calculateTopPadding() + 16.dp,
                    end = horizontalContentPadding,
                    bottom = contentPadding.calculateBottomPadding() + 16.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** Keeps local and source details on the same readable, responsive content grid. */
@Composable
internal fun ComicDetailsHeaderLayout(
    modifier: Modifier = Modifier,
    cover: @Composable (expanded: Boolean) -> Unit,
    metadata: @Composable () -> Unit,
    actions: (@Composable (expanded: Boolean) -> Unit)? = null,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val expanded = maxWidth >= COMIC_DETAILS_EXPANDED_MIN_WIDTH
        Column(
            modifier =
                Modifier
                    .widthIn(
                        max = COMIC_DETAILS_CONTENT_MAX_WIDTH,
                    ).fillMaxWidth()
                    .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(if (expanded) 24.dp else 16.dp)) {
                cover(expanded)
                Column(
                    modifier =
                        Modifier.weight(1F).heightIn(
                            min = if (expanded) COMIC_DETAILS_EXPANDED_COVER_HEIGHT else 0.dp,
                        ),
                    verticalArrangement = if (expanded) Arrangement.SpaceBetween else Arrangement.Top,
                ) {
                    metadata()
                    if (expanded && actions != null) {
                        Box(modifier = Modifier.padding(top = 16.dp)) { actions(true) }
                    }
                }
            }
            if (!expanded && actions != null) actions(false)
        }
    }
}

@Composable
private fun ComicDetailsOverview(
    key: ComicKey,
    title: String,
    cover: String,
    sourceKey: String,
    sourceName: String,
    author: String?,
    subtitle: String,
    stats: String,
    onCoverClick: () -> Unit,
    onCopyTitle: () -> Unit,
    readAction: @Composable (Modifier) -> Unit,
    secondaryActions: @Composable () -> Unit,
) {
    ComicDetailsHero(
        key = key,
        title = title,
        cover = cover,
        sourceKey = sourceKey,
        sourceName = sourceName,
        author = author,
        subtitle = subtitle,
        stats = stats,
        onCoverClick = onCoverClick,
        onCopyTitle = onCopyTitle,
        modifier = Modifier.fillMaxWidth(),
        actions = { expanded ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                readAction(
                    if (expanded) Modifier.width(COMIC_DETAILS_READ_ACTION_WIDTH) else Modifier.fillMaxWidth(),
                )
                secondaryActions()
            }
        },
    )
}

/** Stands in for the page's menu when details failed to load, so links stay reachable. */
@Composable
internal fun ComicExtrasCard(
    container: AppContainer,
    current: ComicReference,
    navigate: (AppRoute) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        AddToCollectionAction(container, current)
        RelatedSourcesSection(container, current, navigate)
    }
}

/** The cover's color bleeds softly into the top of the page and scrolls away with it. */
@Composable
private fun ComicDetailsAmbient(
    cover: String,
    sourceKey: String,
    listState: LazyListState,
    height: Dp,
) {
    val surface = MiuixTheme.colorScheme.surface
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(height)
                .graphicsLayer {
                    val atTop = listState.firstVisibleItemIndex == 0
                    translationY = if (atTop) -listState.firstVisibleItemScrollOffset.toFloat() else 0F
                    alpha = if (atTop) 1F else 0F
                }.clipToBounds(),
    ) {
        AppImage(
            model = cover,
            sourceKey = sourceKey,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().blur(64.dp).graphicsLayer { alpha = 0.5F },
            contentScale = ContentScale.Crop,
            showLoadingPlaceholder = false,
        )
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0F to surface.copy(alpha = 0.2F),
                            0.6F to surface.copy(alpha = 0.65F),
                            1F to surface,
                        ),
                    ),
        )
    }
}

@Composable
private fun ComicFloatingReadButton(
    label: String,
    onClick: () -> Unit,
) {
    val backdrop = LocalVeneraPageBackdrop.current
    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5F
    val shape = remember { GlassShape(CornerSize(50), CornerSize(50), CornerSize(50), CornerSize(50)) }
    val pill = RoundedCornerShape(50)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(bottom = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .glassPanel(
                        backdrop = backdrop,
                        shape = shape,
                        material = GlassMaterials.puredThinGlass(dark),
                        stroke = GlassEdgeStrokes.forTheme(dark),
                        shadow = GlassShadows.Float,
                        shading = false,
                        fallback = Modifier.clip(pill).background(MiuixTheme.colorScheme.surfaceContainerHigh),
                    ).clip(pill)
                    .clickable(role = Role.Button, onClick = onClick)
                    .padding(start = 18.dp, end = 22.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                MiuixIcons.Symbol.Play.vector,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MiuixTheme.colorScheme.primary,
            )
            Text(
                text = label,
                color = MiuixTheme.colorScheme.primary,
                style = MiuixTheme.textStyles.button,
            )
        }
    }
}

/** A quiet row of equal actions; labels and large system fonts determine the column count. */
@Composable
internal fun ComicDetailActionToolbar(actions: List<ComicDetailAction>) {
    if (actions.isEmpty()) return
    val labelStyle = MiuixTheme.textStyles.footnote1.copy(fontSize = 12.sp, lineHeight = 16.sp)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val minimumCellWidth =
        with(density) {
            val labelWidth =
                actions
                    .maxOf {
                        textMeasurer
                            .measure(
                                it.label,
                                labelStyle,
                                softWrap = false,
                            ).size.width
                    }.toDp()
            (labelWidth + 8.dp).coerceIn(64.dp * fontScale, 112.dp * fontScale)
        }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val capacity = (maxWidth / minimumCellWidth).toInt().coerceIn(1, minOf(6, actions.size))
        val rowCount = (actions.size + capacity - 1) / capacity
        val columns = (actions.size + rowCount - 1) / rowCount
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            actions.chunked(columns).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    row.forEach { action ->
                        key(action.key) {
                            ComicDetailActionButton(action, Modifier.weight(1F).fillMaxHeight())
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1F)) }
                }
            }
        }
    }
}

@Composable
private fun ComicDetailActionButton(action: ComicDetailAction, modifier: Modifier = Modifier) {
    val contentColor =
        when {
            !action.enabled -> MiuixTheme.colorScheme.onSurface.copy(alpha = 0.38F)
            action.tint != null -> action.tint
            action.selected -> MiuixTheme.colorScheme.primary
            else -> MiuixTheme.colorScheme.onSurface
        }
    Box(modifier = modifier, propagateMinConstraints = true) {
        Card(
            modifier =
                Modifier.fillMaxWidth().heightIn(min = 64.dp).semantics {
                    role = Role.Button
                    selected = action.selected
                    if (!action.enabled) disabled()
                },
            cornerRadius = 10.dp,
            insideMargin = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            colors =
                CardDefaults.defaultColors(
                    color = Color.Transparent,
                    contentColor = contentColor,
                ),
            showIndication = true,
            onClick = action.onClick.takeIf { action.enabled },
            onLongPress = action.onLongPress.takeIf { action.enabled },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Icon(action.icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = contentColor)
                Text(
                    action.label,
                    color = contentColor,
                    style = MiuixTheme.textStyles.footnote1.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    textAlign = TextAlign.Center,
                )
            }
        }
        action.popup?.invoke()
    }
}

@Composable
internal fun ComicDescriptionCard(description: String) {
    var expanded by remember(description) { mutableStateOf(false) }
    var truncated by remember(description) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = description,
            modifier = Modifier.fillMaxWidth(),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = {
                if (!expanded) {
                    truncated = it.hasVisualOverflow
                }
            },
        )
        if (expanded || truncated) {
            Text(
                text = stringResource(if (expanded) Res.string.collapse else Res.string.expand_description),
                modifier =
                    Modifier
                        .align(Alignment.End)
                        .clickable(role = Role.Button) { expanded = !expanded }
                        .padding(vertical = 6.dp),
                color = MiuixTheme.colorScheme.primary,
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

private fun chapterContentKey(comicKey: ComicKey): String =
    "chapters:${comicKey.sourceKey}:${comicKey.id}"

private fun chapterPageKey(
    comicKey: ComicKey,
    chapterGroupIndex: Int,
): String = "${chapterContentKey(comicKey)}:$chapterGroupIndex"

@Composable
private fun ComicDetailsHero(
    key: ComicKey,
    title: String,
    cover: String,
    sourceKey: String,
    sourceName: String,
    author: String?,
    subtitle: String,
    stats: String,
    onCoverClick: (() -> Unit)?,
    onCopyTitle: () -> Unit,
    modifier: Modifier = Modifier,
    actions: (@Composable (expanded: Boolean) -> Unit)? = null,
) {
    val coverContentScale = sharedComicCoverContentScale(ContentScale.Crop)
    ComicDetailsHeaderLayout(
        modifier = modifier,
        cover = { expanded ->
            val coverWidth = if (expanded) COMIC_DETAILS_EXPANDED_COVER_WIDTH else 112.dp
            val coverHeight = if (expanded) COMIC_DETAILS_EXPANDED_COVER_HEIGHT else 160.dp
            val coverShape = RoundedCornerShape(14.dp)
            Card(
                modifier =
                    Modifier
                        .width(coverWidth)
                        .height(coverHeight)
                        .dropShadow(
                            shape = coverShape,
                            shadow =
                                Shadow(
                                    radius = 18.dp,
                                    color = Color.Black,
                                    alpha = 0.2F,
                                    offset = DpOffset(0.dp, 6.dp),
                                ),
                        ),
                cornerRadius = 14.dp,
                onClick = onCoverClick,
                insideMargin = PaddingValues(0.dp),
            ) {
                AppImage(
                    model = cover,
                    sourceKey = sourceKey,
                    contentDescription = title,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .sharedComicCoverElement(comicCoverSharedKey(key)),
                    contentScale = coverContentScale,
                )
            }
        },
        metadata = {
            Column(
                modifier = Modifier.padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    modifier =
                        Modifier
                            .sharedComicElement(comicTitleSharedKey(key))
                            .pointerInput(title) {
                                detectTapGestures(onLongPress = { onCopyTitle() })
                            },
                    fontWeight = FontWeight.SemiBold,
                    style = MiuixTheme.textStyles.title4,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                val byline =
                    listOf(author.orEmpty(), subtitle)
                        .filter(String::isNotBlank)
                        .distinct()
                        .joinToString(" · ")
                if (byline.isNotBlank()) {
                    Text(
                        text = byline,
                        style = MiuixTheme.textStyles.body2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = listOf(sourceName, stats).filter(String::isNotBlank).joinToString(" · "),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote1,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        actions = actions,
    )
}

private fun Comic.firstAuthor(authorNamespaces: Set<String>): String? =
    tags.firstNotNullOfOrNull { tag ->
        val separator = tag.indexOf(':')
        if (separator <= 0 || tag.substring(0, separator).lowercase() !in authorNamespaces) {
            null
        } else {
            tag.substring(separator + 1).trim().takeIf(String::isNotEmpty)
        }
    }

@Composable
private fun ReaderActionButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    tint: Color? = null,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    popup: (@Composable () -> Unit)? = null,
) {
    val colors =
        if (selected) {
            ButtonDefaults.buttonColorsPrimary()
        } else {
            ButtonDefaults.buttonColors(
                contentColor = tint ?: MiuixTheme.colorScheme.onSecondaryVariant,
            )
        }
    val actionContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = colors.contentColor)
            Text(
                text = label,
                color = colors.contentColor,
                style = MiuixTheme.textStyles.footnote1,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val actionModifier = modifier.widthIn(min = 56.dp, max = 112.dp).semantics { this.selected = selected }
    Box(modifier = actionModifier) {
        if (onLongPress == null) {
            Button(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                colors = colors,
                minWidth = 0.dp,
                insideMargin = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            ) {
                actionContent()
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
                cornerRadius = ButtonDefaults.CornerRadius,
                insideMargin = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                colors = CardDefaults.defaultColors(colors.color, colors.contentColor),
                showIndication = true,
                onClick = onClick,
                onLongPress = onLongPress,
            ) {
                actionContent()
            }
        }
        popup?.invoke()
    }
}

@Composable
internal fun ComicTagGroup(namespace: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val fontScale = LocalDensity.current.fontScale
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = namespace,
            modifier = Modifier.width(44.dp * fontScale.coerceAtMost(1.5F)).padding(top = 8.dp),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.footnote1,
        )
        FlowRow(
            modifier = Modifier.weight(1F),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = { content() },
        )
    }
}

@Composable
internal fun ComicTagChip(
    label: String,
    containerColor: Color = MiuixTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MiuixTheme.colorScheme.onSurface,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Card(
        modifier =
            Modifier.heightIn(min = 32.dp).semantics {
                role = Role.Button
                this.selected = selected
            },
        cornerRadius = 16.dp,
        colors = CardDefaults.defaultColors(color = containerColor, contentColor = contentColor),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        onClick = onClick,
        onLongPress = onLongClick,
        showIndication = true,
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MiuixTheme.textStyles.footnote1,
        )
    }
}

@Composable
internal fun BoxScope.ReaderControlOverlays(
    visible: Boolean,
    title: String,
    backdrop: LayerBackdrop?,
    currentPage: Int,
    pageCount: Int,
    rightToLeft: Boolean,
    actions: List<ReaderToolbarAction>,
    canOpenComments: Boolean,
    canOpenSettings: Boolean,
    canOpenPreviousChapter: Boolean,
    canOpenNextChapter: Boolean,
    onBack: () -> Unit,
    onPageSelected: (Int) -> Unit,
    onPagePicker: () -> Unit,
    onComments: () -> Unit,
    onSettings: () -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    visibilityTransition: Transition<Boolean> = updateTransition(visible, label = "readerControls"),
) {
    val pagePickerLabel = stringResource(Res.string.page)
    val lastPage = (pageCount - 1).coerceAtLeast(0)
    val displayedPage = readerSliderPosition(currentPage, pageCount)
    var sliderPage by remember(currentPage, pageCount, rightToLeft) {
        mutableFloatStateOf(displayedPage.toFloat())
    }
    // A fading parent creates an offscreen buffer bounded by the bar height, clipping the
    // glass band's overhang and shadows until alpha reaches 1. Slide the actual glass instead.
    visibilityTransition.AnimatedVisibility(
        visible = { it },
        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
        enter = slideInVertically { height -> -height },
        exit = slideOutVertically { height -> -height },
    ) {
        TopAppBar(
            title = title,
            backdrop = backdrop,
            isContentScrolled = true,
            navigation = TopBarNavigation.Back,
            onNavigationClick = onBack,
            actions = {
                if (canOpenComments) {
                    IconButton(onClick = onComments) {
                        Icon(VeneraIcons.Comments, contentDescription = stringResource(Res.string.chapter_comments))
                    }
                }
                if (canOpenSettings) {
                    IconButton(onClick = onSettings) {
                        Icon(
                            MiuixIcons.Symbol.Settings.vector,
                            contentDescription = stringResource(Res.string.settings),
                        )
                    }
                }
            },
        )
    }
    visibilityTransition.AnimatedVisibility(
        visible = { it && pageCount > 0 },
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().align(Alignment.BottomCenter),
        enter = slideInVertically { height -> height },
        exit = slideOutVertically { height -> height },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.systemBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    ).padding(12.dp)
                    .readerGlassPanel(backdrop)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                val leftChapterDirection =
                    readerNavigationDirectionForHorizontalSide(
                        side = ReaderHorizontalSide.Left,
                        rightToLeft = rightToLeft,
                    )
                val leftChapterLabel =
                    if (leftChapterDirection == ReaderNavigationDirection.Previous) {
                        stringResource(Res.string.previous_chapter)
                    } else {
                        stringResource(Res.string.next_chapter)
                    }
                IconButton(
                    onClick =
                        if (leftChapterDirection == ReaderNavigationDirection.Previous) {
                            onPreviousChapter
                        } else {
                            onNextChapter
                        },
                    enabled =
                        if (leftChapterDirection == ReaderNavigationDirection.Previous) {
                            canOpenPreviousChapter
                        } else {
                            canOpenNextChapter
                        },
                ) {
                    Icon(MiuixIcons.Symbol.ChevronBackward.vector, contentDescription = leftChapterLabel)
                }
                if (pageCount > 1) {
                    Slider(
                        value = sliderPage,
                        onValueChange = { value -> sliderPage = value },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        height = 16.dp,
                        valueRange = 0f..(pageCount - 1).toFloat(),
                        steps = (pageCount - 2).coerceAtLeast(0),
                        reverseDirection = rightToLeft,
                        onValueChangeFinished = {
                            val selected = sliderPage.roundToInt().coerceIn(0, lastPage)
                            onPageSelected(readerPageFromSlider(selected, pageCount))
                        },
                    )
                } else {
                    Box(modifier = Modifier.weight(1f))
                }
                TextButton(
                    text = "${sliderPage.roundToInt() + 1}/$pageCount",
                    onClick = onPagePicker,
                    enabled = pageCount > 1,
                    modifier = Modifier.semantics { contentDescription = pagePickerLabel },
                    minWidth = 48.dp,
                    minHeight = 48.dp,
                    insideMargin = PaddingValues(horizontal = 8.dp),
                    textStyle = MiuixTheme.textStyles.footnote1,
                    colors = ButtonDefaults.textButtonColors(color = Color.Transparent),
                )
                val rightChapterDirection =
                    readerNavigationDirectionForHorizontalSide(
                        side = ReaderHorizontalSide.Right,
                        rightToLeft = rightToLeft,
                    )
                val rightChapterLabel =
                    if (rightChapterDirection == ReaderNavigationDirection.Previous) {
                        stringResource(Res.string.previous_chapter)
                    } else {
                        stringResource(Res.string.next_chapter)
                    }
                IconButton(
                    onClick =
                        if (rightChapterDirection == ReaderNavigationDirection.Previous) {
                            onPreviousChapter
                        } else {
                            onNextChapter
                        },
                    enabled =
                        if (rightChapterDirection == ReaderNavigationDirection.Previous) {
                            canOpenPreviousChapter
                        } else {
                            canOpenNextChapter
                        },
                ) {
                    Icon(MiuixIcons.Symbol.ChevronForward.vector, contentDescription = rightChapterLabel)
                }
            }
            ReaderToolbar(actions)
        }
    }
}

/** Reader controls float above the page, so they share the glass used by every other floating surface. */
@Composable
private fun Modifier.readerGlassPanel(backdrop: LayerBackdrop?): Modifier {
    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5F
    val fallbackColor = MiuixTheme.colorScheme.surfaceContainer
    return glassPanel(
        backdrop = backdrop,
        shape = GlassShape(READER_PANEL_RADIUS),
        material = GlassMaterials.popupViewGlass(dark),
        stroke = GlassEdgeStrokes.forTheme(dark),
        shadow = GlassShadows.Float,
        shading = false,
        fallback = Modifier.clip(RoundedCornerShape(READER_PANEL_RADIUS)).background(fallbackColor),
    )
}

@Composable
private fun BoxScope.ReaderEndActions(
    backdrop: LayerBackdrop?,
    rightToLeft: Boolean,
    canOpenComments: Boolean,
    canOpenNextChapter: Boolean,
    onComments: () -> Unit,
    onNextChapter: () -> Unit,
) {
    val nextChapterOnLeft =
        readerNavigationDirectionForHorizontalSide(
            side = ReaderHorizontalSide.Left,
            rightToLeft = rightToLeft,
        ) == ReaderNavigationDirection.Next
    Box(
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(
                    WindowInsets.systemBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                ).padding(20.dp)
                .readerGlassPanel(backdrop)
                .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            if (nextChapterOnLeft && canOpenNextChapter) {
                ReaderActionButton(
                    icon = MiuixIcons.Symbol.ChevronBackward.vector,
                    label = stringResource(Res.string.next_chapter),
                    onClick = onNextChapter,
                )
            }
            if (canOpenComments) {
                ReaderActionButton(
                    icon = VeneraIcons.Comments,
                    label = stringResource(Res.string.chapter_comments),
                    onClick = onComments,
                )
            }
            if (!nextChapterOnLeft && canOpenNextChapter) {
                ReaderActionButton(
                    icon = MiuixIcons.Symbol.ChevronForward.vector,
                    label = stringResource(Res.string.next_chapter),
                    onClick = onNextChapter,
                )
            }
        }
    }
}

@Composable
fun ComicCoverViewer(
    container: AppContainer,
    details: ComicDetails,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val coverContentScale = sharedComicCoverContentScale(ContentScale.Fit)
    var message by remember(details.key) { mutableStateOf<String?>(null) }
    AppFeedbackEffect(message) { message = null }
    PageScaffold(
        title = details.title,
        onBack = onBack,
        actions = {
            IconButton(
                onClick = {
                    scope.launch {
                        val path =
                            container.imageRepository
                                .loadThumbnail(details.sourceKey, details.cover)
                                .getOrNull()
                                ?.toPath()
                        if (path == null || !container.fileSystem.exists(path)) {
                            message = getString(Res.string.unable_to_load_image)
                            return@launch
                        }
                        val extension = path.name.substringAfterLast('.', "jpg")
                        val saved =
                            container.platformServices.saveFile(
                                suggestedName = "${details.title.safeFileName()}_cover.$extension",
                                bytes = container.fileSystem.read(path) { readByteArray() },
                                filter =
                                    FilePickerFilter(
                                        description = extension.uppercase(),
                                        extensions = listOf(extension),
                                        mimeTypes = listOf(extension.imageMimeType()),
                                    ),
                            )
                        message =
                            if (saved == null) {
                                getString(Res.string.cancelled)
                            } else {
                                getString(Res.string.saved_to_path, saved)
                            }
                    }
                },
            ) {
                Icon(MiuixIcons.Symbol.Download.vector, contentDescription = stringResource(Res.string.save_image))
            }
            IconButton(
                onClick = {
                    scope.launch {
                        val path =
                            container.imageRepository
                                .loadThumbnail(details.sourceKey, details.cover)
                                .getOrNull()
                                ?.toPath()
                        if (path == null || !container.platformServices.shareFile(path, null)) {
                            message = getString(Res.string.unable_to_share_image)
                        }
                    }
                },
            ) {
                Icon(MiuixIcons.Symbol.Share.vector, contentDescription = stringResource(Res.string.share))
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            ZoomableImage(
                model = details.cover,
                sourceKey = details.sourceKey,
                comicId = null,
                chapterId = null,
                page = 1,
                contentScale = coverContentScale,
                enableDoubleTap = true,
                enableLongPress = true,
                longPressPosition = "press",
                quickCollectMode = "No",
                onQuickCollect = {},
                modifier =
                    Modifier
                        .fillMaxSize()
                        .sharedComicCoverElement(comicCoverSharedKey(details.key)),
                onToggleControls = null,
                onTap = null,
            )
        }
    }
}

private fun String.imageMimeType(): String =
    when (lowercase()) {
        "jpg", "jpeg", "jpe" -> "image/jpeg"
        "svg" -> "image/svg+xml"
        else -> "image/${lowercase()}"
    }

@Composable
fun ReaderPage(
    container: AppContainer,
    route: AppRoute.Reader,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
) {
    val singleChapterName = stringResource(Res.string.single_chapter)
    val chapterNameTemplate = stringResource(Res.string.chapter_chapter, CHAPTER_INDEX_TOKEN)
    val storedSettings by container.settingsStore.settings.collectAsState()
    val readerSettings =
        remember(storedSettings, route.details.comicId, route.details.sourceKey) {
            storedSettings.effectiveReaderSettings(route.details.comicId, route.details.sourceKey)
        }
    val isCollection = route.details.sourceKey == COLLECTION_SOURCE_KEY
    val definition =
        storedSettings.comicCollections
            .firstOrNull {
                it.id == route.details.comicId
            }.takeIf { isCollection }
    val definitionStamp = definition?.definitionStamp()
    val memberOrders =
        definition?.members?.map {
            storedSettings.chapterOrderFor(it.reference.key.id, it.reference.key.sourceKey)
        }
    var refreshedDetails by remember(route.details.key, definitionStamp, memberOrders) {
        mutableStateOf<ComicDetails?>(if (isCollection) null else route.details)
    }
    var detailError by remember(route.details.key, definitionStamp, memberOrders) { mutableStateOf<String?>(null) }
    val effectiveDetails = refreshedDetails ?: route.details
    val definitionIsCurrent = {
        if (!isCollection) {
            true
        } else {
            val settings = container.settingsStore.settings.value
            val current = settings.comicCollections.firstOrNull { it.id == route.details.comicId }
            definitionStamp != null && current != null && current.definitionStamp() == definitionStamp &&
                current.members.map { settings.chapterOrderFor(it.reference.key.id, it.reference.key.sourceKey) } ==
                memberOrders
        }
    }
    LaunchedEffect(route.details.key, definitionStamp, memberOrders) {
        if (isCollection) {
            when (val result = container.sourceService.loadDetails(route.details.sourceKey, route.details.comicId)) {
                is AppResult.Success -> if (definitionIsCurrent()) refreshedDetails = result.value
                is AppResult.Failure -> detailError = result.message
            }
        }
    }
    LaunchedEffect(route.details.key) {
        if (isCollection) return@LaunchedEffect
        container.database.favorites.markRead(
            route.details.comicId,
            route.details.sourceKey,
            storedSettings.moveFavoriteAfterRead,
        )
    }
    val chapterPageCache =
        remember(container.sourceService, route.details.key, definitionStamp, memberOrders, refreshedDetails) {
            ReaderChapterPageCache(isCurrent = definitionIsCurrent) { chapterId ->
                container.sourceService.loadPages(
                    route.details.sourceKey,
                    route.details.comicId,
                    chapterId,
                )
            }
        }
    var pages by remember(chapterPageCache, route.chapterId) {
        mutableStateOf(chapterPageCache.cached(route.chapterId))
    }
    var error by remember(chapterPageCache, route.chapterId) { mutableStateOf<String?>(null) }
    var collectionMarkedRead by remember(route.details.key) { mutableStateOf(false) }
    LaunchedEffect(pages, route.chapterId, definitionStamp) {
        if (isCollection && !collectionMarkedRead && definitionIsCurrent() && !pages.isNullOrEmpty() &&
            refreshedDetails
                ?.chapters
                ?.all
                .orEmpty()
                .any { it.id == route.chapterId }
        ) {
            container.database.favorites.markRead(
                route.details.comicId,
                route.details.sourceKey,
                storedSettings.moveFavoriteAfterRead,
            )
            collectionMarkedRead = true
        }
    }
    val sources by container.sourceService.sources.collectAsState()
    val supportsChapterComments =
        sources
            .firstOrNull { source -> source.key == route.details.sourceKey }
            ?.hasChapterComments == true
    val chapterOrder = storedSettings.chapterOrderFor(route.details.comicId, route.details.sourceKey)
    val navigationChapterGroups =
        remember(refreshedDetails, chapterOrder) {
            val groups = refreshedDetails?.chapters?.groups.orEmpty()
            (if (isCollection) groups else resolveChapterGroups(groups, chapterOrder)).map { group ->
                ReaderChapterGroup(
                    title = group.title,
                    chapters = group.chapters.map { chapter -> chapter.id to chapter.title },
                )
            }
        }
    val displayChapterGroups =
        remember(refreshedDetails, chapterOrder, readerSettings.reverseChapterOrder) {
            val groups = refreshedDetails?.chapters?.groups.orEmpty()
            (
                if (isCollection) {
                    groups
                } else {
                    resolveChapterGroups(
                        groups,
                        chapterOrder,
                        readerSettings.reverseChapterOrder,
                    )
                }
            ).map { group ->
                ReaderChapterGroup(group.title, group.chapters.map { it.id to it.title })
            }
        }
    val navigationChapters =
        readerNavigationChapters(navigationChapterGroups.map { it.chapters }, route.chapterId, isCollection)
    val recordPage =
        rememberDebouncedPageWriter(Triple(route, definitionStamp, memberOrders)) { page ->
            if (isCollection &&
                (
                    !definitionIsCurrent() || refreshedDetails == null || pages.isNullOrEmpty() ||
                        refreshedDetails
                            ?.chapters
                            ?.all
                            .orEmpty()
                            .none { it.id == route.chapterId }
                )
            ) {
                return@rememberDebouncedPageWriter
            }
            val chapters =
                effectiveDetails.chapters
                    ?.all
                    .orEmpty()
            val chapterIndex = chapters.indexOfFirst { it.id == route.chapterId }.coerceAtLeast(0)
            val old = container.database.history.get(route.details.comicId, route.details.sourceKey)
            container.database.history.put(
                HistoryItem(
                    comicId = route.details.comicId,
                    sourceKey = route.details.sourceKey,
                    title = effectiveDetails.title,
                    subtitle = effectiveDetails.subtitle,
                    cover = effectiveDetails.cover,
                    updatedAt = now(),
                    chapterIndex = chapterIndex,
                    pageIndex = page,
                    chapterId = route.chapterId,
                    readChapterIds =
                        (old?.readChapterIds.orEmpty() + listOfNotNull(route.chapterId.takeIf(String::isNotBlank)))
                            .toSet(),
                    maxPage = pages?.size,
                ),
            )
            if (container.database.readLater.contains(route.details.comicId, route.details.sourceKey)) {
                container.database.readLater.remove(route.details.comicId, route.details.sourceKey)
            }
        }
    LaunchedEffect(chapterPageCache, route.chapterId, refreshedDetails) {
        if (isCollection) {
            if (refreshedDetails == null) return@LaunchedEffect
            if (refreshedDetails
                    ?.chapters
                    ?.all
                    .orEmpty()
                    .none { it.id == route.chapterId }
            ) {
                error = getString(Res.string.collection_missing_chapter)
                return@LaunchedEffect
            }
        }
        when (val result = chapterPageCache.load(route.chapterId)) {
            is AppResult.Success -> {
                pages = result.value
            }

            is AppResult.Failure -> {
                error = result.message
            }
        }
    }
    ReaderScaffold(
        container = container,
        title = effectiveDetails.title,
        comicKey = route.details.key,
        cover = effectiveDetails.cover,
        pages = pages,
        error = detailError ?: error,
        initialPage = route.initialPage,
        sourceKey = route.details.sourceKey,
        comicId = route.details.comicId,
        chapterId = route.chapterId,
        chapters = navigationChapters,
        chapterGroups = displayChapterGroups,
        chapterPageCache = chapterPageCache,
        showEntryLoadingHero = route.showEntryLoadingHero,
        onChapterSelected = { chapterId, openAtEnd ->
            navigate(
                route.copy(
                    details = effectiveDetails,
                    chapterId = chapterId,
                    initialPage = if (openAtEnd) Int.MAX_VALUE else 0,
                ),
            )
        },
        onBack = onBack,
        isPageFavorite = { page ->
            container.database.imageFavorites
                .get(route.details.comicId, route.details.sourceKey)
                ?.containsFavoritePage(route.chapterId, page + 1) == true
        },
        onToggleFavorite = { page ->
            toggleRemoteImageFavorite(
                container = container,
                details = route.details,
                chapterId = route.chapterId,
                imageKeys = pages.orEmpty(),
                pageIndex = page,
                singleChapterName = singleChapterName,
                chapterNameTemplate = chapterNameTemplate,
            )
        },
        onComments =
            if (readerSettings.showChapterComments && supportsChapterComments) {
                { navigate(AppRoute.Comments(route.details, route.chapterId)) }
            } else {
                null
            },
        embeddedComments =
            if (supportsChapterComments) {
                { actions ->
                    CommentsPage(
                        container = container,
                        details = route.details,
                        chapterId = route.chapterId,
                        onBack = actions.onExit,
                        navigate = navigate,
                        readerAdvanceAction = actions.onAdvance,
                        readerAdvanceDirection = actions.advanceDirection,
                        readerBackAction = actions.onExit,
                        readerNavigationActive = actions.isVisible,
                    )
                }
            } else {
                null
            },
        onSettings = {
            navigate(AppRoute.ComicReaderSettings(route.details.comicId, route.details.sourceKey, route.details.title))
        },
        onPageChanged = recordPage,
    )
}

@Composable
fun LocalReaderPage(
    container: AppContainer,
    route: AppRoute.LocalReader,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
) {
    val singleChapterName = stringResource(Res.string.single_chapter)
    val chapterNameTemplate = stringResource(Res.string.chapter_chapter, CHAPTER_INDEX_TOKEN)
    val storedSettings by container.settingsStore.settings.collectAsState()
    val readerSettings =
        remember(storedSettings, route.comic.comicId, route.comic.sourceKey) {
            storedSettings.effectiveReaderSettings(route.comic.comicId, route.comic.sourceKey)
        }
    var pages by remember(route) { mutableStateOf<List<String>?>(null) }
    var error by remember(route) { mutableStateOf<String?>(null) }
    val chapterOrder = storedSettings.chapterOrderFor(route.comic.comicId, route.comic.sourceKey)
    val navigationChapterGroups =
        remember(route.comic, chapterOrder) {
            route.comic.availableChapterGroups(chapterOrder).map { group ->
                ReaderChapterGroup(group.title, group.chapters.map { it.id to it.title })
            }
        }
    // Local reading has always continued across group boundaries; only sorting stays group-local.
    val navigationChapters = navigationChapterGroups.flatMap(ReaderChapterGroup::chapters)
    val displayChapterGroups =
        remember(route.comic, chapterOrder, readerSettings.reverseChapterOrder) {
            route.comic.availableChapterGroups(chapterOrder, readerSettings.reverseChapterOrder).map { group ->
                ReaderChapterGroup(group.title, group.chapters.map { it.id to it.title })
            }
        }
    val recordPage =
        rememberDebouncedPageWriter(route) { page ->
            val old = container.database.history.get(route.comic.comicId, route.comic.sourceKey)
            val chapterIndex =
                route.comic
                    .localChapterEntries()
                    .indexOfFirst { (id, _) -> id == route.chapterId }
                    .coerceAtLeast(0)
            container.database.history.put(
                HistoryItem(
                    comicId = route.comic.comicId,
                    sourceKey = route.comic.sourceKey,
                    title = route.comic.title,
                    subtitle = route.comic.subtitle,
                    cover = container.localLibrary.cover(route.comic).toString(),
                    updatedAt = now(),
                    chapterIndex = chapterIndex,
                    pageIndex = page,
                    chapterId = route.chapterId,
                    readChapterIds = (old?.readChapterIds.orEmpty() + listOfNotNull(route.chapterId)).toSet(),
                    maxPage = pages?.size,
                ),
            )
        }
    LaunchedEffect(container.localLibrary, route) {
        try {
            pages =
                withContext(Dispatchers.IO) {
                    container.localLibrary.pages(route.comic, route.chapterId).map(Path::toString)
                }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            AppLogger.warning("LocalReader", "Could not load local comic pages", throwable)
            error = throwable.message ?: getString(Res.string.failed_to_load_chapter)
        }
    }
    ReaderScaffold(
        container = container,
        title = route.comic.title,
        comicKey = route.comic.key,
        cover = container.localLibrary.cover(route.comic).toString(),
        pages = pages,
        error = error,
        initialPage = route.initialPage,
        sourceKey = route.comic.sourceKey,
        comicId = route.comic.comicId,
        chapterId = route.chapterId,
        chapters = navigationChapters,
        chapterGroups = displayChapterGroups,
        showEntryLoadingHero = route.showEntryLoadingHero,
        onChapterSelected = { chapterId, openAtEnd ->
            navigate(route.copy(chapterId = chapterId, initialPage = if (openAtEnd) Int.MAX_VALUE else 0))
        },
        onBack = onBack,
        isPageFavorite = { page ->
            container.database.imageFavorites
                .get(route.comic.comicId, route.comic.sourceKey)
                ?.containsFavoritePage(route.chapterId.orEmpty(), page + 1) == true
        },
        onToggleFavorite = { page ->
            toggleLocalImageFavorite(
                container = container,
                comic = route.comic,
                chapterId = route.chapterId,
                pages = pages.orEmpty(),
                pageIndex = page,
                singleChapterName = singleChapterName,
                chapterNameTemplate = chapterNameTemplate,
            )
        },
        onSettings = {
            navigate(AppRoute.ComicReaderSettings(route.comic.comicId, route.comic.sourceKey, route.comic.title))
        },
        onPageChanged = recordPage,
    )
}

@Composable
internal fun rememberDebouncedPageWriter(
    chapterKey: Any,
    writer: (Int) -> Unit,
): (Int) -> Unit {
    var pendingPage by remember(chapterKey) { mutableStateOf<Int?>(null) }
    var persistedPage by remember(chapterKey) { mutableStateOf<Int?>(null) }
    val currentWriter by key(chapterKey) { rememberUpdatedState(writer) }

    fun writeSafely(page: Int): Boolean =
        runCatching { currentWriter(page) }
            .onFailure { throwable ->
                AppLogger.warning("History", "Could not persist the current reader position", throwable)
            }.isSuccess

    LaunchedEffect(chapterKey, pendingPage) {
        val page = pendingPage ?: return@LaunchedEffect
        delay(HISTORY_WRITE_DEBOUNCE_MILLIS.milliseconds)
        if (writeSafely(page)) persistedPage = page
    }
    DisposableEffect(chapterKey) {
        onDispose {
            pendingPage?.takeIf { page -> page != persistedPage }?.let(::writeSafely)
        }
    }
    return remember(chapterKey) { { page -> pendingPage = page } }
}

private data class ReaderChapterGroup(
    val title: String,
    val chapters: List<Pair<String, String>>,
)

@Composable
private fun ReaderLoadingHero(
    key: ComicKey,
    title: String,
    cover: String,
    sourceKey: String?,
    backgroundColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize().background(backgroundColor),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp).padding(24.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                modifier = Modifier.width(132.dp).height(190.dp),
                insideMargin = PaddingValues(0.dp),
            ) {
                AppImage(
                    model = cover,
                    sourceKey = sourceKey,
                    contentDescription = title,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .sharedComicCoverElement(comicCoverSharedKey(key)),
                    contentScale = ContentScale.Crop,
                )
            }
            Text(
                text = title,
                modifier = Modifier.sharedComicElement(comicTitleSharedKey(key)),
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                style = MiuixTheme.textStyles.title3,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InfiniteProgressIndicator(size = 20.dp, color = contentColor.copy(alpha = 0.62F))
                Text(
                    text = stringResource(Res.string.loading_chapter),
                    color = contentColor.copy(alpha = 0.62F),
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
        }
    }
}

@Composable
private fun ReaderScaffold(
    container: AppContainer,
    title: String,
    comicKey: ComicKey,
    cover: String,
    pages: List<String>?,
    error: String?,
    initialPage: Int,
    sourceKey: String?,
    comicId: String?,
    chapterId: String?,
    chapters: List<Pair<String, String>> = emptyList(),
    chapterGroups: List<ReaderChapterGroup> = emptyList(),
    chapterPageCache: ReaderChapterPageCache? = null,
    showEntryLoadingHero: Boolean,
    onChapterSelected: ((String, Boolean) -> Unit)? = null,
    onBack: () -> Unit,
    isPageFavorite: ((Int) -> Boolean)? = null,
    onToggleFavorite: ((Int) -> Boolean)? = null,
    onComments: (() -> Unit)? = null,
    embeddedComments: (@Composable (ReaderEmbeddedCommentsActions) -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    onPageChanged: (Int) -> Unit,
) {
    val pageVisible = LocalNavigationPageVisible.current
    val storedSettings by container.settingsStore.settings.collectAsState()
    val settings =
        remember(storedSettings, comicId, sourceKey) {
            storedSettings.effectiveReaderSettings(comicId, sourceKey)
        }
    val systemInDarkTheme = isSystemInDarkTheme()
    val readerBackgroundColor = readerBackgroundColor(settings.readerBackgroundMode, systemInDarkTheme)
    val readerContentColor =
        if (readerBackgroundColor.luminance() >= 0.5F) {
            Color.Black
        } else {
            Color.White
        }
    val readerMode = ReaderMode.fromStorageValue(settings.readerMode)
    val readerPreloadScope = ReaderPreloadScope.fromStorageValue(settings.readerPreloadScope)
    val rightToLeft = readerMode.isRightToLeft()
    val tapLayouts =
        remember(settings.readerTapZonePreset, settings.readerTapZones, rightToLeft) {
            ReaderTapLayouts(
                horizontal = settings.readerTapLayout(vertical = false, rightToLeft = rightToLeft),
                vertical = settings.readerTapLayout(vertical = true, rightToLeft = rightToLeft),
            )
        }
    val keyBindings = remember(storedSettings.readerKeyBindings) { readerKeyBindings(storedSettings.readerKeyBindings) }
    val embedsCommentsAtEnd =
        settings.showChapterComments &&
            settings.showChapterCommentsAtEnd &&
            embeddedComments != null
    var currentPage by remember(comicKey, chapterId, pages, initialPage) {
        mutableStateOf(initialPage.coerceIn(0, (pages?.lastIndex ?: 0).coerceAtLeast(0)))
    }
    var requestedPage by remember(comicKey, chapterId, pages, initialPage) { mutableStateOf(currentPage) }
    var requestedPageRevision by remember(comicKey, chapterId, pages, initialPage) { mutableIntStateOf(0) }

    fun requestPage(page: Int) {
        requestedPage = page
        requestedPageRevision++
    }

    var pageStep by remember { mutableStateOf(1) }
    var pagedGroups by remember(comicKey, chapterId, pages) { mutableStateOf<List<List<Int>>?>(null) }
    var showDisplaySheet by remember { mutableStateOf(false) }
    val displaySliders = rememberReaderDisplaySliders(settings)
    val pairingShift = storedSettings.readerPairingShift(comicId, sourceKey, chapterId)
    var autoPageTurning by remember { mutableStateOf(false) }
    var favoriteRevision by remember { mutableStateOf(false) }
    var controlsVisible by remember(comicKey, chapterId) { mutableStateOf(false) }
    var showChapterPicker by remember { mutableStateOf(false) }
    var showPagePicker by remember { mutableStateOf(false) }
    var embeddedCommentsVisible by remember { mutableStateOf(false) }
    val handleEmbeddedCommentsVisibility: (Boolean) -> Unit = { visible ->
        if (visible != embeddedCommentsVisible) controlsVisible = false
        embeddedCommentsVisible = visible
    }
    var embeddedCommentsRequest by remember(comicKey, chapterId, pages) { mutableIntStateOf(0) }
    var actionMessage by remember { mutableStateOf<String?>(null) }
    var savingImage by remember { mutableStateOf(false) }
    var visibleImagePages by remember(comicKey, chapterId, pages) { mutableStateOf(emptyList<Int>()) }
    var imageActionSelection by remember(comicKey, chapterId, pages) {
        mutableStateOf<Pair<ReaderImageAction, List<Int>>?>(null)
    }
    var keyboardScrollCommand by remember { mutableStateOf(ReaderScrollCommand()) }
    val entryChapterId = remember(comicKey) { chapterId }
    var initialChapterResolved by remember(comicKey) { mutableStateOf(false) }
    var entryTransitionComplete by remember(comicKey) { mutableStateOf(!showEntryLoadingHero) }
    val entryHeroVisible =
        showEntryLoadingHero && chapterId == entryChapterId &&
            (!entryTransitionComplete || (!initialChapterResolved && pages == null && error == null))
    val reportReaderActivity =
        rememberReadingTimeTracker(
            container = container,
            comicId = comicId,
            sourceKey = sourceKey,
            title = title,
            cover = cover,
            chapterId = chapterId,
            currentPage = currentPage,
            readerReady = !pages.isNullOrEmpty() && error == null && !entryHeroVisible,
        )
    val controlsTransition =
        updateTransition(
            controlsVisible && pages != null && !entryHeroVisible && !embeddedCommentsVisible,
            label = "readerControls",
        )
    val readerInfoBackdrop =
        rememberVeneraBackdrop(
            enabled =
                (
                    settings.showReaderInfoBackground || controlsTransition.currentState ||
                        controlsTransition.targetState ||
                        controlsTransition.isRunning
                ) &&
                    LocalVisualEffectsEnabled.current &&
                    pageVisible &&
                    !embeddedCommentsVisible,
        )
    val readerInfoStyle =
        ReaderInfoStyle(
            backgroundEnabled = settings.showReaderInfoBackground,
            backdrop = readerInfoBackdrop,
            contentColor =
                if (settings.showReaderInfoBackground) {
                    MiuixTheme.colorScheme.onSurface
                } else if (readerBackgroundColor.luminance() >= 0.5F) {
                    Color.Black.copy(alpha = 0.68F)
                } else {
                    Color.White.copy(alpha = 0.78F)
                },
        )
    val currentChapterTitle =
        remember(chapters, chapterId) {
            chapters
                .firstOrNull { (id, _) -> id == chapterId.orEmpty() }
                ?.second
                ?.takeIf(String::isNotBlank)
                ?: chapters.singleOrNull()?.second?.takeIf(String::isNotBlank)
        } ?: stringResource(Res.string.single_chapter).takeIf { chapters.isEmpty() }
    val readerFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val fullScreenUnavailableMessage = stringResource(Res.string.full_screen_is_not_available)
    val screenRotationUnavailableMessage = stringResource(Res.string.screen_rotation_is_not_available)
    AppFeedbackEffect(actionMessage) { actionMessage = null }
    val previousChapter = readerChapterTarget(chapters, chapterId, ReaderNavigationDirection.Previous)
    val nextChapter = readerChapterTarget(chapters, chapterId, ReaderNavigationDirection.Next)
    val imagePrefetchCoordinator =
        remember(scope, container.imageRepository, sourceKey, comicId, chapterPageCache) {
            ReaderImagePrefetchCoordinator(
                scope = scope,
                imageRepository = container.imageRepository,
                sourceKey = sourceKey,
                comicId = comicId,
            )
        }
    val prefetchContext =
        remember(
            imagePrefetchCoordinator,
            chapterPageCache,
            chapters,
            chapterId,
            initialPage,
            readerPreloadScope,
        ) {
            ReaderPrefetchContext(
                coordinator = imagePrefetchCoordinator,
                chapterPageCache = chapterPageCache,
                chapters = chapters,
                chapterId = chapterId,
                preloadScope = readerPreloadScope,
                initialDirection =
                    if (initialPage == Int.MAX_VALUE) {
                        ReaderNavigationDirection.Previous
                    } else {
                        ReaderNavigationDirection.Next
                    },
            )
        }

    fun pageTurnTarget(direction: ReaderNavigationDirection): Int =
        readerPageTurnTarget(
            pageCount = pages?.size ?: 0,
            currentPage = currentPage,
            pageStep = pageStep,
            showSingleFirst = settings.showSingleImageOnFirstPage,
            continuous = readerMode.isContinuous(),
            direction = direction,
            pagedGroups = pagedGroups,
        )

    val isAtEnd = !pages.isNullOrEmpty() && pageTurnTarget(ReaderNavigationDirection.Next) > pages.lastIndex
    val volumeEventHandler by
        rememberUpdatedState<(VolumeKeyEvent) -> Unit> { event ->
            if (imageActionSelection != null) return@rememberUpdatedState
            val loadedPages = pages ?: return@rememberUpdatedState
            if (loadedPages.isEmpty()) return@rememberUpdatedState
            val direction =
                if (event == VolumeKeyEvent.Down) ReaderNavigationDirection.Next else ReaderNavigationDirection.Previous
            val target = pageTurnTarget(direction)
            when {
                event == VolumeKeyEvent.Down && embeddedCommentsVisible &&
                    nextChapter != null && onChapterSelected != null -> {
                    onChapterSelected(nextChapter.first, false)
                }

                event != VolumeKeyEvent.Down && embeddedCommentsVisible -> {
                    requestPage(loadedPages.lastIndex)
                }

                target > loadedPages.lastIndex && embedsCommentsAtEnd -> {
                    embeddedCommentsRequest++
                }

                target > loadedPages.lastIndex && nextChapter != null && onChapterSelected != null -> {
                    onChapterSelected(nextChapter.first, false)
                }

                target < 0 && previousChapter != null && onChapterSelected != null -> {
                    onChapterSelected(previousChapter.first, true)
                }

                else -> {
                    requestPage(target.coerceIn(loadedPages.indices))
                }
            }
        }

    /** The end of a chapter while turning automatically: comments, then the next chapter, else stop. */
    fun finishAutoPageTurning() {
        if (embedsCommentsAtEnd && !embeddedCommentsVisible) {
            embeddedCommentsRequest++
            autoPageTurning = false
        } else if (nextChapter != null && onChapterSelected != null) {
            onChapterSelected(nextChapter.first, false)
        } else {
            autoPageTurning = false
        }
    }

    fun handleReaderKey(event: androidx.compose.ui.input.key.KeyEvent): Boolean {
        val chord = event.readerKeyChord() ?: return false
        val action = readerKeyActionFor(chord, keyBindings) ?: return false
        // Full screen switches on release so the window change does not swallow the key-up.
        if (action == ReaderKeyAction.ToggleFullScreen) {
            return event.type == KeyEventType.KeyUp && container.platformServices.toggleFullScreen()
        }
        if (
            event.type != KeyEventType.KeyDown || showChapterPicker || showPagePicker || imageActionSelection != null ||
            embeddedCommentsVisible
        ) {
            return false
        }
        val loadedPages = pages?.takeIf(List<String>::isNotEmpty) ?: return false
        when (action) {
            ReaderKeyAction.FirstPage -> {
                requestPage(0)
            }

            ReaderKeyAction.LastPage -> {
                requestPage(loadedPages.lastIndex)
            }

            ReaderKeyAction.PreviousChapter -> {
                if (previousChapter == null || onChapterSelected == null) return false
                onChapterSelected(previousChapter.first, true)
            }

            ReaderKeyAction.NextChapter -> {
                if (nextChapter == null || onChapterSelected == null) return false
                onChapterSelected(nextChapter.first, false)
            }

            ReaderKeyAction.ToggleFavorite -> {
                if (onToggleFavorite == null) return false
                onToggleFavorite(currentPage)
                favoriteRevision = !favoriteRevision
            }

            ReaderKeyAction.ToggleControls -> {
                controlsVisible = !controlsVisible
            }

            ReaderKeyAction.ToggleAutoScroll -> {
                autoPageTurning = !autoPageTurning
            }

            ReaderKeyAction.NextPage,
            ReaderKeyAction.PreviousPage,
            -> {
                val forward =
                    readerKeyPageDirectionIsForward(
                        action = action,
                        chord = chord,
                        vertical = readerMode.isVerticalReaderMode(),
                        rightToLeft = rightToLeft,
                    ) ?: return false
                if (readerMode.isContinuous()) {
                    // Arrow keys nudge a continuous reader; other keys move most of a screen.
                    val fraction = if (chord.isArrow) 0.25F else 0.8F
                    keyboardScrollCommand =
                        ReaderScrollCommand(
                            sequence = keyboardScrollCommand.sequence + 1,
                            viewportFraction = if (forward) fraction else -fraction,
                        )
                } else {
                    volumeEventHandler(if (forward) VolumeKeyEvent.Down else VolumeKeyEvent.Up)
                }
            }

            ReaderKeyAction.ToggleFullScreen -> {
                return false
            }
        }
        return true
    }

    LaunchedEffect(pageVisible, pages, showChapterPicker, showPagePicker, embeddedCommentsVisible) {
        if (
            pageVisible && pages != null && !showChapterPicker && !showPagePicker &&
            !embeddedCommentsVisible
        ) {
            readerFocusRequester.requestFocus()
        }
    }
    LaunchedEffect(comicKey, pages, error) {
        if (pages != null || error != null) initialChapterResolved = true
    }
    LaunchedEffect(comicKey, showEntryLoadingHero) {
        if (!showEntryLoadingHero) return@LaunchedEffect
        delay(READER_ENTRY_HERO_DURATION_MILLIS.milliseconds)
        entryTransitionComplete = true
    }
    LaunchedEffect(
        controlsVisible,
        currentPage,
        pages,
        showChapterPicker,
        showPagePicker,
        imageActionSelection,
        embeddedCommentsVisible,
        pageVisible,
    ) {
        if (
            pageVisible && controlsVisible && pages?.isNotEmpty() == true && !showChapterPicker &&
            !showPagePicker && imageActionSelection == null && !embeddedCommentsVisible
        ) {
            delay(READER_CONTROLS_TIMEOUT_MILLIS.milliseconds)
            controlsVisible = false
        }
    }

    suspend fun resolvePageFile(page: Int): Path? {
        val key = pages?.getOrNull(page) ?: return null
        return resolveReaderImageFile(key, container.fileSystem) {
            if (sourceKey == null || comicId == null) {
                AppResult.Failure("Unable to load image")
            } else {
                container.imageRepository.loadReaderImage(sourceKey, key, comicId, chapterId.orEmpty(), page + 1)
            }
        }
    }

    fun savePageImage(page: Int, chooseDirectory: Boolean) {
        if (savingImage) return
        savingImage = true
        showPagePicker = false
        scope.launch {
            try {
                val path = resolvePageFile(page)
                if (path == null || !container.fileSystem.exists(path)) {
                    actionMessage = getString(Res.string.unable_to_load_image)
                    return@launch
                }
                val extension = path.name.substringAfterLast('.', "jpg")
                val chapterPart = chapterId?.takeIf(String::isNotBlank)?.let { "_${it.safeFileName()}" }.orEmpty()
                val saved =
                    container.readerImageSaver.save(
                        image = path,
                        suggestedName = "${title.safeFileName()}${chapterPart}_P${page + 1}.$extension",
                        mimeType = extension.imageMimeType(),
                        chooseDirectory = chooseDirectory,
                    )
                actionMessage =
                    if (saved == null) getString(Res.string.cancelled) else getString(Res.string.saved_to_path, saved)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                AppLogger.warning("Reader", "Could not save the reader image", throwable)
                actionMessage = getString(Res.string.reader_image_save_failed)
            } finally {
                savingImage = false
            }
        }
    }

    fun performImageAction(action: ReaderImageAction, page: Int) {
        if (action == ReaderImageAction.Save || action == ReaderImageAction.SaveAs) {
            savePageImage(page, chooseDirectory = action == ReaderImageAction.SaveAs)
            return
        }
        if (savingImage) return
        savingImage = true
        scope.launch {
            val failureMessage =
                getString(
                    if (action ==
                        ReaderImageAction.Copy
                    ) {
                        Res.string.unable_to_copy_image
                    } else {
                        Res.string.unable_to_share_image
                    },
                )
            try {
                val path = resolvePageFile(page)
                if (action == ReaderImageAction.Copy) {
                    actionMessage =
                        if (path != null && container.platformServices.writeClipboardImage(path)) {
                            getString(Res.string.copied)
                        } else {
                            failureMessage
                        }
                } else if (path == null ||
                    !container.platformServices.shareFile(
                        path,
                        path.name.substringAfterLast('.', "jpg").imageMimeType(),
                    )
                ) {
                    actionMessage = failureMessage
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.warning("Reader", "Could not export the reader image", error)
                actionMessage = failureMessage
            } finally {
                savingImage = false
            }
        }
    }

    fun requestImageAction(action: ReaderImageAction) {
        if (savingImage) return
        val candidates = readerImageActionPages(visibleImagePages, currentPage, pages?.size ?: 0)
        if (candidates.isEmpty()) return
        autoPageTurning = false
        if (candidates.size == 1) {
            performImageAction(action, candidates.single())
        } else {
            imageActionSelection = action to candidates
        }
    }

    imageActionSelection?.let { (action, candidates) ->
        ReaderImageActionDialog(
            action = action,
            candidates = candidates,
            pages = pages.orEmpty(),
            sourceKey = sourceKey,
            comicId = comicId,
            chapterId = chapterId,
            onDismiss = { imageActionSelection = null },
            onSelected = { page ->
                imageActionSelection = null
                performImageAction(action, page)
            },
        )
    }
    DisposableEffect(pageVisible) {
        if (pageVisible) container.platformServices.setKeepScreenOn(true)
        onDispose {
            if (pageVisible) container.platformServices.setKeepScreenOn(false)
        }
    }
    DisposableEffect(imagePrefetchCoordinator) {
        onDispose(imagePrefetchCoordinator::cancelAll)
    }
    DisposableEffect(pageVisible, settings.enableTurnPageByVolumeKey) {
        if (pageVisible) {
            container.platformServices.setVolumeKeyHandlingEnabled(settings.enableTurnPageByVolumeKey)
        }
        onDispose {
            if (pageVisible) container.platformServices.setVolumeKeyHandlingEnabled(false)
        }
    }
    DisposableEffect(pageVisible, settings.showSystemStatusBar) {
        if (pageVisible) container.platformServices.setSystemStatusBarVisible(settings.showSystemStatusBar)
        onDispose {
            if (pageVisible) container.platformServices.setSystemStatusBarVisible(true)
        }
    }
    DisposableEffect(pageVisible) {
        onDispose {
            if (pageVisible) container.platformServices.resetScreenOrientation()
        }
    }
    LaunchedEffect(pageVisible, settings.enableTurnPageByVolumeKey) {
        if (!pageVisible || !settings.enableTurnPageByVolumeKey) return@LaunchedEffect
        container.platformServices.volumeKeyEvents.collect { event -> volumeEventHandler(event) }
    }
    LaunchedEffect(
        pageVisible,
        autoPageTurning,
        settings.autoPageTurningInterval,
        pages,
        currentPage,
        pageStep,
        readerMode,
        settings.showSingleImageOnFirstPage,
    ) {
        // Continuous modes scroll smoothly instead; see readerAutoScroll.
        if (!pageVisible || !autoPageTurning || pages.isNullOrEmpty() || readerMode.isContinuous()) {
            return@LaunchedEffect
        }
        delay((settings.autoPageTurningInterval.coerceIn(1, 20) * 1_000L).milliseconds)
        val target = pageTurnTarget(ReaderNavigationDirection.Next)
        if (target > pages.lastIndex) {
            finishAutoPageTurning()
        } else {
            requestPage(target)
        }
    }
    LaunchedEffect(embeddedCommentsVisible) {
        if (embeddedCommentsVisible && readerMode.isContinuous()) autoPageTurning = false
    }
    ReaderLongStripDetectionEffect(container, comicId, sourceKey, chapterId, title, pages)
    Scaffold(
        modifier =
            Modifier
                .fillMaxSize()
                .onSecondaryClick {
                    if (!pages.isNullOrEmpty()) {
                        controlsVisible = true
                    }
                }.pointerInput(readerMode, showChapterPicker, showPagePicker, embeddedCommentsVisible) {
                    if (readerMode.isContinuous()) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (
                                event.type != PointerEventType.Scroll || event.keyboardModifiers.isCtrlPressed ||
                                showChapterPicker || showPagePicker || embeddedCommentsVisible
                            ) {
                                continue
                            }
                            val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                            val direction = if (delta.y != 0F) delta.y else delta.x
                            if (direction == 0F) continue
                            event.changes.forEach { change -> change.consume() }
                            volumeEventHandler(
                                if (direction > 0F) VolumeKeyEvent.Down else VolumeKeyEvent.Up,
                            )
                        }
                    }
                }.readerActivity(reportReaderActivity)
                .focusRequester(readerFocusRequester)
                .onPreviewKeyEvent { event ->
                    reportReaderActivity()
                    handleReaderKey(event)
                }.focusable(),
        containerColor = readerBackgroundColor,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            if (showChapterPicker && onChapterSelected != null) {
                ReaderChapterPicker(
                    groups = chapterGroups.ifEmpty { listOf(ReaderChapterGroup("", chapters)) },
                    navigationChapters = chapters,
                    currentChapterId = chapterId,
                    rightToLeft = rightToLeft,
                    onDismiss = { showChapterPicker = false },
                    onSelect = { selected, openAtEnd ->
                        showChapterPicker = false
                        onChapterSelected(selected, openAtEnd)
                    },
                )
            }
            ReaderDisplaySheet(
                show = showDisplaySheet,
                settings = settings,
                sliders = displaySliders,
                pagedMode = !readerMode.isContinuous(),
                pairingAvailable = !readerMode.isContinuous() && pageStep > 1,
                pairingShift = pairingShift,
                onSetting = { key, value ->
                    container.settingsStore.update { it.withReaderSetting(key, value, comicId, sourceKey) }
                },
                onPairingShift = { shift ->
                    if (comicId != null && sourceKey != null) {
                        container.settingsStore.update {
                            it.withReaderPairingShift(comicId, sourceKey, chapterId, shift)
                        }
                    }
                },
                onMoreSettings = onSettings,
                onDismiss = { showDisplaySheet = false },
            )
            ReaderPagePicker(
                show = showPagePicker,
                currentPage = currentPage,
                pageCount = pages?.size ?: 0,
                rightToLeft = rightToLeft,
                onDismiss = { showPagePicker = false },
                onPageSelected = { page ->
                    requestPage(page)
                    showPagePicker = false
                },
            )
            when {
                error != null -> {
                    MessageState(
                        stringResource(Res.string.failed_to_load_chapter),
                        message = error,
                        action = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (onChapterSelected != null && chapterGroups.any { it.chapters.isNotEmpty() }) {
                                    TextButton(
                                        stringResource(Res.string.collection_choose_chapter),
                                        onClick = { showChapterPicker = true },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                TextButton(
                                    stringResource(Res.string.back),
                                    onClick = onBack,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        },
                    )
                }

                pages == null -> {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(readerBackgroundColor),
                    )
                }

                pages.isEmpty() -> {
                    MessageState(
                        stringResource(Res.string.this_chapter_has_no_images),
                        action = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (onChapterSelected != null && chapterGroups.any { it.chapters.isNotEmpty() }) {
                                    TextButton(
                                        stringResource(Res.string.collection_choose_chapter),
                                        onClick = { showChapterPicker = true },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                TextButton(
                                    stringResource(Res.string.back),
                                    onClick = onBack,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        },
                    )
                }

                else -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        ReaderTapLayoutKey(tapLayouts, comicKey, chapterId, initialPage, pages) {
                            when (readerMode) {
                                ReaderMode.ContinuousTopToBottom,
                                ReaderMode.Webtoon,
                                -> {
                                    ContinuousReader(
                                        pages = pages,
                                        initialPage = currentPage,
                                        requestedPage = requestedPage,
                                        requestedPageRevision = requestedPageRevision,
                                        keyboardScrollCommand = keyboardScrollCommand,
                                        autoScroll = autoPageTurning && pageVisible,
                                        autoScrollSpeed = settings.readerAutoScrollSpeed,
                                        onAutoScrollEnd = ::finishAutoPageTurning,
                                        preloadCount = settings.preloadImageCount,
                                        prefetchEnabled = pageVisible,
                                        prefetchContext = prefetchContext,
                                        sourceKey = sourceKey,
                                        comicId = comicId,
                                        chapterId = chapterId,
                                        showPageNumber = settings.showPageNumberInReader,
                                        readerInfoStyle = readerInfoStyle,
                                        limitImageWidth = settings.limitImageWidth,
                                        scrollSpeed = settings.readerScrollSpeed,
                                        enableDoubleTap = settings.enableDoubleTapToZoom,
                                        enableTap = settings.enableTapToTurnPages,
                                        reverseTap = settings.reverseTapToTurnPages,
                                        onToggleControls = { controlsVisible = !controlsVisible },
                                        enableLongPress = settings.enableLongPressToZoom,
                                        longPressPosition = settings.longPressZoomPosition,
                                        quickCollectMode = settings.quickCollectImage,
                                        onQuickCollect =
                                            if (settings.quickCollectImage != "No") {
                                                { page ->
                                                    onToggleFavorite?.invoke(page)
                                                    favoriteRevision = !favoriteRevision
                                                }
                                            } else {
                                                null
                                            },
                                        onPreviousChapter =
                                            if (previousChapter != null && onChapterSelected != null) {
                                                { onChapterSelected(previousChapter.first, true) }
                                            } else {
                                                null
                                            },
                                        onNextChapter =
                                            if (nextChapter != null && onChapterSelected != null) {
                                                { onChapterSelected(nextChapter.first, false) }
                                            } else {
                                                null
                                            },
                                        embeddedComments = if (embedsCommentsAtEnd) embeddedComments else null,
                                        embeddedCommentsRequest = embeddedCommentsRequest,
                                        onEmbeddedExit = {
                                            requestPage(pages.lastIndex)
                                        },
                                        onEmbeddedVisibilityChanged = handleEmbeddedCommentsVisibility,
                                        onVisiblePagesChanged = { visibleImagePages = it },
                                        onPageChanged = { page ->
                                            pageStep = 1
                                            currentPage = page
                                            onPageChanged(page)
                                        },
                                    )
                                }

                                ReaderMode.ContinuousLeftToRight,
                                ReaderMode.ContinuousRightToLeft,
                                -> {
                                    HorizontalContinuousReader(
                                        pages = pages,
                                        initialPage = currentPage,
                                        requestedPage = requestedPage,
                                        requestedPageRevision = requestedPageRevision,
                                        keyboardScrollCommand = keyboardScrollCommand,
                                        autoScroll = autoPageTurning && pageVisible,
                                        autoScrollSpeed = settings.readerAutoScrollSpeed,
                                        onAutoScrollEnd = ::finishAutoPageTurning,
                                        reverseLayout = readerMode == ReaderMode.ContinuousRightToLeft,
                                        preloadCount = settings.preloadImageCount,
                                        prefetchEnabled = pageVisible,
                                        prefetchContext = prefetchContext,
                                        sourceKey = sourceKey,
                                        comicId = comicId,
                                        chapterId = chapterId,
                                        showPageNumber = settings.showPageNumberInReader,
                                        readerInfoStyle = readerInfoStyle,
                                        scrollSpeed = settings.readerScrollSpeed,
                                        enableDoubleTap = settings.enableDoubleTapToZoom,
                                        enableTap = settings.enableTapToTurnPages,
                                        reverseTap = settings.reverseTapToTurnPages,
                                        onToggleControls = { controlsVisible = !controlsVisible },
                                        enableLongPress = settings.enableLongPressToZoom,
                                        longPressPosition = settings.longPressZoomPosition,
                                        quickCollectMode = settings.quickCollectImage,
                                        onQuickCollect =
                                            if (settings.quickCollectImage != "No") {
                                                { page ->
                                                    onToggleFavorite?.invoke(page)
                                                    favoriteRevision = !favoriteRevision
                                                }
                                            } else {
                                                null
                                            },
                                        onPreviousChapter =
                                            if (previousChapter != null && onChapterSelected != null) {
                                                { onChapterSelected(previousChapter.first, true) }
                                            } else {
                                                null
                                            },
                                        onNextChapter =
                                            if (nextChapter != null && onChapterSelected != null) {
                                                { onChapterSelected(nextChapter.first, false) }
                                            } else {
                                                null
                                            },
                                        embeddedComments = if (embedsCommentsAtEnd) embeddedComments else null,
                                        embeddedCommentsRequest = embeddedCommentsRequest,
                                        onEmbeddedExit = {
                                            requestPage(pages.lastIndex)
                                        },
                                        onEmbeddedVisibilityChanged = handleEmbeddedCommentsVisibility,
                                        onVisiblePagesChanged = { visibleImagePages = it },
                                        onPageChanged = { page ->
                                            pageStep = 1
                                            currentPage = page
                                            onPageChanged(page)
                                        },
                                    )
                                }

                                else -> {
                                    PagedReader(
                                        pages = pages,
                                        initialPage = currentPage,
                                        requestedPage = requestedPage,
                                        requestedPageRevision = requestedPageRevision,
                                        reverseLayout = readerMode == ReaderMode.GalleryRightToLeft,
                                        vertical = readerMode == ReaderMode.GalleryTopToBottom,
                                        showPageNumber = settings.showPageNumberInReader,
                                        readerInfoStyle = readerInfoStyle,
                                        enableDoubleTap = settings.enableDoubleTapToZoom,
                                        enableTap = settings.enableTapToTurnPages,
                                        reverseTap = settings.reverseTapToTurnPages,
                                        onToggleControls = { controlsVisible = !controlsVisible },
                                        enableAnimation = settings.enablePageAnimation,
                                        enableLongPress = settings.enableLongPressToZoom,
                                        longPressPosition = settings.longPressZoomPosition,
                                        quickCollectMode = settings.quickCollectImage,
                                        preloadCount = settings.preloadImageCount,
                                        prefetchEnabled = pageVisible,
                                        prefetchContext = prefetchContext,
                                        imagesPerScreenPortrait = settings.readerScreenPicNumberForPortrait,
                                        imagesPerScreenLandscape = settings.readerScreenPicNumberForLandscape,
                                        showSingleFirst = settings.showSingleImageOnFirstPage,
                                        spreadOptions =
                                            ReaderSpreadOptions(
                                                widePageAlone = settings.readerWidePageAlone,
                                                pairingShift = pairingShift,
                                                pageMargin = { displaySliders.pageMargin.value / 100F },
                                                onGroupsChanged = { groups -> pagedGroups = groups },
                                            ),
                                        sourceKey = sourceKey,
                                        comicId = comicId,
                                        chapterId = chapterId,
                                        onQuickCollect = { page ->
                                            onToggleFavorite?.invoke(page)
                                            favoriteRevision = !favoriteRevision
                                        },
                                        embeddedComments = if (embedsCommentsAtEnd) embeddedComments else null,
                                        embeddedCommentsRequest = embeddedCommentsRequest,
                                        onEmbeddedExit = {
                                            requestPage(pages.lastIndex)
                                        },
                                        onEmbeddedVisibilityChanged = handleEmbeddedCommentsVisibility,
                                        onVisiblePagesChanged = { visibleImagePages = it },
                                        onPreviousChapter =
                                            if (previousChapter != null && onChapterSelected != null) {
                                                { onChapterSelected(previousChapter.first, true) }
                                            } else {
                                                null
                                            },
                                        onNextChapter =
                                            if (nextChapter != null && onChapterSelected != null) {
                                                { onChapterSelected(nextChapter.first, false) }
                                            } else {
                                                null
                                            },
                                        onPageStepChanged = { step -> pageStep = step },
                                        onPageChanged = { page ->
                                            currentPage = page
                                            onPageChanged(page)
                                        },
                                    )
                                }
                            }
                        }
                        ReaderNightFilterOverlay(settings) { displaySliders.nightFilterIntensity.value }
                        if (
                            settings.enableClockAndBatteryInfoInReader && !embeddedCommentsVisible &&
                            !controlsVisible
                        ) {
                            Row(
                                modifier =
                                    Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .windowInsetsPadding(
                                            WindowInsets.systemBars
                                                .union(WindowInsets.displayCutout)
                                                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                                        ).padding(
                                            start = 12.dp,
                                            top = 8.dp,
                                            end = 12.dp,
                                        ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier.weight(1F).padding(end = 16.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    currentChapterTitle?.let { chapterTitle ->
                                        ReaderInfoText(
                                            text = chapterTitle,
                                            style = readerInfoStyle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                ReaderStatusInfo(
                                    batteryLevelProvider = { container.platformServices.batteryLevel },
                                    style = readerInfoStyle,
                                )
                            }
                        }
                        val canOpenNextAtEnd = nextChapter != null && onChapterSelected != null
                        if (
                            !embeddedCommentsVisible && !controlsVisible && !embedsCommentsAtEnd && isAtEnd &&
                            (onComments != null || canOpenNextAtEnd)
                        ) {
                            ReaderEndActions(
                                backdrop = readerInfoBackdrop,
                                rightToLeft = rightToLeft,
                                canOpenComments = onComments != null,
                                canOpenNextChapter = canOpenNextAtEnd,
                                onComments = { onComments?.invoke() },
                                onNextChapter = {
                                    nextChapter?.let { chapter -> onChapterSelected?.invoke(chapter.first, false) }
                                },
                            )
                        }
                    }
                }
            }
            if (entryHeroVisible) {
                ReaderLoadingHero(
                    key = comicKey,
                    title = title,
                    cover = cover,
                    sourceKey = sourceKey,
                    backgroundColor = readerBackgroundColor,
                    contentColor = readerContentColor,
                )
            }
            ReaderControlOverlays(
                visible = controlsVisible && pages != null && !entryHeroVisible && !embeddedCommentsVisible,
                visibilityTransition = controlsTransition,
                title = title,
                backdrop = readerInfoBackdrop,
                currentPage = currentPage,
                pageCount = pages?.size ?: 0,
                rightToLeft = rightToLeft,
                actions =
                    buildList {
                        if (onToggleFavorite != null) {
                            val favoriteSelected = favoriteRevision.let { isPageFavorite?.invoke(currentPage) == true }
                            add(
                                ReaderToolbarAction(
                                    key = "favorite",
                                    icon = if (favoriteSelected) MiuixIcons.Symbol.FavoritesFill.vector else MiuixIcons.Symbol.Favorites.vector,
                                    label = localizedString(if (favoriteSelected) "Unfavorite" else "Favorite"),
                                    selected = favoriteSelected,
                                    onClick = {
                                        onToggleFavorite(currentPage)
                                        favoriteRevision = !favoriteRevision
                                        controlsVisible = true
                                    },
                                ),
                            )
                        }
                        if (chapters.isNotEmpty() && onChapterSelected != null) {
                            add(
                                ReaderToolbarAction(
                                    key = "chapters",
                                    icon = MiuixIcons.Symbol.ListView.vector,
                                    label = stringResource(Res.string.chapters),
                                    onClick = {
                                        controlsVisible = false
                                        showChapterPicker = true
                                    },
                                ),
                            )
                        }
                        add(
                            ReaderToolbarAction(
                                key = "auto",
                                icon = VeneraIcons.AutoPageTurning.forState(autoPageTurning),
                                label = localizedString("Auto Page Turning"),
                                description =
                                    localizedString(
                                        if (autoPageTurning) "Stop Auto Page Turning" else "Auto Page Turning",
                                    ),
                                selected = autoPageTurning,
                                onClick = {
                                    autoPageTurning = !autoPageTurning
                                    controlsVisible = true
                                },
                            ),
                        )
                        if (container.platformServices.platform == AppPlatform.Android) {
                            add(
                                ReaderToolbarAction(
                                    key = "rotate",
                                    icon = MiuixIcons.Symbol.RotateLeft.vector,
                                    label = stringResource(Res.string.screen_rotation),
                                    onClick = {
                                        if (!container.platformServices.cycleScreenOrientation()) {
                                            actionMessage = screenRotationUnavailableMessage
                                        }
                                    },
                                ),
                            )
                        } else {
                            add(
                                ReaderToolbarAction(
                                    key = "fullscreen",
                                    icon = MiuixIcons.Symbol.ScreenMirroring.vector,
                                    label = stringResource(Res.string.full_screen),
                                    onClick = {
                                        if (!container.platformServices.toggleFullScreen()) {
                                            actionMessage = fullScreenUnavailableMessage
                                        }
                                    },
                                ),
                            )
                        }
                        add(
                            ReaderToolbarAction(
                                key = "save",
                                icon = MiuixIcons.Symbol.Download.vector,
                                label = stringResource(Res.string.save_image),
                                enabled = !savingImage,
                                onClick = { requestImageAction(ReaderImageAction.Save) },
                                onLongPress = { requestImageAction(ReaderImageAction.SaveAs) },
                                longPressLabel = stringResource(Res.string.reader_image_save_once),
                            ),
                        )
                        add(
                            ReaderToolbarAction(
                                key = "share",
                                icon = MiuixIcons.Symbol.Share.vector,
                                label = stringResource(Res.string.share),
                                enabled = !savingImage,
                                onClick = { requestImageAction(ReaderImageAction.Share) },
                            ),
                        )
                        if (container.platformServices.platform != AppPlatform.Android) {
                            add(
                                ReaderToolbarAction(
                                    key = "copy",
                                    icon = MiuixIcons.Symbol.Copy.vector,
                                    label = stringResource(Res.string.copy_image),
                                    enabled = !savingImage,
                                    onClick = { requestImageAction(ReaderImageAction.Copy) },
                                ),
                            )
                        }
                    },
                canOpenComments = onComments != null,
                canOpenSettings = true,
                canOpenPreviousChapter = previousChapter != null && onChapterSelected != null,
                canOpenNextChapter = nextChapter != null && onChapterSelected != null,
                onBack = onBack,
                onPageSelected = { page ->
                    requestPage(page)
                    controlsVisible = true
                },
                onPagePicker = { showPagePicker = true },
                onComments = {
                    controlsVisible = false
                    if (embedsCommentsAtEnd) {
                        embeddedCommentsRequest++
                    } else {
                        onComments?.invoke()
                    }
                },
                onSettings = {
                    controlsVisible = false
                    showDisplaySheet = true
                },
                onPreviousChapter = {
                    previousChapter?.let { chapter -> onChapterSelected?.invoke(chapter.first, true) }
                },
                onNextChapter = {
                    nextChapter?.let { chapter -> onChapterSelected?.invoke(chapter.first, false) }
                },
            )
        }
    }
}

@Composable
private fun ReaderPagePicker(
    show: Boolean,
    currentPage: Int,
    pageCount: Int,
    rightToLeft: Boolean,
    onDismiss: () -> Unit,
    onPageSelected: (Int) -> Unit,
) {
    val lastPage = (pageCount - 1).coerceAtLeast(0)
    var selectedPage by remember(show, currentPage, pageCount) {
        mutableFloatStateOf(currentPage.coerceIn(0, lastPage).toFloat())
    }
    AppDialog(
        show = show,
        title = stringResource(Res.string.page),
        onDismissRequest = onDismiss,
        dismissText = stringResource(Res.string.cancel),
        confirmText = stringResource(Res.string.done),
        onConfirm = {
            onPageSelected(selectedPage.roundToInt().coerceIn(0, lastPage))
        },
    ) {
        Text(
            text = "${selectedPage.roundToInt() + 1}/$pageCount",
            style = MiuixTheme.textStyles.body1,
        )
        if (pageCount > 1) {
            Slider(
                value = selectedPage,
                onValueChange = { selectedPage = it },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                valueRange = 0F..lastPage.toFloat(),
                steps = (pageCount - 2).coerceAtLeast(0),
                reverseDirection = rightToLeft,
            )
        }
    }
}

@Composable
private fun ReaderChapterPicker(
    groups: List<ReaderChapterGroup>,
    navigationChapters: List<Pair<String, String>>,
    currentChapterId: String?,
    rightToLeft: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String, Boolean) -> Unit,
) {
    var selectedGroupIndex by remember(groups, currentChapterId) {
        mutableIntStateOf(
            groups
                .indexOfFirst { group -> group.chapters.any { (id, _) -> id == currentChapterId } }
                .coerceAtLeast(0),
        )
    }
    val visibleGroupIndex = selectedGroupIndex.coerceIn(0, groups.lastIndex.coerceAtLeast(0))
    val chapters = groups.getOrNull(visibleGroupIndex)?.chapters.orEmpty()
    val currentChapterInSelectedGroup = chapters.any { (id, _) -> id == currentChapterId }
    val defaultChapterGroupTitle = stringResource(Res.string.default)
    val chapterGroupTitles = groups.map { group -> group.title.ifBlank { defaultChapterGroupTitle } }
    val listState = rememberLazyListState()
    LaunchedEffect(chapters, currentChapterId) {
        if (chapters.isNotEmpty()) {
            listState.scrollToItem(chapters.indexOfFirst { it.first == currentChapterId }.coerceAtLeast(0))
        }
    }
    AppDialog(
        show = true,
        title = stringResource(Res.string.chapters),
        onDismissRequest = onDismiss,
        dismissText = stringResource(Res.string.cancel),
        scrollable = false,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1F, fill = false),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (groups.size > 1) {
                AppTabRow(
                    tabs = chapterGroupTitles,
                    selectedTabIndex = visibleGroupIndex,
                    onTabSelected = { index -> selectedGroupIndex = index },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReaderHorizontalSide.entries.forEach { side ->
                    val direction = readerNavigationDirectionForHorizontalSide(side, rightToLeft)
                    val targetChapter =
                        if (currentChapterInSelectedGroup) {
                            readerChapterTarget(navigationChapters, currentChapterId, direction)
                        } else {
                            null
                        }
                    ReaderChapterNavigationAction(
                        icon =
                            if (side == ReaderHorizontalSide.Left) {
                                MiuixIcons.Symbol.ChevronBackward.vector
                            } else {
                                MiuixIcons.Symbol.ChevronForward.vector
                            },
                        label =
                            if (direction == ReaderNavigationDirection.Previous) {
                                stringResource(Res.string.previous_chapter)
                            } else {
                                stringResource(Res.string.next_chapter)
                            },
                        modifier = Modifier.weight(1F),
                        enabled = targetChapter != null,
                        onClick = {
                            targetChapter?.let { (id, _) ->
                                onSelect(id, direction == ReaderNavigationDirection.Previous)
                            }
                        },
                    )
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1F, fill = false).heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(chapters, key = { (id, _) -> id }) { (id, title) ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        RadioButtonPreference(
                            title = title,
                            selected = id == currentChapterId,
                            onClick = { onSelect(id, false) },
                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderChapterNavigationAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            modifier = Modifier.padding(start = 6.dp),
            style = MiuixTheme.textStyles.body2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private data class ReaderEmbeddedCommentsActions(
    val onExit: () -> Unit,
    val onAdvance: (() -> Unit)?,
    val advanceDirection: ReaderAdvanceDirection,
    val isVisible: Boolean,
)

@Composable
private fun PagedReader(
    pages: List<String>,
    initialPage: Int,
    requestedPage: Int,
    requestedPageRevision: Int,
    reverseLayout: Boolean,
    vertical: Boolean,
    showPageNumber: Boolean,
    readerInfoStyle: ReaderInfoStyle,
    enableDoubleTap: Boolean,
    enableTap: Boolean,
    reverseTap: Boolean,
    onToggleControls: () -> Unit,
    enableAnimation: Boolean,
    enableLongPress: Boolean,
    longPressPosition: String,
    quickCollectMode: String,
    preloadCount: Int,
    prefetchEnabled: Boolean,
    prefetchContext: ReaderPrefetchContext,
    imagesPerScreenPortrait: Int,
    imagesPerScreenLandscape: Int,
    showSingleFirst: Boolean,
    spreadOptions: ReaderSpreadOptions,
    sourceKey: String?,
    comicId: String?,
    chapterId: String?,
    onQuickCollect: (Int) -> Unit,
    embeddedComments: (@Composable (ReaderEmbeddedCommentsActions) -> Unit)?,
    embeddedCommentsRequest: Int,
    onEmbeddedExit: () -> Unit,
    onEmbeddedVisibilityChanged: (Boolean) -> Unit,
    onVisiblePagesChanged: (List<Int>) -> Unit,
    onPreviousChapter: (() -> Unit)?,
    onNextChapter: (() -> Unit)?,
    onPageStepChanged: (Int) -> Unit,
    onPageChanged: (Int) -> Unit,
) {
    val notifyVisiblePages by rememberUpdatedState(onVisiblePagesChanged)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val imagesPerScreen =
            if (maxWidth > maxHeight) imagesPerScreenLandscape else imagesPerScreenPortrait
        val pageStep = imagesPerScreen.coerceIn(1, 5)
        val imageAspectRatios = remember(pages) { mutableStateMapOf<Int, Float>() }
        val aspectRatioFailures = remember(pages) { mutableStateMapOf<Int, Boolean>() }
        val onImageSizeAvailable: (Int, Int, Int) -> Unit = { page, width, height ->
            val aspectRatio = readerImageAspectRatio(width, height)
            if (aspectRatio == null) {
                if (aspectRatioFailures.put(page, true) == null) {
                    AppLogger.warning(
                        "ReaderLayout",
                        "Reader image ${page + 1} reported an invalid intrinsic size: ${width}x$height",
                    )
                }
            } else if (imageAspectRatios[page] != aspectRatio) {
                imageAspectRatios[page] = aspectRatio
                aspectRatioFailures.remove(page)
            }
        }
        val onImageSizeFailed: (Int, Throwable) -> Unit = { page, throwable ->
            if (aspectRatioFailures.put(page, true) == null) {
                AppLogger.warning(
                    "ReaderLayout",
                    "Could not resolve the intrinsic size of reader image ${page + 1}; using fallback ratio",
                    throwable,
                )
            }
        }
        val widePages by remember(imageAspectRatios) {
            derivedStateOf { imageAspectRatios.filterValues(::readerPageIsWide).keys }
        }
        val effectiveWidePages = if (spreadOptions.widePageAlone) widePages else emptySet()
        val targetGroups =
            remember(
                pages,
                pageStep,
                showSingleFirst,
                embeddedComments != null,
                onPreviousChapter != null,
                onNextChapter != null,
                effectiveWidePages,
                spreadOptions.pairingShift,
            ) {
                buildPagedReaderGroups(
                    pageCount = pages.size,
                    pageStep = pageStep,
                    showSingleFirst = showSingleFirst,
                    includeComments = embeddedComments != null,
                    includePreviousChapter = onPreviousChapter != null,
                    includeNextChapter = onNextChapter != null,
                    isWidePage = effectiveWidePages::contains,
                    pairingShift = spreadOptions.pairingShift,
                )
            }
        val initialGroup = readerGroupForPage(targetGroups, initialPage)
        key(
            pageStep,
            showSingleFirst,
            pages.size,
            embeddedComments != null,
            onPreviousChapter != null,
            onNextChapter != null,
        ) {
            val anchoredGroups = remember { ReaderAnchoredGroups(targetGroups) }
            val groups = anchoredGroups.groups
            val pagerState = rememberPagerState(initialPage = initialGroup, pageCount = groups::size)
            ReaderGroupAnchorEffect(anchoredGroups, targetGroups, pagerState)
            LaunchedEffect(groups) { spreadOptions.onGroupsChanged(groups) }
            val scope = rememberCoroutineScope()
            val requestedGroup = readerGroupForPage(groups, requestedPage)
            var prefetchViewport by
                remember(
                    groups,
                    prefetchContext.chapterId,
                    prefetchContext.initialDirection,
                ) {
                    mutableStateOf(
                        initialReaderPrefetchViewport(
                            readerImagePages(groups[readerGroupForPage(groups, initialPage)], pages.size),
                            prefetchContext.initialDirection,
                        ),
                    )
                }
            DisposableEffect(Unit) {
                onDispose { onEmbeddedVisibilityChanged(false) }
            }
            LaunchedEffect(pageStep) { onPageStepChanged(pageStep) }
            ReaderPageRequestEffect(requestedGroup, requestedPageRevision) { group ->
                if (enableAnimation) {
                    pagerState.animateScrollToPage(group)
                } else {
                    pagerState.scrollToPage(group)
                }
            }
            ReaderCommentsRequestEffect(embeddedCommentsRequest) {
                val target =
                    groups.indexOfFirst { group ->
                        group.firstOrNull() == CHAPTER_COMMENTS_SENTINEL
                    }
                if (target < 0 || target == pagerState.currentPage) return@ReaderCommentsRequestEffect
                if (enableAnimation) pagerState.animateScrollToPage(target) else pagerState.scrollToPage(target)
            }
            LaunchedEffect(pagerState, groups, pages) {
                snapshotFlow {
                    Triple(
                        pagerState.currentPage,
                        pagerState.settledPage,
                        pagerState.isScrollInProgress,
                    )
                }.distinctUntilChanged()
                    .collect { (group, settledGroup, scrollInProgress) ->
                        val indices = groups[group]
                        notifyVisiblePages(readerImagePages(indices, pages.size))
                        prefetchViewport =
                            advanceReaderPrefetchViewport(
                                previous = prefetchViewport,
                                visiblePages = readerImagePages(indices, pages.size),
                            )
                        val embedded = indices.firstOrNull() == CHAPTER_COMMENTS_SENTINEL
                        onEmbeddedVisibilityChanged(embedded)
                        when (readerNavigationDirectionForChapterSentinel(indices)) {
                            ReaderNavigationDirection.Previous -> {
                                if (!scrollInProgress && group == settledGroup) onPreviousChapter?.invoke()
                            }

                            ReaderNavigationDirection.Next -> {
                                if (!scrollInProgress && group == settledGroup) onNextChapter?.invoke()
                            }

                            null -> {
                                if (!isChapterCommentsGroup(indices)) {
                                    indices.firstOrNull()?.let { firstVisiblePage ->
                                        onPageChanged(
                                            readerProgressPage(
                                                firstVisiblePage = firstVisiblePage,
                                                lastPage = pages.lastIndex,
                                                lastPageFullyVisible =
                                                    !scrollInProgress && group == settledGroup &&
                                                        pages.lastIndex in indices,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                val pageContent: @Composable (Int) -> Unit = { groupIndex ->
                    val rawIndices = groups[groupIndex]
                    if (rawIndices.firstOrNull() == CHAPTER_COMMENTS_SENTINEL) {
                        val onAdvance: (() -> Unit)? =
                            readerAdvanceTargetGroup(groups, groupIndex)?.let { targetGroup ->
                                {
                                    if (
                                        pagerState.currentPage == groupIndex &&
                                        !pagerState.isScrollInProgress
                                    ) {
                                        scope.launch {
                                            if (enableAnimation) {
                                                pagerState.animateScrollToPage(targetGroup)
                                            } else {
                                                pagerState.scrollToPage(targetGroup)
                                            }
                                        }
                                    }
                                }
                            }
                        embeddedComments?.invoke(
                            ReaderEmbeddedCommentsActions(
                                onExit = onEmbeddedExit,
                                onAdvance = onAdvance,
                                isVisible = pagerState.currentPage == groupIndex && !pagerState.isScrollInProgress,
                                advanceDirection =
                                    readerAdvanceVisualDirection(
                                        vertical = vertical,
                                        reverseLayout = reverseLayout,
                                    ),
                            ),
                        )
                    } else if (rawIndices.first() < 0) {
                        Box(modifier = Modifier.fillMaxSize())
                    } else {
                        val indices = if (reverseLayout) rawIndices.asReversed() else rawIndices
                        val navigatePage: ((Boolean) -> Unit)? =
                            if (enableTap) {
                                { next ->
                                    var direction = readerNavigationDirection(next)
                                    if (reverseTap) direction = direction.opposite()
                                    val target =
                                        (pagerState.currentPage + direction.delta)
                                            .coerceIn(groups.indices)
                                    scope.launch {
                                        if (enableAnimation) {
                                            pagerState.animateScrollToPage(target)
                                        } else {
                                            pagerState.scrollToPage(target)
                                        }
                                    }
                                }
                            } else {
                                null
                            }
                        PagedReaderSpread(
                            pages = pages,
                            indices = indices,
                            imageAspectRatios = imageAspectRatios,
                            aspectRatioFailures = aspectRatioFailures,
                            sourceKey = sourceKey,
                            comicId = comicId,
                            chapterId = chapterId,
                            enableDoubleTap = enableDoubleTap,
                            enableLongPress = enableLongPress,
                            longPressPosition = longPressPosition,
                            quickCollectMode = quickCollectMode,
                            vertical = vertical,
                            pageMargin = spreadOptions.pageMargin,
                            onQuickCollect = onQuickCollect,
                            onToggleControls = onToggleControls,
                            onTap = navigatePage,
                            onImageSizeAvailable = onImageSizeAvailable,
                            onImageSizeFailed = onImageSizeFailed,
                        )
                    }
                }
                if (vertical) {
                    VerticalPager(
                        state = pagerState,
                        reverseLayout = reverseLayout,
                        userScrollEnabled = true,
                        beyondViewportPageCount = READER_PAGER_BEYOND_VIEWPORT_GROUPS,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .captureVeneraBackdrop(readerInfoStyle.backdrop),
                    ) { groupIndex -> pageContent(groupIndex) }
                } else {
                    HorizontalPager(
                        state = pagerState,
                        reverseLayout = reverseLayout,
                        userScrollEnabled = true,
                        beyondViewportPageCount = READER_PAGER_BEYOND_VIEWPORT_GROUPS,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .captureVeneraBackdrop(readerInfoStyle.backdrop),
                    ) { groupIndex -> pageContent(groupIndex) }
                }
                val pageLabel = readerPageLabel(groups[pagerState.currentPage], pages.size)
                if (showPageNumber && pageLabel != null) {
                    ReaderInfoText(
                        text = pageLabel,
                        style = readerInfoStyle,
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .windowInsetsPadding(
                                    WindowInsets.systemBars
                                        .union(WindowInsets.displayCutout)
                                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                                ).padding(16.dp),
                    )
                }
            }
            ReaderImagePrefetchEffect(
                pages = pages,
                viewport = prefetchViewport,
                preloadCount = preloadCount,
                enabled = prefetchEnabled,
                context = prefetchContext,
            )
        }
    }
}

private const val READER_PAGER_BEYOND_VIEWPORT_GROUPS = 1

internal fun readerChapterTarget(
    chapters: List<Pair<String, String>>,
    currentChapterId: String?,
    direction: ReaderNavigationDirection,
): Pair<String, String>? {
    val currentIndex = chapters.indexOfFirst { (id, _) -> id == currentChapterId }
    if (currentIndex !in chapters.indices) return null
    return chapters.getOrNull(currentIndex + direction.delta)
}

enum class ReaderAdvanceDirection {
    Left,
    Right,
    Down,
}

internal fun readerAdvanceVisualDirection(
    vertical: Boolean,
    reverseLayout: Boolean,
): ReaderAdvanceDirection =
    when {
        vertical -> ReaderAdvanceDirection.Down
        reverseLayout -> ReaderAdvanceDirection.Left
        else -> ReaderAdvanceDirection.Right
    }

internal fun readerNavigationDirectionForOutwardDrag(
    delta: Float,
    horizontal: Boolean,
    reverseLayout: Boolean,
): ReaderNavigationDirection? {
    if (delta == 0F) return null
    val pointsTowardPrevious =
        if (horizontal && reverseLayout) {
            delta < 0F
        } else {
            delta > 0F
        }
    return if (pointsTowardPrevious) {
        ReaderNavigationDirection.Previous
    } else {
        ReaderNavigationDirection.Next
    }
}

internal fun readerNavigationDirectionForChapterSentinel(group: List<Int>): ReaderNavigationDirection? =
    when (group.firstOrNull()) {
        PREVIOUS_CHAPTER_SENTINEL -> ReaderNavigationDirection.Previous
        NEXT_CHAPTER_SENTINEL -> ReaderNavigationDirection.Next
        else -> null
    }

internal fun readerSliderPosition(
    currentPage: Int,
    pageCount: Int,
): Int {
    val lastPage = (pageCount - 1).coerceAtLeast(0)
    return currentPage.coerceIn(0, lastPage)
}

internal fun readerPageFromSlider(
    sliderPosition: Int,
    pageCount: Int,
): Int {
    val lastPage = (pageCount - 1).coerceAtLeast(0)
    return sliderPosition.coerceIn(0, lastPage)
}

internal fun readerProgressPage(
    firstVisiblePage: Int,
    lastPage: Int,
    lastPageFullyVisible: Boolean,
): Int =
    if (lastPage >= 0 && lastPageFullyVisible) {
        lastPage
    } else {
        firstVisiblePage
    }

internal fun readerItemIsFullyVisible(
    offset: Int,
    size: Int,
    viewportStartOffset: Int,
    viewportEndOffset: Int,
): Boolean =
    size > 0 &&
        offset >= viewportStartOffset &&
        offset.toLong() + size <= viewportEndOffset.toLong()

internal fun readerBackgroundIsDark(
    mode: String,
    systemInDarkTheme: Boolean,
): Boolean =
    when (mode) {
        "light" -> false
        "dark" -> true
        else -> systemInDarkTheme
    }

internal fun isChapterCommentsGroup(group: List<Int>): Boolean =
    group.firstOrNull() == CHAPTER_COMMENTS_SENTINEL

internal fun readerGroupForPage(
    groups: List<List<Int>>,
    page: Int,
): Int = groups.indexOfFirst { group -> page in group }.coerceAtLeast(0)

internal fun readerAdvanceTargetGroup(
    groups: List<List<Int>>,
    currentGroup: Int,
): Int? {
    if (!isChapterCommentsGroup(groups.getOrNull(currentGroup).orEmpty())) return null
    return (currentGroup + 1).takeIf { target -> target in groups.indices }
}

internal data class ReaderPrefetchViewport(
    val generation: Long,
    val visiblePages: List<Int>,
    val direction: ReaderNavigationDirection,
)

internal fun readerImagePages(
    group: Iterable<Int>,
    pageCount: Int,
): List<Int> =
    group
        .filter { page -> page in 0 until pageCount.coerceAtLeast(0) }
        .distinct()
        .sorted()

internal fun readerPageLabel(
    group: Iterable<Int>,
    imagePageCount: Int,
): String? {
    val visiblePages = readerImagePages(group, imagePageCount)
    if (visiblePages.isEmpty()) return null
    val current =
        if (visiblePages.size == 1) {
            "${visiblePages.first() + 1}"
        } else {
            "${visiblePages.first() + 1}-${visiblePages.last() + 1}"
        }
    return "$current / $imagePageCount"
}

internal fun initialReaderPrefetchViewport(
    visiblePages: Iterable<Int>,
    direction: ReaderNavigationDirection = ReaderNavigationDirection.Next,
): ReaderPrefetchViewport =
    ReaderPrefetchViewport(
        generation = 0L,
        visiblePages = visiblePages.filter { page -> page >= 0 }.distinct().sorted(),
        direction = direction,
    )

internal fun advanceReaderPrefetchViewport(
    previous: ReaderPrefetchViewport,
    visiblePages: Iterable<Int>,
): ReaderPrefetchViewport {
    val normalized = visiblePages.filter { page -> page >= 0 }.distinct().sorted()
    val previousAnchor = previous.visiblePages.firstOrNull()
    val currentAnchor = normalized.firstOrNull()
    val direction =
        when {
            previousAnchor == null || currentAnchor == null -> previous.direction
            currentAnchor > previousAnchor -> ReaderNavigationDirection.Next
            currentAnchor < previousAnchor -> ReaderNavigationDirection.Previous
            else -> previous.direction
        }
    if (normalized == previous.visiblePages && direction == previous.direction) return previous
    return ReaderPrefetchViewport(
        generation = previous.generation + 1L,
        visiblePages = normalized,
        direction = direction,
    )
}

internal fun readerPrefetchTargets(
    pageCount: Int,
    visiblePages: Iterable<Int>,
    preloadImageCount: Int,
    direction: ReaderNavigationDirection,
    reverseReserve: Int = 1,
): List<Int> {
    val safePageCount = pageCount.coerceAtLeast(0)
    val visible = readerImagePages(visiblePages, safePageCount)
    val targetCount = preloadImageCount.coerceIn(0, (safePageCount - visible.size).coerceAtLeast(0))
    if (visible.isEmpty() || targetCount == 0) return emptyList()

    val forward = ((visible.last() + 1) until safePageCount)
    val backward = (visible.first() - 1 downTo 0)
    val primary =
        if (direction == ReaderNavigationDirection.Next) {
            forward.iterator()
        } else {
            backward.iterator()
        }
    val secondary =
        if (direction == ReaderNavigationDirection.Next) {
            backward.iterator()
        } else {
            forward.iterator()
        }
    val reservedForSecondary =
        if (targetCount > 1 && primary.hasNext() && secondary.hasNext()) {
            reverseReserve.coerceIn(0, targetCount - 1)
        } else {
            0
        }
    val targets = ArrayList<Int>(targetCount)
    repeat(targetCount - reservedForSecondary) {
        if (primary.hasNext()) targets += primary.next()
    }
    repeat(reservedForSecondary) {
        if (secondary.hasNext()) targets += secondary.next()
    }
    while (targets.size < targetCount && primary.hasNext()) targets += primary.next()
    while (targets.size < targetCount && secondary.hasNext()) targets += secondary.next()
    return targets
}

internal data class ReaderAdjacentChapterPrefetchTarget(
    val chapterId: String,
    val direction: ReaderNavigationDirection,
)

internal fun readerAdjacentPreloadDirections(scope: ReaderPreloadScope): List<ReaderNavigationDirection> =
    when (scope) {
        ReaderPreloadScope.CurrentChapter -> {
            emptyList()
        }

        ReaderPreloadScope.PreviousChapter -> {
            listOf(ReaderNavigationDirection.Previous)
        }

        ReaderPreloadScope.NextChapter -> {
            listOf(ReaderNavigationDirection.Next)
        }

        ReaderPreloadScope.PreviousAndNextChapters -> {
            listOf(ReaderNavigationDirection.Previous, ReaderNavigationDirection.Next)
        }
    }

internal fun readerAdjacentChapterPrefetchTargets(
    chapters: List<Pair<String, String>>,
    currentChapterId: String?,
    scope: ReaderPreloadScope,
): List<ReaderAdjacentChapterPrefetchTarget> =
    readerAdjacentPreloadDirections(scope).mapNotNull { direction ->
        readerChapterTarget(chapters, currentChapterId, direction)?.let { (chapterId, _) ->
            ReaderAdjacentChapterPrefetchTarget(chapterId, direction)
        }
    }

internal fun readerChapterBoundaryPrefetchPages(
    pageCount: Int,
    targetCount: Int,
    direction: ReaderNavigationDirection,
): List<Int> {
    val safePageCount = pageCount.coerceAtLeast(0)
    val safeTargetCount = targetCount.coerceIn(0, safePageCount)
    if (safeTargetCount == 0) return emptyList()
    return if (direction == ReaderNavigationDirection.Next) {
        (0 until safeTargetCount).toList()
    } else {
        (safePageCount - 1 downTo safePageCount - safeTargetCount).toList()
    }
}

internal fun isReaderPrefetchGenerationCurrent(
    expected: Long,
    current: Long,
): Boolean = expected == current

internal fun readerPrefetchPagesToRetain(
    visiblePages: Iterable<Int>,
    targets: Iterable<Int>,
): Set<Int> = (visiblePages + targets).toSet()

private data class ReaderPrefetchImageKey(
    val chapterId: String,
    val page: Int,
)

private data class ReaderPrefetchImageTarget(
    val key: ReaderPrefetchImageKey,
    val imageKey: String,
)

private data class ReaderPrefetchContext(
    val coordinator: ReaderImagePrefetchCoordinator,
    val chapterPageCache: ReaderChapterPageCache?,
    val chapters: List<Pair<String, String>>,
    val chapterId: String?,
    val preloadScope: ReaderPreloadScope,
    val initialDirection: ReaderNavigationDirection,
)

private class ReaderImagePrefetchCoordinator(
    private val scope: CoroutineScope,
    private val imageRepository: ImageRepository,
    sourceKey: String?,
    comicId: String?,
) {
    private val sourceKey = sourceKey?.takeIf { it.isNotBlank() && it != "local" }
    private val comicId = comicId?.takeIf(String::isNotBlank)
    private val lock = Any()
    private val jobs = mutableMapOf<ReaderPrefetchImageKey, Job>()

    fun update(
        enabled: Boolean,
        visiblePages: Set<ReaderPrefetchImageKey>,
        targets: List<ReaderPrefetchImageTarget>,
        pruneStale: Boolean = true,
    ) {
        val resolvedSourceKey = sourceKey
        val resolvedComicId = comicId
        if (!enabled || resolvedSourceKey == null || resolvedComicId == null) {
            cancelAll()
            return
        }

        if (pruneStale) {
            val retainedPages = visiblePages + targets.map(ReaderPrefetchImageTarget::key)
            val staleJobs =
                synchronized(lock) {
                    jobs.keys
                        .filterNot(retainedPages::contains)
                        .mapNotNull(jobs::remove)
                }
            staleJobs.forEach(Job::cancel)
        }

        targets.forEach { target ->
            lateinit var job: Job
            job =
                scope.launch(start = CoroutineStart.LAZY) {
                    try {
                        imageRepository.prefetchReaderImage(
                            sourceKey = resolvedSourceKey,
                            imageKey = target.imageKey,
                            comicId = resolvedComicId,
                            chapterId = target.key.chapterId,
                            page = target.key.page + 1,
                        )
                    } catch (throwable: Throwable) {
                        if (throwable is CancellationException) throw throwable
                        AppLogger.warning(
                            "ReaderPrefetch",
                            "Could not prefetch reader image ${target.key.page + 1} " +
                                "from chapter ${target.key.chapterId}",
                            throwable,
                        )
                    } finally {
                        synchronized(lock) {
                            if (jobs[target.key] === job) jobs.remove(target.key)
                        }
                    }
                }
            val accepted =
                synchronized(lock) {
                    if (jobs.containsKey(target.key)) {
                        false
                    } else {
                        jobs[target.key] = job
                        true
                    }
                }
            if (accepted) job.start() else job.cancel()
        }
    }

    fun cancelAll() {
        val activeJobs =
            synchronized(lock) {
                jobs.values.toList().also { jobs.clear() }
            }
        activeJobs.forEach(Job::cancel)
    }
}

@Composable
private fun ReaderImagePrefetchEffect(
    pages: List<String>,
    viewport: ReaderPrefetchViewport,
    preloadCount: Int,
    enabled: Boolean,
    context: ReaderPrefetchContext,
) {
    LaunchedEffect(context, pages, enabled, viewport, preloadCount) {
        val currentChapterId = context.chapterId.orEmpty()
        val visiblePages = readerImagePages(viewport.visiblePages, pages.size)
        val visibleKeys =
            visiblePages
                .mapTo(mutableSetOf()) { page -> ReaderPrefetchImageKey(currentChapterId, page) }
        val currentTargets =
            readerPrefetchTargets(
                pageCount = pages.size,
                visiblePages = visiblePages,
                preloadImageCount = preloadCount,
                direction = viewport.direction,
            ).mapNotNull { page ->
                pages.getOrNull(page)?.let { imageKey ->
                    ReaderPrefetchImageTarget(
                        key = ReaderPrefetchImageKey(currentChapterId, page),
                        imageKey = imageKey,
                    )
                }
            }
        val allTargets = currentTargets.toMutableList()
        val chapterPageCache = context.chapterPageCache
        val adjacentChapters =
            if (chapterPageCache == null || preloadCount <= 0) {
                emptyList()
            } else {
                readerAdjacentChapterPrefetchTargets(
                    chapters = context.chapters,
                    currentChapterId = context.chapterId,
                    scope = context.preloadScope,
                )
            }
        context.coordinator.update(
            enabled = enabled,
            visiblePages = visibleKeys,
            targets = allTargets,
            pruneStale = adjacentChapters.isEmpty(),
        )
        if (!enabled || chapterPageCache == null || adjacentChapters.isEmpty()) {
            return@LaunchedEffect
        }

        adjacentChapters.forEachIndexed { index, adjacentChapter ->
            val adjacentPages =
                when (val result = chapterPageCache.load(adjacentChapter.chapterId)) {
                    is AppResult.Success -> {
                        result.value
                    }

                    is AppResult.Failure -> {
                        AppLogger.warning(
                            "ReaderPrefetch",
                            "Could not preload chapter ${adjacentChapter.chapterId}: ${result.message}",
                            result.throwable,
                        )
                        emptyList()
                    }
                }
            val adjacentTargets =
                readerChapterBoundaryPrefetchPages(
                    pageCount = adjacentPages.size,
                    targetCount = preloadCount,
                    direction = adjacentChapter.direction,
                ).map { page ->
                    ReaderPrefetchImageTarget(
                        key = ReaderPrefetchImageKey(adjacentChapter.chapterId, page),
                        imageKey = adjacentPages[page],
                    )
                }
            allTargets += adjacentTargets
            context.coordinator.update(
                enabled = true,
                visiblePages = visibleKeys,
                targets = allTargets,
                pruneStale = index == adjacentChapters.lastIndex,
            )
        }
    }
}

internal data class ReaderSpreadItemLayout(
    val page: Int,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float
        get() = left + width

    val bottom: Float
        get() = top + height
}

internal data class ReaderSpreadLayout(
    val vertical: Boolean,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val items: List<ReaderSpreadItemLayout>,
)

internal fun readerImageAspectRatio(
    width: Int,
    height: Int,
): Float? {
    if (width <= 0 || height <= 0) return null
    return (width.toDouble() / height.toDouble())
        .toFloat()
        .takeIf { ratio -> ratio.isFinite() && ratio > 0F }
}

internal fun resolveReaderSpreadAspectRatios(
    aspectRatios: List<Float?>,
    fallbackAspectRatio: Float = 1F,
): List<Float> {
    val fallback = fallbackAspectRatio.takeIf { it.isFinite() && it > 0F } ?: 1F
    val validated = aspectRatios.map { ratio -> ratio?.takeIf { it.isFinite() && it > 0F } }
    return if (validated.all { it != null }) {
        validated.map { checkNotNull(it) }
    } else {
        List(aspectRatios.size) { fallback }
    }
}

internal fun calculateReaderSpreadLayout(
    pages: List<Int>,
    aspectRatios: List<Float?>,
    viewportWidth: Float,
    viewportHeight: Float,
    vertical: Boolean,
    marginFraction: Float = 0F,
): ReaderSpreadLayout {
    val width = viewportWidth.takeIf { it.isFinite() && it > 0F }?.toDouble() ?: 0.0
    val height = viewportHeight.takeIf { it.isFinite() && it > 0F }?.toDouble() ?: 0.0
    if (pages.isEmpty() || width == 0.0 || height == 0.0) {
        return ReaderSpreadLayout(vertical, 0F, 0F, 0F, 0F, emptyList())
    }
    // One margin on every side, from the shorter edge, so the frame is even; the spread stays centred.
    val margin = readerSpreadMargin(width, height, marginFraction)
    val boundsWidth = width - 2 * margin
    val boundsHeight = height - 2 * margin
    val resolvedRatios =
        resolveReaderSpreadAspectRatios(
            pages.indices.map { index -> aspectRatios.getOrNull(index) },
        ).map(Float::toDouble)
    if (vertical) {
        val totalHeightFactor = resolvedRatios.sumOf { ratio -> 1.0 / ratio }
        val sharedWidth = minOf(boundsWidth, boundsHeight / totalHeightFactor)
        val itemHeights = resolvedRatios.map { ratio -> sharedWidth / ratio }
        val spreadHeight = itemHeights.sum()
        val spreadLeft = (width - sharedWidth) / 2.0
        val spreadTop = (height - spreadHeight) / 2.0
        var cursor = spreadTop
        val items =
            pages.mapIndexed { index, page ->
                val itemHeight = itemHeights[index]
                ReaderSpreadItemLayout(
                    page = page,
                    left = spreadLeft.toFloat(),
                    top = cursor.toFloat(),
                    width = sharedWidth.toFloat(),
                    height = itemHeight.toFloat(),
                ).also { cursor += itemHeight }
            }
        return ReaderSpreadLayout(
            vertical = true,
            left = spreadLeft.toFloat(),
            top = spreadTop.toFloat(),
            width = sharedWidth.toFloat(),
            height = spreadHeight.toFloat(),
            items = items,
        )
    }

    val totalWidthFactor = resolvedRatios.sum()
    val sharedHeight = minOf(boundsHeight, boundsWidth / totalWidthFactor)
    val itemWidths = resolvedRatios.map { ratio -> sharedHeight * ratio }
    val spreadWidth = itemWidths.sum()
    val spreadLeft = (width - spreadWidth) / 2.0
    val spreadTop = (height - sharedHeight) / 2.0
    var cursor = spreadLeft
    val items =
        pages.mapIndexed { index, page ->
            val itemWidth = itemWidths[index]
            ReaderSpreadItemLayout(
                page = page,
                left = cursor.toFloat(),
                top = spreadTop.toFloat(),
                width = itemWidth.toFloat(),
                height = sharedHeight.toFloat(),
            ).also { cursor += itemWidth }
        }
    return ReaderSpreadLayout(
        vertical = false,
        left = spreadLeft.toFloat(),
        top = spreadTop.toFloat(),
        width = spreadWidth.toFloat(),
        height = sharedHeight.toFloat(),
        items = items,
    )
}

internal fun readerSpreadMargin(
    width: Double,
    height: Double,
    marginFraction: Float,
): Double {
    val fraction = marginFraction.takeIf(Float::isFinite)?.coerceIn(0F, MAX_READER_PAGE_MARGIN / 100F) ?: 0F
    return minOf(width, height) * fraction
}

internal fun readerSpreadPageAtPosition(
    layout: ReaderSpreadLayout,
    x: Float,
    y: Float,
): Int? {
    if (!x.isFinite() || !y.isFinite()) return null
    return layout.items.firstNotNullOfOrNull { item ->
        val isLast = item === layout.items.last()
        val insideX =
            if (layout.vertical) {
                x in item.left..item.right
            } else {
                x >= item.left && (x < item.right || (isLast && x <= item.right))
            }
        val insideY =
            if (layout.vertical) {
                y >= item.top && (y < item.bottom || (isLast && y <= item.bottom))
            } else {
                y in item.top..item.bottom
            }
        item.page.takeIf { insideX && insideY }
    }
}

private data class ReaderScrollCommand(
    val sequence: Int = 0,
    val viewportFraction: Float = 0F,
)

private fun ReaderMode.isContinuous(): Boolean =
    this in
        setOf(
            ReaderMode.ContinuousTopToBottom,
            ReaderMode.ContinuousLeftToRight,
            ReaderMode.ContinuousRightToLeft,
            ReaderMode.Webtoon,
        )

private fun ReaderMode.isRightToLeft(): Boolean =
    this == ReaderMode.GalleryRightToLeft || this == ReaderMode.ContinuousRightToLeft

internal fun readerQuickCollectUsesVerticalDrag(readerScrollsVertically: Boolean): Boolean =
    !readerScrollsVertically

@Composable
private fun PagedReaderSpread(
    pages: List<String>,
    indices: List<Int>,
    imageAspectRatios: Map<Int, Float>,
    aspectRatioFailures: Map<Int, Boolean>,
    sourceKey: String?,
    comicId: String?,
    chapterId: String?,
    enableDoubleTap: Boolean,
    enableLongPress: Boolean,
    longPressPosition: String,
    quickCollectMode: String,
    vertical: Boolean,
    pageMargin: () -> Float,
    onQuickCollect: (Int) -> Unit,
    onToggleControls: () -> Unit,
    onTap: ((Boolean) -> Unit)?,
    onImageSizeAvailable: (page: Int, width: Int, height: Int) -> Unit,
    onImageSizeFailed: (page: Int, throwable: Throwable) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val marginFraction = pageMargin()
        val imageLoading =
            remember(pages, indices) {
                mutableStateMapOf<Int, Boolean>().apply {
                    indices.forEach { page -> this[page] = true }
                }
            }
        val dimensionsResolved =
            indices.all { page -> imageAspectRatios.containsKey(page) || aspectRatioFailures[page] == true }
        val resolvedRatios =
            resolveReaderSpreadAspectRatios(
                if (dimensionsResolved) {
                    indices.map { page -> imageAspectRatios[page] ?: 1F }
                } else {
                    List(indices.size) { null }
                },
            )
        val layout =
            calculateReaderSpreadLayout(
                pages = indices,
                aspectRatios = resolvedRatios,
                viewportWidth = maxWidth.value,
                viewportHeight = maxHeight.value,
                vertical = vertical,
                marginFraction = marginFraction,
            )
        val surfaceKey = remember(indices, vertical) { indices to vertical }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .readerZoomSurface(
                        key = surfaceKey,
                        enableDoubleTap = enableDoubleTap,
                        enableLongPress = enableLongPress,
                        longPressPosition = longPressPosition,
                        quickCollectMode = quickCollectMode,
                        quickCollectVertical = readerQuickCollectUsesVerticalDrag(vertical),
                        onQuickCollect = { position, surfaceSize ->
                            val hitLayout =
                                calculateReaderSpreadLayout(
                                    pages = indices,
                                    aspectRatios = resolvedRatios,
                                    viewportWidth = surfaceSize.width.toFloat(),
                                    viewportHeight = surfaceSize.height.toFloat(),
                                    vertical = vertical,
                                    marginFraction = marginFraction,
                                )
                            readerSpreadPageAtPosition(hitLayout, position.x, position.y)
                                ?.let(onQuickCollect)
                        },
                        verticalTap = vertical,
                        onToggleControls = onToggleControls,
                        onTap = onTap,
                    ),
        ) {
            val spreadModifier =
                Modifier
                    .width(layout.width.dp)
                    .height(layout.height.dp)
                    .align(Alignment.Center)
            if (vertical) {
                Column(modifier = spreadModifier) {
                    layout.items.forEach { item ->
                        PagedReaderSpreadImage(
                            model = pages[item.page],
                            sourceKey = sourceKey,
                            comicId = comicId,
                            chapterId = chapterId,
                            page = item.page,
                            onImageSizeAvailable = onImageSizeAvailable,
                            onImageSizeFailed = onImageSizeFailed,
                            onLoadingChanged = { page, loading -> imageLoading[page] = loading },
                            modifier = Modifier.fillMaxWidth().height(item.height.dp),
                        )
                    }
                }
            } else {
                Row(modifier = spreadModifier) {
                    layout.items.forEach { item ->
                        PagedReaderSpreadImage(
                            model = pages[item.page],
                            sourceKey = sourceKey,
                            comicId = comicId,
                            chapterId = chapterId,
                            page = item.page,
                            onImageSizeAvailable = onImageSizeAvailable,
                            onImageSizeFailed = onImageSizeFailed,
                            onLoadingChanged = { page, loading -> imageLoading[page] = loading },
                            modifier = Modifier.width(item.width.dp).fillMaxHeight(),
                        )
                    }
                }
            }
            if (indices.any { page -> imageLoading[page] != false }) {
                InfiniteProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    size = 36.dp,
                )
            }
        }
    }
}

@Composable
private fun PagedReaderSpreadImage(
    model: String,
    sourceKey: String?,
    comicId: String?,
    chapterId: String?,
    page: Int,
    onImageSizeAvailable: (page: Int, width: Int, height: Int) -> Unit,
    onImageSizeFailed: (page: Int, throwable: Throwable) -> Unit,
    onLoadingChanged: (page: Int, loading: Boolean) -> Unit,
    modifier: Modifier,
) {
    AppImage(
        model = model,
        sourceKey = sourceKey,
        comicId = comicId,
        chapterId = chapterId,
        page = page + 1,
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.FillBounds,
        onIntrinsicSizeAvailable = { width, height -> onImageSizeAvailable(page, width, height) },
        onError = { throwable -> onImageSizeFailed(page, throwable) },
        showLoadingPlaceholder = false,
        onLoadingChanged = { loading -> onLoadingChanged(page, loading) },
    )
}

@Composable
private fun ContinuousReaderImage(
    model: String,
    sourceKey: String?,
    comicId: String?,
    chapterId: String?,
    page: Int,
    modifier: Modifier,
    imageModifier: Modifier,
    contentScale: ContentScale,
    placeholderHeight: Dp? = null,
) {
    var imageLoading by remember(model, sourceKey, comicId, chapterId, page) { mutableStateOf(true) }
    var imageSizeAvailable by remember(model, sourceKey, comicId, chapterId, page) { mutableStateOf(false) }
    val reservePlaceholder = imageLoading || !imageSizeAvailable
    Box(
        modifier =
            if (reservePlaceholder && placeholderHeight != null) {
                modifier.height(placeholderHeight)
            } else {
                modifier
            },
        contentAlignment = Alignment.Center,
    ) {
        AppImage(
            model = model,
            sourceKey = sourceKey,
            comicId = comicId,
            chapterId = chapterId,
            page = page,
            contentDescription = null,
            modifier = imageModifier,
            contentScale = contentScale,
            onIntrinsicSizeAvailable = { _, _ -> imageSizeAvailable = true },
            showLoadingPlaceholder = false,
            onLoadingChanged = { loading -> imageLoading = loading },
        )
        if (imageLoading) {
            InfiniteProgressIndicator(size = 36.dp)
        }
    }
}

private data class ReaderContinuousViewport(
    val progressPage: Int,
    val embeddedCommentsVisible: Boolean,
    val visiblePages: List<Int>,
)

private fun LazyListState.readerPageIsFullyVisible(page: Int): Boolean {
    val currentLayout = layoutInfo
    val item = currentLayout.visibleItemsInfo.firstOrNull { visibleItem -> visibleItem.index == page }
    return item != null &&
        readerItemIsFullyVisible(
            offset = item.offset,
            size = item.size,
            viewportStartOffset = currentLayout.viewportStartOffset,
            viewportEndOffset = currentLayout.viewportEndOffset,
        )
}

private fun LazyListState.readerContinuousViewport(
    pageCount: Int,
    hasEmbeddedComments: Boolean,
): ReaderContinuousViewport {
    val currentLayout = layoutInfo
    val visiblePages =
        currentLayout.visibleItemsInfo.mapNotNull { item ->
            item.index.takeIf { page -> page in 0 until pageCount }
        }
    val lastPage = pageCount - 1
    return ReaderContinuousViewport(
        progressPage =
            readerProgressPage(
                firstVisiblePage = firstVisibleItemIndex,
                lastPage = lastPage,
                lastPageFullyVisible = readerPageIsFullyVisible(lastPage),
            ),
        embeddedCommentsVisible =
            hasEmbeddedComments &&
                currentLayout.visibleItemsInfo.any { item -> item.index == pageCount },
        visiblePages = visiblePages,
    )
}

@Composable
private fun HorizontalContinuousReader(
    pages: List<String>,
    initialPage: Int,
    requestedPage: Int,
    requestedPageRevision: Int,
    keyboardScrollCommand: ReaderScrollCommand,
    autoScroll: Boolean,
    autoScrollSpeed: Int,
    onAutoScrollEnd: () -> Unit,
    reverseLayout: Boolean,
    preloadCount: Int,
    prefetchEnabled: Boolean,
    prefetchContext: ReaderPrefetchContext,
    showPageNumber: Boolean,
    readerInfoStyle: ReaderInfoStyle,
    sourceKey: String?,
    comicId: String?,
    chapterId: String?,
    scrollSpeed: Double,
    enableDoubleTap: Boolean,
    enableTap: Boolean,
    reverseTap: Boolean,
    onToggleControls: () -> Unit,
    enableLongPress: Boolean,
    longPressPosition: String,
    quickCollectMode: String,
    onQuickCollect: ((Int) -> Unit)?,
    onPreviousChapter: (() -> Unit)?,
    onNextChapter: (() -> Unit)?,
    embeddedComments: (@Composable (ReaderEmbeddedCommentsActions) -> Unit)?,
    embeddedCommentsRequest: Int,
    onEmbeddedExit: () -> Unit,
    onEmbeddedVisibilityChanged: (Boolean) -> Unit,
    onVisiblePagesChanged: (List<Int>) -> Unit,
    onPageChanged: (Int) -> Unit,
) {
    val notifyVisiblePages by rememberUpdatedState(onVisiblePagesChanged)
    val state =
        androidx.compose.foundation.lazy.rememberLazyListState(
            initialFirstVisibleItemIndex = initialPage.coerceIn(pages.indices),
        )
    val scope = rememberCoroutineScope()
    var handledKeyboardCommand by remember { mutableIntStateOf(keyboardScrollCommand.sequence) }
    var commentsVisible by remember { mutableStateOf(false) }
    var progressPage by remember(state) {
        mutableIntStateOf(initialPage.coerceIn(pages.indices))
    }
    var prefetchViewport by
        remember(state, prefetchContext.chapterId, prefetchContext.initialDirection) {
            mutableStateOf(
                initialReaderPrefetchViewport(
                    listOf(initialPage.coerceIn(pages.indices)),
                    prefetchContext.initialDirection,
                ),
            )
        }
    ReaderPageRequestEffect(requestedPage, requestedPageRevision) { page ->
        state.animateScrollToItem(page)
    }
    LaunchedEffect(keyboardScrollCommand.sequence) {
        if (keyboardScrollCommand.sequence == handledKeyboardCommand) return@LaunchedEffect
        handledKeyboardCommand = keyboardScrollCommand.sequence
        val viewport = state.layoutInfo.viewportSize.width
        state.animateScrollBy(viewport * keyboardScrollCommand.viewportFraction)
    }
    DisposableEffect(Unit) {
        onDispose { onEmbeddedVisibilityChanged(false) }
    }
    ReaderCommentsRequestEffect(embeddedCommentsRequest) {
        if (embeddedComments != null) {
            state.animateScrollToItem(pages.size)
        }
    }
    LaunchedEffect(state, pages, embeddedComments != null) {
        snapshotFlow { state.readerContinuousViewport(pages.size, embeddedComments != null) }
            .distinctUntilChanged()
            .collect { viewport ->
                val page = viewport.progressPage
                notifyVisiblePages(viewport.visiblePages)
                prefetchViewport =
                    advanceReaderPrefetchViewport(
                        previous = prefetchViewport,
                        visiblePages =
                            viewport.visiblePages.ifEmpty {
                                listOfNotNull(page.takeIf { it in pages.indices })
                            },
                    )
                commentsVisible = viewport.embeddedCommentsVisible
                onEmbeddedVisibilityChanged(viewport.embeddedCommentsVisible)
                if (page in pages.indices) {
                    progressPage = page
                    onPageChanged(page)
                }
            }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        val scrollModifier =
            if (scrollSpeed == 1.0) {
                Modifier
            } else {
                Modifier.pointerInput(scrollSpeed) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Scroll) continue
                            val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                            event.changes.forEach { change -> change.consume() }
                            scope.launch { state.scrollBy((delta.x + delta.y) * scrollSpeed.toFloat()) }
                        }
                    }
                }
            }
        LazyRow(
            state = state,
            reverseLayout = reverseLayout,
            modifier =
                Modifier
                    .fillMaxSize()
                    .captureVeneraBackdrop(readerInfoStyle.backdrop)
                    .continuousChapterSwipe(
                        state = state,
                        horizontal = true,
                        reverseLayout = reverseLayout,
                        onPreviousChapter = if (commentsVisible) null else onPreviousChapter,
                        onNextChapter = if (commentsVisible) null else onNextChapter,
                    ).readerZoomSurface(
                        key = pages,
                        enableDoubleTap = enableDoubleTap && !commentsVisible,
                        enableLongPress = enableLongPress && !commentsVisible,
                        longPressPosition = longPressPosition,
                        quickCollectMode = quickCollectMode,
                        quickCollectVertical = readerQuickCollectUsesVerticalDrag(readerScrollsVertically = false),
                        onQuickCollect =
                            if (commentsVisible) {
                                null
                            } else {
                                onQuickCollect?.let { callback ->
                                    { position, _ ->
                                        state.layoutInfo.visibleItemsInfo
                                            .firstOrNull { item ->
                                                position.x >= item.offset && position.x < item.offset + item.size
                                            }?.index
                                            ?.takeIf { page -> page in pages.indices }
                                            ?.let(callback)
                                    }
                                }
                            },
                        verticalTap = false,
                        onToggleControls = if (commentsVisible) null else onToggleControls,
                        onTap =
                            if (enableTap && !commentsVisible) {
                                { next ->
                                    var direction = readerNavigationDirection(next)
                                    if (reverseTap) direction = direction.opposite()
                                    val target =
                                        (state.firstVisibleItemIndex + direction.delta)
                                            .coerceIn(pages.indices)
                                    scope.launch { state.animateScrollToItem(target) }
                                }
                            } else {
                                null
                            },
                    ).then(scrollModifier)
                    .readerAutoScroll(
                        state = state,
                        active = autoScroll && !commentsVisible,
                        screensPerMinute = autoScrollSpeed,
                        horizontal = true,
                        onReachedEnd = onAutoScrollEnd,
                    ),
        ) {
            itemsIndexed(pages) { index, page ->
                ContinuousReaderImage(
                    model = page,
                    sourceKey = sourceKey,
                    comicId = comicId,
                    chapterId = chapterId,
                    page = index + 1,
                    modifier =
                        Modifier
                            .fillParentMaxWidth()
                            .fillMaxHeight(),
                    imageModifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
            if (embeddedComments != null) {
                item(key = "chapter-comments") {
                    Box(modifier = Modifier.fillParentMaxWidth().fillParentMaxHeight()) {
                        embeddedComments(
                            ReaderEmbeddedCommentsActions(
                                onExit = onEmbeddedExit,
                                onAdvance = onNextChapter,
                                isVisible = commentsVisible,
                                advanceDirection =
                                    readerAdvanceVisualDirection(
                                        vertical = false,
                                        reverseLayout = reverseLayout,
                                    ),
                            ),
                        )
                    }
                }
            }
        }
        if (showPageNumber && progressPage in pages.indices) {
            ReaderInfoText(
                text = "${progressPage + 1} / ${pages.size}",
                style = readerInfoStyle,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(
                            WindowInsets.systemBars
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                        ).padding(16.dp),
            )
        }
    }
    ReaderImagePrefetchEffect(
        pages = pages,
        viewport = prefetchViewport,
        preloadCount = preloadCount,
        enabled = prefetchEnabled,
        context = prefetchContext,
    )
}

@Composable
private fun ContinuousReader(
    pages: List<String>,
    initialPage: Int,
    requestedPage: Int,
    requestedPageRevision: Int,
    keyboardScrollCommand: ReaderScrollCommand,
    autoScroll: Boolean,
    autoScrollSpeed: Int,
    onAutoScrollEnd: () -> Unit,
    preloadCount: Int,
    prefetchEnabled: Boolean,
    prefetchContext: ReaderPrefetchContext,
    showPageNumber: Boolean,
    readerInfoStyle: ReaderInfoStyle,
    sourceKey: String?,
    comicId: String?,
    chapterId: String?,
    limitImageWidth: Boolean,
    scrollSpeed: Double,
    enableDoubleTap: Boolean,
    enableTap: Boolean,
    reverseTap: Boolean,
    onToggleControls: () -> Unit,
    enableLongPress: Boolean,
    longPressPosition: String,
    quickCollectMode: String,
    onQuickCollect: ((Int) -> Unit)?,
    onPreviousChapter: (() -> Unit)?,
    onNextChapter: (() -> Unit)?,
    embeddedComments: (@Composable (ReaderEmbeddedCommentsActions) -> Unit)?,
    embeddedCommentsRequest: Int,
    onEmbeddedExit: () -> Unit,
    onEmbeddedVisibilityChanged: (Boolean) -> Unit,
    onVisiblePagesChanged: (List<Int>) -> Unit,
    onPageChanged: (Int) -> Unit,
) {
    val notifyVisiblePages by rememberUpdatedState(onVisiblePagesChanged)
    val state =
        androidx.compose.foundation.lazy.rememberLazyListState(
            initialFirstVisibleItemIndex = initialPage.coerceIn(pages.indices),
        )
    val scope = rememberCoroutineScope()
    var handledKeyboardCommand by remember { mutableIntStateOf(keyboardScrollCommand.sequence) }
    var commentsVisible by remember { mutableStateOf(false) }
    var progressPage by remember(state) {
        mutableIntStateOf(initialPage.coerceIn(pages.indices))
    }
    var prefetchViewport by
        remember(state, prefetchContext.chapterId, prefetchContext.initialDirection) {
            mutableStateOf(
                initialReaderPrefetchViewport(
                    listOf(initialPage.coerceIn(pages.indices)),
                    prefetchContext.initialDirection,
                ),
            )
        }
    ReaderPageRequestEffect(requestedPage, requestedPageRevision) { page ->
        state.animateScrollToItem(page)
    }
    LaunchedEffect(keyboardScrollCommand.sequence) {
        if (keyboardScrollCommand.sequence == handledKeyboardCommand) return@LaunchedEffect
        handledKeyboardCommand = keyboardScrollCommand.sequence
        val viewport = state.layoutInfo.viewportSize.height
        state.animateScrollBy(viewport * keyboardScrollCommand.viewportFraction)
    }
    DisposableEffect(Unit) {
        onDispose { onEmbeddedVisibilityChanged(false) }
    }
    ReaderCommentsRequestEffect(embeddedCommentsRequest) {
        if (embeddedComments != null) {
            state.animateScrollToItem(pages.size)
        }
    }
    LaunchedEffect(state, pages, embeddedComments != null) {
        snapshotFlow { state.readerContinuousViewport(pages.size, embeddedComments != null) }
            .distinctUntilChanged()
            .collect { viewport ->
                val page = viewport.progressPage
                notifyVisiblePages(viewport.visiblePages)
                prefetchViewport =
                    advanceReaderPrefetchViewport(
                        previous = prefetchViewport,
                        visiblePages =
                            viewport.visiblePages.ifEmpty {
                                listOfNotNull(page.takeIf { it in pages.indices })
                            },
                    )
                commentsVisible = viewport.embeddedCommentsVisible
                onEmbeddedVisibilityChanged(viewport.embeddedCommentsVisible)
                if (page in pages.indices) {
                    progressPage = page
                    onPageChanged(page)
                }
            }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val placeholderHeight = maxHeight
        val maximumImageWidth =
            if (limitImageWidth && maxHeight > 0.dp && maxWidth / maxHeight > 0.7F) {
                maxHeight * 0.7F
            } else {
                maxWidth
            }
        val scrollModifier =
            if (scrollSpeed == 1.0) {
                Modifier
            } else {
                Modifier.pointerInput(scrollSpeed) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Scroll) continue
                            val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                            event.changes.forEach { change -> change.consume() }
                            scope.launch { state.scrollBy(delta.y * scrollSpeed.toFloat()) }
                        }
                    }
                }
            }
        LazyColumn(
            state = state,
            modifier =
                Modifier
                    .fillMaxSize()
                    .captureVeneraBackdrop(readerInfoStyle.backdrop)
                    .continuousChapterSwipe(
                        state = state,
                        horizontal = false,
                        reverseLayout = false,
                        onPreviousChapter = if (commentsVisible) null else onPreviousChapter,
                        onNextChapter = if (commentsVisible) null else onNextChapter,
                    ).readerZoomSurface(
                        key = pages,
                        enableDoubleTap = enableDoubleTap && !commentsVisible,
                        enableLongPress = enableLongPress && !commentsVisible,
                        longPressPosition = longPressPosition,
                        quickCollectMode = quickCollectMode,
                        quickCollectVertical = readerQuickCollectUsesVerticalDrag(readerScrollsVertically = true),
                        onQuickCollect =
                            if (commentsVisible) {
                                null
                            } else {
                                onQuickCollect?.let { callback ->
                                    { position, _ ->
                                        state.layoutInfo.visibleItemsInfo
                                            .firstOrNull { item ->
                                                position.y >= item.offset && position.y < item.offset + item.size
                                            }?.index
                                            ?.takeIf { page -> page in pages.indices }
                                            ?.let(callback)
                                    }
                                }
                            },
                        verticalTap = true,
                        onToggleControls = if (commentsVisible) null else onToggleControls,
                        onTap =
                            if (enableTap && !commentsVisible) {
                                { next ->
                                    var forward = next
                                    if (reverseTap) forward = !forward
                                    val viewport = state.layoutInfo.viewportSize.height
                                    scope.launch {
                                        state.animateScrollBy(viewport * if (forward) 0.8F else -0.8F)
                                    }
                                }
                            } else {
                                null
                            },
                    ).then(scrollModifier)
                    .readerAutoScroll(
                        state = state,
                        active = autoScroll && !commentsVisible,
                        screensPerMinute = autoScrollSpeed,
                        horizontal = false,
                        onReachedEnd = onAutoScrollEnd,
                    ),
        ) {
            itemsIndexed(pages) { index, page ->
                Box(
                    modifier =
                        Modifier
                            .fillParentMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    ContinuousReaderImage(
                        model = page,
                        sourceKey = sourceKey,
                        comicId = comicId,
                        chapterId = chapterId,
                        page = index + 1,
                        modifier =
                            Modifier.widthIn(max = maximumImageWidth).fillMaxWidth(),
                        imageModifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.FillWidth,
                        placeholderHeight = placeholderHeight,
                    )
                }
            }
            if (embeddedComments != null) {
                item(key = "chapter-comments") {
                    Box(modifier = Modifier.fillParentMaxWidth().fillParentMaxHeight()) {
                        embeddedComments(
                            ReaderEmbeddedCommentsActions(
                                onExit = onEmbeddedExit,
                                onAdvance = onNextChapter,
                                isVisible = commentsVisible,
                                advanceDirection =
                                    readerAdvanceVisualDirection(
                                        vertical = true,
                                        reverseLayout = false,
                                    ),
                            ),
                        )
                    }
                }
            }
        }
        if (showPageNumber && progressPage in pages.indices) {
            ReaderInfoText(
                text = "${progressPage + 1} / ${pages.size}",
                style = readerInfoStyle,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(
                            WindowInsets.systemBars
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                        ).padding(16.dp),
            )
        }
    }
    ReaderImagePrefetchEffect(
        pages = pages,
        viewport = prefetchViewport,
        preloadCount = preloadCount,
        enabled = prefetchEnabled,
        context = prefetchContext,
    )
}

private const val READER_MAX_PERSISTENT_SCALE = 6F
private const val READER_DOUBLE_TAP_SCALE = 2.5F
private const val READER_DOUBLE_TAP_ANIMATION_MILLIS = 180
private const val READER_LONG_PRESS_SCALE = 2.5F
private const val READER_LONG_PRESS_IN_MILLIS = 160
private const val READER_LONG_PRESS_OUT_MILLIS = 180

private class ReaderZoomAnimationJobs {
    var persistentZoom: Job? = null
    var temporaryZoom: Job? = null

    fun cancelPersistentZoom() {
        persistentZoom?.cancel()
        persistentZoom = null
    }

    fun cancel() {
        cancelPersistentZoom()
        temporaryZoom?.cancel()
        temporaryZoom = null
    }
}

internal fun readerTemporaryZoomTranslation(
    persistentOffset: Offset,
    temporaryScale: Float,
    focus: Offset,
    viewportWidth: Float,
    viewportHeight: Float,
    temporaryDragOffset: Offset = Offset.Zero,
): Offset {
    val scale = temporaryScale.takeIf { it.isFinite() && it > 0F } ?: 1F
    val center = Offset(viewportWidth / 2F, viewportHeight / 2F)
    val safeFocus =
        focus.takeIf { point -> point.x.isFinite() && point.y.isFinite() }
            ?: center
    val dragProgress =
        ((scale - 1F) / (READER_LONG_PRESS_SCALE - 1F))
            .coerceIn(0F, 1F)
    return Offset(
        x =
            persistentOffset.x * scale + (center.x - safeFocus.x) * (scale - 1F) +
                temporaryDragOffset.x * dragProgress,
        y =
            persistentOffset.y * scale + (center.y - safeFocus.y) * (scale - 1F) +
                temporaryDragOffset.y * dragProgress,
    )
}

@Composable
private fun Modifier.readerZoomSurface(
    key: Any,
    enableDoubleTap: Boolean,
    enableLongPress: Boolean,
    longPressPosition: String,
    quickCollectMode: String,
    quickCollectVertical: Boolean,
    onQuickCollect: ((position: Offset, surfaceSize: IntSize) -> Unit)?,
    verticalTap: Boolean,
    onToggleControls: (() -> Unit)?,
    /** Called with true for the next page and false for the previous one, per the tap zones. */
    onTap: ((Boolean) -> Unit)?,
): Modifier {
    val tapLayout = LocalReaderTapLayouts.current.forAxis(verticalTap)
    var persistentScale by remember(key) { mutableFloatStateOf(1F) }
    var persistentOffset by remember(key) { mutableStateOf(Offset.Zero) }
    var longPressFocus by remember(key) { mutableStateOf(Offset.Zero) }
    var longPressDragOffset by remember(key) { mutableStateOf(Offset.Zero) }
    var longPressActive by remember(key) { mutableStateOf(false) }
    var multiplePointersSeen by remember(key) { mutableStateOf(false) }
    val temporaryScale = remember(key) { Animatable(1F) }
    val animationJobs = remember(key) { ReaderZoomAnimationJobs() }
    val animationScope = rememberCoroutineScope()

    fun animatePersistentZoom(
        targetScale: Float,
        targetOffset: Offset,
    ) {
        animationJobs.cancelPersistentZoom()
        val startScale = persistentScale
        val startOffset = persistentOffset
        animationJobs.persistentZoom =
            animationScope.launch {
                Animatable(0F).animateTo(
                    targetValue = 1F,
                    animationSpec = tween(durationMillis = READER_DOUBLE_TAP_ANIMATION_MILLIS),
                ) {
                    persistentScale = startScale + (targetScale - startScale) * value
                    persistentOffset =
                        Offset(
                            x = startOffset.x + (targetOffset.x - startOffset.x) * value,
                            y = startOffset.y + (targetOffset.y - startOffset.y) * value,
                        )
                }
            }
    }

    fun animateTemporaryZoom(
        target: Float,
        durationMillis: Int,
    ) {
        animationJobs.temporaryZoom?.cancel()
        animationJobs.temporaryZoom =
            animationScope.launch {
                temporaryScale.animateTo(target, tween(durationMillis = durationMillis))
            }
    }

    fun endTemporaryZoom() {
        longPressActive = false
        animateTemporaryZoom(1F, READER_LONG_PRESS_OUT_MILLIS)
    }

    DisposableEffect(temporaryScale) {
        onDispose {
            animationJobs.cancel()
        }
    }
    val transformableState =
        rememberTransformableState { _, zoomChange, offsetChange, _ ->
            if (longPressActive) return@rememberTransformableState
            animationJobs.cancelPersistentZoom()
            persistentScale = (persistentScale * zoomChange).coerceIn(1F, READER_MAX_PERSISTENT_SCALE)
            persistentOffset =
                if (persistentScale <= 1.01F) {
                    Offset.Zero
                } else {
                    persistentOffset + offsetChange
                }
        }
    return clipToBounds()
        .pointerInput(
            key,
            enableDoubleTap,
            enableLongPress,
            longPressPosition,
            quickCollectMode,
            quickCollectVertical,
            onQuickCollect,
            tapLayout,
            onToggleControls,
            onTap,
        ) {
            detectTapGestures(
                onPress = {
                    try {
                        tryAwaitRelease()
                    } finally {
                        if (longPressActive || temporaryScale.value != 1F) {
                            endTemporaryZoom()
                        }
                    }
                },
                onTap = { position ->
                    if (persistentScale <= 1.05F && temporaryScale.value <= 1.01F) {
                        when (
                            readerTapResult(
                                position.x,
                                position.y,
                                size.width.toFloat(),
                                size.height.toFloat(),
                                tapLayout,
                            )
                        ) {
                            ReaderTapResult.Menu -> onToggleControls?.invoke()
                            ReaderTapResult.Previous -> onTap?.invoke(false)
                            ReaderTapResult.Next -> onTap?.invoke(true)
                        }
                    }
                },
                onDoubleTap = { position ->
                    if (quickCollectMode == "DoubleTap" && onQuickCollect != null) {
                        onQuickCollect(position, size)
                    } else if (enableDoubleTap) {
                        val targetScale =
                            if (persistentScale > 1F) {
                                1F
                            } else {
                                READER_DOUBLE_TAP_SCALE
                            }
                        val targetOffset =
                            if (targetScale == 1F) {
                                Offset.Zero
                            } else {
                                Offset(
                                    (size.width / 2F - position.x) * (targetScale - 1F),
                                    (size.height / 2F - position.y) * (targetScale - 1F),
                                )
                            }
                        animatePersistentZoom(targetScale, targetOffset)
                    }
                },
                onLongPress = { position ->
                    if (enableLongPress) {
                        animationJobs.cancelPersistentZoom()
                        longPressFocus = position
                        longPressDragOffset = Offset.Zero
                        longPressActive = true
                        animateTemporaryZoom(READER_LONG_PRESS_SCALE, READER_LONG_PRESS_IN_MILLIS)
                    }
                },
            )
        }.pointerInput(key, enableLongPress) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressedCount = event.changes.count { change -> change.pressed }
                    val temporaryZoomWasActive = longPressActive
                    when {
                        pressedCount > 1 -> {
                            multiplePointersSeen = true
                            if (temporaryZoomWasActive) endTemporaryZoom()
                        }

                        pressedCount == 0 -> {
                            multiplePointersSeen = false
                        }
                    }
                    if (temporaryZoomWasActive && pressedCount == 1) {
                        event.changes.firstOrNull { change -> change.pressed }?.let { change ->
                            longPressDragOffset += change.position - change.previousPosition
                        }
                    }
                    if (temporaryZoomWasActive) {
                        event.changes.forEach { change ->
                            if (change.position != change.previousPosition) change.consume()
                        }
                    }
                }
            }
        }.transformable(
            state = transformableState,
            canPan = { persistentScale > 1.01F && !longPressActive },
        ).graphicsLayer {
            val transientScale = temporaryScale.value
            val focus =
                if (longPressPosition == "center") {
                    Offset(size.width / 2F, size.height / 2F)
                } else {
                    longPressFocus
                }
            val translation =
                readerTemporaryZoomTranslation(
                    persistentOffset = persistentOffset,
                    temporaryScale = transientScale,
                    focus = focus,
                    viewportWidth = size.width,
                    viewportHeight = size.height,
                    temporaryDragOffset = longPressDragOffset,
                )
            scaleX = persistentScale * transientScale
            scaleY = persistentScale * transientScale
            translationX = translation.x
            translationY = translation.y
        }.then(
            if (
                quickCollectMode == "Swipe" &&
                onQuickCollect != null &&
                persistentScale <= 1.01F &&
                !longPressActive &&
                !multiplePointersSeen
            ) {
                Modifier.quickCollectGesture(
                    vertical = quickCollectVertical,
                    canStart = {
                        persistentScale <= 1.01F &&
                            !longPressActive &&
                            !multiplePointersSeen
                    },
                    onCollect = onQuickCollect,
                )
            } else {
                Modifier
            },
        )
}

private fun Modifier.continuousChapterSwipe(
    state: LazyListState,
    horizontal: Boolean,
    reverseLayout: Boolean,
    onPreviousChapter: (() -> Unit)?,
    onNextChapter: (() -> Unit)?,
): Modifier {
    if (onPreviousChapter == null && onNextChapter == null) return this
    return pointerInput(state, horizontal, reverseLayout, onPreviousChapter, onNextChapter) {
        val threshold = 96.dp.toPx()
        var previousDistance = 0F
        var nextDistance = 0F
        var eligible = false
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                when (event.type) {
                    PointerEventType.Press -> {
                        previousDistance = 0F
                        nextDistance = 0F
                        eligible = event.changes.size == 1
                    }

                    PointerEventType.Move -> {
                        if (!eligible || event.changes.size != 1) {
                            eligible = false
                            continue
                        }
                        val change = event.changes.single()
                        val movement = change.position - change.previousPosition
                        val delta = if (horizontal) movement.x else movement.y
                        when (readerNavigationDirectionForOutwardDrag(delta, horizontal, reverseLayout)) {
                            ReaderNavigationDirection.Previous -> {
                                if (!state.canScrollBackward) previousDistance += abs(delta)
                            }

                            ReaderNavigationDirection.Next -> {
                                if (!state.canScrollForward) nextDistance += abs(delta)
                            }

                            null -> {}
                        }
                    }

                    PointerEventType.Release -> {
                        if (eligible) {
                            when {
                                previousDistance >= threshold -> onPreviousChapter?.invoke()
                                nextDistance >= threshold -> onNextChapter?.invoke()
                            }
                        }
                        eligible = false
                        previousDistance = 0F
                        nextDistance = 0F
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImage(
    model: String,
    sourceKey: String?,
    comicId: String?,
    chapterId: String?,
    page: Int,
    contentScale: ContentScale = ContentScale.Fit,
    enableDoubleTap: Boolean,
    enableLongPress: Boolean,
    longPressPosition: String,
    quickCollectMode: String,
    quickCollectVertical: Boolean = true,
    verticalTap: Boolean = false,
    onQuickCollect: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleControls: (() -> Unit)?,
    onTap: ((Boolean) -> Unit)?,
) {
    Box(
        modifier =
            modifier
                .readerZoomSurface(
                    key = model,
                    enableDoubleTap = enableDoubleTap,
                    enableLongPress = enableLongPress,
                    longPressPosition = longPressPosition,
                    quickCollectMode = quickCollectMode,
                    quickCollectVertical = quickCollectVertical,
                    onQuickCollect = { _, _ -> onQuickCollect() },
                    verticalTap = verticalTap,
                    onToggleControls = onToggleControls,
                    onTap = onTap,
                ),
        contentAlignment = Alignment.Center,
    ) {
        AppImage(
            model = model,
            sourceKey = sourceKey,
            comicId = comicId,
            chapterId = chapterId,
            page = page,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale,
        )
    }
}

private data class ReaderInfoStyle(
    val backgroundEnabled: Boolean,
    val backdrop: LayerBackdrop?,
    val contentColor: Color,
)

@Composable
private fun ReaderInfoText(
    text: String,
    style: ReaderInfoStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val shape = RoundedCornerShape(10.dp)
    val infoSurface =
        glassSurface(
            backdrop = style.backdrop,
            visuals = GlassPopupDefaults.visuals(shadow = null),
            cornerRadius = 10.dp,
        )
    val surfaceModifier =
        if (style.backgroundEnabled) {
            Modifier
                .clip(shape)
                .then(infoSurface(shape))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        } else {
            Modifier
        }
    Text(
        text = text,
        modifier = modifier.then(surfaceModifier),
        color = style.contentColor,
        style = MiuixTheme.textStyles.footnote1,
        maxLines = maxLines,
        overflow = overflow,
    )
}

@Composable
private fun ReaderStatusInfo(
    batteryLevelProvider: () -> Int?,
    style: ReaderInfoStyle,
    modifier: Modifier = Modifier,
) {
    var timestamp by remember { mutableStateOf(Clock.System.now()) }
    var batteryLevel by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            batteryLevel =
                withContext(Dispatchers.Default) {
                    try {
                        batteryLevelProvider()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        AppLogger.warning("Reader", "Failed to read battery information", error)
                        null
                    }
                }
            delay(30_000.milliseconds)
            timestamp = Clock.System.now()
        }
    }
    val time = timestamp.toLocalDateTime(TimeZone.currentSystemDefault()).time
    ReaderInfoText(
        text =
            buildString {
                append(time.hour.toString().padStart(2, '0'))
                append(':')
                append(time.minute.toString().padStart(2, '0'))
                batteryLevel?.let { level -> append(" · ").append(level).append('%') }
            },
        style = style,
        modifier = modifier,
    )
}

private fun Modifier.quickCollectGesture(
    vertical: Boolean,
    canStart: () -> Boolean,
    onCollect: ((position: Offset, surfaceSize: IntSize) -> Unit)?,
): Modifier {
    if (onCollect == null) return this
    return pointerInput(vertical, onCollect) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var distance = 0F
            var collectPosition = down.position
            var eligible = false
            val drag =
                if (vertical) {
                    awaitVerticalPointerSlopOrCancellation(down.id, down.type) { change, overSlop ->
                        if (canStart() && currentEvent.changes.count { it.pressed } == 1) {
                            eligible = true
                            distance = overSlop
                            collectPosition = change.position
                            change.consume()
                        }
                    }
                } else {
                    awaitHorizontalPointerSlopOrCancellation(down.id, down.type) { change, overSlop ->
                        if (canStart() && currentEvent.changes.count { it.pressed } == 1) {
                            eligible = true
                            distance = overSlop
                            collectPosition = change.position
                            change.consume()
                        }
                    }
                }
            if (drag == null || !eligible) return@awaitEachGesture
            val completed =
                if (vertical) {
                    verticalDrag(drag.id) { change ->
                        if (canStart() && currentEvent.changes.count { it.pressed } == 1) {
                            distance += change.position.y - change.previousPosition.y
                            change.consume()
                        } else {
                            eligible = false
                        }
                    }
                } else {
                    horizontalDrag(drag.id) { change ->
                        if (canStart() && currentEvent.changes.count { it.pressed } == 1) {
                            distance += change.position.x - change.previousPosition.x
                            change.consume()
                        } else {
                            eligible = false
                        }
                    }
                }
            if (completed && eligible && abs(distance) >= QUICK_COLLECT_THRESHOLD) {
                onCollect(collectPosition, size)
            }
        }
    }
}

private fun toggleRemoteImageFavorite(
    container: AppContainer,
    details: ComicDetails,
    chapterId: String,
    imageKeys: List<String>,
    pageIndex: Int,
    singleChapterName: String,
    chapterNameTemplate: String,
): Boolean {
    val chapters = details.chapters?.all.orEmpty()
    val chapter = chapters.firstOrNull { it.id == chapterId }
    return toggleImageFavorite(
        container = container,
        comicId = details.comicId,
        sourceKey = details.sourceKey,
        title = details.title,
        subtitle = details.subtitle,
        author = details.firstAuthor(container.contentLocalization.authorNamespaces()),
        tags = details.plainTags,
        chapterId = chapterId,
        chapterIndex = chapters.indexOfFirst { it.id == chapterId }.coerceAtLeast(0) + 1,
        chapterName = chapter?.title ?: singleChapterName,
        maxPage = imageKeys.size,
        firstImageKey = imageKeys.firstOrNull().orEmpty(),
        imageKey = imageKeys.getOrNull(pageIndex).orEmpty(),
        page = pageIndex + 1,
        chapterNameTemplate = chapterNameTemplate,
    )
}

private fun toggleLocalImageFavorite(
    container: AppContainer,
    comic: LocalComic,
    chapterId: String?,
    pages: List<String>,
    pageIndex: Int,
    singleChapterName: String,
    chapterNameTemplate: String,
): Boolean {
    val entries = comic.localChapterEntries()
    val id = chapterId.orEmpty()
    val chapter = entries.firstOrNull { it.first == id }
    return toggleImageFavorite(
        container = container,
        comicId = comic.comicId,
        sourceKey = comic.sourceKey,
        title = comic.title,
        subtitle = comic.subtitle,
        author = comic.subtitle,
        tags = comic.tags,
        chapterId = id,
        chapterIndex = entries.indexOfFirst { it.first == id }.coerceAtLeast(0) + 1,
        chapterName = chapter?.second ?: singleChapterName,
        maxPage = pages.size,
        firstImageKey = pages.firstOrNull().orEmpty(),
        imageKey = pages.getOrNull(pageIndex).orEmpty(),
        page = pageIndex + 1,
        chapterNameTemplate = chapterNameTemplate,
    )
}

private fun toggleImageFavorite(
    container: AppContainer,
    comicId: String,
    sourceKey: String,
    title: String,
    subtitle: String,
    author: String?,
    tags: List<String>,
    chapterId: String,
    chapterIndex: Int,
    chapterName: String,
    maxPage: Int,
    firstImageKey: String,
    imageKey: String,
    page: Int,
    chapterNameTemplate: String,
): Boolean {
    if (imageKey.isBlank()) return false
    val repository = container.database.imageFavorites
    val existing = repository.get(comicId, sourceKey)
    val pages =
        existing
            ?.favoritePages { chapterIndex ->
                chapterNameTemplate.replace(CHAPTER_INDEX_TOKEN, chapterIndex.toString())
            }.orEmpty()
            .toMutableList()
    val current = pages.indexOfFirst { it.chapterId == chapterId && it.page == page }
    val adding = current < 0
    if (adding) {
        val hasChapterFavorite = pages.any { item -> item.chapterId == chapterId }
        if (
            !hasChapterFavorite && page != 1 && firstImageKey.isNotBlank() &&
            container.settingsStore.settings.value.autoFavoriteCover
        ) {
            pages +=
                StoredFavoritePage(
                    chapterId = chapterId,
                    chapterIndex = chapterIndex,
                    chapterName = chapterName,
                    maxPage = maxPage,
                    page = 1,
                    imageKey = firstImageKey,
                    isAutoFavorite = true,
                )
        }
        pages +=
            StoredFavoritePage(
                chapterId = chapterId,
                chapterIndex = chapterIndex,
                chapterName = chapterName,
                maxPage = maxPage,
                page = page,
                imageKey = imageKey,
            )
    } else {
        val removed = pages.removeAt(current)
        if (
            removed.isAutoFavorite != true &&
            pages.none { item -> item.chapterId == chapterId && item.isAutoFavorite != true }
        ) {
            pages.removeAll { item -> item.chapterId == chapterId && item.isAutoFavorite == true }
        }
    }
    if (pages.isEmpty()) {
        repository.remove(comicId, sourceKey)
    } else {
        repository.put(
            (existing ?: ImageFavorite(comicId, sourceKey, title, subtitle, author, tags, createdAt = now())).copy(
                title = title,
                subtitle = subtitle,
                author = author,
                tags = tags,
                maxPage = pages.distinctBy { it.chapterId to it.chapterIndex }.sumOf(StoredFavoritePage::maxPage),
                chapters = pages.toFavoriteChapters(),
            ),
        )
    }
    return adding
}

private fun ImageFavorite.containsFavoritePage(
    chapterId: String,
    page: Int,
): Boolean = favoritePages { "" }.any { it.chapterId == chapterId && it.page == page }

private fun ImageFavorite.favoritePages(chapterNameFallback: (Int) -> String): List<StoredFavoritePage> =
    chapters.flatMap { chapterElement ->
        val chapter = chapterElement as? JsonObject ?: return@flatMap emptyList()
        val chapterId = chapter.stringValue("eid")
        val chapterIndex = chapter.intValue("ep") ?: 1
        val chapterName = chapter.stringValue("epName").ifBlank { chapterNameFallback(chapterIndex) }
        val maxPage = chapter.intValue("maxPage") ?: 1
        (chapter["imageFavorites"] as? JsonArray).orEmpty().mapNotNull { pageElement ->
            val item = pageElement as? JsonObject ?: return@mapNotNull null
            val page = item.intValue("page") ?: return@mapNotNull null
            StoredFavoritePage(
                chapterId = chapterId,
                chapterIndex = chapterIndex,
                chapterName = chapterName,
                maxPage = maxPage,
                page = page,
                imageKey = item.stringValue("imageKey"),
                isAutoFavorite = (item["isAutoFavorite"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull(),
            )
        }
    }

private fun List<StoredFavoritePage>.toFavoriteChapters(): JsonArray =
    buildJsonArray {
        this@toFavoriteChapters
            .groupBy { it.chapterId to it.chapterIndex }
            .values
            .sortedBy { it.first().chapterIndex }
            .forEach { pages ->
                val first = pages.first()
                add(
                    buildJsonObject {
                        put("eid", JsonPrimitive(first.chapterId))
                        put("ep", JsonPrimitive(first.chapterIndex))
                        put("maxPage", JsonPrimitive(first.maxPage))
                        put("epName", JsonPrimitive(first.chapterName))
                        put(
                            "imageFavorites",
                            buildJsonArray {
                                pages.sortedBy(StoredFavoritePage::page).forEach { page ->
                                    add(
                                        buildJsonObject {
                                            put("page", JsonPrimitive(page.page))
                                            put("imageKey", JsonPrimitive(page.imageKey))
                                            page.isAutoFavorite?.let { value ->
                                                put("isAutoFavorite", JsonPrimitive(value))
                                            }
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
            }
    }

private fun LocalComic.localChapterEntries(): List<Pair<String, String>> =
    chapters.flatMap { (key, value) ->
        if (value is JsonObject) {
            value.map { (id, title) -> id to ((title as? JsonPrimitive)?.contentOrNull ?: id) }
        } else {
            listOf(key to ((value as? JsonPrimitive)?.contentOrNull ?: key))
        }
    }

private fun JsonObject.stringValue(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonObject.intValue(key: String): Int? = (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

private fun String.safeFileName(): String =
    replace(Regex("""[\\/:*?"<>|\p{Cc}]"""), "_").trim().take(96).ifBlank { "comic" }

private fun ComicDetails.toFavoriteItem(
    folderName: String,
    authorNamespaces: Set<String>,
): FavoriteItem =
    FavoriteItem(
        folderName = folderName,
        comicId = comicId,
        sourceKey = sourceKey,
        title = title,
        subtitle = subtitle,
        author = firstAuthor(authorNamespaces),
        tags = plainTags,
        cover = cover,
        createdAt = now(),
        displayOrder = now(),
        lastUpdateTime = findUpdateTime(),
    )

private data class StoredFavoritePage(
    val chapterId: String,
    val chapterIndex: Int,
    val chapterName: String,
    val maxPage: Int,
    val page: Int,
    val imageKey: String,
    val isAutoFavorite: Boolean? = null,
)

private fun now(): Long = Clock.System.now().toEpochMilliseconds()

private const val HISTORY_WRITE_DEBOUNCE_MILLIS = 1_000L
private const val READER_CONTROLS_TIMEOUT_MILLIS = 3_500L
private const val READER_ENTRY_HERO_DURATION_MILLIS = 320L
private const val CHAPTER_PAGE_SIZE = 24
private const val CHAPTER_INDEX_TOKEN = "__chapter_index__"

private val READER_PANEL_RADIUS = 26.dp
private val COMIC_DETAILS_AMBIENT_HEIGHT = 320.dp
private val COMIC_DETAILS_FLOATING_ACTION_CLEARANCE = 80.dp
private val CHAPTER_ITEM_MIN_WIDTH = 150.dp
private val CHAPTER_ITEM_SPACING = 8.dp
private val CHAPTER_ITEM_HORIZONTAL_PADDING = 12.dp
private const val QUICK_COLLECT_THRESHOLD = 120f
