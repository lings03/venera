
package com.lings.venera.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.lings.venera.AppContainer
import com.lings.venera.AppStartupState
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppResult
import com.lings.venera.i18n.LocalContentLocalization
import com.lings.venera.i18n.LocalResourceLocale
import com.lings.venera.model.Comic
import com.lings.venera.source.TestPlatformServices
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.LocalAppContainer
import com.lings.venera.ui.LocalNavigationPageVisible
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.components.AppUiHost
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
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.jetbrains.skia.EncodedImageFormat
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class SearchPageIntegrationTest {
    @Test
    fun oneCompletedBackLeavesTheExpandedSearchPage() =
        runBlocking {
            withSearchIntegrationFixture(AppRoute.Search(PRIMARY_SEARCH_KEY)) { scene ->
                scene.backInput.backStarted(NavigationEvent(progress = 0F))
                scene.backInput.backProgressed(NavigationEvent(progress = 0.5F))
                scene.backInput.backCancelled()
                scene.advanceFrames(12)
                assertEquals(0, scene.backCount())
                scene.backInput.backCompleted()
                scene.advanceFrames(12)
                assertEquals(1, scene.backCount())
            }
        }

    @Test
    fun switchingTabsSearchesTheCurrentDraftWithTheSelectedSources() =
        runBlocking {
            withSearchIntegrationFixture(
                route = AppRoute.Search(PRIMARY_SEARCH_KEY, "seed"),
                includeRetrySource = true,
            ) { scene ->
                scene.awaitText("Search Fixture seed popular page 1")
                scene.setQuery("current draft")
                scene.clickTextAction("Retry Fixture")
                scene.await("selected source search") { scene.requests(RETRY_SEARCH_KEY).isNotEmpty() }
                assertEquals(
                    listOf(RecordedSearch("current draft", listOf("popular"), 1)),
                    scene.requests(RETRY_SEARCH_KEY),
                )
                scene.await("selected source failure") { scene.hasTextContaining(SEARCH_FIXTURE_FAILURE) }
                scene.clickTextAction("Aggregated")
                scene.awaitText("Search Fixture current draft popular page 1")
                scene.awaitText("Retry Fixture current draft popular page 1")
                assertEquals("current draft", scene.query())

                scene.clickTextAction("Search Fixture")
                scene.await("returning source search") { scene.requests(PRIMARY_SEARCH_KEY).size == 3 }
                scene.awaitText("Search Fixture current draft popular page 1")
                assertFalse(scene.hasText("Retry Fixture current draft popular page 1"))
            }
        }

    @Test
    fun switchingBetweenAggregateAndTheOnlySourceSearchesButAnEmptyQueryDoesNot() =
        runBlocking {
            withSearchIntegrationFixture(AppRoute.Search(PRIMARY_SEARCH_KEY, "seed")) { scene ->
                scene.awaitText("Search Fixture seed popular page 1")
                scene.setQuery("current draft")
                scene.clickTextAction("Aggregated")
                scene.awaitText("Search Fixture current draft popular page 1")
                scene.clickTextAction("Search Fixture")
                scene.await("single-source tab search") { scene.requests(PRIMARY_SEARCH_KEY).size == 3 }

                scene.setQuery("")
                scene.clickTextAction("Aggregated")
                scene.advanceFrames(20)
                assertEquals(3, scene.requests(PRIMARY_SEARCH_KEY).size)
                assertEquals("", scene.query())
            }
        }

    @Test
    fun continuousPaginationAndRecompositionKeepTheScrollPosition() =
        runBlocking {
            withSearchIntegrationFixture(
                route = AppRoute.Search(PRIMARY_SEARCH_KEY, "seed"),
                displayMode = "continuous",
                comicsPerPage = 60,
            ) { scene ->
                scene.awaitText("Search Fixture seed popular page 1 item 0")
                scene.scrollResultsTo(35)
                val position = scene.resultScrollPosition()
                assertTrue(position > 0F)
                scene.advanceFrames(20)
                assertEquals(position, scene.resultScrollPosition(), "Recomposition moved the results")

                scene.scrollResultsTo(55)
                scene.await("second page request") { scene.requests(PRIMARY_SEARCH_KEY).size >= 2 }
                scene.await("second page layout") { scene.resultIndex("seed-popular-2-59") == 119 }
                assertTrue(scene.resultScrollPosition() > position, "Appending page two reset the scroll")

                scene.scrollResultsTo(115)
                scene.await("third page layout") { scene.resultIndex("seed-popular-3-59") == 179 }
                assertTrue(scene.resultScrollPosition() > position, "Appending page three reset the scroll")
                assertEquals(listOf(1, 2, 3), scene.requests(PRIMARY_SEARCH_KEY).map { it.page })
            }
        }

    @Test
    fun aggregateResultsKeepTheirPositionWhileScrollingAndAppendingAcrossSources() =
        runBlocking {
            for (displayMode in listOf("paging", "continuous")) {
                withSearchIntegrationFixture(
                    route = AppRoute.Search(initialQuery = "seed"),
                    includeRetrySource = true,
                    retrySourceFails = false,
                    displayMode = displayMode,
                    comicsPerPage = 60,
                ) { scene ->
                    scene.awaitText("Search Fixture seed popular page 1 item 0")
                    scene.scrollResultsTo(65)
                    val beforeWheel = scene.resultScrollPosition()
                    scene.scrollResultsByWheel()
                    val afterWheel = scene.resultScrollPosition()
                    assertTrue(afterWheel > beforeWheel, "$displayMode: scrolling across source results jumped back")
                    scene.advanceFrames(20)
                    assertEquals(afterWheel, scene.resultScrollPosition())

                    if (displayMode == "continuous") {
                        scene.scrollResultsTo(115)
                        scene.await("aggregate page two") {
                            scene.resultIndex("seed-popular-2-59", RETRY_SEARCH_KEY) == 239
                        }
                        assertTrue(scene.resultScrollPosition() > afterWheel, "Aggregate pagination jumped back")
                        for (source in listOf(PRIMARY_SEARCH_KEY, RETRY_SEARCH_KEY)) {
                            assertEquals(listOf(1, 2), scene.requests(source).map { it.page })
                        }
                    } else {
                        scene.clickIcon("Next")
                        scene.awaitText("Search Fixture seed popular page 2 item 0")
                        assertEquals(0F, scene.resultScrollPosition())
                        scene.scrollResultsTo(65)
                        scene.clickIcon("Previous")
                        scene.awaitText("Search Fixture seed popular page 1 item 0")
                        assertEquals(0F, scene.resultScrollPosition())
                        scene.scrollResultsTo(65)
                        scene.clickIcon("Next")
                        scene.awaitText("Search Fixture seed popular page 2 item 0")
                        assertEquals(0F, scene.resultScrollPosition())
                    }

                    scene.scrollResultsTo(35)
                    val beforeDetail = scene.resultScrollPosition()
                    scene.setQuery("fixture-id-42")
                    scene.clickIcon("Search")
                    scene.awaitText(RETURN_TO_SEARCH)
                    scene.clickTextAction(RETURN_TO_SEARCH)
                    scene.await("return to retained aggregate results") { !scene.hasText(RETURN_TO_SEARCH) }
                    assertEquals(
                        beforeDetail,
                        scene.resultScrollPosition(),
                        "Opening a shortcut reset aggregate results",
                    )

                    scene.setQuery("replacement")
                    scene.clickIcon("Search")
                    scene.awaitText("Search Fixture replacement popular page 1 item 0")
                    assertEquals(0F, scene.resultScrollPosition(), "A new keyword must start at the top")
                }
            }
        }

    @Test
    fun initialQuerySearchesAutomaticallyAndPagingKeepsSubmittedQueryAndFilters() =
        runBlocking {
            withSearchIntegrationFixture(AppRoute.Search(PRIMARY_SEARCH_KEY, "seed")) { scene ->
                scene.awaitText("Search Fixture seed popular page 1")
                assertEquals(listOf(RecordedSearch("seed", listOf("popular"), 1)), scene.requests(PRIMARY_SEARCH_KEY))
                scene.capture("search-initial-query")

                scene.setQuery("unfinished draft")
                scene.clickIcon("Filter")
                scene.clickTextAction("Sort")
                scene.clickTextAction("Latest")
                scene.clickIcon("Filter")
                scene.await("filter popup to close") { !scene.hasText("Latest") }
                assertEquals("unfinished draft", scene.query())

                scene.clickIcon("Next")
                scene.awaitText("Search Fixture seed popular page 2")
                assertEquals(
                    listOf(
                        RecordedSearch("seed", listOf("popular"), 1),
                        RecordedSearch("seed", listOf("popular"), 2),
                    ),
                    scene.requests(PRIMARY_SEARCH_KEY),
                    "Pagination must use the committed query and options, not the edited controls",
                )
                assertEquals("unfinished draft", scene.query())
                scene.capture("search-edited-draft-original-pagination")

                scene.clickIcon("Search")
                scene.awaitText("Search Fixture unfinished draft latest page 1")
                assertEquals(
                    RecordedSearch("unfinished draft", listOf("latest"), 1),
                    scene.requests(PRIMARY_SEARCH_KEY).last(),
                    "An explicit submit must start a fresh result set with the edited controls",
                )
                assertFalse(scene.hasText("Search Fixture seed popular page 2"))
                scene.capture("search-resubmitted-filters")
            }
        }

    @Test
    fun aggregateFailureStaysVisibleAcrossPagesAndRetryUsesTheOriginalRequest() =
        runBlocking {
            withSearchIntegrationFixture(
                route = AppRoute.Search(initialQuery = "aggregate"),
                includeRetrySource = true,
            ) { scene ->
                scene.awaitText("Search Fixture aggregate popular page 1")
                scene.await("partial source failure") { scene.hasTextContaining(SEARCH_FIXTURE_FAILURE) }
                assertTrue(scene.hasTextContaining("Retry Fixture:"), "A partial failure must identify its source")
                scene.capture("search-aggregate-partial-failure")

                scene.clickIcon("Next")
                scene.awaitText("Search Fixture aggregate popular page 2")
                assertTrue(
                    scene.hasTextContaining(SEARCH_FIXTURE_FAILURE),
                    "A successful page from the remaining source must not hide an unresolved failure",
                )
                assertEquals(
                    1,
                    scene.requests(RETRY_SEARCH_KEY).size,
                    "The exhausted failed source was requested again",
                )
                scene.capture("search-aggregate-page-two-error-retained")

                scene.setQuery("do not submit this draft")
                scene.clickTextAction("Retry")
                scene.awaitText("Retry Fixture aggregate popular page 1")
                scene.await("recovered error to disappear") { !scene.hasTextContaining(SEARCH_FIXTURE_FAILURE) }
                assertEquals(
                    listOf(
                        RecordedSearch("aggregate", listOf("popular"), 1),
                        RecordedSearch("aggregate", listOf("popular"), 1),
                    ),
                    scene.requests(RETRY_SEARCH_KEY),
                )
                assertEquals(
                    RecordedSearch("aggregate", listOf("popular"), 1),
                    scene.requests(PRIMARY_SEARCH_KEY).last(),
                )
                assertEquals("do not submit this draft", scene.query())
                scene.capture("search-aggregate-recovered")
            }
        }

    @Test
    fun idAndUrlShortcutsPreserveTheRetainedSearchSnapshotAfterReturning() =
        runBlocking {
            withSearchIntegrationFixture(AppRoute.Search(PRIMARY_SEARCH_KEY, "seed")) { scene ->
                scene.awaitText("Search Fixture seed popular page 1")
                val shortcuts =
                    listOf(
                        "fixture-id-42" to "fixture-id-42",
                        "https://search-fixture.invalid/comic/42" to "fixture-url-id",
                    )
                shortcuts.forEachIndexed { index, (query, comicId) ->
                    val requestsBeforeShortcut = scene.requests(PRIMARY_SEARCH_KEY)
                    scene.setQuery(query)
                    scene.clickIcon("Search")
                    scene.awaitText(RETURN_TO_SEARCH)
                    assertEquals(comicId, scene.openedComics.last().id)
                    assertEquals(PRIMARY_SEARCH_KEY, scene.openedComics.last().sourceKey)
                    assertEquals(
                        requestsBeforeShortcut,
                        scene.requests(PRIMARY_SEARCH_KEY),
                        "Opening an ID or URL must not run a new keyword search",
                    )

                    scene.clickTextAction(RETURN_TO_SEARCH)
                    scene.await("detail placeholder to close") { !scene.hasText(RETURN_TO_SEARCH) }
                    scene.clickIcon("Next")
                    val expectedPage = index + 2
                    scene.awaitText("Search Fixture seed popular page $expectedPage")
                    assertEquals(
                        RecordedSearch("seed", listOf("popular"), expectedPage),
                        scene.requests(PRIMARY_SEARCH_KEY).last(),
                        "Returning from a shortcut must not combine its URL/ID with the old pagination cursor",
                    )
                    scene.capture(if (index == 0) "search-id-return-pagination" else "search-url-return-pagination")
                }
                assertEquals(2, scene.openedComics.size)
            }
        }
}

