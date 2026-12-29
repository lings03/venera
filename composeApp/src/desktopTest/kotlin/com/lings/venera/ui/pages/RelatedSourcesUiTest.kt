package com.lings.venera.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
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
import com.lings.venera.core.AppResult
import com.lings.venera.i18n.LocalResourceLocale
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicPage
import com.lings.venera.model.ComicReference
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.LocalComic
import com.lings.venera.model.OptionGroup
import com.lings.venera.model.SameWorkLink
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.components.AppUiHost
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.skia.EncodedImageFormat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RelatedSourcesUiTest {
    private val current =
        ComicReference(ComicKey("a-id", "a"), "Original work", "", sourceName = "Source A")
    private val target =
        ComicReference(ComicKey("b-id", "b"), "Related work", "", sourceName = "Source B")
    private val source = ComicSourceInfo("b", "Source B", "1", "b.js", hasSearch = true)

    @Test
    fun searchAndCandidateCancelDoNotWriteAndSeparateConfirmationWritesOnce() =
        runBlocking {
            val writes = mutableListOf<ComicReference>()
            val queries = mutableListOf<Pair<String, List<String>>>()
            var show by mutableStateOf(true)
            val candidates =
                listOf(
                    source,
                    source.copy(key = "a"),
                    source.copy(key = "disabled", enabled = false),
                )
            withRelatedScene(content = {
                if (show) {
                    RelatedSourcesPicker(
                        current,
                        candidates,
                        emptySet(),
                        loadOptions = {
                            val default =
                                OptionGroup(
                                    options = emptyList(),
                                    defaultValue = JsonPrimitive("latest"),
                                )
                            AppResult.Success(listOf(default))
                        },
                        search = { key, query, options, _, _ ->
                            assertEquals("b", key)
                            queries += query to options
                            AppResult.Success(ComicPage(listOf(target.toComic()), maxPage = 1))
                        },
                        onDismissRequest = { show = false },
                        onConfirm = {
                            writes += it
                            AppResult.Success(Unit)
                        },
                    )
                }
            }) { scene ->
                assertEquals("Original work", scene.inputText())
                // The title is already filled in, so the sheet opens with results.
                scene.await { scene.hasText("Related work") }
                assertEquals(listOf("Original work" to listOf("latest")), queries)
                assertTrue(writes.isEmpty())
                scene.tap("Related work")
                scene.await { scene.hasText("Confirm link") }
                assertTrue(scene.hasText("Original work"))
                assertTrue(scene.hasText("Related work"))
                assertTrue(scene.hasText("Source A · a"))
                assertTrue(scene.hasText("Source B · b"))
                assertTrue(writes.isEmpty())
                scene.tap("Cancel")
                scene.await { scene.hasText("Search") }
                scene.tap("Close")
                assertFalse(show)
                assertTrue(writes.isEmpty())
                show = true
                scene.await { scene.hasText("Search") }
                scene.input("Edited query")
                scene.tap("Search")
                scene.await { scene.hasText("Related work") }
                scene.tap("Related work")
                scene.tap("Confirm link")
                scene.await { !show }
                assertEquals(listOf(target), writes)
                assertEquals("Edited query", queries.last().first)
            }
        }

    @Test
    fun failedSaveKeepsConfirmationAndBusyStateRejectsRepeatAndBack() =
        runBlocking {
            var attempts = 0
            var show by mutableStateOf(true)
            val gate = CompletableDeferred<Unit>()
            withRelatedScene(content = {
                if (show) {
                    SameWorkConfirmationDialog(
                        current,
                        target,
                        onDismissRequest = { show = false },
                        onConfirm = {
                            attempts++
                            if (attempts == 1) {
                                AppResult.Failure("Disk full")
                            } else {
                                gate.await()
                                AppResult.Success(Unit)
                            }
                        },
                    )
                }
            }) { scene ->
                scene.tap("Confirm link")
                val failure = "Could not save. Your confirmation is still here; try again."
                scene.await { scene.hasText(failure) }
                assertTrue(show)
                assertTrue(scene.hasText("Related work"))
                scene.capture("same-work-save-failed")
                scene.tap("Confirm link")
                scene.await { attempts == 2 }
                scene.assertDisabled("Confirm link")
                scene.assertDisabled("Cancel")
                scene.tap("Confirm link")
                scene.back()
                assertTrue(show)
                assertEquals(2, attempts)
                gate.complete(Unit)
                scene.await { !show }
            }
        }

    @Test
    fun sourceChangingAfterSelectionDisablesConfirmationAndBackNeverWrites() =
        runBlocking {
            var sources by mutableStateOf(listOf(source))
            var writes = 0
            var show by mutableStateOf(true)
            withRelatedScene(content = {
                if (show) {
                    RelatedSourcesPicker(
                        current,
                        sources,
                        emptySet(),
                        loadOptions = { AppResult.Success(emptyList()) },
                        search = { _, _, _, _, _ ->
                            val page = ComicPage(listOf(target.toComic()), maxPage = 1)
                            AppResult.Success(page)
                        },
                        onDismissRequest = { show = false },
                        onConfirm = {
                            writes++
                            AppResult.Success(Unit)
                        },
                    )
                }
            }) { scene ->
                scene.await { scene.hasText("Related work") }
                scene.tap("Related work")
                sources = listOf(source.copy(version = "2"))
                val stale =
                    "This source changed. Search again."
                scene.await { scene.hasText(stale) }
                scene.assertDisabled("Confirm link")
                scene.back()
                scene.await { scene.hasText("Search") }
                scene.back()
                scene.await { !show }
                assertEquals(0, writes)
            }
        }

    @Test
    fun longLinkListsRemainUsableAtNarrowLargeFontAndWideSizesAndUnlinkOnlySelectedPair() =
        runBlocking {
            for ((width, scale) in listOf(320 to 1f, 320 to 1.6f, 1100 to 1f)) {
                val last = "A long related comic title with source-specific editions and volumes 79"
                var links by mutableStateOf(
                    (0..79).map { index ->
                        val reference =
                            target.copy(
                                key = target.key.copy(id = "id-$index"),
                                title = if (index == 79) last else "Work $index",
                            )
                        SameWorkLink(current, reference, index.toLong())
                    },
                )
                val lastTag = "same-work-link:${links.last().id}"
                val removed = mutableListOf<String>()
                val opened = mutableListOf<ComicReference>()
                withRelatedScene(width, scale, content = {
                    RelatedLinksDialog(
                        current,
                        links,
                        emptyList(),
                        onDismissRequest = {},
                        canOpen = { false },
                        onOpen = opened::add,
                        onRemove = { id ->
                            removed += id
                            links = links.filterNot { it.id == id }
                            AppResult.Success(Unit)
                        },
                    )
                }) { scene ->
                    scene.scrollTo("same-work-links", 79)
                    scene.await { scene.hasText(last) }
                    scene.scrollBy("same-work-links", 100_000f)
                    scene.visible("Close")
                    scene.assertDisabled(last, lastTag)
                    scene.capture("same-work-list-$width-$scale")
                    scene.tap("Unlink", lastTag)
                    scene.await { scene.hasText("Unlink these works?") }
                    scene.frames(60)
                    assertTrue(removed.isEmpty())
                    scene.visible("Cancel")
                    scene.visible("Unlink")
                    scene.capture("same-work-unlink-$width-$scale")
                    scene.tap("Cancel")
                    assertEquals(80, links.size)
                    scene.scrollTo("same-work-links", 79)
                    scene.scrollBy("same-work-links", 100_000f)
                    scene.tap("Unlink", lastTag)
                    scene.tap("Unlink")
                    scene.await { removed.size == 1 }
                    assertEquals(79, links.size)
                    assertTrue(links.none { it.second.title == last })
                    assertTrue(opened.isEmpty())
                }
            }
        }

    @Test
    fun routeUsesOriginalIdentityAndLocalFallbackWithoutCreatingProgress() {
        val local =
            LocalComic(
                target.key.id,
                target.title,
                "",
                emptyList(),
                "/local",
                JsonObject(emptyMap()),
                "",
                0,
                emptyList(),
                0,
                target.key.sourceKey,
            )
        val onlineRoute = relatedWorkRoute(target, listOf(source), listOf(local))
        assertEquals(AppRoute.Details(target.toComic()), onlineRoute)
        val fallback = relatedWorkRoute(target, listOf(source.copy(enabled = false)), listOf(local))
        assertEquals(AppRoute.LocalDetails(local), fallback)
        assertNull(relatedWorkRoute(target, emptyList(), emptyList()))
    }

    @Test
    fun onlineAndLocalSectionsOpenOriginalTargetWithoutChangingHistory() =
        runBlocking {
            withSourceFixture { container ->
                val onlineTarget = target.copy(key = target.key.copy(sourceKey = "source_fixture"))
                val local =
                    LocalComic(
                        current.key.id,
                        current.title,
                        "",
                        emptyList(),
                        "/unavailable-local-directory",
                        JsonObject(emptyMap()),
                        "",
                        0,
                        emptyList(),
                        0,
                        current.key.sourceKey,
                    )
                listOf(current, onlineTarget).forEachIndexed { index, reference ->
                    container.database.history.put(
                        HistoryItem(
                            reference.key.id,
                            reference.key.sourceKey,
                            reference.title,
                            "",
                            updatedAt = index.toLong(),
                            chapterId = "chapter-$index",
                            pageIndex = index + 9,
                        ),
                    )
                }
                val before = container.database.history.allNow()
                val linked = container.sameWorkRepository.addConfirmed(current, onlineTarget)
                assertIs<AppResult.Success<Unit>>(linked)
                for (localDetails in listOf(false, true)) {
                    val routes = mutableListOf<AppRoute>()
                    withSourceScene(container, content = {
                        if (localDetails) {
                            LocalDetailsPage(
                                container,
                                local,
                                onBack = {},
                                navigate = routes::add,
                                openReader = { _, _ -> },
                            )
                        } else {
                            RelatedSourcesSection(container, current, routes::add)
                        }
                    }) { scene ->
                        if (localDetails) {
                            scene.await { scene.hasText("Also on") }
                            scene.click("More", icon = true)
                        }
                        scene.await { scene.hasText("Other sources") }
                        scene.click("Other sources")
                        scene.await { scene.hasText("Related work") }
                        scene.click("Related work")
                        scene.await { routes.size == 1 && !scene.hasText("Related work") }
                        val expectedRoute = AppRoute.Details(onlineTarget.toComic())
                        assertEquals(listOf<AppRoute>(expectedRoute), routes)
                        assertEquals(before, container.database.history.allNow())
                    }
                }
            }
        }

    @Test
    fun linksAppearBesideTheMetadataOnlyOnceTheyExist() =
        runBlocking {
            withSourceFixture { container ->
                val onlineTarget = target.copy(key = target.key.copy(sourceKey = "source_fixture"))
                val local =
                    LocalComic(
                        current.key.id,
                        current.title,
                        "",
                        emptyList(),
                        "/unavailable-local-directory",
                        JsonObject(emptyMap()),
                        "",
                        0,
                        emptyList(),
                        0,
                        current.key.sourceKey,
                    )
                val routes = mutableListOf<AppRoute>()
                withSourceScene(container, content = {
                    LocalDetailsPage(container, local, onBack = {}, navigate = routes::add, openReader = { _, _ -> })
                }) { scene ->
                    scene.await { scene.hasText(current.title) }
                    assertFalse(scene.hasText("Also on"))
                    assertFalse(scene.hasText("Other sources"), "Finding other sources belongs in the menu")
                    assertIs<AppResult.Success<Unit>>(container.sameWorkRepository.addConfirmed(current, onlineTarget))
                    scene.await { scene.hasText("Also on") }
                    scene.click("星河漫画")
                    assertEquals(listOf<AppRoute>(AppRoute.Details(onlineTarget.toComic())), routes)
                }
            }
        }

    @Test
    fun failedOnlineDetailsStillAllowUnlinkWithoutChangingOriginalHistory() =
        runBlocking {
            withSourceFixture { container ->
                val original = current.copy(key = ComicKey("missing-details", "source_fixture"))
                container.database.history.put(
                    HistoryItem(
                        original.key.id,
                        original.key.sourceKey,
                        original.title,
                        "",
                        updatedAt = 7,
                        chapterId = "original-chapter",
                        pageIndex = 19,
                    ),
                )
                container.database.history.put(
                    HistoryItem(
                        target.key.id,
                        target.key.sourceKey,
                        target.title,
                        "",
                        updatedAt = 8,
                        chapterId = "other-chapter",
                        pageIndex = 4,
                    ),
                )
                val before = container.database.history.allNow()
                val linked = container.sameWorkRepository.addConfirmed(original, target)
                assertIs<AppResult.Success<Unit>>(linked)
                withSourceScene(
                    container,
                    content = { ComicDetailsPage(container, original.toComic(), {}, {}) },
                ) { scene ->
                    scene.await { scene.hasText("Other sources") }
                    scene.click("Other sources")
                    scene.await { scene.hasText("Related work") }
                    assertTrue(scene.hasText("Source unavailable. The confirmed link is kept."))
                    scene.click("Unlink")
                    scene.await { scene.hasText("Unlink these works?") }
                    scene.click("Unlink")
                    scene.await {
                        container.settingsStore.settings.value.sameWorkLinks
                            .isEmpty()
                    }
                }
                assertEquals(before, container.database.history.allNow())
            }
        }
}

