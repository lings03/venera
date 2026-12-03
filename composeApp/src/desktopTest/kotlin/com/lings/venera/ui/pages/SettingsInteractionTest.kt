
package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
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
import androidx.compose.ui.unit.Density
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.add
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.confirm
import com.lings.venera.generated.resources.down
import com.lings.venera.generated.resources.next_chapter
import com.lings.venera.generated.resources.previous_chapter
import com.lings.venera.generated.resources.reader_image_save_once
import com.lings.venera.generated.resources.remove
import com.lings.venera.generated.resources.save_image
import com.lings.venera.generated.resources.settings_operation_failed
import com.lings.venera.generated.resources.up
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.components.AppUiHost
import com.lings.venera.ui.components.SettingsSlider
import com.lings.venera.ui.components.rememberSettingsCoroutineScope
import com.lings.venera.ui.components.rememberSettingsSliderState
import com.lings.venera.ui.vector
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.jetbrains.compose.resources.getString
import org.jetbrains.skia.EncodedImageFormat
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.RotateLeft
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class SettingsInteractionTest {
    @Test
    fun readerToolbarKeepsEveryActionVisibleAndClickableAtPhoneAndDesktopSizes() =
        runBlocking {
            val icons =
                listOf(
                    MiuixIcons.Symbol.Favorites.vector,
                    MiuixIcons.Symbol.ListView.vector,
                    MiuixIcons.Symbol.Play.vector,
                    MiuixIcons.Symbol.RotateLeft.vector,
                    MiuixIcons.Symbol.Download.vector,
                    MiuixIcons.Symbol.Share.vector,
                )
            val labelSets =
                listOf(
                    listOf("收藏", "章节", "自动翻页", "屏幕旋转", "保存图片", "分享"),
                    listOf("Favorite", "Chapters", "Auto Page Turning", "Screen Rotation", "Save Image", "Share"),
                )
            for (width in listOf(320, 390, 1080)) {
                for (scale in listOf(1F, 2F)) {
                    for ((language, baseLabels) in labelSets.withIndex()) {
                        val labels =
                            if (width == 1080) {
                                baseLabels + if (language == 0) "复制图片" else "Copy Image"
                            } else {
                                baseLabels
                            }
                        val clicks = IntArray(labels.size)
                        var saveEnabled by mutableStateOf(true)
                        var selected by mutableStateOf(false)
                        withSettingsScene(width, 800, scale, {
                            Box(Modifier.fillMaxSize()) {
                                ReaderControlOverlays(
                                    visible = true,
                                    title = "阅读器",
                                    backdrop = null,
                                    currentPage = 29,
                                    pageCount = 30,
                                    rightToLeft = false,
                                    actions =
                                        labels.mapIndexed { index, label ->
                                            ReaderToolbarAction(
                                                key = index.toString(),
                                                icon = icons.getOrElse(index) { MiuixIcons.Symbol.Copy.vector },
                                                label = label,
                                                selected = index == 0 && selected,
                                                enabled = index != 4 || saveEnabled,
                                                onClick = {
                                                    clicks[index]++
                                                    if (index == 0) selected = !selected
                                                },
                                            )
                                        },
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
                        }, dark = width == 390 && language == 0) { scene ->
                            val buttons = labels.map { scene.buttons(it).single() }
                            buttons.forEachIndexed { index, button ->
                                val bounds = button.boundsInRoot
                                assertTrue(bounds.width >= 48F && bounds.height >= 48F, "$width/$scale: $bounds")
                                assertTrue(bounds.left >= 12F && bounds.right <= width - 12F)
                                assertTrue(bounds.top >= 0F && bounds.bottom <= 800F)
                                buttons.drop(index + 1).forEach { other ->
                                    val overlap = bounds.intersect(other.boundsInRoot)
                                    assertTrue(overlap.width <= 0F || overlap.height <= 0F)
                                }
                                scene.tap(button)
                                assertEquals(1, clicks[index], "${labels[index]} must work with a single tap")
                            }
                            assertEquals(
                                true,
                                scene
                                    .buttons(labels[0])
                                    .single()
                                    .config
                                    .getOrNull(SemanticsProperties.Selected),
                            )
                            if (language == 0 && scale == 1F) {
                                assertEquals(1, buttons.map { it.boundsInRoot.top }.distinct().size)
                            }
                            scene.capture("reader-toolbar-$width-$scale-$language")
                            saveEnabled = false
                            scene.advanceFrames(3)
                            val save = scene.buttons(labels[4]).single()
                            assertNotNull(save.config.getOrNull(SemanticsProperties.Disabled))
                            scene.tap(save)
                            assertEquals(1, clicks[4], "Saving must not be repeated while a save is in progress")
                        }
                    }
                }
            }
        }

    @Test
    fun readerPagePickerAndChapterControlsRemainDirectInBothReadingDirections() =
        runBlocking {
            val previousLabel = getString(Res.string.previous_chapter)
            val nextLabel = getString(Res.string.next_chapter)
            for (rtl in listOf(false, true)) {
                var previous = 0
                var next = 0
                var picker = 0
                val pages = mutableListOf<Int>()
                withSettingsScene(320, 800, 1F, {
                    Box(Modifier.fillMaxSize()) {
                        ReaderControlOverlays(
                            visible = true,
                            title = "Reader",
                            backdrop = null,
                            currentPage = 14,
                            pageCount = 30,
                            rightToLeft = rtl,
                            actions = emptyList(),
                            canOpenComments = false,
                            canOpenSettings = false,
                            canOpenPreviousChapter = true,
                            canOpenNextChapter = true,
                            onBack = {},
                            onPageSelected = { pages += it },
                            onPagePicker = { picker++ },
                            onComments = {},
                            onSettings = {},
                            onPreviousChapter = { previous++ },
                            onNextChapter = { next++ },
                        )
                    }
                }) { scene ->
                    val previousButton = scene.buttons(previousLabel).single()
                    val nextButton = scene.buttons(nextLabel).single()
                    assertEquals(rtl, previousButton.boundsInRoot.left > nextButton.boundsInRoot.left)
                    scene.tap(previousButton)
                    scene.tap(nextButton)
                    scene.tap(scene.buttons("15/30").single())
                    assertEquals(1, previous)
                    assertEquals(1, next)
                    assertEquals(1, picker)
                    val slider =
                        scene.nodes().single { it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) != null }
                    val bounds = slider.boundsInRoot
                    assertTrue(bounds.height >= 48F)
                    scene.drag(bounds.center, Offset(bounds.right - 1F, bounds.center.y))
                    assertEquals(listOf(if (rtl) 0 else 29), pages)
                }
            }
        }

    @Test
    fun readerSaveTapAndLongPressTriggerOnlyTheirOwnAction() =
        runBlocking {
            val saveLabel = getString(Res.string.save_image)
            val longPressLabel = getString(Res.string.reader_image_save_once)
            for (longPress in listOf(false, true)) {
                var clicks = 0
                var longClicks = 0
                withSettingsScene(400, 800, 1F, {
                    ReaderToolbar(
                        actions =
                            listOf(
                                ReaderToolbarAction(
                                    key = "save",
                                    icon = MiuixIcons.Symbol.Download.vector,
                                    label = saveLabel,
                                    onClick = { clicks++ },
                                    onLongPress = { longClicks++ },
                                    longPressLabel = longPressLabel,
                                ),
                            ),
                    )
                }) { scene ->
                    val button = scene.buttons(saveLabel).single()
                    assertTrue(
                        button.allNodes().any { it.config.getOrNull(SemanticsActions.OnLongClick)?.action != null },
                    )
                    if (longPress) {
                        scene.longPress(button.boundsInRoot.center) { assertEquals(1, longClicks) }
                    } else {
                        scene.tap(button)
                    }
                    assertEquals(if (longPress) 0 else 1, clicks)
                    assertEquals(if (longPress) 1 else 0, longClicks)
                }
            }
        }

    @Test
    fun selectedContentActionsStayVisibleAndWorkWithoutAnOverflowMenu() =
        runBlocking {
            val up = getString(Res.string.up)
            val down = getString(Res.string.down)
            val remove = getString(Res.string.remove)
            listOf(320 to 1.6F, 1000 to 1F).forEach { (width, fontScale) ->
                var selected by mutableStateOf(listOf("a", "b"))
                withSettingsScene(width, 800, fontScale, {
                    ContentPageSelectionPage(
                        title = "Search sources",
                        choices = testChoices,
                        selectedKeys = selected,
                        onSelectedKeysChange = { selected = it },
                        onBack = {},
                    )
                }) { scene ->
                    if (width == 1000) scene.capture("settings-direct-actions")
                    listOf(up, down, remove).forEach { label ->
                        val buttons = scene.buttons(label)
                        assertEquals(2, buttons.size, "$label actions must be directly available")
                        buttons.forEach { button ->
                            val bounds = button.boundsInRoot
                            assertTrue(
                                bounds.left >= 0 && bounds.right <= width &&
                                    bounds.top >= 0 && bounds.bottom <= 800,
                            )
                            assertTrue(bounds.width > 0 && bounds.height > 0)
                        }
                    }
                    scene.tap(scene.buttons(down).first())
                    assertEquals(listOf("b", "a"), selected)
                    scene.tap(scene.buttons(up).last())
                    assertEquals(listOf("a", "b"), selected)
                    scene.tap(scene.buttons(remove).first())
                    assertEquals(listOf("b"), selected)
                }
            }
        }

    @Test
    fun failedSelectionSaveRestoresThePersistedOrder() =
        runBlocking {
            var saves = 0
            val down = getString(Res.string.down)
            withSettingsScene(400, 800, 1F, {
                ContentPageSelectionPage(
                    title = "Search sources",
                    choices = testChoices,
                    selectedKeys = listOf("a", "b"),
                    onSelectedKeysChange = {
                        saves++
                        throw IllegalStateException("Simulated settings write failure")
                    },
                    onBack = {},
                )
            }) { scene ->
                scene.tap(scene.buttons(down).first())
                assertEquals(1, saves)
                val alpha = scene.nodes().single { it.hasText("Alpha") }
                val beta = scene.nodes().single { it.hasText("Beta") }
                assertTrue(
                    alpha.boundsInRoot.top < beta.boundsInRoot.top,
                    "A failed write must restore the saved order",
                )
            }
        }

    @Test
    fun rapidContentChangesPreserveTheLastIntentAcrossDelayedSuccessAndFailure() =
        runBlocking {
            val up = getString(Res.string.up)
            val down = getString(Res.string.down)
            val remove = getString(Res.string.remove)
            val add = getString(Res.string.add)
            for (failFirst in listOf(false, true)) {
                for (removeAndAdd in listOf(false, true)) {
                    var selected by mutableStateOf(listOf("a", "b"))
                    val submitted = mutableListOf<List<String>>()
                    val gates = List(2) { CompletableDeferred<Unit>() }
                    withSettingsScene(400, 900, 1F, {
                        ContentPageSelectionPage(
                            title = "Search sources",
                            choices = testChoices,
                            selectedKeys = selected,
                            onSelectedKeysChange = { keys ->
                                val index = submitted.size
                                submitted += keys
                                gates[index].await()
                                if (index == 0 && failFirst) {
                                    throw IllegalStateException("First save failed")
                                }
                                selected = keys
                            },
                            onBack = {},
                        )
                    }) { scene ->
                        if (removeAndAdd) {
                            scene.tap(scene.buttons(remove).last())
                            assertEquals(
                                listOf(listOf("a")),
                                submitted,
                                "Removing Beta must enqueue its removal",
                            )
                            val addButtons = scene.buttons(add)
                            assertTrue(
                                addButtons.isNotEmpty(),
                                "Missing Add after removal. Texts: ${scene.nodes().flatMap { it.texts() }}",
                            )
                            scene.tap(addButtons.last())
                        } else {
                            scene.tap(scene.buttons(down).first())
                            scene.tap(scene.buttons(up).last())
                        }
                        assertEquals(1, submitted.size, "Writes must be serialized")
                        gates[0].complete(Unit)
                        scene.advanceFrames(90)
                        assertEquals(
                            2,
                            submitted.size,
                            "Returning to the old value must still enqueue a save",
                        )
                        assertEquals(listOf("a", "b"), submitted.last())
                        val alpha = scene.nodes().single { it.hasText("Alpha") }
                        val beta = scene.nodes().single { it.hasText("Beta") }
                        assertTrue(
                            alpha.boundsInRoot.top < beta.boundsInRoot.top,
                            "An older save must not reset the latest order",
                        )
                        gates[1].complete(Unit)
                        scene.advanceFrames(90)
                        assertEquals(listOf("a", "b"), selected)
                    }
                }
            }
        }

    @Test
    fun finishingAnUnchangedDragAfterAFailedSaveRestoresTheSavedOrder() =
        runBlocking {
            val firstSave = CompletableDeferred<Unit>()
            val down = getString(Res.string.down)
            withSettingsScene(400, 800, 1F, {
                ContentPageSelectionPage(
                    title = "Search sources",
                    choices = testChoices,
                    selectedKeys = listOf("a", "b"),
                    onSelectedKeysChange = {
                        firstSave.await()
                        throw IllegalStateException("Simulated save failure during drag")
                    },
                    onBack = {},
                )
            }) { scene ->
                scene.tap(scene.buttons(down).first())
                val beta = scene.nodes().single { it.hasText("Beta") }
                scene.longPress(beta.boundsInRoot.center) {
                    firstSave.complete(Unit)
                    scene.advanceFrames(60)
                }
                val alphaAfter = scene.nodes().single { it.hasText("Alpha") }
                val betaAfter = scene.nodes().single { it.hasText("Beta") }
                assertTrue(alphaAfter.boundsInRoot.top < betaAfter.boundsInRoot.top)
            }
        }

    @Test
    fun rapidSliderChangesPreserveTheLastIntentAcrossDelayedSuccessAndFailure() =
        runBlocking {
            for (failFirst in listOf(false, true)) {
                var value by mutableStateOf(1F)
                val submitted = mutableListOf<Float>()
                val gates = List(2) { CompletableDeferred<Unit>() }
                withSettingsScene(400, 500, 1F, {
                    SettingsSlider(
                        title = "Download threads",
                        state = rememberSettingsSliderState(value, rememberSettingsCoroutineScope()),
                        valueText = { it.toInt().toString() },
                        valueRange = 1F..32F,
                        steps = 30,
                        onValueCommitted = { next ->
                            val index = submitted.size
                            submitted += next
                            gates[index].await()
                            if (index == 0 && failFirst) {
                                throw IllegalStateException("First save failed")
                            }
                            value = next
                        },
                    )
                }) { scene ->
                    fun slider() = scene.slider()
                    slider()
                        .config
                        .getOrNull(SemanticsActions.SetProgress)
                        ?.action
                        ?.invoke(20F)
                    scene.advanceFrames(30)
                    slider()
                        .config
                        .getOrNull(SemanticsActions.SetProgress)
                        ?.action
                        ?.invoke(1F)
                    scene.advanceFrames(30)
                    assertEquals(listOf(20F), submitted, "Writes must be serialized")
                    gates[0].complete(Unit)
                    scene.advanceFrames(90)
                    assertEquals(listOf(20F, 1F), submitted)
                    val pendingProgress =
                        slider().config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)
                    assertEquals(1F, pendingProgress?.current)
                    gates[1].complete(Unit)
                    scene.advanceFrames(90)
                    assertEquals(1F, value)
                }
            }
        }

    @Test
    fun cancellingBackupImportDoesNotRestoreAndReopeningCanConfirmOnce() =
        runBlocking {
            val cancel = getString(Res.string.cancel)
            val confirm = getString(Res.string.confirm)
            var fileName by mutableStateOf<String?>("backup.zip")
            var imports = 0
            var dismissals = 0
            withSettingsScene(320, 640, 1.6F, {
                BackupImportConfirmation(
                    fileName = fileName,
                    onDismissRequest = {
                        dismissals++
                        fileName = null
                    },
                    onConfirm = {
                        imports++
                        fileName = null
                    },
                )
            }) { scene ->
                scene.capture("settings-backup-confirmation")
                assertTrue(scene.nodes().any { node -> node.texts().any { "backup.zip" in it } })
                scene.tap(scene.buttons(cancel).single())
                assertEquals(1, dismissals)
                assertEquals(0, imports)
                assertEquals(null, fileName)
                fileName = "second.zip"
                scene.advanceFrames(90)
                scene.tap(scene.buttons(confirm).single())
                assertEquals(1, imports)
                assertEquals(null, fileName)
            }
        }

    @Test
    fun failedSettingsOperationsShowFeedbackWithoutCrashing() =
        runBlocking {
            val failure = getString(Res.string.settings_operation_failed)
            var attempt by mutableIntStateOf(0)
            var successes = 0
            withSettingsScene(400, 500, 1F, {
                val scope = rememberSettingsCoroutineScope()
                LaunchedEffect(attempt) {
                    scope.launch {
                        if (attempt == 0) {
                            throw IllegalStateException("Simulated settings write failure")
                        }
                        successes++
                    }
                }
            }) { scene ->
                assertTrue(scene.nodes().any { it.hasText(failure) })
                attempt = 1
                scene.advanceFrames(60)
                assertEquals(
                    1,
                    successes,
                    "A failed operation must not cancel subsequent settings actions",
                )
            }
        }

    @Test
    fun accessibleSliderActionsCommitAndSnapToAValidSetting() =
        runBlocking {
            var value by mutableStateOf(1F)
            val commits = mutableListOf<Float>()
            withSettingsScene(400, 400, 1F, {
                SettingsSlider(
                    title = "Download threads",
                    state = rememberSettingsSliderState(value, rememberSettingsCoroutineScope()),
                    valueText = { it.toInt().toString() },
                    valueRange = 1F..32F,
                    steps = 30,
                    onValueCommitted = {
                        commits += it
                        value = it
                    },
                )
            }) { scene ->
                val slider = scene.slider()
                val setProgress = slider.config.getOrNull(SemanticsActions.SetProgress)
                assertEquals(true, setProgress?.action?.invoke(20.3F))
                scene.advanceFrames(30)
                assertEquals(listOf(20F), commits)
                assertEquals(20F, value)
            }
        }

    @Test
    fun unacceptedSliderCommitReturnsToTheStoredValue() =
        runBlocking {
            val commits = mutableListOf<Float>()
            withSettingsScene(400, 400, 1F, {
                Column {
                    SettingsSlider(
                        title = "Preload images",
                        state = rememberSettingsSliderState(0F, rememberSettingsCoroutineScope()),
                        valueText = { it.toInt().toString() },
                        valueRange = 0F..16F,
                        steps = 15,
                        onValueCommitted = {
                            commits += it
                            throw IllegalStateException("Simulated settings write failure")
                        },
                    )
                }
            }) { scene ->
                val slider = scene.slider()
                val bounds = slider.boundsInRoot
                scene.drag(
                    Offset(bounds.left + bounds.width * .3F, bounds.bottom - 24F),
                    Offset(bounds.left + bounds.width * .75F, bounds.bottom - 24F),
                )
                assertEquals(1, commits.size)
                assertTrue(commits.single() > 0F)
                val progress = scene.slider().config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)
                assertNotNull(progress)
                assertEquals(0F, progress.current)
            }
        }
}

