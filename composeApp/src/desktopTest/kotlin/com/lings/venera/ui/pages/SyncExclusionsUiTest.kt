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
import com.lings.venera.settings.SyncExclusionCategory
import com.lings.venera.settings.SyncExclusions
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

class SyncExclusionsUiTest {
    @Test
    fun categorySelectionAndFixedActionsWorkAtNarrowWideAndLargeFontSizes() =
        runBlocking {
            val viewports =
                listOf(
                    SyncViewport(320, 640, 1f),
                    SyncViewport(1100, 800, 1f),
                    SyncViewport(320, 640, 1.6f),
                )
            for (viewport in viewports) {
                val saved = mutableListOf<String>()
                var show by mutableStateOf(true)
                withExclusionsScene(viewport, content = {
                    if (show) SyncExclusionsDialog("futureOption", { show = false }, { saved += it })
                }) { scene ->
                    scene.assertActionVisible("Save")
                    scene.assertActionVisible("Cancel")
                    scene.scrollToBottom()
                    scene.tap("Search history", Role.Switch)
                    scene.capture("selected-${viewport.width}-${viewport.scale}")
                    scene.tap("Save")
                    assertEquals(1, saved.size)
                    assertEquals(setOf("futureOption", "searchHistory"), SyncExclusions.parse(saved.single()))
                    assertFalse(show)
                }
            }
        }

    @Test
    fun cancelAndBackDiscardTheDraftAndReopeningUsesPersistedChoices() =
        runBlocking {
            val saved = mutableListOf<String>()
            var show by mutableStateOf(true)
            withExclusionsScene(content = {
                if (show) SyncExclusionsDialog("futureOption", { show = false }, { saved += it })
            }) { scene ->
                scene.scrollToBottom()
                scene.tap("Search history", Role.Switch)
                scene.tap("Cancel")
                assertFalse(show)
                assertTrue(saved.isEmpty())
                show = true
                scene.frames(60)
                scene.scrollToBottom()
                scene.tap("Save")
                assertEquals(listOf("futureOption"), saved)
                show = true
                scene.frames(60)
                scene.scrollToBottom()
                scene.tap("Search history", Role.Switch)
                scene.input.backStarted(NavigationEvent(progress = 0f))
                scene.input.backProgressed(NavigationEvent(progress = 0.5f))
                scene.input.backCancelled()
                scene.frames(30)
                assertTrue(show)
                scene.input.backStarted(NavigationEvent(progress = 0f))
                scene.input.backCompleted()
                scene.frames(60)
                assertFalse(show)
                assertEquals(1, saved.size)
            }
        }

    @Test
    fun failedSaveKeepsDraftAndCanRetryWithoutLosingUnknownExclusions() =
        runBlocking {
            var attempts = 0
            var saved: String? = null
            var show by mutableStateOf(true)
            withExclusionsScene(content = {
                if (show) {
                    SyncExclusionsDialog("futureOption,readerMode", { show = false }, onSave = { value ->
                        attempts++
                        if (attempts == 1) error("Simulated disk failure")
                        saved = value
                    })
                }
            }) { scene ->
                scene.scrollToBottom()
                scene.tap("Search history", Role.Switch)
                scene.tap("Save")
                assertTrue(show)
                assertEquals(null, saved)
                val failureText = "Could not save these choices. Your previous settings are unchanged. Try again."
                assertTrue(scene.hasText(failureText))
                scene.capture("save-error")
                scene.tap("Save")
                assertEquals(2, attempts)
                assertFalse(show)
                assertEquals(
                    setOf("futureOption", "readerMode", "searchHistory"),
                    SyncExclusions.parse(assertNotNull(saved)),
                )
            }
        }

    @Test
    fun savingDisablesRepeatAndDismissActionsUntilCommitCompletes() =
        runBlocking {
            val gate = CompletableDeferred<Unit>()
            var attempts = 0
            var show by mutableStateOf(true)
            withExclusionsScene(content = {
                if (show) {
                    SyncExclusionsDialog("", { show = false }, onSave = {
                        attempts++
                        gate.await()
                    })
                }
            }) { scene ->
                scene.tap("Save")
                assertEquals(1, attempts)
                assertTrue(scene.action("Save").config.contains(SemanticsProperties.Disabled))
                assertTrue(scene.action("Cancel").config.contains(SemanticsProperties.Disabled))
                scene.input.backStarted(NavigationEvent(progress = 0f))
                scene.input.backCompleted()
                scene.frames(10)
                assertTrue(show)
                gate.complete(Unit)
                scene.frames(30)
                assertFalse(show)
                assertEquals(1, attempts)
            }
        }