private suspend fun withSearchIntegrationFixture(
    route: AppRoute.Search,
    includeRetrySource: Boolean = false,
    retrySourceFails: Boolean = true,
    displayMode: String = "paging",
    comicsPerPage: Int = 1,
    assertions: suspend (SearchIntegrationScene) -> Unit,
) {
    val root =
        withContext(
            Dispatchers.IO,
        ) { Files.createTempDirectory("venera-search-page-integration-").toFile().toOkioPath() }
    val fileSystem = FileSystem.SYSTEM
    val container = AppContainer(TestPlatformServices(root))
    var runtimeReady = false
    try {
        fileSystem.createDirectories(root / "comic_source")
        fileSystem.write(root / "comic_source" / "search.js") {
            writeUtf8(
                searchIntegrationSource("SearchFixture", PRIMARY_SEARCH_KEY, "Search Fixture", false, comicsPerPage),
            )
        }
        if (includeRetrySource) {
            fileSystem.write(root / "comic_source" / "retry.js") {
                writeUtf8(
                    searchIntegrationSource(
                        "RetryFixture",
                        RETRY_SEARCH_KEY,
                        "Retry Fixture",
                        retrySourceFails,
                        comicsPerPage,
                    ),
                )
            }
        }
        container.settingsStore.load()
        container.settingsStore.update {
            it.copy(
                language = "en",
                comicListDisplayMode = displayMode,
                searchSources =
                    if (includeRetrySource) {
                        listOf(
                            PRIMARY_SEARCH_KEY,
                            RETRY_SEARCH_KEY,
                        )
                    } else {
                        listOf(PRIMARY_SEARCH_KEY)
                    },
                showFavoriteStatusOnTile = false,
                checkUpdateOnStart = false,
                blurEffectsEnabled = false,
            )
        }
        // Startup checks the source index independently of checkUpdateOnStart. Keep this fixture offline.
        container.implicitDataStore.load()
        container.implicitDataStore.put("lastCheckUpdate", JsonPrimitive(System.currentTimeMillis()))
        container.initialize()
        assertIs<AppStartupState.Ready>(container.startupState.value)
        withTimeout(20_000.milliseconds) { container.sourcesReady.first { it } }
        runtimeReady = true
        assertEquals(
            if (includeRetrySource) setOf(PRIMARY_SEARCH_KEY, RETRY_SEARCH_KEY) else setOf(PRIMARY_SEARCH_KEY),
            container.sourceService.sources.value
                .map { it.key }
                .toSet(),
            "The isolated QuickJS fixtures must be loaded before composing SearchPage",
        )

        withContext(Dispatchers.Swing) {
            val originalLocale = Locale.getDefault()
            val sceneJob = SupervisorJob()
            val openedComics = mutableListOf<Comic>()
            var detail by mutableStateOf<Comic?>(null)
            var backCount = 0
            val navigationOwner =
                object : NavigationEventDispatcherOwner {
                    override val navigationEventDispatcher = NavigationEventDispatcher()
                }
            val backInput = DirectNavigationEventInput().also { navigationOwner.navigationEventDispatcher.addInput(it) }
            var imageScene: ImageComposeScene? = null
            Locale.setDefault(Locale.US)
            try {
                val renderedScene =
                    ImageComposeScene(
                        width = 900,
                        height = 1100,
                        density = Density(1F),
                        coroutineContext = Dispatchers.Swing + sceneJob,
                    ) {
                        CompositionLocalProvider(
                            LocalAppContainer provides container,
                            LocalContentLocalization provides container.contentLocalization,
                            LocalVisualEffectsEnabled provides false,
                            LocalResourceLocale provides "en_US",
                            LocalNavigationEventDispatcherOwner provides navigationOwner,
                        ) {
                            MiuixTheme(
                                controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light),
                                textStyles = defaultTextStyles(),
                            ) {
                                AppUiHost {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        CompositionLocalProvider(LocalNavigationPageVisible provides (detail == null)) {
                                            SearchPage(
                                                container = container,
                                                route = route,
                                                onBack = { backCount++ },
                                                openComic = {
                                                    openedComics += it
                                                    detail = it
                                                },
                                            )
                                        }
                                        if (detail != null) {
                                            // Retain SearchPage exactly as the app's navigation stack does.
                                            // This placeholder avoids invoking unrelated comic-detail APIs.
                                            Column(
                                                modifier =
                                                    Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface),
                                            ) {
                                                Text("Opened ${detail?.id}")
                                                TextButton(text = RETURN_TO_SEARCH, onClick = { detail = null })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                imageScene = renderedScene
                val scene = SearchIntegrationScene(renderedScene, container, openedComics, backInput) { backCount }
                scene.advanceFrames(12)
                assertions(scene)
            } finally {
                try {
                    withContext(NonCancellable) {
                        try {
                            imageScene?.close()
                        } finally {
                            // Disposal cancels effects; join them before their native runtime is released.
                            sceneJob.cancelAndJoin()
                        }
                    }
                } finally {
                    navigationOwner.navigationEventDispatcher.dispose()
                    Locale.setDefault(originalLocale)
                }
            }
        }
    } finally {
        withContext(NonCancellable) {
            try {
                if (runtimeReady) {
                    // All scene producers have stopped. Await a serialized source-service evaluation so
                    // previous calls and their cancellation cleanup cannot overlap container.close().
                    val drained = withTimeout(20_000.milliseconds) { container.sourceService.evaluateJavaScript("1") }
                    assertEquals("1", assertIs<AppResult.Success<String>>(drained).value)
                }
            } finally {
                try {
                    container.close()
                } finally {
                    fileSystem.deleteRecursively(root)
                }
            }
        }
    }
}

private class SearchIntegrationScene(
    private val scene: ImageComposeScene,
    private val container: AppContainer,
    val openedComics: List<Comic>,
    val backInput: DirectNavigationEventInput,
    val backCount: () -> Int,
) {
    private var frameTimeNanos = 0L

    suspend fun advanceFrames(count: Int) {
        repeat(count) {
            frameTimeNanos += 16_666_667L
            scene.render(frameTimeNanos).close()
            yield()
        }
    }

    suspend fun capture(name: String) {
        val configuredDirectory =
            System.getenv("VENERA_TEST_SCREENSHOT_DIR")?.trim()?.takeIf { it.isNotEmpty() }
                ?: return
        val directory = Path.of(configuredDirectory)
        require(directory.isAbsolute) { "VENERA_TEST_SCREENSHOT_DIR must be an absolute output directory" }
        withContext(Dispatchers.IO) { Files.createDirectories(directory) }
        advanceFrames(12)
        frameTimeNanos += 16_666_667L
        scene.render(frameTimeNanos).use { rendered ->
            assertNotNull(
                rendered.encodeToData(EncodedImageFormat.PNG),
                "Could not encode screenshot $name",
            ).use { png ->
                withContext(Dispatchers.IO) { Files.write(directory.resolve("$name.png"), png.bytes) }
            }
        }
        yield()
    }

    private fun nodes(): List<SemanticsNode> =
        scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.searchIntegrationDescendants() }

    fun hasText(text: String): Boolean = nodes().any { it.hasSearchIntegrationText(text) }

    fun hasTextContaining(text: String): Boolean =
        nodes().any { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { text in it.text } == true
        }

    suspend fun await(description: String, condition: () -> Boolean) {
        try {
            withTimeout(20_000.milliseconds) {
                do {
                    advanceFrames(2)
                    if (condition()) return@withTimeout
                    delay(5.milliseconds)
                } while (true)
            }
        } catch (failure: kotlinx.coroutines.TimeoutCancellationException) {
            val text = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
            throw AssertionError("Timed out waiting for $description. Visible text: $text", failure)
        }
    }

    suspend fun awaitText(text: String) = await("text '$text'") { hasText(text) }

    private fun input(): SemanticsNode =
        nodes().single { it.config.getOrNull(SemanticsActions.SetText) != null }

    fun query(): String =
        input()
            .config
            .getOrNull(SemanticsProperties.EditableText)
            ?.text
            .orEmpty()

    private fun resultsGrid(): SemanticsNode =
        nodes().single {
            it.config.getOrNull(SemanticsActions.ScrollToIndex) != null &&
                it.config.getOrNull(SemanticsProperties.CollectionInfo)?.columnCount == -1
        }

    fun resultScrollPosition(): Float =
        assertNotNull(resultsGrid().config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)).value()

    fun resultIndex(id: String, sourceKey: String = PRIMARY_SEARCH_KEY): Int =
        assertNotNull(resultsGrid().config.getOrNull(SemanticsProperties.IndexForKey))(
            "$sourceKey:$sourceKey-$id",
        )

    suspend fun scrollResultsTo(index: Int) {
        val scroll = assertNotNull(resultsGrid().config.getOrNull(SemanticsActions.ScrollToIndex)?.action)
        assertTrue(scroll(index))
        advanceFrames(5)
    }

    suspend fun scrollResultsByWheel() {
        scene.sendPointerEvent(
            eventType = PointerEventType.Scroll,
            position = resultsGrid().boundsInRoot.center,
            scrollDelta = Offset(0F, 4F),
            timeMillis = frameTimeNanos / 1_000_000L,
            type = PointerType.Mouse,
        )
        advanceFrames(30)
    }

    suspend fun setQuery(text: String) {
        val setText = assertNotNull(input().config.getOrNull(SemanticsActions.SetText)?.action)
        assertTrue(setText(AnnotatedString(text)), "Search input rejected its accessibility edit action")
        await("query '$text'") { query() == text }
    }

    private fun iconButton(label: String): SemanticsNode? =
        nodes().singleOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                node.searchIntegrationDescendants().any {
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
                }
        }

    suspend fun clickIcon(label: String) {
        await("enabled '$label' button") {
            iconButton(label)?.config?.getOrNull(SemanticsActions.OnClick)?.action != null &&
                iconButton(label)?.config?.getOrNull(SemanticsProperties.Disabled) == null
        }
        val click = assertNotNull(iconButton(label)?.config?.getOrNull(SemanticsActions.OnClick)?.action)
        assertTrue(click(), "The '$label' button rejected its accessibility click action")
        advanceFrames(3)
    }

    private fun textAction(text: String): SemanticsNode? =
        nodes()
            .filter { node ->
                node.config.getOrNull(SemanticsActions.OnClick)?.action != null &&
                    node.searchIntegrationDescendants().any { it.hasSearchIntegrationText(text) }
            }.minByOrNull { it.boundsInRoot.width * it.boundsInRoot.height }

    suspend fun clickTextAction(text: String) {
        await("click action '$text'") { textAction(text) != null }
        val click = assertNotNull(textAction(text)?.config?.getOrNull(SemanticsActions.OnClick)?.action)
        assertTrue(click(), "The '$text' control rejected its accessibility click action")
        advanceFrames(3)
    }

    fun requests(sourceKey: String): List<RecordedSearch> =
        container.database.sources
            .getData(sourceKey, "requests")
            ?.let { AppJson.parseToJsonElement(it).jsonArray }
            .orEmpty()
            .map { value ->
                val request = value.jsonObject
                RecordedSearch(
                    query = request.getValue("query").jsonPrimitive.content,
                    options = request.getValue("options").jsonArray.map { it.jsonPrimitive.content },
                    page = request.getValue("page").jsonPrimitive.int,
                )
            }
}

private data class RecordedSearch(
    val query: String,
    val options: List<String>,
    val page: Int,
)

private fun SemanticsNode.hasSearchIntegrationText(text: String): Boolean =
    config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true

private fun SemanticsNode.searchIntegrationDescendants(): List<SemanticsNode> =
    buildList {
        add(this@searchIntegrationDescendants)
        children.forEach { addAll(it.searchIntegrationDescendants()) }
    }

private fun searchIntegrationSource(
    className: String,
    key: String,
    name: String,
    failFirst: Boolean,
    comicsPerPage: Int = 1,
): String =
    """
    class $className extends ComicSource {
        name = "$name";
        key = "$key";
        version = "1.0.0";

        search = {
            optionList: [{label: "Sort", options: ["popular-Popular", "latest-Latest"], default: "popular"}],
            load: async (query, options, page) => {
                const requests = this.loadData("requests") || [];
                requests.push({query: query, options: options, page: page});
                this.saveData("requests", requests);
                if ($failFirst && requests.length === 1) throw new Error("$SEARCH_FIXTURE_FAILURE");
                const sort = options[0] || "missing";
                return {
                    comics: Array.from({length: $comicsPerPage}, (_, index) => new Comic({
                        id: this.key + "-" + query + "-" + sort + "-" + page + "-" + index,
                        title: this.name + " " + query + " " + sort + " page " + page +
                            ($comicsPerPage > 1 ? " item " + index : ""),
                        cover: ""
                    })),
                    maxPage: 5
                };
            }
        };

        comic = {
            idMatch: "^fixture-id-[0-9]+$",
            link: {
                domains: ["search-fixture.invalid"],
                linkToId: () => "fixture-url-id"
            }
        };
    }
    """.trimIndent()

private const val PRIMARY_SEARCH_KEY = "search_fixture"
private const val RETRY_SEARCH_KEY = "retry_fixture"
private const val SEARCH_FIXTURE_FAILURE = "temporary fixture failure"
private const val RETURN_TO_SEARCH = "Return to search"
