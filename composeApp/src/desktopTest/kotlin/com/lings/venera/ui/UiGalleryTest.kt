package com.lings.venera.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import com.lings.venera.AppContainer
import com.lings.venera.VeneraApp
import com.lings.venera.core.AppResult
import com.lings.venera.data.FollowUpdateScope
import com.lings.venera.data.ReadingStatEntry
import com.lings.venera.data.ReadingStatsRange
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.reverse_default_chapter_order
import com.lings.venera.i18n.LocalContentLocalization
import com.lings.venera.i18n.LocalResourceLocale
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.ReadLaterItem
import com.lings.venera.model.newCollectionMember
import com.lings.venera.model.toReference
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.ReaderKeyAction
import com.lings.venera.settings.ReaderKeyChord
import com.lings.venera.settings.ReaderTapAction
import com.lings.venera.settings.ReaderTapZones
import com.lings.venera.source.SourceCheckFailureKind
import com.lings.venera.source.SourceCheckReport
import com.lings.venera.source.SourceCheckStatus
import com.lings.venera.source.TestPlatformServices
import com.lings.venera.ui.components.AppImage
import com.lings.venera.ui.components.AppUiHost
import com.lings.venera.ui.components.LocalSettingFocus
import com.lings.venera.ui.pages.AboutPage
import com.lings.venera.ui.pages.AppearanceSettingsPage
import com.lings.venera.ui.pages.BackupPage
import com.lings.venera.ui.pages.CategoryComicsPage
import com.lings.venera.ui.pages.ChapterOrderEditor
import com.lings.venera.ui.pages.CollectionEditPage
import com.lings.venera.ui.pages.CollectionMemberPicker
import com.lings.venera.ui.pages.CollectionsPage
import com.lings.venera.ui.pages.ComicDetailsPage
import com.lings.venera.ui.pages.CommentsPage
import com.lings.venera.ui.pages.ContentSettingsPage
import com.lings.venera.ui.pages.DownloadsPage
import com.lings.venera.ui.pages.FavoriteFoldersPage
import com.lings.venera.ui.pages.FollowUpdateScopeDialog
import com.lings.venera.ui.pages.FollowUpdatesPage
import com.lings.venera.ui.pages.GeneralSettingsPage
import com.lings.venera.ui.pages.HistoryPage
import com.lings.venera.ui.pages.HomePage
import com.lings.venera.ui.pages.ImageFavoritesPage
import com.lings.venera.ui.pages.LocalComicsPage
import com.lings.venera.ui.pages.NetworkSettingsPage
import com.lings.venera.ui.pages.ReadLaterPage
import com.lings.venera.ui.pages.ReaderControlOverlays
import com.lings.venera.ui.pages.ReaderImageAction
import com.lings.venera.ui.pages.ReaderImageActionDialog
import com.lings.venera.ui.pages.ReaderKeyBindingsPage
import com.lings.venera.ui.pages.ReaderPage
import com.lings.venera.ui.pages.ReaderSettingsPage
import com.lings.venera.ui.pages.ReaderTapZoneSettings
import com.lings.venera.ui.pages.ReadingStatisticsPage
import com.lings.venera.ui.pages.RelatedSourcesOverlays
import com.lings.venera.ui.pages.RelatedSourcesState
import com.lings.venera.ui.pages.SearchPage
import com.lings.venera.ui.pages.SettingsPage
import com.lings.venera.ui.pages.SourceCheckAllSheetView
import com.lings.venera.ui.pages.SourceCheckSheetView
import com.lings.venera.ui.pages.SourceSettingsPage
import com.lings.venera.ui.pages.SourcesPage
import com.lings.venera.ui.pages.SyncExclusionsDialog
import com.lings.venera.ui.pages.toCollectionComic
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonPrimitive
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import org.jetbrains.skia.EncodedImageFormat
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Album1
import top.yukonga.miuix.kmp.icon.symbol.Backup
import top.yukonga.miuix.kmp.icon.symbol.Book
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.MiniDrama
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.Playlist
import top.yukonga.miuix.kmp.icon.symbol.Read
import top.yukonga.miuix.kmp.icon.symbol.Scan
import top.yukonga.miuix.kmp.icon.symbol.Stopwatch
import top.yukonga.miuix.kmp.icon.symbol.Store
import top.yukonga.miuix.kmp.icon.symbol.Tasks
import top.yukonga.miuix.kmp.icon.symbol.Timer
import top.yukonga.miuix.kmp.icon.symbol.Waiting
import top.yukonga.miuix.kmp.icon.symbol.WorldClock
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.ui.graphics.Color as ComposeColor

/**
 * Renders real screens to PNG with seeded data, so visual changes can be reviewed without a device.
 * PNG capture runs only when VENERA_UI_GALLERY names an output directory.
 */
