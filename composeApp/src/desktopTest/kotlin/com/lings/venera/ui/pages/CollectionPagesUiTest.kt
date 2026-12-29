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
import com.lings.venera.model.CollectionMember
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicCollection
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicPage
import com.lings.venera.model.ComicReference
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.LocalComic
import com.lings.venera.model.OptionGroup
import com.lings.venera.model.SameWorkLink
import com.lings.venera.model.newCollectionMember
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

class CollectionPagesUiTest {
    private val first = newCollectionMember(ComicReference(ComicKey("a", "source-a"), "First original work", ""))
    private val second = newCollectionMember(ComicReference(ComicKey("b", "source-b"), "Second original work", ""))
    private val collection =
        ComicCollection("00000000-0000-0000-0000-000000000001", "Collection draft", listOf(first, second), 1)

    @Test
    fun createCancelFailureRetryAndBusyAreRealDialogInteractions() =
        runBlocking {
            var show by mutableStateOf(true)
            var attempts = 0
            val gate = CompletableDeferred<Unit>()
            val saved = mutableListOf<String>()
            withCollectionScene(width = 320, scale = 1.6f, content = {
                if (show) {
                    CollectionNameDialog({ show = false }) { name ->
                        attempts++
                        if (attempts == 1) {
                            AppResult.Failure("Disk full")
                        } else {
                            gate.await()
                            saved += name
                            AppResult.Success(Unit)
                        }
                    }
                }
            }) { scene ->
                scene.input("Draft that survives a failed save")
                scene.tap("Create collection")
                scene.await { scene.hasText("Could not save. Your draft is still here; try again.") }
                assertEquals("Draft that survives a failed save", scene.inputText())
                scene.tap("Create collection")
                scene.await { attempts == 2 }
                scene.assertDisabled("Create collection")
                scene.assertDisabled("Cancel")
                scene.back()
                assertTrue(show)
                gate.complete(Unit)
                scene.await { !show }
                assertEquals(listOf("Draft that survives a failed save"), saved)
                show = true
                scene.await { scene.hasText("Cancel") }
                scene.input("Never save me")
                scene.back()
                assertFalse(show)
                assertEquals(2, attempts)
            }
        }

    @Test
    fun editorPreservesMemberIdentityReordersLabelsAndSavesOnlyOnSave() =
        runBlocking {
            var saved: List<CollectionMember>? = null
            var savedName = ""
            var back = 0
            withCollectionScene(width = 900, content = {
                CollectionEditor(collection, { back++ }, { name, members, revision ->
                    assertEquals(collection.revision, revision)
                    savedName = name
                    saved = members
                    AppResult.Success(Unit)
                }, { AppResult.Success(Unit) }, { _, _, _ -> })
            }) { scene ->
                scene.input("Edited title", "collection-name")
                scene.scrollTo("collection-editor", 1)
                scene.input("Volume one", "collection-label:${first.id}")
                assertNull(saved)
                scene.tap("Move down")
                scene.scrollTo("collection-editor", 0)
                scene.tap("Save")
                scene.await { back == 1 }
                assertEquals("Edited title", savedName)
                assertEquals(listOf(second.id, first.id), saved!!.map { it.id })
                assertEquals("Volume one", saved!!.last().label)
                assertEquals(first.reference.key, saved!!.last().reference.key)
            }
        }

    @Test
    fun editorCancelAndDeleteConfirmationDoNotLeakDraftWrites() =
        runBlocking {
            var saves = 0
            var deletes = 0
            var back = 0
            withCollectionScene(content = {
                CollectionEditor(collection.copy(members = emptyList()), { back++ }, { _, _, _ ->
                    saves++
                    AppResult.Success(Unit)
                }, {
                    deletes++
                    AppResult.Success(Unit)
                }, { _, _, _ -> })
            }) { scene ->
                scene.input("Unsaved rename", "collection-name")
                scene.tap("Delete collection")
                scene.tap("Cancel")
                assertEquals(0, deletes)
                assertEquals(0, saves)
                scene.tap("Delete collection")
                scene.tap("Delete")
                scene.await { deletes == 1 }
                assertEquals(1, back)
                assertEquals(0, saves)
            }
        }

    @Test
    fun editorBackDiscardsDraftWithoutSaving() =
        runBlocking {
            var show by mutableStateOf(true)
            var saves = 0
            withCollectionScene(content = {
                if (show) {
                    CollectionEditor(
                        collection = collection,
                        onBack = { show = false },
                        onSave = { _, _, _ ->
                            saves++
                            AppResult.Success(Unit)
                        },
                        onDelete = { AppResult.Success(Unit) },
                        memberPicker = { _, _, _ -> },
                    )
                }
            }) { scene ->
                scene.input("Never commit this rename", "collection-name")
                scene.back()
                assertFalse(show)
                assertEquals(0, saves)
            }
        }

    @Test
    fun longEditorAtNarrowLargeFontKeepsBottomDeleteAndSaveReachable() =
        runBlocking {
            val many =
                (0..59).map { index ->
                    val key = ComicKey("id$index", "source")
                    val title = "Long member title $index that wraps on narrow screens"
                    newCollectionMember(ComicReference(key, title, ""))
                }
            withCollectionScene(width = 320, scale = 1.6f, content = {
                CollectionEditor(
                    collection = collection.copy(members = many),
                    onBack = {},
                    onSave = { _, _, _ -> AppResult.Success(Unit) },
                    onDelete = { AppResult.Success(Unit) },
                    memberPicker = { _, _, _ -> },
                )
            }) { scene ->
                scene.visible("Save")
                scene.scrollTo("collection-editor", 1)
                scene.visible("Move up")
                scene.visible("Move down")
                scene.capture("collection-member-narrow-large-font")
                scene.scrollTo("collection-editor", many.size + 1)
                scene.visible("Delete collection")
                scene.capture("collection-editor-narrow-large-font")
                scene.tap("Delete collection")
                scene.visible("Cancel")
                scene.visible("Delete")
                scene.capture("collection-delete-narrow-large-font")
                scene.back()
            }
        }
}

private suspend fun withCollectionScene(
    width: Int = 390,
    scale: Float = 1f,
    content: @Composable () -> Unit,
    block: suspend (CollectionTestScene) -> Unit,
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
        val helper = CollectionTestScene(scene, input, width)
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

private class CollectionTestScene(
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
        scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.collectionNodes() }

    fun hasText(text: String) = nodes().any { it.collectionHasText(text) }

    fun action(text: String, withinTag: String? = null): SemanticsNode {
        val candidates =
            if (withinTag == null) {
                nodes()
            } else {
                val root =
                    nodes().single {
                        it.config.getOrNull(SemanticsProperties.TestTag) == withinTag
                    }
                root.collectionNodes()
            }
        return assertNotNull(
            candidates
                .filter { node ->
                    node.config.getOrNull(SemanticsActions.OnClick)?.action != null &&
                        node.collectionNodes().any { it.collectionHasText(text) }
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

    suspend fun input(value: String, tag: String? = null) {
        val candidates =
            if (tag == null) {
                nodes()
            } else {
                val tagged = nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
                tagged.collectionNodes()
            }
        val node = candidates.single { it.config.getOrNull(SemanticsActions.SetText) != null }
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
                list.collectionNodes().firstNotNullOfOrNull {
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
                list.collectionNodes().firstNotNullOfOrNull {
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

private fun SemanticsNode.collectionNodes(): List<SemanticsNode> =
    listOf(this) + children.flatMap { it.collectionNodes() }

private fun SemanticsNode.collectionHasText(text: String): Boolean =
    config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true ||
        config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true
