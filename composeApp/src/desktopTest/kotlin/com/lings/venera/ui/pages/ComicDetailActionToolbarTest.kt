
package com.lings.venera.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.collapse
import com.lings.venera.generated.resources.expand_description
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.VeneraIcons
import com.lings.venera.ui.vector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.jetbrains.compose.resources.getString
import org.jetbrains.skia.EncodedImageFormat
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicDetailActionToolbarTest {
    @Test
    fun everySourceActionRemainsVisibleReadableAndClickableAtPhoneAndDesktopWidths() =
        runBlocking {
            for (viewport in detailActionViewports()) {
                val fixtures =
                    listOf(
                        DetailActionFixture("favorites", "Favorites", selected = true),
                        DetailActionFixture("choose-folder", "Choose folder"),
                        DetailActionFixture("download", "Download"),
                        DetailActionFixture("read-later", "Read Later", selected = true),
                        DetailActionFixture("browser", "Open in browser"),
                        DetailActionFixture("copy-url", "Copy URL"),
                        DetailActionFixture("comments", "Comments (1234)"),
                        DetailActionFixture("like", "Unlike 1234", selected = true),
                        DetailActionFixture("rating", "Rate (4.5)"),
                    )
                val clicks = IntArray(fixtures.size)
                val actions = fixtures.mapIndexed { index, fixture -> fixture.action { clicks[index]++ } }
                withDetailActionScene(viewport, { ComicDetailActionToolbar(actions) }) { scene ->
                    val buttons = scene.requireVisibleActions(fixtures, viewport)
                    scene.capture("actions-${viewport.width}-${viewport.fontScale}")
                    buttons.forEachIndexed { index, button ->
                        scene.tap(button)
                        assertEquals(
                            fixtures.indices.map { if (it <= index) 1 else 0 },
                            clicks.toList(),
                            "$viewport: tapping '${fixtures[index].label}' must invoke only that action once",
                        )
                    }
                }
            }
            // Render the actual detail sections together for visual review of the compact controls and fade.
            for (dark in listOf(false, true)) {
                val description =
                    "因为卷入了一起公共汽车事故，主人公转生到了异世界。而且看来在转生时，还可以让我选择一个特殊职业。".repeat(4)
                val expand = getString(Res.string.expand_description)
                val collapse = getString(Res.string.collapse)
                withDetailActionScene(
                    DetailActionViewport(width = 390, fontScale = 1F, height = 450),
                    content = {
                        ComicDetailActionToolbar(
                            listOf(
                                DetailActionFixture("favorites", "收藏", selected = true).action {},
                                DetailActionFixture(
                                    "choose-folder",
                                    "选择文件夹",
                                ).action {}.copy(icon = MiuixIcons.Symbol.Folder.vector),
                                DetailActionFixture(
                                    "download",
                                    "下载",
                                ).action {}.copy(icon = MiuixIcons.Symbol.Download.vector),
                                DetailActionFixture(
                                    "read-later",
                                    "稍后阅读",
                                ).action {}.copy(icon = VeneraIcons.ReadLater.outlined),
                                DetailActionFixture("comments", "评论").action {}.copy(icon = VeneraIcons.Comments),
                            ),
                        )
                        ComicDescriptionCard(description)
                        ComicTagGroup("作者") {
                            ComicTagChip("雪", onClick = {})
                            ComicTagChip("砂くじら", onClick = {})
                        }
                        ComicTagGroup("标签") {
                            listOf("冒险", "奇幻", "性转换").forEach { ComicTagChip(it, onClick = {}) }
                        }
                    },
                    dark = dark,
                ) { scene ->
                    scene.capture("detail-sections-${if (dark) "dark" else "light"}")
                    scene.tap(scene.requireButton(expand))
                    scene.requireButton(collapse)
                    scene.tap(scene.requireButton(collapse))
                    scene.requireButton(expand)
                }
            }
        }

    @Test
    fun disabledLocalExportAndDeleteActionsStayVisibleButCannotBeActivated() =
        runBlocking {
            for (viewport in detailActionViewports()) {
                val fixtures =
                    listOf(
                        DetailActionFixture("read-later", "Read Later", selected = true),
                        DetailActionFixture("export-cbz", "Export as cbz", enabled = false),
                        DetailActionFixture("export-pdf", "Export as pdf", enabled = false),
                        DetailActionFixture("delete", "Delete Comic", enabled = false),
                    )
                val clicks = IntArray(fixtures.size)
                var longPresses = 0
                val actions =
                    fixtures.mapIndexed { index, fixture ->
                        fixture.action { clicks[index]++ }.copy(onLongPress = { longPresses++ })
                    }
                withDetailActionScene(viewport, { ComicDetailActionToolbar(actions) }) { scene ->
                    val buttons = scene.requireVisibleActions(fixtures, viewport)
                    buttons.forEach { scene.tap(it) }
                    assertEquals(listOf(1, 0, 0, 0), clicks.toList(), "$viewport: disabled actions received a tap")
                    assertEquals(0, longPresses, "$viewport: a tap must not invoke a long-press callback")
                }
            }
        }

    @Test
    fun readLaterSelectionUpdatesAndFavoriteLongPressRemainsAvailable() =
        runBlocking {
            val viewport = DetailActionViewport(width = 320, fontScale = 2F)
            var queuedForLater by mutableStateOf(false)
            var readLaterClicks = 0
            var favoriteClicks = 0
            var favoriteLongPresses = 0
            withDetailActionScene(
                viewport = viewport,
                content = {
                    ComicDetailActionToolbar(
                        listOf(
                            DetailActionFixture("favorites", "Favorites", selected = true)
                                .action { favoriteClicks++ }
                                .copy(onLongPress = { favoriteLongPresses++ }),
                            DetailActionFixture("read-later", "Read Later", selected = queuedForLater)
                                .action {
                                    queuedForLater = !queuedForLater
                                    readLaterClicks++
                                },
                        ),
                    )
                },
            ) { scene ->
                assertEquals(false, scene.requireButton("Read Later").config.getOrNull(SemanticsProperties.Selected))
                scene.tap(scene.requireButton("Read Later"))
                assertEquals(true, scene.requireButton("Read Later").config.getOrNull(SemanticsProperties.Selected))
                scene.tap(scene.requireButton("Read Later"))
                assertEquals(false, scene.requireButton("Read Later").config.getOrNull(SemanticsProperties.Selected))
                assertEquals(2, readLaterClicks)

                val favorite = scene.requireButton("Favorites")
                assertEquals(true, favorite.config.getOrNull(SemanticsProperties.Selected))
                val longPress =
                    favorite
                        .descendantsIncludingSelf()
                        .mapNotNull {
                            it.config.getOrNull(SemanticsActions.OnLongClick)?.action
                        }.single()
                assertTrue(longPress(), "The favorite long-press accessibility action must be handled")
                assertEquals(1, favoriteLongPresses)
                assertEquals(0, favoriteClicks, "A long press must not activate the favorite toggle")
                scene.tap(favorite)
                assertEquals(1, favoriteClicks)
                assertEquals(1, favoriteLongPresses)
            }
        }
}

