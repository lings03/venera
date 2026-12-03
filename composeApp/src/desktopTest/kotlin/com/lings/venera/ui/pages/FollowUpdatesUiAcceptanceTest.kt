
package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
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
import com.lings.venera.core.AppResult
import com.lings.venera.data.FollowUpdateProgress
import com.lings.venera.data.FollowUpdatesReport
import com.lings.venera.data.FollowUpdatesTask
import com.lings.venera.data.FollowUpdatesTaskPhase
import com.lings.venera.data.FollowUpdatesTaskState
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.follow_check_background
import com.lings.venera.generated.resources.follow_check_close
import com.lings.venera.generated.resources.follow_check_enable_notifications
import com.lings.venera.generated.resources.follow_check_live_updates_off
import com.lings.venera.generated.resources.follow_check_notifications_off
import com.lings.venera.generated.resources.follow_check_progress
import com.lings.venera.generated.resources.follow_check_title
import com.lings.venera.generated.resources.follow_check_view_progress
import com.lings.venera.model.FavoriteItem
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.components.AppUiHost
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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

class FollowUpdatesUiAcceptanceTest {
    @Test
    fun automaticCheckStaysSilentUntilProgressIsOpenedAndCanContinueBehindTheDialog() =
        runBlocking {
            val finish = CompletableDeferred<Unit>()
            val task =
                FollowUpdatesTask(
                    execute = { _, _, report ->
                        report(testProgress)
                        finish.await()
                        AppResult.Success(FollowUpdatesReport(12, 3, 1))
                    },
                    hasDueItems = { true },
                    scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
                )
            assertTrue(task.startIfDue())
            var show by mutableStateOf(false)
            val dialogTitle = getString(Res.string.follow_check_title)
            val background = getString(Res.string.follow_check_background)
            val viewProgress = getString(Res.string.follow_check_view_progress)
            val progressLabel = getString(Res.string.follow_check_progress, 5, 12)
            try {
                withFollowScene(400, 800, 1F, {
                    val state by task.state.collectAsState()
                    Column {
                        FollowUpdatesTaskCard(state) { show = true }
                        FollowUpdatesTaskDialog(show, state, true, { show = false }, task::cancel, {})
                    }
                }) { scene ->
                    assertFalse(show)
                    assertFalse(scene.hasText(dialogTitle))
                    assertTrue(task.state.value.isActive)
                    scene.click(viewProgress)
                    assertTrue(scene.hasText(dialogTitle))
                    scene.capture("follow-updates-running")
                    scene.click(background)
                    assertFalse(show)
                    assertTrue(task.state.value.isActive)
                    scene.click(viewProgress)
                    assertTrue(show)
                    assertTrue(scene.hasText(progressLabel))
                    show = false
                    scene.advance()
                    finish.complete(Unit)
                    scene.advance()
                    assertEquals(FollowUpdatesTaskPhase.Completed, task.state.value.phase)
                    scene.click(viewProgress)
                    scene.capture("follow-updates-complete")
                    assertTrue(show)
                    assertTrue(scene.nodes().any { node -> node.texts().any { "12" in it && "3" in it } })
                    assertFalse(scene.hasText(background))
                }
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun explicitCancelStopsTaskWhilePermissionRefusalStillAllowsBackground() =
        runBlocking {
            val finish = CompletableDeferred<Unit>()
            var permissionRequests = 0
            val task =
                FollowUpdatesTask(
                    execute = { _, _, report ->
                        report(testProgress)
                        finish.await()
                        AppResult.Success(FollowUpdatesReport(12, 0, 0))
                    },
                    scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
                )
            task.start()
            val enable = getString(Res.string.follow_check_enable_notifications)
            val cancel = getString(Res.string.cancel)
            try {
                withFollowScene(320, 760, 1.6F, {
                    val state by task.state.collectAsState()
                    FollowUpdatesTaskDialog(true, state, false, {}, task::cancel, { permissionRequests++ })
                }) { scene ->
                    scene.capture("follow-updates-notifications-off-large-font")
                    scene.click(enable)
                    assertEquals(1, permissionRequests)
                    assertTrue(task.state.value.isActive)
                    scene.click(cancel)
                    assertEquals(FollowUpdatesTaskPhase.Cancelled, task.state.value.phase)
                    assertFalse(scene.hasText(cancel))
                }
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun failureRemainsVisibleAndCanBeDismissed() =
        runBlocking {
            var show by mutableStateOf(true)
            val close = getString(Res.string.follow_check_close)
            withFollowScene(320, 640, 1.6F, {
                FollowUpdatesTaskDialog(
                    show,
                    FollowUpdatesTaskState(phase = FollowUpdatesTaskPhase.Failed, error = "Temporary network error"),
                    true,
                    { show = false },
                    {},
                    {},
                )
            }) { scene ->
                scene.capture("follow-updates-failure-large-font")
                assertTrue(scene.nodes().any { node -> node.texts().any { "Temporary network error" in it } })
                scene.click(close)
                assertFalse(show)
            }
        }

    @Test
    fun returningFromSettingsRefreshesTheHintWithoutInterruptingTheCheck() =
        runBlocking {
            var notificationsEnabled by mutableStateOf(false)
            var liveUpdatesEnabled by mutableStateOf(false)
            var show by mutableStateOf(true)
            var cancelled = false
            var settingsOpened = 0
            val notificationsOff = getString(Res.string.follow_check_notifications_off)
            val liveUpdatesOff = getString(Res.string.follow_check_live_updates_off)
            val settings = getString(Res.string.follow_check_enable_notifications)
            val background = getString(Res.string.follow_check_background)
            withFollowScene(400, 800, 1F, {
                FollowUpdatesTaskDialog(
                    show = show,
                    state = FollowUpdatesTaskState(phase = FollowUpdatesTaskPhase.Running, progress = testProgress),
                    notificationsEnabled = notificationsEnabled,
                    liveUpdatesEnabled = liveUpdatesEnabled,
                    onDismissRequest = { show = false },
                    onCancel = { cancelled = true },
                    onEnableNotifications = { settingsOpened++ },
                )
            }) { scene ->
                scene.capture("follow-updates-notifications-off")
                assertTrue(scene.hasText(notificationsOff))
                assertFalse(scene.hasText(liveUpdatesOff))
                scene.click(settings)
                assertEquals(1, settingsOpened)
                notificationsEnabled = true
                scene.advance()
                scene.capture("follow-updates-live-updates-off")
                assertFalse(scene.hasText(notificationsOff))
                assertTrue(scene.hasText(liveUpdatesOff))
                scene.click(settings)
                assertEquals(2, settingsOpened)
                liveUpdatesEnabled = true
                scene.advance()
                assertFalse(scene.hasText(liveUpdatesOff))
                scene.click(background)
                assertFalse(show)
                assertFalse(cancelled)
            }
        }
}

private val testProgress =
    FollowUpdateProgress(
        5,
        12,
        FavoriteItem(
            "Folder",
            "id",
            "source",
            "A comic with a long title for progress layout verification",
            "",
            createdAt = 0,
            displayOrder = 0,
        ),
        false,
    )

private suspend fun withFollowScene(
    width: Int,
    height: Int,
    scale: Float,
    content: @Composable () -> Unit,
    assertions: suspend (FollowTestScene) -> Unit,
) = withContext(Dispatchers.Swing) {
    val image =
        ImageComposeScene(width, height, density = Density(1F, scale), coroutineContext = Dispatchers.Swing) {
            CompositionLocalProvider(LocalVisualEffectsEnabled provides false) {
                MiuixTheme(controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light)) {
                    AppUiHost(content = content)
                }
            }
        }
    try {
        val scene = FollowTestScene(image)
        scene.advance()
        assertions(scene)
    } finally {
        image.close()
    }
}

private class FollowTestScene(
    private val scene: ImageComposeScene,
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

    fun nodes(): List<SemanticsNode> = scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.descendants() }

    fun hasText(text: String) = nodes().any { text in it.texts() }

    suspend fun click(text: String) {
        val target =
            nodes()
                .filter { node ->
                    val clickable = node.config.getOrNull(SemanticsActions.OnClick) != null
                    val matches =
                        node.descendants().any { text in it.texts() } ||
                            node.config.getOrNull(SemanticsActions.OnClick)?.label == text
                    clickable && matches
                }.minByOrNull { node -> node.boundsInRoot.width * node.boundsInRoot.height }
        assertNotNull(target, "No action for $text; texts=${nodes().flatMap { it.texts() }}")
        val point: Offset = target.boundsInRoot.center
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

private fun SemanticsNode.texts(): List<String> = config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()

private fun SemanticsNode.descendants(): List<SemanticsNode> = listOf(this) + children.flatMap { it.descendants() }