private val testChoices =
    listOf(
        ContentPageChoice("a", "Alpha", legacyKey = "a"),
        ContentPageChoice("b", "Beta", legacyKey = "b"),
    )

private suspend fun withSettingsScene(
    width: Int,
    height: Int,
    fontScale: Float,
    content: @Composable () -> Unit,
    dark: Boolean = false,
    assertions: suspend (SettingsTestScene) -> Unit,
) = withContext(Dispatchers.Swing) {
    val imageScene =
        ImageComposeScene(
            width = width,
            height = height,
            density = Density(1F, fontScale),
            coroutineContext = Dispatchers.Swing,
        ) {
            CompositionLocalProvider(LocalVisualEffectsEnabled provides false) {
                MiuixTheme(
                    controller =
                        ThemeController(
                            colorSchemeMode = if (dark) ColorSchemeMode.Dark else ColorSchemeMode.Light,
                        ),
                ) {
                    AppUiHost(content = content)
                }
            }
        }
    try {
        val scene = SettingsTestScene(imageScene)
        scene.advanceFrames(90)
        assertions(scene)
    } finally {
        imageScene.close()
    }
}

private class SettingsTestScene(
    private val scene: ImageComposeScene,
) {
    private var time = 0L

    suspend fun advanceFrames(count: Int) {
        repeat(count) {
            time += 16_666_667L
            Snapshot.sendApplyNotifications()
            scene.render(time).close()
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
        time += 16_666_667L
        scene.render(time).use { rendered ->
            assertNotNull(
                rendered.encodeToData(EncodedImageFormat.PNG),
                "Could not encode screenshot $name",
            ).use { png ->
                withContext(Dispatchers.IO) { Files.write(directory.resolve("$name.png"), png.bytes) }
            }
        }
        yield()
    }

    fun nodes(): List<SemanticsNode> =
        scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.allNodes() }

    fun slider(): SemanticsNode =
        nodes().single {
            it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) != null &&
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.isNotEmpty() == true
        }

    fun buttons(label: String): List<SemanticsNode> =
        nodes()
            .filter { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.allNodes().any {
                        it.hasText(label) ||
                            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
                    }
            }.sortedBy { it.boundsInRoot.top }

    suspend fun tap(node: SemanticsNode) = tapAt(node.boundsInRoot.center)

    suspend fun longPress(position: Offset, whilePressed: suspend () -> Unit) {
        scene.sendPointerEvent(
            PointerEventType.Press,
            position,
            timeMillis = time / 1_000_000L,
            type = PointerType.Touch,
        )
        delay(650.milliseconds)
        advanceFrames(3)
        whilePressed()
        scene.sendPointerEvent(
            PointerEventType.Release,
            position,
            timeMillis = time / 1_000_000L + 1,
            type = PointerType.Touch,
        )
        advanceFrames(90)
    }

    suspend fun drag(from: Offset, to: Offset) {
        scene.sendPointerEvent(
            PointerEventType.Press,
            from,
            timeMillis = time / 1_000_000L,
            type = PointerType.Touch,
        )
        repeat(6) { index ->
            val position = from + (to - from) * ((index + 1) / 6F)
            scene.sendPointerEvent(
                PointerEventType.Move,
                position,
                timeMillis = time / 1_000_000L,
                type = PointerType.Touch,
            )
            advanceFrames(2)
        }
        scene.sendPointerEvent(
            PointerEventType.Release,
            to,
            timeMillis = time / 1_000_000L + 1,
            type = PointerType.Touch,
        )
        advanceFrames(60)
    }

    suspend fun tapAt(position: Offset) {
        scene.sendPointerEvent(
            PointerEventType.Press,
            position,
            timeMillis = time / 1_000_000L,
            type = PointerType.Touch,
        )
        scene.sendPointerEvent(
            PointerEventType.Release,
            position,
            timeMillis = time / 1_000_000L + 1,
            type = PointerType.Touch,
        )
        advanceFrames(60)
    }
}

private fun SemanticsNode.texts(): List<String> =
    config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()

private fun SemanticsNode.hasText(text: String): Boolean = text in texts()

private fun SemanticsNode.allNodes(): List<SemanticsNode> =
    listOf(this) + children.flatMap { it.allNodes() }