private suspend fun withDetailActionScene(
    viewport: DetailActionViewport,
    content: @Composable () -> Unit,
    dark: Boolean = false,
    assertions: suspend (DetailActionTestScene) -> Unit,
) {
    withContext(Dispatchers.Swing) {
        val scene =
            ImageComposeScene(
                width = viewport.width,
                height = viewport.height,
                density = Density(1F, viewport.fontScale),
                coroutineContext = Dispatchers.Swing,
            ) {
                CompositionLocalProvider(LocalVisualEffectsEnabled provides false) {
                    MiuixTheme(
                        controller =
                            ThemeController(
                                colorSchemeMode = if (dark) ColorSchemeMode.Dark else ColorSchemeMode.Light,
                            ),
                        textStyles = defaultTextStyles(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface).padding(16.dp),
                        ) { content() }
                    }
                }
            }
        try {
            val testScene = DetailActionTestScene(scene)
            testScene.advanceFrames(12)
            assertions(testScene)
        } finally {
            scene.close()
        }
    }
}

private class DetailActionTestScene(
    private val scene: ImageComposeScene,
) {
    private var frameTimeNanos = 0L

    suspend fun advanceFrames(count: Int) {
        repeat(count) {
            frameTimeNanos += 16_666_667L
            scene.render(frameTimeNanos).close()
            yield()
        }
    }

    fun capture(name: String) {
        val directory = Path.of("build", "reports", "comic-details-ui")
        Files.createDirectories(directory)
        scene.render(frameTimeNanos).use { rendered ->
            assertNotNull(rendered.encodeToData(EncodedImageFormat.PNG)).use { png ->
                Files.write(directory.resolve("$name.png"), png.bytes)
            }
        }
    }

    private fun nodes(): List<SemanticsNode> =
        scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.descendantsIncludingSelf() }

    fun requireButton(label: String): SemanticsNode {
        val matches =
            nodes().filter { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.descendantsIncludingSelf().any { it.hasText(label) }
            }
        assertEquals(1, matches.size, "Expected exactly one visible button labeled '$label'")
        return matches.single()
    }

    fun requireVisibleActions(
        fixtures: List<DetailActionFixture>,
        viewport: DetailActionViewport,
    ): List<SemanticsNode> {
        assertEquals(
            fixtures.size,
            nodes().count { it.config.getOrNull(SemanticsProperties.Role) == Role.Button },
            "$viewport: every supplied action must be a button without an additional overflow menu",
        )
        val buttons =
            fixtures.map { fixture ->
                requireButton(fixture.label).also { button ->
                    assertFullyVisible(button, viewport, fixture.label)
                    assertTouchSized(button, viewport, fixture.label)
                    assertReadableLabel(button, fixture.label, viewport)
                    assertEquals(fixture.selected, button.config.getOrNull(SemanticsProperties.Selected), fixture.label)
                    val descendants = button.descendantsIncludingSelf()
                    val clickTargets = descendants.filter { it.config.getOrNull(SemanticsActions.OnClick) != null }
                    if (fixture.enabled) {
                        assertNull(button.config.getOrNull(SemanticsProperties.Disabled), fixture.label)
                        assertEquals(1, clickTargets.size, "${fixture.label}: expected one direct action target")
                        assertFullyVisible(clickTargets.single(), viewport, fixture.label)
                        assertTouchSized(clickTargets.single(), viewport, fixture.label)
                    } else {
                        assertNotNull(button.config.getOrNull(SemanticsProperties.Disabled), fixture.label)
                        assertTrue(clickTargets.isEmpty(), "${fixture.label}: disabled actions must not expose OnClick")
                        assertTrue(
                            descendants.none { it.config.getOrNull(SemanticsActions.OnLongClick) != null },
                            "${fixture.label}: disabled actions must not expose OnLongClick",
                        )
                    }
                }
            }
        buttons.forEachIndexed { index, button ->
            buttons.drop(index + 1).forEach { other ->
                val overlap = button.boundsInRoot.intersect(other.boundsInRoot)
                assertFalse(
                    overlap.width > 1F && overlap.height > 1F,
                    "$viewport: action targets overlap: ${button.boundsInRoot} and ${other.boundsInRoot}",
                )
            }
        }
        if (viewport.width <= 390 && fixtures.size > 6) {
            assertTrue(
                buttons.map { it.boundsInRoot.top }.distinct().size > 1,
                "$viewport: phone layouts must wrap visible actions onto multiple rows",
            )
        }
        return buttons
    }

    suspend fun tap(node: SemanticsNode) {
        val position = node.boundsInRoot.center
        val timeMillis = frameTimeNanos / 1_000_000L
        scene.sendPointerEvent(PointerEventType.Press, position, timeMillis = timeMillis, type = PointerType.Touch)
        scene.sendPointerEvent(
            PointerEventType.Release,
            position,
            timeMillis = timeMillis + 1,
            type = PointerType.Touch,
        )
        advanceFrames(3)
    }
}

