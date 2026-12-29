package com.lings.venera.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.lings.venera.i18n.LocalResourceLocale
import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicChapters.ChapterGroup
import com.lings.venera.settings.ChapterOrderMode
import com.lings.venera.settings.ChapterOrderPreference
import com.lings.venera.settings.resolveChapterGroups
import com.lings.venera.settings.withGroupOrder
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.components.AppUiHost
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ChapterOrderEditorUiTest {
    private val source =
        listOf(
            ChapterGroup(
                "",
                listOf(
                    ComicChapter("ten", "Chapter 10"),
                    ComicChapter("two", "Chapter 2"),
                    ComicChapter("one", "Chapter 1"),
                ),
            ),
        )

    @Test
    fun allChaptersRemainReachableAndManualMovesSaveAtNarrowWideAndLargeFontSizes() =
        runBlocking {
            val longSource = listOf(ChapterGroup("", (1..180).map { ComicChapter("id-$it", "Chapter $it") }))
            val viewports =
                listOf(
                    ChapterViewport(320, 640, 1f),
                    ChapterViewport(1100, 800, 1f),
                    ChapterViewport(320, 640, 1.6f),
                )
            for (viewport in viewports) {
                var saved: ChapterOrderPreference? = null
                var show by mutableStateOf(true)
                withChapterOrderScene(viewport, content = {
                    if (show) {
                        ChapterOrderEditor(
                            longSource,
                            null,
                            onDismissRequest = { show = false },
                            onSave = { saved = it },
                        )
                    }
                }) { scene ->
                    scene.assertActionVisible("Save")
                    scene.assertActionVisible("Cancel")
                    scene.scrollToBottom()
                    scene.tap("Move Chapter 180 up")
                    scene.capture("last-chapter-${viewport.width}-${viewport.scale}")
                    scene.assertActionVisible("Save")
                    scene.tap("Save")
                    assertFalse(show)
                    val lastIds =
                        resolveChapterGroups(longSource, saved)
                            .single()
                            .chapters
                            .takeLast(2)
                            .map { it.id }
                    assertEquals(listOf("id-180", "id-179"), lastIds)
                }
            }
        }

    @Test
    fun naturalSortCancelBackAndReopenNeverSaveAnUnconfirmedDraft() =
        runBlocking {
            var show by mutableStateOf(true)
            val saved = mutableListOf<ChapterOrderPreference>()
            withChapterOrderScene(content = {
                if (show) {
                    ChapterOrderEditor(
                        source,
                        null,
                        onDismissRequest = { show = false },
                        onSave = { saved += it },
                    )
                }
            }) { scene ->
                scene.scrollToItem(2)
                scene.tap("Natural number order: ascending", Role.RadioButton)
                scene.tap("Cancel")
                assertFalse(show)
                assertTrue(saved.isEmpty())
                show = true
                scene.frames(60)
                scene.scrollToItem(3)
                scene.tap("Natural number order: descending", Role.RadioButton)
                scene.input.backStarted(NavigationEvent(progress = 0f))
                scene.input.backProgressed(NavigationEvent(progress = 0.5f))
                scene.input.backCancelled()
                scene.frames(30)
                assertTrue(show)
                scene.input.backStarted(NavigationEvent(progress = 0f))
                scene.input.backCompleted()
                scene.frames(60)
                assertFalse(show)
                assertTrue(saved.isEmpty())
                show = true
                scene.frames(60)
                scene.tap("Save")
                assertTrue(saved.single().groups.isEmpty())
            }
        }

    @Test
    fun failedSaveRetainsNaturalOrderAndRetryCanSucceed() =
        runBlocking {
            var attempts = 0
            var saved: ChapterOrderPreference? = null
            var show by mutableStateOf(true)
            withChapterOrderScene(content = {
                if (show) {
                    ChapterOrderEditor(source, null, onDismissRequest = { show = false }, onSave = {
                        attempts++
                        if (attempts == 1) error("Simulated write error")
                        saved = it
                    })
                }
            }) { scene ->
                scene.scrollToItem(2)
                scene.tap("Natural number order: ascending", Role.RadioButton)
                scene.tap("Save")
                assertTrue(show)
                assertEquals(null, saved)
                val failureText = "Could not save the chapter order. Your previous order is unchanged. Try again."
                assertTrue(scene.hasText(failureText))
                scene.capture("save-error")
                scene.tap("Save")
                assertFalse(show)
                assertEquals(2, attempts)
                val savedIds = resolveChapterGroups(source, saved).single().chapters.map { it.id }
                assertEquals(listOf("one", "two", "ten"), savedIds)
            }
        }

    @Test
    fun restoringSourceOrderClearsSavedOverrideAndLongDuplicateGroupLabelsStayUsable() =
        runBlocking {
            val title = "A very long chapter group title with duplicate names and narrow-screen wrapping"
            val grouped = listOf(source.single().copy(title = title), source.single().copy(title = title))
            val preference = null.withGroupOrder(grouped, 0, ChapterOrderMode.NaturalAscending)
            var saved: ChapterOrderPreference? = null
            withChapterOrderScene(ChapterViewport(320, 640, 1.6f), content = {
                ChapterOrderEditor(grouped, preference, onDismissRequest = {}, onSave = { saved = it })
            }) { scene ->
                scene.scrollToItem(1)
                assertTrue(scene.hasText("1. $title"))
                scene.assertActionVisible("Save")
                scene.capture("long-group-large-font")
                scene.scrollToItem(2)
                scene.tap("Restore source order", Role.RadioButton)
                scene.tap("Save")
                assertTrue(assertNotNull(saved).groups.isEmpty())
                assertEquals(grouped, resolveChapterGroups(grouped, saved))
            }
        }

    @Test
    fun reverseCurrentOrderUsesManualDraftAndCancelDoesNotPersistIt() =
        runBlocking {
            val members = source.single().chapters
            val reverseSource = listOf(ChapterGroup("", listOf(members[0], members[2], members[1])))
            var show by mutableStateOf(true)
            val saved = mutableListOf<ChapterOrderPreference>()
            withChapterOrderScene(content = {
                if (show) {
                    ChapterOrderEditor(
                        reverseSource,
                        null,
                        onDismissRequest = { show = false },
                        onSave = { saved += it },
                    )
                }
            }) { scene ->
                scene.scrollToItem(5)
                scene.tap("Reverse current order")
                scene.tap("Cancel")
                assertTrue(saved.isEmpty())
                show = true
                scene.frames(60)
                scene.scrollToItem(5)
                scene.tap("Reverse current order")
                scene.tap("Save")
                val ids = resolveChapterGroups(reverseSource, saved.single()).single().chapters.map { it.id }
                assertEquals(listOf("two", "one", "ten"), ids)
                assertEquals(
                    ChapterOrderMode.Manual.storageValue,
                    saved
                        .single()
                        .groups.values
                        .single()
                        .mode,
                )
            }
        }

    @Test
    fun saveDisablesRepeatedClicksAndBackUntilDurableWriteCompletes() =
        runBlocking {
            val gate = CompletableDeferred<Unit>()
            var saves = 0
            var show by mutableStateOf(true)
            withChapterOrderScene(content = {
                if (show) {
                    ChapterOrderEditor(source, null, onDismissRequest = { show = false }, onSave = {
                        saves++
                        gate.await()
                    })
                }
            }) { scene ->
                scene.tap("Save")
                assertEquals(1, saves)
                assertTrue(scene.isDisabled("Save"))
                assertTrue(scene.isDisabled("Cancel"))
                scene.input.backStarted(NavigationEvent(progress = 0f))
                scene.input.backCompleted()
                scene.frames(30)
                assertTrue(show)
                gate.complete(Unit)
                scene.frames(60)
                assertFalse(show)
                assertEquals(1, saves)
            }
        }
}