    @Test
    fun restoreBecomingPendingWhileEditingBlocksSaveAndStillAllowsCancel() =
        runBlocking {
            var unavailable by mutableStateOf<String?>(null)
            var show by mutableStateOf(true)
            var saves = 0
            withExclusionsScene(content = {
                if (show) {
                    SyncExclusionsDialog(
                        "",
                        { show = false },
                        { saves++ },
                        unavailableReason = unavailable,
                    )
                }
            }) { scene ->
                scene.scrollToBottom()
                scene.tap("Search history", Role.Switch)
                unavailable = "Restart the app to finish the pending restore before changing sync exclusions."
                scene.frames(30)
                assertTrue(scene.hasText(assertNotNull(unavailable)))
                assertTrue(scene.action("Save").config.contains(SemanticsProperties.Disabled))
                assertNotNull(
                    scene
                        .action("Save")
                        .config
                        .getOrNull(SemanticsActions.OnClick)
                        ?.action,
                ).invoke()
                scene.frames(10)
                assertEquals(0, saves)
                scene.tap("Cancel")
                assertFalse(show)
            }
        }

    @Test
    fun existingPartialCategoryCanBeSelectedThenClearedWithoutAffectingUnknownFields() =
        runBlocking {
            var saved: String? = null
            withExclusionsScene(content = {
                SyncExclusionsDialog("theme_mode,futureOption", {}, { saved = it })
            }) { scene ->
                assertTrue(
                    scene.nodes().any { node -> node.syncText().any { it.contains("already excluded") } },
                )
                scene.scrollToTop()
                scene.click("Appearance", Role.Switch)
                scene.click("Appearance", Role.Switch)
                scene.tap("Save")
                assertEquals("futureOption", saved)
                assertFalse(SyncExclusions.isSelected(assertNotNull(saved), SyncExclusionCategory.Appearance))
            }
        }
}

private data class SyncViewport(
    val width: Int,
    val height: Int,
    val scale: Float,
)

private suspend fun withExclusionsScene(
    viewport: SyncViewport = SyncViewport(390, 800, 1f),
    content: @Composable () -> Unit,
    block: suspend (SyncDialogScene) -> Unit,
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
        val testScene = SyncDialogScene(scene, input, viewport)
        testScene.frames(90)
        block(testScene)
    } finally {
        scene.close()
        owner.navigationEventDispatcher.dispose()
        Locale.setDefault(oldLocale)
    }
}

private class SyncDialogScene(
    private val scene: ImageComposeScene,
    val input: DirectNavigationEventInput,
    private val viewport: SyncViewport,
) {
    private var time = 0L

    suspend fun frames(count: Int) {
        repeat(count) {
            time += 16_666_667
            scene.render(time).close()
            yield()
        }
    }

    fun nodes(): List<SemanticsNode> = scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.syncDescendants() }

    fun hasText(text: String): Boolean = nodes().any { text in it.syncText() }

    fun action(text: String, role: Role = Role.Button): SemanticsNode =
        assertNotNull(
            nodes()
                .filter { node ->
                    node.config.getOrNull(SemanticsProperties.Role) == role &&
                        node.config.getOrNull(SemanticsActions.OnClick)?.action != null &&
                        node.syncDescendants().any { text in it.syncText() }
                }.minByOrNull { it.boundsInRoot.width * it.boundsInRoot.height },
            "No $role action '$text'",
        )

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
        assertNotNull(scrollable.config.getOrNull(SemanticsActions.ScrollBy)?.action).invoke(0f, amount)
        frames(60)
    }

    fun capture(name: String) {
        System.getenv("VENERA_TEST_SCREENSHOT_DIR")?.let { directory ->
            val path = Path.of(directory)
            require(path.isAbsolute)
            Files.createDirectories(path)
            scene.render(time + 1).use { image ->
                assertNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { png ->
                    Files.write(path.resolve("sync-exclusions-$name.png"), png.bytes)
                }
            }
        }
    }
}

private fun SemanticsNode.syncText(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

private fun SemanticsNode.syncDescendants(): List<SemanticsNode> =
    buildList {
        add(this@syncDescendants)
        children.forEach { addAll(it.syncDescendants()) }
    }