private fun assertFullyVisible(node: SemanticsNode, viewport: DetailActionViewport, label: String) {
    val bounds = node.boundsInRoot
    assertTrue(bounds.width > 0F && bounds.height > 0F, "$viewport: '$label' has no visible bounds: $bounds")
    assertTrue(
        bounds.left >= 15F && bounds.top >= 15F &&
            bounds.right <= viewport.width - 15F && bounds.bottom <= viewport.height - 15F,
        "$viewport: '$label' overflows the padded content: $bounds",
    )
    assertTrue(
        abs(bounds.width - node.size.width) <= 1F && abs(bounds.height - node.size.height) <= 1F,
        "$viewport: '$label' is clipped: visible=$bounds, measured=${node.size}",
    )
}

private fun assertTouchSized(node: SemanticsNode, viewport: DetailActionViewport, label: String) {
    assertTrue(
        node.boundsInRoot.width >= 48F && node.boundsInRoot.height >= 48F,
        "$viewport: '$label' must have at least a 48 x 48 dp touch target: ${node.boundsInRoot}",
    )
}

private fun assertReadableLabel(button: SemanticsNode, label: String, viewport: DetailActionViewport) {
    val textNodes = button.descendantsIncludingSelf().filter { it.hasText(label) }
    assertEquals(1, textNodes.size, "$viewport: '$label' must have a persistent visible text label")
    val textNode = textNodes.single()
    assertFullyVisible(textNode, viewport, label)
    val layouts = mutableListOf<TextLayoutResult>()
    val getLayout = assertNotNull(textNode.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action)
    assertTrue(getLayout(layouts))
    val observed = layouts.single { it.layoutInput.text.text == label }
    // Plain-string BasicText semantics can rebuild using a wider incoming maxWidth.
    // Remeasure at the rendered node width so overflowing glyphs cannot pass unnoticed.
    val input = observed.layoutInput
    val layout =
        TextMeasurer(
            input.fontFamilyResolver,
            input.defaultLocaleList,
            input.density,
            input.layoutDirection,
            cacheSize = 0,
        ).measure(
            text = input.text,
            style = input.style,
            overflow = input.overflow,
            softWrap = input.softWrap,
            maxLines = input.maxLines,
            placeholders = input.placeholders,
            constraints = input.constraints.copy(minWidth = observed.size.width, maxWidth = observed.size.width),
        )
    assertEquals(observed.lineCount, layout.lineCount, "$viewport: '$label' has inconsistent line wrapping")
    assertTrue(layout.lineCount > 0, "$viewport: '$label' is empty")
    assertTrue(layout.multiParagraph.height <= observed.size.height + 1F, "$viewport: '$label' is vertically clipped")
    repeat(layout.lineCount) { line ->
        assertTrue(
            layout.getLineLeft(line) >= -1F && layout.getLineRight(line) <= observed.size.width + 1F,
            "$viewport: line ${line + 1} of '$label' overflows its measured width",
        )
        assertFalse(layout.isLineEllipsized(line), "$viewport: '$label' is ellipsized")
    }
    assertEquals(label.length, layout.getLineEnd(layout.lineCount - 1), "$viewport: '$label' is truncated")
}

private fun SemanticsNode.hasText(text: String): Boolean =
    config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true

private fun SemanticsNode.descendantsIncludingSelf(): List<SemanticsNode> =
    buildList {
        add(this@descendantsIncludingSelf)
        children.forEach { addAll(it.descendantsIncludingSelf()) }
    }

private fun detailActionViewports(): List<DetailActionViewport> =
    listOf(320, 390, 648, 1080).flatMap { width ->
        listOf(1F, 2F).map { fontScale -> DetailActionViewport(width, fontScale) }
    }

private data class DetailActionViewport(
    val width: Int,
    val fontScale: Float,
    val height: Int = 1800,
)

private data class DetailActionFixture(
    val key: String,
    val label: String,
    val selected: Boolean = false,
    val enabled: Boolean = true,
) {
    fun action(onClick: () -> Unit): ComicDetailAction =
        ComicDetailAction(
            key = key,
            icon = MiuixIcons.Symbol.Favorites.vector,
            label = label,
            selected = selected,
            enabled = enabled,
            onClick = onClick,
        )
}