class UiGalleryTest {
    @Test
    fun homeEditsRequireConfirmationAndSearchOpensTheSettingWithoutRunningItsAction() =
        runBlocking {
            withGalleryFixture { container, _ ->
                withContext(Dispatchers.Swing) {
                    val job = SupervisorJob()
                    var settings by mutableStateOf(false)
                    var opened: AppRoute? = null
                    val scene =
                        ImageComposeScene(390, 844, Density(1F), coroutineContext = Dispatchers.Swing + job) {
                            val owner = rememberNavigationEventDispatcherOwner(parent = null)
                            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                                PageHost(container, dark = false) {
                                    if (settings) {
                                        SettingsPage(container, { opened = it }, onBack = {})
                                    } else {
                                        HomePage(container, {}, {})
                                    }
                                }
                            }
                        }
                    var time = 0L

                    suspend fun frames(count: Int) {
                        repeat(count) {
                            time += 16_666_667L
                            scene.render(time).close()
                            yield()
                        }
                    }

                    fun nodes() = scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.allNodes() }

                    suspend fun tap(label: String) {
                        val target =
                            nodes()
                                .filter { it.hasLabel(label) && !it.boundsInRoot.isEmpty }
                                .minByOrNull { it.boundsInRoot.top } ?: error("Control missing: $label")
                        val point = target.boundsInRoot.center
                        scene.sendPointerEvent(PointerEventType.Press, point, type = PointerType.Touch)
                        scene.sendPointerEvent(PointerEventType.Release, point, type = PointerType.Touch)
                        frames(42)
                    }

                    try {
                        frames(16)
                        tap("编辑首页")
                        tap("纯文字")
                        assertTrue(
                            container.settingsStore.settings.value.homeSectionModes
                                .isEmpty(),
                        )
                        tap("取消")
                        assertTrue(
                            container.settingsStore.settings.value.homeSectionModes
                                .isEmpty(),
                        )
                        tap("编辑首页")
                        tap("纯文字")
                        tap("完成")
                        withTimeout(5_000L) {
                            container.settingsStore.settings.first { it.homeSectionModes.isNotEmpty() }
                        }
                        assertEquals(
                            mapOf("continue" to "text"),
                            container.settingsStore.settings.value.homeSectionModes,
                        )

                        settings = true
                        frames(12)
                        val input = nodes().firstNotNullOf { it.config.getOrNull(SemanticsActions.SetText)?.action }
                        assertTrue(input(AnnotatedString("缓存")))
                        withTimeout(5_000L) {
                            while (nodes().none { it.hasLabel("清除缓存") }) {
                                frames(2)
                                delay(5L)
                            }
                        }
                        tap("清除缓存")
                        assertEquals(AppRoute.Setting(AppRoute.NetworkSettings, 1, "清除缓存"), opened)
                    } finally {
                        scene.close()
                        job.cancelAndJoin()
                    }
                }
            }
        }

    @Test
    fun capture() =
        runBlocking {
            val output = System.getenv("VENERA_UI_GALLERY") ?: return@runBlocking
            val only =
                System
                    .getenv("VENERA_UI_GALLERY_ONLY")
                    ?.split(',')
                    ?.map(String::trim)
                    ?.toSet()
            withGalleryFixture { container, comic ->
                val directory =
                    java.nio.file.Path
                        .of(output)
                withContext(Dispatchers.IO) { Files.createDirectories(directory) }
                val phone = GalleryWindow("phone", 390, 844)
                val desktop = GalleryWindow("desktop", 1280, 800)
                val screens = galleryScreens(container, comic)
                for (dark in listOf(false, true)) {
                    container.settingsStore.update { it.copy(themeMode = if (dark) "dark" else "light") }
                    val theme = if (dark) "dark" else "light"
                    if (only == null || "desktop-frame" in only) {
                        container.settingsStore.update { it.copy(initialPage = "0") }
                        val frame = GalleryWindow("desktop", 1080, 760)
                        renderScreen(directory, "desktop-frame-$theme", frame, 2F) {
                            VeneraApp(
                                platformServices = container.platformServices,
                                providedContainer = container,
                                closeContainerOnDispose = false,
                                contentFrame = { content ->
                                    // The real Compose frame colour over a deliberately opposite desktop.
                                    // Native AppKit controls are outside this offscreen scene.
                                    val desktopColor = if (dark) ComposeColor.White else ComposeColor(0xFF2F3136)
                                    CompositionLocalProvider(
                                        LocalWindowFrameActive provides true,
                                        LocalWindowFrameRounded provides true,
                                        LocalWindowBackdropEnabled provides true,
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .background(desktopColor)
                                                .background(windowChromeMaterialColor(true))
                                                .padding(top = 40.dp, end = 8.dp, bottom = 8.dp),
                                        ) { content() }
                                    }
                                },
                            )
                        }
                    }
                    for (root in 0..3) {
                        if (only != null && "root$root" !in only) continue
                        container.settingsStore.update { it.copy(initialPage = root.toString()) }
                        for (window in listOf(phone, desktop)) {
                            renderScreen(directory, "root$root-${window.name}-$theme", window, 3f) {
                                VeneraApp(
                                    platformServices = container.platformServices,
                                    providedContainer = container,
                                    closeContainerOnDispose = false,
                                )
                            }
                        }
                    }
                    for (screen in screens) {
                        if (only != null && screen.name !in only) continue
                        val savedSettings =
                            screen.settings?.let { transform ->
                                container.settingsStore.settings.value.also {
                                    container.settingsStore.update(
                                        transform,
                                    )
                                }
                            }
                        val windows =
                            if (screen.name in setOf("home-edit", "home-text", "settings-search", "settings-match")) {
                                listOf(phone, desktop, GalleryWindow("narrow", 320, 680, fontScale = 1.3f))
                            } else {
                                listOf(phone, desktop)
                            }
                        for (window in windows) {
                            val density = if (window.name == "desktop") 1.5f else 3f
                            renderScreen(
                                directory,
                                "${screen.name}-${window.name}-$theme",
                                window,
                                density,
                                screen.tap,
                            ) {
                                // Mirrors the desktop title bar, which moves the app away from the window origin.
                                Box(Modifier.padding(top = if (screen.name == "menu-offset") 40.dp else 0.dp)) {
                                    PageHost(container, dark, screen.content)
                                }
                            }
                        }
                        savedSettings?.let { saved -> container.settingsStore.update { saved } }
                    }
                }
            }
        }
}

private fun galleryCheckReport(
    vararg statuses: SourceCheckStatus,
    finished: Boolean = false,
    comicId: String? = null,
) = SourceCheckReport("gallery", comicId, statuses.toList(), finished)

private data class GalleryWindow(
    val name: String,
    val width: Int,
    val height: Int,
    val fontScale: Float = 1f,
)

private class GalleryScreen(
    val name: String,
    /** Content description or text of a control to tap before capturing, such as a menu button. */
    val tap: String? = null,
    /** Settings for this screen only; the previous settings return afterwards. */
    val settings: ((AppSettings) -> AppSettings)? = null,
    val content: @Composable () -> Unit,
)