private data class ChapterViewport(
    val width: Int,
    val height: Int,
    val scale: Float,
)

private suspend fun withChapterOrderScene(
    viewport: ChapterViewport = ChapterViewport(390, 800, 1f),
    content: @Composable () -> Unit,
    block: suspend (ChapterOrderScene) -> Unit,
) = withContext(Dispatchers.Swing) {
    val oldLocale = Locale.getDefault()
    Locale.setDefault(Locale.US)
    val owner =
        object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }
    val input = DirectNavigationEventInput().also { owner.navigationEventDispatcher.addInput(it) }
    val scene =
        ImageComposeScene(
            viewport.width,
            viewport.height,
            Density(1f, viewport.scale),
            coroutineContext = Dispatchers.Swing,
        ) {
            CompositionLocalProvider(
                LocalResourceLocale provides "en_US",
                LocalNavigationEventDispatcherOwner provides owner,
                LocalVisualEffectsEnabled provides false,
            ) {
                MiuixTheme(controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light)) {
                    AppUiHost(content = content)
                }
            }
        }
    try {
        val testScene = ChapterOrderScene(scene, input, viewport)
        testScene.frames(90)
        block(testScene)
    } finally {
        scene.close()
        owner.navigationEventDispatcher.dispose()
        Locale.setDefault(oldLocale)
    }
}

