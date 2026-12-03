package com.lings.venera.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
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
import com.lings.venera.data.FollowUpdateScope
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.confirm
import com.lings.venera.generated.resources.disable
import com.lings.venera.generated.resources.follow_scope_all_folders
import com.lings.venera.generated.resources.follow_scope_empty_selection
import com.lings.venera.generated.resources.follow_scope_interval
import com.lings.venera.generated.resources.follow_scope_interval_hours
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.components.AppUiHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.jetbrains.compose.resources.getString
import org.jetbrains.skia.EncodedImageFormat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FollowUpdateScopeUiTest {
    @Test
    fun wideDialogSelectsMultipleFoldersAndIntervalBeforeConfirming() =
        runBlocking {
            var result: Pair<FollowUpdateScope, Int>? = null
            withScopeScene(1024, 820, 1F, {
                FollowUpdateScopeDialog(
                    true,
                    listOf("Favorites A", "Favorites B"),
                    FollowUpdateScope(folderNames = setOf("Favorites A")),
                    24,
                    false,
                    null,
                    {},
                    { scope, hours -> result = scope to hours },
                    {},
                )
            }) { scene ->
                scene.click("Favorites B")
                scene.click(getString(Res.string.follow_scope_interval))
                scene.click(getString(Res.string.follow_scope_interval_hours, 6))
                scene.capture("follow-scope-wide-multiple")
                scene.click(getString(Res.string.confirm))
                assertEquals(FollowUpdateScope(folderNames = setOf("Favorites A", "Favorites B")) to 6, result)
            }
        }

    @Test
    fun narrowLargeFontDialogSupportsAllFoldersWithReachableButtons() =
        runBlocking {
            var result: Pair<FollowUpdateScope, Int>? = null
            withScopeScene(320, 760, 1.6F, {
                FollowUpdateScopeDialog(
                    true,
                    listOf("A favorite folder with a very long descriptive title", "Favorites B"),
                    FollowUpdateScope(folderNames = setOf("Favorites B")),
                    24,
                    false,
                    null,
                    {},
                    { scope, hours -> result = scope to hours },
                    {},
                )
            }) { scene ->
                val all = getString(Res.string.follow_scope_all_folders)
                scene.capture("follow-scope-narrow-large-font")
                scene.assertActionFits(getString(Res.string.cancel))
                scene.assertActionFits(getString(Res.string.confirm))
                scene.click(all)
                scene.assertTextHeight(getString(Res.string.follow_scope_interval), 120F)
                scene.capture("follow-scope-all-large-font")
                assertFalse(scene.hasText("Favorites B"))
                scene.click(getString(Res.string.confirm))
                assertTrue(assertNotNull(result).first.allFolders)
                assertEquals(24, result?.second)
            }
        }

    @Test
    fun cancellingEditsAndReopeningPreservesSavedSelection() =
        runBlocking {
            var show by mutableStateOf(true)
            var result: FollowUpdateScope? = null
            val saved = FollowUpdateScope(folderNames = setOf("Favorites A"))
            withScopeScene(400, 800, 1F, {
                FollowUpdateScopeDialog(
                    show,
                    listOf("Favorites A", "Favorites B"),
                    saved,
                    24,
                    false,
                    null,
                    { show = false },
                    { scope, _ -> result = scope },
                    {},
                )
            }) { scene ->
                scene.click("Favorites B")
                scene.click(getString(Res.string.cancel))
                assertFalse(show)
                assertEquals(null, result)
                show = true
                scene.advance()
                scene.click(getString(Res.string.confirm))
                assertEquals(saved, result)
            }
        }

    @Test
    fun predictiveBackCancellationKeepsEditorAndCompletedBackDiscardsChanges() =
        runBlocking {
            var show by mutableStateOf(true)
            var confirmations = 0
            withScopeScene(400, 800, 1F, {
                FollowUpdateScopeDialog(
                    show,
                    listOf("Favorites A", "Favorites B"),
                    FollowUpdateScope(folderNames = setOf("Favorites A")),
                    24,
                    false,
                    null,
                    { show = false },
                    { _, _ -> confirmations++ },
                    {},
                )
            }) { scene ->
                scene.click("Favorites B")
                scene.input.backStarted(NavigationEvent(progress = 0F))
                scene.input.backProgressed(NavigationEvent(progress = 0.5F))
                scene.input.backCancelled()
                scene.advance()
                assertTrue(show)
                scene.input.backStarted(NavigationEvent(progress = 0F))
                scene.input.backProgressed(NavigationEvent(progress = 0.5F))
                scene.input.backCompleted()
                scene.advance()
                assertFalse(show)
                assertEquals(0, confirmations)
            }
        }

    @Test
    fun emptySelectionCannotConfirmAndDisableRemainsExplicit() =
        runBlocking {
            var confirmations = 0
            var disabled = false
            withScopeScene(400, 800, 1F, {
                FollowUpdateScopeDialog(
                    true,
                    listOf("Favorites A"),
                    FollowUpdateScope(folderNames = setOf("Favorites A")),
                    24,
                    false,
                    null,
                    {},
                    { _, _ -> confirmations++ },
                    { disabled = true },
                )
            }) { scene ->
                scene.click("Favorites A")
                assertTrue(scene.hasText(getString(Res.string.follow_scope_empty_selection)))
                assertTrue(scene.action(getString(Res.string.confirm)).config.contains(SemanticsProperties.Disabled))
                scene.click(getString(Res.string.confirm))
                assertEquals(0, confirmations)
                scene.click(getString(Res.string.disable))
                assertTrue(disabled)
            }
        }

    @Test
    fun failedSaveKeepsEditedSelectionVisibleAndRetryUsesSameSelection() =
        runBlocking {
            var error by mutableStateOf<String?>(null)
            var attempted: FollowUpdateScope? = null
            var saved: FollowUpdateScope? = null
            var attempts = 0
            var show by mutableStateOf(true)
            withScopeScene(320, 760, 1.6F, {
                FollowUpdateScopeDialog(
                    show,
                    listOf("Favorites A", "Favorites B"),
                    FollowUpdateScope(folderNames = setOf("Favorites A")),
                    24,
                    false,
                    error,
                    { show = false },
                    { scope, _ ->
                        attempts++
                        if (attempts == 1) {
                            attempted = scope
                            error = "Could not save settings"
                        } else {
                            saved = scope
                            show = false
                        }
                    },
                    {},
                )
            }) { scene ->
                // All-folders mode reduces rows on the small screen and is retained after a failed save.
                scene.click(getString(Res.string.follow_scope_all_folders))
                scene.click(getString(Res.string.confirm))
                assertTrue(show)
                assertEquals(null, saved)
                assertTrue(scene.hasText("Could not save settings"))
                scene.capture("follow-scope-save-error-large-font")
                scene.click(getString(Res.string.confirm))
                assertEquals(attempted, saved)
                assertTrue(assertNotNull(saved).allFolders)
                assertFalse(show)
            }
        }

    @Test
    fun runningCheckDisablesScopeAndIntervalChanges() =
        runBlocking {
            var changed = false
            withScopeScene(400, 800, 1F, {
                FollowUpdateScopeDialog(
                    true,
                    listOf("Favorites A"),
                    FollowUpdateScope(folderNames = setOf("Favorites A")),
                    24,
                    true,
                    null,
                    {},
                    { _, _ -> changed = true },
                    { changed = true },
                )
            }) { scene ->
                assertTrue(scene.action(getString(Res.string.confirm)).config.contains(SemanticsProperties.Disabled))
                scene.click(getString(Res.string.confirm))
                assertFalse(changed)
                scene.capture("follow-scope-busy")
            }
        }
}