private suspend fun galleryScreens(
    container: AppContainer,
    comic: Comic,
): List<GalleryScreen> {
    val details =
        (container.sourceService.loadDetails(comic.sourceKey, comic.id) as AppResult.Success).value
    val chapterId =
        details.chapters
            ?.all
            ?.firstOrNull()
            ?.id
            .orEmpty()
    return listOf(
        GalleryScreen("collections") { CollectionsPage(container, {}, {}) },
        GalleryScreen("collection-edit") {
            CollectionEditPage(
                container,
                container.collectionRepository.collections.value
                    .first()
                    .id,
                {},
                {},
            )
        },
        GalleryScreen("collection-details") {
            ComicDetailsPage(
                container,
                container.collectionRepository.collections.value
                    .first()
                    .toCollectionComic(),
                {},
                {},
            )
        },
        GalleryScreen("member-picker") { CollectionMemberPicker(container, emptySet(), {}) {} },
        GalleryScreen("related-picker") {
            val plain = galleryPlainComic(comic)
            val state = remember { RelatedSourcesState().apply { finding = true } }
            ComicDetailsPage(container, plain, {}, {})
            RelatedSourcesOverlays(container, plain.toReference("星河漫画"), state, {})
        },
        GalleryScreen("related-manage") {
            val state = remember { RelatedSourcesState().apply { managing = true } }
            ComicDetailsPage(container, comic, {}, {})
            RelatedSourcesOverlays(container, comic.toReference("星河漫画"), state, {})
        },
        GalleryScreen("details-plain") { ComicDetailsPage(container, galleryPlainComic(comic), {}, {}) },
        GalleryScreen("details-menu", tap = "更多") { ComicDetailsPage(container, comic, {}, {}) },
        GalleryScreen("source-settings") { SourceSettingsPage(container, GALLERY_SOURCE_KEY, {}, {}) },
        GalleryScreen("source-check-menu", tap = "更多") { SourceSettingsPage(container, GALLERY_SOURCE_KEY, {}, {}) },
        GalleryScreen("source-check-running") {
            SourceSettingsPage(container, GALLERY_SOURCE_KEY, {}, {})
            SourceCheckSheetView(
                "星河漫画",
                galleryCheckReport(
                    SourceCheckStatus.Passed(count = 24),
                    SourceCheckStatus.Running,
                    SourceCheckStatus.Pending,
                    SourceCheckStatus.Pending,
                ),
                {},
                {},
                {},
                {},
                {},
            )
        },
        GalleryScreen("source-check-passed") {
            SourceSettingsPage(container, GALLERY_SOURCE_KEY, {}, {})
            SourceCheckSheetView(
                "星河漫画",
                galleryCheckReport(
                    SourceCheckStatus.Passed(count = 24),
                    SourceCheckStatus.Passed(count = 18, label = "星河的尽头"),
                    SourceCheckStatus.Passed(count = 32),
                    SourceCheckStatus.Passed(label = "WEBP"),
                    finished = true,
                ),
                {},
                {},
                {},
                {},
                {},
            )
        },
        GalleryScreen("source-check-failed") {
            SourceSettingsPage(container, GALLERY_SOURCE_KEY, {}, {})
            SourceCheckSheetView(
                "星河漫画",
                galleryCheckReport(
                    SourceCheckStatus.Passed(count = 24),
                    SourceCheckStatus.Passed(count = 18, label = "星河的尽头"),
                    SourceCheckStatus.Failed(
                        "Exception: Invalid statusCode: 403\n  at comic.loadEp (source.js:412)\n" +
                            "  at <anonymous> (source.js:97)",
                    ),
                    SourceCheckStatus.Skipped,
                    finished = true,
                ),
                {},
                {},
                {},
                {},
                {},
            )
        },
        GalleryScreen("source-check-timeout") {
            SourceSettingsPage(container, GALLERY_SOURCE_KEY, {}, {})
            SourceCheckSheetView(
                "星河漫画",
                galleryCheckReport(
                    SourceCheckStatus.Skipped,
                    SourceCheckStatus.Failed("", SourceCheckFailureKind.Timeout),
                    SourceCheckStatus.Skipped,
                    SourceCheckStatus.Skipped,
                    finished = true,
                    comicId = "1234567890123456789012345678901234567890",
                ),
                {},
                {},
                {},
                {},
                {},
            )
        },
        GalleryScreen("source-check-all") {
            val sources =
                listOf("星河漫画", "拷贝漫画", "哔哩哔哩漫画", "Nhentai", "一个名字特别特别长的漫画源用来测试省略号").mapIndexed { index, name ->
                    ComicSourceInfo("s$index", name, "1.0", "s$index.js")
                }
            val reports =
                mapOf(
                    "s0" to
                        galleryCheckReport(
                            SourceCheckStatus.Passed(count = 24),
                            SourceCheckStatus.Passed(),
                            SourceCheckStatus.Passed(count = 3),
                            SourceCheckStatus.Passed(),
                            finished = true,
                        ),
                    "s1" to
                        galleryCheckReport(
                            SourceCheckStatus.Passed(count = 24),
                            SourceCheckStatus.Passed(),
                            SourceCheckStatus.Failed("HTTP 403 Forbidden"),
                            SourceCheckStatus.Skipped,
                            finished = true,
                        ),
                    "s2" to
                        galleryCheckReport(
                            SourceCheckStatus.Passed(count = 24),
                            SourceCheckStatus.Running,
                            SourceCheckStatus.Pending,
                            SourceCheckStatus.Pending,
                        ),
                    "s3" to
                        galleryCheckReport(
                            SourceCheckStatus.Failed("", SourceCheckFailureKind.Timeout),
                            SourceCheckStatus.Skipped,
                            SourceCheckStatus.Skipped,
                            SourceCheckStatus.Skipped,
                            finished = true,
                        ),
                    "s4" to
                        galleryCheckReport(
                            SourceCheckStatus.Pending,
                            SourceCheckStatus.Pending,
                            SourceCheckStatus.Pending,
                            SourceCheckStatus.Pending,
                        ),
                ).mapKeys { it.key }
            SourcesPage(container, {}, {})
            SourceCheckAllSheetView(sources, reports, {}, {}, {}, {})
        },
        GalleryScreen("sources-available") { SourcesPage(container, {}, {}, initialTab = 1) },
        GalleryScreen("sources-repositories") { SourcesPage(container, {}, {}, initialTab = 2) },
        GalleryScreen("chapter-order") {
            ChapterOrderEditor(details.chapters?.groups.orEmpty(), null, onDismissRequest = {}, onSave = {})
        },
        GalleryScreen("follow-scope") {
            FollowUpdateScopeDialog(
                show = true,
                folders = listOf("默认", "连载中", "已完结"),
                currentScope = FollowUpdateScope(false, setOf("连载中")),
                intervalHours = 24,
                busy = false,
                error = null,
                onDismissRequest = {},
                onConfirm = { _, _ -> },
                onDisable = {},
            )
        },
        GalleryScreen("sync-exclusions") { SyncExclusionsDialog("", {}, {}) },
        GalleryScreen("home-edit", tap = "编辑首页") { HomePage(container, {}, {}) },
        GalleryScreen(
            "home-text",
            settings = {
                it.copy(
                    homeSectionModes =
                        mapOf(
                            "continue" to "text",
                            "history" to "text",
                            "readLater" to "text",
                        ),
                )
            },
        ) { HomePage(container, {}, {}) },
        GalleryScreen("settings") { SettingsPage(container, {}, onBack = {}) },
        GalleryScreen("settings-search", tap = "@input:缓存") { SettingsPage(container, {}, onBack = {}) },
        GalleryScreen("settings-match") {
            val title =
                org.jetbrains.compose.resources
                    .stringResource(Res.string.reverse_default_chapter_order)
            CompositionLocalProvider(LocalSettingFocus provides AppRoute.Setting(AppRoute.ReaderSettings, 4, title)) {
                ReaderSettingsPage(container, {})
            }
        },
        GalleryScreen("general") { GeneralSettingsPage(container, {}) },
        GalleryScreen("appearance") { AppearanceSettingsPage(container, {}) },
        GalleryScreen("reader-settings") { ReaderSettingsPage(container, {}) },
        GalleryScreen(
            "reader-settings-display",
            tap = GALLERY_SCROLL,
            settings = { it.copy(readerNightFilter = "warm") },
        ) { ReaderSettingsPage(container, {}) },
        GalleryScreen("reader-settings-scrolled", tap = GALLERY_SCROLL) {
            ReaderSettingsPage(container, {}, onOpenKeyBindings = {})
        },
        GalleryScreen("reader-tap-zones") { GalleryTapZones() },
        GalleryScreen("reader-keys") { ReaderKeyBindingsPage(container, {}) },
        GalleryScreen("reader-keys-recording") {
            ReaderKeyBindingsPage(container, {}, initialRecording = ReaderKeyAction.NextPage)
        },
        GalleryScreen("reader-keys-conflict") {
            ReaderKeyBindingsPage(
                container,
                {},
                initialRecording = ReaderKeyAction.ToggleControls,
                initialPendingKey = ReaderKeyChord("B"),
            )
        },
        GalleryScreen("content-settings") { ContentSettingsPage(container, {}, {}) },
        GalleryScreen(
            "blocked-tags",
            settings = { it.copy(blockedTags = listOf("科幻", "female:guro", "ntr*")) },
        ) {
            ContentSettingsPage(container, {}, {}, AppRoute.ContentSettingsDestination.BlockedTags)
        },
        GalleryScreen("blocked-tags-empty") {
            ContentSettingsPage(container, {}, {}, AppRoute.ContentSettingsDestination.BlockedTags)
        },
        GalleryScreen("details-blocked", settings = { it.copy(blockedTags = listOf("科幻")) }) {
            ComicDetailsPage(container, comic.copy(id = "comic-12"), {}, {})
        },
        GalleryScreen("network-settings") { NetworkSettingsPage(container, {}, {}) },
        GalleryScreen("backup") { BackupPage(container, {}, {}) },
        GalleryScreen("sources") { SourcesPage(container, {}, {}) },
        GalleryScreen("history") { HistoryPage(container, {}, {}) },
        GalleryScreen("history-menu", tap = "更多") { HistoryPage(container, {}, {}, openStatistics = {}) },
        GalleryScreen("stats-week") { ReadingStatisticsPage(container, {}, {}, ReadingStatsRange.Week) },
        GalleryScreen("stats-month") { ReadingStatisticsPage(container, {}, {}, ReadingStatsRange.Month) },
        GalleryScreen("stats-year") { ReadingStatisticsPage(container, {}, {}, ReadingStatsRange.Year) },
        GalleryScreen("stats-all") { ReadingStatisticsPage(container, {}, {}, ReadingStatsRange.All) },
        GalleryScreen("stats-menu", tap = "更多") { ReadingStatisticsPage(container, {}, {}) },
        GalleryScreen("read-later") { ReadLaterPage(container, {}, {}) },
        GalleryScreen("local") { LocalComicsPage(container, {}, {}, {}) },
        GalleryScreen("image-favorites") { ImageFavoritesPage(container, {}, {}) },
        GalleryScreen("follow-updates") { FollowUpdatesPage(container, {}, {}) },
        GalleryScreen("downloads") { DownloadsPage(container, {}) },
        GalleryScreen("search") { SearchPage(container, AppRoute.Search(), {}, {}) },
        GalleryScreen("search-results") {
            SearchPage(container, AppRoute.Search(initialQuery = "星"), {}, {})
        },
        GalleryScreen("details") { ComicDetailsPage(container, comic, {}, {}) },
        GalleryScreen("details-menu", tap = "更多") { ComicDetailsPage(container, comic, {}, {}) },
        GalleryScreen("comments") { CommentsPage(container, details, null, {}, {}) },
        GalleryScreen("reader-comments") {
            CommentsPage(
                container,
                details,
                chapterId,
                {},
                {},
                readerAdvanceAction = {},
                readerBackAction = {},
                readerNavigationActive = true,
            )
        },
        GalleryScreen("reader-image-picker") {
            ReaderImageActionDialog(
                action = ReaderImageAction.Copy,
                candidates = listOf(0, 1),
                pages = listOf(comic.cover, comic.cover),
                sourceKey = comic.sourceKey,
                comicId = details.comicId,
                chapterId = chapterId,
                onDismiss = {},
                onSelected = {},
            )
        },
        GalleryScreen("folders") { FavoriteFoldersPage(container, {}) {} },
        GalleryScreen("category-comics") {
            CategoryComicsPage(container, AppRoute.CategoryComics(comic.sourceKey, "冒险"), {}, {})
        },
        GalleryScreen("about") { AboutPage(container, {}) {} },
        GalleryScreen("reader", tap = GALLERY_TAP_CENTER) {
            ReaderPage(container, AppRoute.Reader(details, chapterId), {}, {})
        },
        GalleryScreen(
            "reader-display",
            tap = "$GALLERY_TAP_CENTER+设置",
            settings = {
                it.copy(
                    readerBackgroundMode = "sepia",
                    readerNightFilter = "warm",
                    readerPageMargin = 6,
                    readerScreenPicNumberForLandscape = 2,
                )
            },
        ) {
            ReaderPage(container, AppRoute.Reader(details, chapterId), {}, {})
        },
        // Opens on the wide third page while ratios are unknown: it must regroup to stand alone, in place.
        GalleryScreen(
            "reader-wide",
            settings = {
                it.copy(readerBackgroundMode = "gray", readerPageMargin = 4, readerScreenPicNumberForLandscape = 2)
            },
        ) {
            ReaderPage(container, AppRoute.Reader(details, chapterId, initialPage = 2), {}, {})
        },
        GalleryScreen("details-scrolled", tap = GALLERY_SCROLL) { ComicDetailsPage(container, comic, {}, {}) },
        GalleryScreen("dialog", tap = "新建文件夹") { FavoriteFoldersPage(container, {}) {} },
        GalleryScreen("reader-controls") {
            val backdrop = rememberVeneraBackdrop()
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().captureVeneraBackdrop(backdrop)) {
                    AppImage(
                        model = comic.cover,
                        sourceKey = comic.sourceKey,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                ReaderControlOverlays(
                    visible = true,
                    title = comic.title,
                    backdrop = backdrop,
                    currentPage = 4,
                    pageCount = 24,
                    rightToLeft = false,
                    actions = emptyList(),
                    canOpenComments = true,
                    canOpenSettings = true,
                    canOpenPreviousChapter = true,
                    canOpenNextChapter = true,
                    onBack = {},
                    onPageSelected = {},
                    onPagePicker = {},
                    onComments = {},
                    onSettings = {},
                    onPreviousChapter = {},
                    onNextChapter = {},
                )
            }
        },
        GalleryScreen("icons") {
            val candidates =
                listOf(
                    "ClockOutline" to MiuixIcons.Symbol.Waiting.vector,
                    "Timer" to MiuixIcons.Symbol.Timer.vector,
                    "Stopwatch" to MiuixIcons.Symbol.Stopwatch.vector,
                    "ClockFill" to MiuixIcons.Symbol.WorldClock.vector,
                    "BookFill" to MiuixIcons.Symbol.Book.vector,
                    "Album" to MiuixIcons.Symbol.Album1.vector,
                    "NotesOutline" to MiuixIcons.Symbol.Notes.vector,
                    "Read" to MiuixIcons.Symbol.Read.vector,
                    "MiniDrama" to MiuixIcons.Symbol.MiniDrama.vector,
                    "Layers" to MiuixIcons.Symbol.Layers.vector,
                    "Tasks" to MiuixIcons.Symbol.Tasks.vector,
                    "Playlist" to MiuixIcons.Symbol.Playlist.vector,
                    "Backup" to MiuixIcons.Symbol.Backup.vector,
                    "Store" to MiuixIcons.Symbol.Store.vector,
                    "Scan" to MiuixIcons.Symbol.Scan.vector,
                )
            Column(Modifier.padding(16.dp)) {
                candidates.forEach { (name, icon) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(32.dp))
                        Text(name, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        GalleryScreen("menu-open", tap = "更多") { HistoryPage(container, {}, {}) },
        GalleryScreen("dropdown-open", tap = "主题模式") { AppearanceSettingsPage(container, {}) },
        GalleryScreen("menu-offset", tap = "更多") { HistoryPage(container, {}, {}) },
        GalleryScreen("long-press", tap = "${GALLERY_LONG_PRESS}夏日终点") {
            SearchPage(container, AppRoute.Search(initialQuery = "星"), {}, {})
        },
    )
}

/** Tap-zone settings for the main layouts, including an edited one in a right-to-left mode. */
@Composable
private fun GalleryTapZones() {
    var auto by remember { mutableStateOf(AppSettings()) }
    var custom by remember {
        mutableStateOf(
            AppSettings(
                readerMode = "galleryRightToLeft",
                readerTapZonePreset = "custom",
                readerTapZones =
                    ReaderTapZones(
                        ReaderTapAction.Previous,
                        ReaderTapAction.None,
                        ReaderTapAction.Previous,
                        ReaderTapAction.Next,
                    ),
            ),
        )
    }
    val webtoon = AppSettings(readerMode = "webtoon", readerTapZonePreset = "lShape")
    Column(
        Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        listOf(
            auto to { value: AppSettings -> auto = value },
            custom to { value: AppSettings -> custom = value },
            webtoon to { _: AppSettings -> },
        ).forEach { (settings, onChange) ->
            Card(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                ReaderTapZoneSettings(settings) { preset, zones ->
                    onChange(
                        settings.copy(
                            readerTapZonePreset = preset.storageValue,
                            readerTapZones =
                                zones ?: settings.readerTapZones,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun PageHost(
    container: AppContainer,
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalAppContainer provides container,
        LocalContentLocalization provides container.contentLocalization,
        LocalResourceLocale provides "zh_CN",
        LocalVisualEffectsEnabled provides true,
    ) {
        MiuixTheme(
            textStyles = remember { veneraTextStyles() },
            controller =
                ThemeController(colorSchemeMode = if (dark) ColorSchemeMode.Dark else ColorSchemeMode.Light),
        ) {
            CompositionLocalProvider(LocalIndication provides rememberVeneraIndication()) {
                AppUiHost(content = content)
            }
        }
    }
}

private suspend fun renderScreen(
    directory: java.nio.file.Path,
    name: String,
    window: GalleryWindow,
    density: Float,
    tap: String? = null,
    content: @Composable () -> Unit,
) = withContext(Dispatchers.Swing) {
    val job = SupervisorJob()
    val scene =
        ImageComposeScene(
            width = (window.width * density).toInt(),
            height = (window.height * density).toInt(),
            density = Density(density, window.fontScale),
            coroutineContext = Dispatchers.Swing + job,
        ) {
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) { content() }
        }
    try {
        var time = 0L
        // Sources, covers and details load asynchronously; give them real time between frames.
        repeat(45) {
            repeat(2) {
                time += 16_666_667
                scene.render(time).close()
                yield()
            }
            delay(50.milliseconds)
        }
        if (tap?.startsWith(GALLERY_TAP_CENTER) == true) {
            val center = Offset(window.width * density / 2f, window.height * density / 2f)
            val millis = time / 1_000_000
            scene.sendPointerEvent(PointerEventType.Press, center, timeMillis = millis, type = PointerType.Touch)
            scene.sendPointerEvent(PointerEventType.Release, center, timeMillis = millis + 1, type = PointerType.Touch)
            repeat(60) {
                time += 16_666_667
                scene.render(time).close()
                yield()
                delay(10.milliseconds)
            }
            // "@center+label" then taps a control the center tap revealed, such as a reader toolbar button.
            tap.substringAfter('+', "").takeIf(String::isNotEmpty)?.let { label ->
                scene.clickLabel(label, SemanticsActions.OnClick)
                repeat(50) {
                    time += 16_666_667
                    scene.render(time).close()
                    yield()
                    delay(10.milliseconds)
                }
            }
        } else if (tap?.startsWith("@input:") == true) {
            val setText =
                scene.semanticsOwners
                    .flatMap { it.unmergedRootSemanticsNode.allNodes() }
                    .firstNotNullOf { it.config.getOrNull(SemanticsActions.SetText)?.action }
            check(setText(AnnotatedString(tap.substringAfter(':'))))
            repeat(32) {
                time += 16_666_667
                scene.render(time).close()
                yield()
                delay(10.milliseconds)
            }
        } else if (tap == GALLERY_SCROLL) {
            val scroll =
                scene.semanticsOwners
                    .flatMap { it.unmergedRootSemanticsNode.allNodes() }
                    .firstNotNullOfOrNull { it.config.getOrNull(SemanticsActions.ScrollBy)?.action }
            if (scroll?.invoke(0f, 1500f * density) != true) println("Gallery could not scroll $name")
            repeat(40) {
                time += 16_666_667
                scene.render(time).close()
                yield()
                delay(10.milliseconds)
            }
        } else {
            tap?.let { rawLabel ->
                val label = rawLabel.removePrefix(GALLERY_LONG_PRESS)
                val action =
                    if (rawLabel.startsWith(GALLERY_LONG_PRESS)) {
                        SemanticsActions.OnLongClick
                    } else {
                        SemanticsActions.OnClick
                    }
                scene.clickLabel(label, action)
                repeat(50) {
                    time += 16_666_667
                    scene.render(time).close()
                    yield()
                    delay(10.milliseconds)
                }
            }
        }
        scene.render(time + 1).use { image ->
            val data = image.encodeToData(EncodedImageFormat.PNG) ?: error("Could not encode $name")
            data.use { encoded ->
                withContext(Dispatchers.IO) { Files.write(directory.resolve("$name.png"), encoded.bytes) }
            }
        }
    } finally {
        withContext(NonCancellable) {
            scene.close()
            job.cancelAndJoin()
        }
    }
}

private suspend fun withGalleryFixture(block: suspend (AppContainer, Comic) -> Unit) {
    val root = withContext(Dispatchers.IO) { Files.createTempDirectory("venera-ui-gallery-").toFile().toOkioPath() }
    val container = AppContainer(TestPlatformServices(root))
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/cover/") { exchange ->
        val index =
            exchange.requestURI.path
                .substringAfterLast('/')
                .substringBefore('.')
                .toIntOrNull() ?: 0
        val body = coverImage(index)
        exchange.responseHeaders.add("Content-Type", "image/png")
        exchange.sendResponseHeaders(200, body.size.toLong())
        exchange.responseBody.use { it.write(body) }
    }
    for ((path, wide) in listOf("/page/" to false, "/wide/" to true)) {
        server.createContext(path) { exchange ->
            val index =
                exchange.requestURI.path
                    .substringAfterLast('/')
                    .substringBefore('.')
                    .toIntOrNull() ?: 0
            val body = mangaPageImage(index, wide)
            exchange.responseHeaders.add("Content-Type", "image/png")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
    }
    server.createContext("/index.json") { exchange ->
        val body =
            """
            [
              {"name":"星河漫画","key":"$GALLERY_SOURCE_KEY","version":"1.3.0","description":"高清连载",
               "url":"http://127.0.0.1:${server.address.port}/gallery.js"},
              {"name":"晨星书库","key":"morning_star","version":"2.0.1","description":"经典完结作品",
               "url":"http://127.0.0.1:${server.address.port}/morning.js"}
            ]
            """.trimIndent().toByteArray()
        exchange.sendResponseHeaders(200, body.size.toLong())
        exchange.responseBody.use { it.write(body) }
    }
    server.start()
    val base = "http://127.0.0.1:${server.address.port}"
    val originalLocale = Locale.getDefault()
    Locale.setDefault(Locale.SIMPLIFIED_CHINESE)
    try {
        writeSource(root, base)
        container.settingsStore.load()
        container.settingsStore.addSearchHistory("星河")
        container.settingsStore.addSearchHistory(
            "a rather long search keyword that wraps",
            GALLERY_SOURCE_KEY,
            emptyList(),
        )
        container.settingsStore.addSearchHistory("星", GALLERY_SOURCE_KEY, emptyList())
        container.settingsStore.update {
            it.copy(
                language = "zh_CN",
                comicSourceListUrl = "$base/index.json",
                checkUpdateOnStart = false,
                blurEffectsEnabled = true,
            )
        }
        container.implicitDataStore.load()
        container.implicitDataStore.put("lastCheckUpdate", JsonPrimitive(System.currentTimeMillis()))
        container.initialize()
        withTimeout(20_000.milliseconds) { container.sourcesReady.first { it } }
        seedLibrary(container, base)
        container.sourceService.login(GALLERY_SOURCE_KEY, "reader", "password")
        container.sourceService
            .refreshRepositories()
            .flatMap { it.entries }
            .first { it.entry.key == GALLERY_SOURCE_KEY }
            .let { container.sourceService.bindSource(GALLERY_SOURCE_KEY, it) }
        val members =
            sampleComics(base).take(3).map { comic ->
                newCollectionMember(ComicReference(comic.key, comic.title, comic.cover, comic.subtitle, "星河漫画"))
            }
        container.collectionRepository.create("周末连读", members)
        val comic = sampleComics(base)[0]
        container.sameWorkRepository.addConfirmed(
            comic.toReference("星河漫画"),
            ComicReference(
                ComicKey("elsewhere", SECOND_SOURCE_KEY),
                comic.title,
                comic.cover,
                comic.subtitle,
                "Komiic",
            ),
        )
        block(container, comic)
    } finally {
        withContext(NonCancellable) {
            container.sourceService.evaluateJavaScript("1")
            container.close()
            server.stop(0)
            FileSystem.SYSTEM.deleteRecursively(root)
            Locale.setDefault(originalLocale)
        }
    }
}

/** Has reading history, but no links or collection, like most comics a person opens. */
private fun galleryPlainComic(comic: Comic): Comic =
    comic.copy(id = "comic-3", title = SAMPLE_TITLES[3])

private val SAMPLE_TITLES =
    listOf(
        "星之彼方的旅人",
        "夏日终点与蓝色海岸线",
        "Midnight Library",
        "雾都侦探事务所 第二季",
        "龙与魔法学院的日常",
        "The Last Train Home",
        "樱花坡道上的约定",
        "机巧少女与钢铁都市编年史",
        "深海来信",
        "Summer Wars Reloaded",
        "白昼之月",
        "猫咪咖啡馆的午后时光",
    )

private fun sampleComics(base: String): List<Comic> =
    SAMPLE_TITLES.mapIndexed { index, title ->
        Comic(
            id = "comic-$index",
            sourceKey = GALLERY_SOURCE_KEY,
            title = title,
            cover = "$base/cover/$index.png",
            subtitle = listOf("鸟山幸", "Mika Aoi", "佐藤健一")[index % 3],
            tags = listOf("冒险", "奇幻", "校园"),
            maxPage = 24 + index * 7,
        )
    }

private fun seedLibrary(container: AppContainer, base: String) {
    val now = System.currentTimeMillis()
    val comics = sampleComics(base)
    comics.take(6).forEachIndexed { index, comic ->
        container.database.history.put(
            HistoryItem(
                comicId = comic.id,
                sourceKey = comic.sourceKey,
                title = comic.title,
                cover = comic.cover,
                subtitle = comic.subtitle,
                updatedAt = now - index * 3_600_000L,
                pageIndex = 3 + index * 2,
                maxPage = comic.maxPage,
            ),
        )
    }
    comics.drop(6).take(4).forEachIndexed { index, comic ->
        container.database.readLater.put(
            ReadLaterItem(
                comicId = comic.id,
                sourceKey = comic.sourceKey,
                title = comic.title,
                cover = comic.cover,
                subtitle = comic.subtitle,
                addedAt = now - index * 60_000L,
            ),
        )
    }
    seedReadingStatistics(container, comics, now)
    listOf("默认", "连载中", "已完结").forEach { container.database.favorites.createFolder(it) }
    comics.forEachIndexed { index, comic ->
        container.database.favorites.add(
            FavoriteItem(
                folderName = if (index % 3 == 0) "连载中" else "默认",
                comicId = comic.id,
                sourceKey = comic.sourceKey,
                title = comic.title,
                cover = comic.cover,
                subtitle = comic.subtitle,
                author = comic.subtitle,
                tags = comic.tags,
                createdAt = now - index * 1_000L,
                displayOrder = now - index * 1_000L,
            ),
        )
    }
}

/** About ten weeks of reading: most evenings, a few long weekends, and some days off. */
private fun seedReadingStatistics(container: AppContainer, comics: List<Comic>, now: Long) {
    val random = kotlin.random.Random(7)
    val today = java.time.LocalDate.now()
    val entries =
        (0L until 72L).flatMap { back ->
            val day = today.minusDays(back)
            if (back > 0 && random.nextInt(10) < 3) return@flatMap emptyList()
            val weekend = day.dayOfWeek.value >= 6
            val sessions = if (weekend) 1 + random.nextInt(3) else 1 + random.nextInt(2)
            (0 until sessions).map { session ->
                val comic = comics[(back.toInt() / 9 + session * 2 + random.nextInt(2)) % 6]
                val minutes = if (weekend) 15 + random.nextInt(70) else 3 + random.nextInt(40)
                ReadingStatEntry(
                    day = day.toString(),
                    comicId = comic.id,
                    sourceKey = comic.sourceKey,
                    title = comic.title,
                    cover = comic.cover,
                    durationMs = minutes * 60_000L + random.nextInt(60_000),
                    pagesRead = minutes * 2,
                    lastReadTime = now - back * 86_400_000L,
                )
            }
        }
    container.database.readingStats.add(entries)
}

private fun writeSource(root: Path, base: String) {
    val comicsJson =
        sampleComics(base).joinToString(",") { comic ->
            """{id:"${comic.id}",title:"${comic.title}",subtitle:"${comic.subtitle}",cover:"${comic.cover}",""" +
                """tags:["冒险","奇幻"],pages:${comic.maxPage},language:"中文",stars:4.5}"""
        }
    FileSystem.SYSTEM.createDirectories(root / "comic_source")
    FileSystem.SYSTEM.write(root / "comic_source" / "second.js") {
        writeUtf8(
            """
            class SecondSource extends ComicSource {
                name = "Komiic";
                key = "$SECOND_SOURCE_KEY";
                version = "1.0.3";
                minAppVersion = "1.0.0";
                search = {
                    load: async () => ({comics: [$comicsJson], maxPage: 2}),
                };
                comic = {
                    loadInfo: async (id) => ({title: "Komiic", cover: "$base/cover/1.png", chapters: {"c1":"第 1 话"}}),
                    loadEp: async () => ({images: ["$base/cover/1.png"]}),
                };
            }
            """.trimIndent(),
        )
    }
    FileSystem.SYSTEM.write(root / "comic_source" / "gallery.js") {
        writeUtf8(
            """
            class GallerySource extends ComicSource {
                name = "星河漫画";
                key = "$GALLERY_SOURCE_KEY";
                version = "1.2.0";
                minAppVersion = "1.0.0";
                account = {
                    login: async () => true,
                    logout: () => {},
                    infoItems: [{ title: "会员状态", data: () => "高级会员" }]
                };
                settings = {
                    base: { title: "API 地址", type: "input", default: "https://api.example.com" },
                    quality: {
                        title: "图片质量", type: "select", default: "original",
                        options: [{ value: "original", text: "原图" }, { value: "low", text: "省流" }]
                    },
                    preload: { title: "预加载下一章", type: "switch", default: true },
                };
                explore = [
                    {
                        title: "推荐",
                        type: "multiPartPage",
                        load: async () => {
                            const all = [$comicsJson];
                            return [
                                {title: "本周热门", comics: all.slice(0, 6)},
                                {title: "新作速递", comics: all.slice(6, 12)},
                                {title: "编辑精选", comics: all.slice(2, 8)},
                            ];
                        },
                    },
                    {
                        title: "最新更新",
                        type: "multiPageComicList",
                        load: async (page) => ({comics: [$comicsJson], maxPage: 3}),
                    },
                ];
                category = {
                    title: "星河漫画",
                    enableRankingPage: true,
                    parts: [
                        {name: "题材", type: "fixed", itemType: "category",
                         categories: ["全部","冒险","校园","奇幻","悬疑","恋爱","科幻","日常","运动"]},
                        {name: "地区", type: "fixed", itemType: "category",
                         categories: ["日本","韩国","中国","欧美"]},
                    ],
                };
                categoryComics = {
                    load: async () => ({comics: [$comicsJson], maxPage: 1}),
                    ranking: {options: ["day-日榜","week-周榜"], load: async () => ({comics: [$comicsJson], maxPage: 1})},
                };
                search = {
                    load: async () => ({comics: [$comicsJson], maxPage: 1}),
                    optionList: [{type: "select", options: ["new-最新","hot-最热"], label: "排序"}],
                };
                comic = {
                    loadInfo: async (id) => ({
                        title: "星之彼方的旅人",
                        subtitle: "鸟山幸",
                        cover: "$base/cover/0.png",
                        description: "少女在废弃的天文台里发现了一封来自未来的信，于是踏上了穿越星海的旅程。她要在群星熄灭之前，找到写信的人。",
                        tags: {"作者": ["鸟山幸"], "题材": ["冒险", "奇幻", "科幻"], "语言": ["中文"]},
                        chapters: {"c1":"第 1 话 天文台","c2":"第 2 话 来信","c3":"第 3 话 星海","c4":"第 4 话 归途","c5":"第 5 话 约定"},
                        thumbnails: ["$base/cover/1.png","$base/cover/2.png","$base/cover/3.png","$base/cover/4.png"],
                        recommend: [$comicsJson],
                        commentCount: 128,
                        likesCount: 1024,
                        isLiked: false,
                        uploader: "鸟山幸",
                        updateTime: "2026-10-20",
                        stars: 4.5,
                        maxPage: 186,
                        comments: [{userName:"读者甲",content:"这一话的分镜太棒了！",time:"2026-10-20",replyCount:3,score:12,isLiked:false}],
                    }),
                    loadEp: async () => ({images: ["$base/page/1.png","$base/page/2.png","$base/wide/3.png","$base/page/4.png","$base/page/5.png"]}),
                    loadComments: async () => ({comments: [
                        {id:"1",userName:"读者甲",avatar:"$base/cover/4.png",content:"这一话的分镜太棒了！尤其是最后一页，主角回头那一幕，我来回翻了好几遍。",time:"2026-10-20 21:14",replyCount:3,score:12,isLiked:false},
                        {id:"2",userName:"夜航船",avatar:"$base/cover/7.png",content:"这是复活了吗？",time:"2026-10-19 08:02",score:3,isLiked:true},
                        {id:"3",userName:"ReaderWithAVeryLongNameThatKeepsGoing",avatar:"$base/cover/2.png",content:"Does anyone know when the next chapter drops?",time:"2026-10-18 23:45",replyCount:1,score:0,isLiked:false},
                        {id:"4",userName:"没有头像的人",content:"断更好像也好多年了",time:"2026-10-17",score:1,isLiked:false},
                        {id:"5",userName:"猫猫",avatar:"$base/cover/9.png",content:"生肉 b 站有人上传一堆了，可惜没有人接手翻译。",time:"2026-10-16 16:19",score:5,isLiked:false},
                    ], maxPage: 1}),
                    loadCommentReplies: async () => ({comments: [{id:"r1",userName:"路人",content:"同感",time:"2026-10-20"}], maxPage: 1}),
                    loadChapterComments: async () => this.comic.loadComments(),
                    sendChapterComment: async () => true,
                    sendComment: async () => true,
                    likeComment: async () => true,
                };
            }
            """.trimIndent(),
        )
    }
}

private val COVER_HUES = listOf(0.58f, 0.95f, 0.08f, 0.45f, 0.75f, 0.14f, 0.32f, 0.86f, 0.52f, 0.02f, 0.66f, 0.2f)

private fun coverImage(index: Int): ByteArray {
    val image = BufferedImage(420, 600, BufferedImage.TYPE_INT_RGB)
    val graphics = image.createGraphics()
    graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    val hue = COVER_HUES[index.mod(COVER_HUES.size)]
    graphics.paint =
        GradientPaint(
            0f,
            0f,
            Color.getHSBColor(hue, 0.55f, 0.95f),
            420f,
            600f,
            Color.getHSBColor((hue + 0.12f) % 1f, 0.85f, 0.45f),
        )
    graphics.fillRect(0, 0, 420, 600)
    graphics.color = Color(255, 255, 255, 60)
    graphics.fillOval(120 + index * 13 % 120, 90 + index * 29 % 160, 280, 280)
    graphics.color = Color(0, 0, 0, 50)
    graphics.fillOval(-60, 340, 360, 360)
    graphics.color = Color(255, 255, 255, 220)
    graphics.fillRoundRect(40, 60, 220, 22, 11, 11)
    graphics.fillRoundRect(40, 94, 150, 14, 7, 7)
    graphics.dispose()
    return ByteArrayOutputStream().use { stream ->
        ImageIO.write(image, "png", stream)
        stream.toByteArray()
    }
}

/** White paper with inked panels, so reader backgrounds, margins and filters read as they would on a page. */
private fun mangaPageImage(
    index: Int,
    wide: Boolean,
): ByteArray {
    val width = if (wide) 1200 else 600
    val height = 860
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    val graphics = image.createGraphics()
    graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    graphics.color = Color.WHITE
    graphics.fillRect(0, 0, width, height)
    val gutter = 18
    val rows = if (wide) 2 else 3
    val rowHeight = (height - gutter * (rows + 1)) / rows
    for (row in 0 until rows) {
        val columns = if (wide) 3 else 1 + (row + index) % 2
        val columnWidth = (width - gutter * (columns + 1)) / columns
        for (column in 0 until columns) {
            val x = gutter + column * (columnWidth + gutter)
            val y = gutter + row * (rowHeight + gutter)
            val hue = COVER_HUES[(index + row + column).mod(COVER_HUES.size)]
            graphics.color = Color.getHSBColor(hue, 0.08f, 0.93f - 0.08f * ((row + column) % 2))
            graphics.fillRect(x, y, columnWidth, rowHeight)
            graphics.color = Color(40, 40, 40)
            graphics.fillOval(x + columnWidth / 3, y + rowHeight / 4, columnWidth / 3, rowHeight / 2)
            graphics.color = Color.WHITE
            graphics.fillRoundRect(x + 12, y + 12, columnWidth / 2, 34, 17, 17)
            graphics.color = Color.BLACK
            graphics.stroke = java.awt.BasicStroke(4f)
            graphics.drawRect(x, y, columnWidth, rowHeight)
            graphics.drawRoundRect(x + 12, y + 12, columnWidth / 2, 34, 17, 17)
        }
    }
    graphics.dispose()
    return ByteArrayOutputStream().use { stream ->
        ImageIO.write(image, "png", stream)
        stream.toByteArray()
    }
}

private const val GALLERY_SOURCE_KEY = "gallery_source"
private const val SECOND_SOURCE_KEY = "second_source"
private const val GALLERY_TAP_CENTER = "@center"
private const val GALLERY_SCROLL = "@scroll"
private const val GALLERY_LONG_PRESS = "@long:"

private fun ImageComposeScene.clickLabel(
    label: String,
    action: androidx.compose.ui.semantics.SemanticsPropertyKey<
        androidx.compose.ui.semantics.AccessibilityAction<() -> Boolean>,
    >,
) {
    val target =
        semanticsOwners
            .flatMap { it.unmergedRootSemanticsNode.allNodes() }
            .filter { node ->
                node.config.getOrNull(action) != null &&
                    node.allNodes().any { child -> child.hasLabel(label) }
            }.minByOrNull { it.boundsInRoot.width * it.boundsInRoot.height }
    val click = target?.config?.getOrNull(action)?.action
    if (click?.invoke() != true) println("Gallery could not activate '$label'")
}

private fun SemanticsNode.allNodes(): List<SemanticsNode> = listOf(this) + children.flatMap { it.allNodes() }

private fun SemanticsNode.hasLabel(label: String): Boolean =
    config.getOrNull(SemanticsProperties.ContentDescription)?.any { label in it } == true ||
        config.getOrNull(SemanticsProperties.Text)?.any { label in it.text } == true