private suspend fun withRelatedScene(
    width: Int = 390,
    scale: Float = 1f,
    content: @Composable () -> Unit,
    block: suspend (RelatedTestScene) -> Unit,
) = withContext(Dispatchers.Swing) {
    val originalLocale = Locale.getDefault()
    Locale.setDefault(Locale.US)
    val owner =
        object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }
    val input = DirectNavigationEventInput().also { owner.navigationEventDispatcher.addInput(it) }
    val job = SupervisorJob()
    val scene =
        ImageComposeScene(
            width,
            640,
            Density(1f, scale),
            coroutineContext = Dispatchers.Swing + job,
        ) {
            CompositionLocalProvider(
                LocalResourceLocale provides "en_US",
                LocalVisualEffectsEnabled provides false,
                LocalNavigationEventDispatcherOwner provides owner,
            ) {
                MiuixTheme(controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light)) {
                    AppUiHost(content = content)
                }
            }
        }
    try {
        val helper = RelatedTestScene(scene, input, width)
        helper.frames(50)
        block(helper)
    } finally {
        withContext(NonCancellable) {
            scene.close()
            job.cancelAndJoin()
            owner.navigationEventDispatcher.dispose()
            Locale.setDefault(originalLocale)
        }
    }
}

private class RelatedTestScene(
    private val scene: ImageComposeScene,
    private val input: DirectNavigationEventInput,
    private val width: Int,
) {
    private var time = 0L

    suspend fun frames(count: Int = 20) {
        repeat(count) {
            time += 16_666_667
            scene.render(time).close()
            yield()
        }
    }

    private fun nodes() =
        scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.relatedNodes() }

    fun hasText(text: String) = nodes().any { it.relatedHasText(text) }

    fun action(text: String, withinTag: String? = null): SemanticsNode {
        val candidates =
            if (withinTag == null) {
                nodes()
            } else {
                val root =
                    nodes().single {
                        it.config.getOrNull(SemanticsProperties.TestTag) == withinTag
                    }
                root.relatedNodes()
            }
        return assertNotNull(
            candidates
                .filter { node ->
                    node.config.getOrNull(SemanticsActions.OnClick)?.action != null &&
                        node.relatedNodes().any { it.relatedHasText(text) }
                }.filter { it.boundsInRoot.height > 0 && it.boundsInRoot.width > 0 }
                .minByOrNull { it.boundsInRoot.width * it.boundsInRoot.height },
            "Missing action: $text",
        )
    }

    fun assertDisabled(text: String, withinTag: String? = null) {
        assertTrue(action(text, withinTag).config.contains(SemanticsProperties.Disabled))
    }

    fun visible(text: String) {
        val node = action(text)
        val bounds = node.boundsInRoot
        assertTrue(bounds.left >= -1 && bounds.right <= width + 1)
        assertTrue(bounds.top >= -1 && bounds.bottom <= 641)
        assertTrue(abs(bounds.width - node.size.width) <= 1)
        assertTrue(abs(bounds.height - node.size.height) <= 1)
    }

    suspend fun tap(text: String, withinTag: String? = null) {
        val position = action(text, withinTag).boundsInRoot.center
        scene.sendPointerEvent(
            PointerEventType.Press,
            position,
            timeMillis = time / 1_000_000,
            type = PointerType.Touch,
        )
        scene.sendPointerEvent(
            PointerEventType.Release,
            position,
            timeMillis = time / 1_000_000 + 1,
            type = PointerType.Touch,
        )
        frames()
    }

    fun inputText(): String {
        val input = nodes().single { it.config.getOrNull(SemanticsActions.SetText) != null }
        return input.config[SemanticsProperties.EditableText].text
    }

    suspend fun input(value: String) {
        val node = nodes().single { it.config.getOrNull(SemanticsActions.SetText) != null }
        val setText = assertNotNull(node.config.getOrNull(SemanticsActions.SetText)?.action)
        assertTrue(setText(AnnotatedString(value)))
        frames()
    }

    suspend fun back() {
        input.backStarted(NavigationEvent(progress = 0f))
        input.backCompleted()
        frames(40)
    }

    suspend fun scrollTo(tag: String, index: Int) {
        val list =
            assertNotNull(
                nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag },
            )
        val scroll =
            assertNotNull(
                list.relatedNodes().firstNotNullOfOrNull {
                    it.config.getOrNull(SemanticsActions.ScrollToIndex)?.action
                },
            )
        assertTrue(scroll(index))
        frames(40)
    }

    suspend fun scrollBy(tag: String, amount: Float) {
        val list =
            assertNotNull(
                nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag },
            )
        val scroll =
            assertNotNull(
                list.relatedNodes().firstNotNullOfOrNull {
                    it.config.getOrNull(SemanticsActions.ScrollBy)?.action
                },
            )
        assertTrue(scroll(0f, amount))
        frames(40)
    }

    suspend fun await(condition: () -> Boolean) =
        withTimeout(10_000) {
            while (!condition()) {
                frames(4)
                delay(5)
            }
        }

    suspend fun capture(name: String) {
        val directory = System.getenv("VENERA_SOURCE_UI_SCREENSHOTS")?.let(Path::of) ?: return
        Files.createDirectories(directory)
        frames(10)
        scene.render(++time).use { image ->
            assertNotNull(image.encodeToData(EncodedImageFormat.PNG)).use {
                Files.write(directory.resolve("$name.png"), it.bytes)
            }
        }
    }
}

private fun SemanticsNode.relatedNodes(): List<SemanticsNode> =
    listOf(this) + children.flatMap { it.relatedNodes() }

private fun SemanticsNode.relatedHasText(text: String): Boolean =
    config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true ||
        config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true