private suspend fun withScopeScene(
    width: Int,
    height: Int,
    scale: Float,
    content: @Composable () -> Unit,
    assertions: suspend (ScopeTestScene) -> Unit,
) = withContext(Dispatchers.Swing) {
    val owner =
        object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }
    val input = DirectNavigationEventInput().also { owner.navigationEventDispatcher.addInput(it) }
    val image =
        ImageComposeScene(width, height, density = Density(1F, scale), coroutineContext = Dispatchers.Swing) {
            CompositionLocalProvider(
                LocalVisualEffectsEnabled provides false,
                LocalNavigationEventDispatcherOwner provides owner,
            ) {
                MiuixTheme(controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light)) {
                    AppUiHost(content = content)
                }
            }
        }
    try {
        val scene = ScopeTestScene(image, input, width, height)
        scene.advance()
        assertions(scene)
    } finally {
        image.close()
        owner.navigationEventDispatcher.dispose()
    }
}

private class ScopeTestScene(
    private val scene: ImageComposeScene,
    val input: DirectNavigationEventInput,
    private val width: Int,
    private val height: Int,
) {
    private var time = 0L

    suspend fun advance() {
        repeat(90) {
            time += 16_666_667L
            Snapshot.sendApplyNotifications()
            scene.render(time).close()
            yield()
        }
    }

    private fun nodes(): List<SemanticsNode> =
        scene.semanticsOwners.flatMap {
            it.unmergedRootSemanticsNode.scopeDescendants()
        }

    fun hasText(text: String): Boolean = nodes().any { text in it.scopeTexts() }

    fun action(text: String): SemanticsNode =
        assertNotNull(
            nodes()
                .filter { node ->
                    node.config.getOrNull(SemanticsActions.OnClick) != null &&
                        (
                            node.scopeDescendants().any { text in it.scopeTexts() } ||
                                node.config.getOrNull(SemanticsActions.OnClick)?.label == text
                        )
                }.minByOrNull { node -> node.boundsInRoot.width * node.boundsInRoot.height },
            "No action for $text; texts=${nodes().flatMap { it.scopeTexts() }}",
        )

    fun assertTextHeight(text: String, maximum: Float) {
        val title = assertNotNull(nodes().firstOrNull { text in it.scopeTexts() })
        assertTrue(title.boundsInRoot.height <= maximum, "$text wraps into an unreadable narrow column")
    }

    fun assertActionFits(text: String) {
        val bounds = action(text).boundsInRoot
        assertTrue(bounds.width > 0 && bounds.height > 0, "$text has empty bounds: $bounds")
        assertTrue(
            bounds.left >= 0 && bounds.right <= width && bounds.top >= 0 && bounds.bottom <= height,
            "$text is clipped: $bounds",
        )
    }

    suspend fun click(text: String) {
        val point: Offset = action(text).boundsInRoot.center
        scene.sendPointerEvent(PointerEventType.Press, point, timeMillis = time / 1_000_000, type = PointerType.Touch)
        scene.sendPointerEvent(
            PointerEventType.Release,
            point,
            timeMillis = time / 1_000_000 + 1,
            type = PointerType.Touch,
        )
        advance()
    }

    suspend fun capture(name: String) {
        val directory = System.getenv("VENERA_TEST_SCREENSHOT_DIR")?.let(Path::of) ?: return
        withContext(Dispatchers.IO) { Files.createDirectories(directory) }
        scene.render(++time).use { rendered ->
            assertNotNull(rendered.encodeToData(EncodedImageFormat.PNG)).use { png ->
                withContext(Dispatchers.IO) { Files.write(directory.resolve("$name.png"), png.bytes) }
            }
        }
    }
}

private fun SemanticsNode.scopeTexts(): List<String> =
    config
        .getOrNull(SemanticsProperties.Text)
        ?.map {
            it.text
        }.orEmpty()

private fun SemanticsNode.scopeDescendants(): List<SemanticsNode> =
    listOf(this) + children.flatMap { it.scopeDescendants() }