private class ChapterOrderScene(
    private val scene: ImageComposeScene,
    val input: DirectNavigationEventInput,
    private val viewport: ChapterViewport,
) {
    private var time = 0L

    suspend fun frames(count: Int) {
        repeat(count) {
            time += 16_666_667
            scene.render(time).close()
            yield()
        }
    }

    fun nodes(): List<SemanticsNode> =
        scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.chapterDescendants() }

    fun hasText(text: String): Boolean = nodes().any { text in it.chapterText() }

    fun action(text: String, role: Role = Role.Button): SemanticsNode =
        assertNotNull(
            nodes()
                .filter { node ->
                    node.config.getOrNull(SemanticsProperties.Role) == role &&
                        node.config.getOrNull(SemanticsActions.OnClick)?.action != null &&
                        node.chapterDescendants().any { text in it.chapterText() }
                }.minByOrNull { it.boundsInRoot.width * it.boundsInRoot.height },
            "No $role action '$text'",
        )

    /** A disabled icon button exposes no click action, only its role and disabled state. */
    fun isDisabled(text: String): Boolean =
        nodes().any { node ->
            node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                node.config.contains(SemanticsProperties.Disabled) &&
                node.chapterDescendants().any { text in it.chapterText() }
        }

    fun assertActionVisible(text: String) {
        val node = action(text)
        val bounds = node.boundsInRoot
        assertTrue(bounds.width > 0 && bounds.height > 0)
        assertTrue(bounds.left >= -1 && bounds.right <= viewport.width + 1)
        assertTrue(bounds.top >= -1 && bounds.bottom <= viewport.height + 1)
        assertTrue(abs(bounds.width - node.size.width) <= 1 && abs(bounds.height - node.size.height) <= 1)
    }

    suspend fun tap(text: String, role: Role = Role.Button) {
        val node = action(text, role)
        val position = node.boundsInRoot.center
        assertTrue(position.x >= 0 && position.x <= viewport.width && position.y >= 0 && position.y <= viewport.height)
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
        frames(30)
    }

    suspend fun click(text: String, role: Role) {
        assertTrue(assertNotNull(action(text, role).config.getOrNull(SemanticsActions.OnClick)?.action).invoke())
        frames(30)
    }

    suspend fun scrollToItem(index: Int) {
        val editorList =
            assertNotNull(
                nodes().firstOrNull { node ->
                    node.config.getOrNull(SemanticsProperties.TestTag) == "chapter-order-list"
                },
            )
        val scrollNode =
            assertNotNull(
                editorList.chapterDescendants().firstOrNull { node ->
                    node.config.getOrNull(SemanticsActions.ScrollToIndex)?.action != null
                },
            )
        val scroll = assertNotNull(scrollNode.config.getOrNull(SemanticsActions.ScrollToIndex)?.action)
        assertTrue(scroll(index))
        frames(60)
    }

    suspend fun scrollToBottom() = scroll(100_000f)

    suspend fun scrollToTop() = scroll(-100_000f)

    private suspend fun scroll(amount: Float) {
        val scrollable =
            assertNotNull(
                nodes().firstOrNull { node ->
                    node.config
                        .getOrNull(SemanticsProperties.VerticalScrollAxisRange)
                        ?.maxValue()
                        ?.let { it > 0 } == true &&
                        node.config.getOrNull(SemanticsActions.ScrollBy)?.action != null
                },
            )
        val scroll = assertNotNull(scrollable.config.getOrNull(SemanticsActions.ScrollBy)?.action)
        assertTrue(scroll(0f, amount))
        frames(60)
    }

    fun capture(name: String) {
        System.getenv("VENERA_TEST_SCREENSHOT_DIR")?.let { directory ->
            val path = Path.of(directory)
            require(path.isAbsolute)
            Files.createDirectories(path)
            scene.render(time + 1).use { image ->
                assertNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { png ->
                    Files.write(path.resolve("chapter-order-$name.png"), png.bytes)
                }
            }
        }
    }
}

private fun SemanticsNode.chapterText(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
        config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

private fun SemanticsNode.chapterDescendants(): List<SemanticsNode> =
    buildList {
        add(this@chapterDescendants)
        children.forEach { addAll(it.chapterDescendants()) }
    }
