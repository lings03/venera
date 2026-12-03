
package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.Density
import com.lings.venera.i18n.LocalResourceLocale
import com.lings.venera.i18n.TagSuggestion
import com.lings.venera.settings.SearchHistoryEntry
import com.lings.venera.ui.LocalVisualEffectsEnabled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import java.util.Locale
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SearchPageInteractionTest {
    @Test
    fun searchControlsRemainVisibleAndReceiveOnlyTheirOwnPointerActionsAcrossLayouts() =
        runBlocking {
            for (width in listOf(320, 360, 1280)) {
                for (fontScale in listOf(1F, 1.6F, 2F)) {
                    for (locale in listOf(Locale.US, Locale.SIMPLIFIED_CHINESE)) {
                        for (theme in listOf(ColorSchemeMode.Light, ColorSchemeMode.Dark)) {
                            verifySearchControls(SearchControlViewport(width, fontScale, locale, theme))
                        }
                    }
                }
            }
        }
}

private suspend fun verifySearchControls(viewport: SearchControlViewport) =
    withContext(Dispatchers.Swing) {
        val originalLocale = Locale.getDefault()
        val chinese = viewport.locale == Locale.SIMPLIFIED_CHINESE
        val keyword =
            if (chinese) {
                "\u8FD9\u662F\u4E00\u4E2A\u975E\u5E38\u957F\u7684\u6F2B\u753B\u6807\u9898\u548C" +
                    "\u4F5C\u8005\u641C\u7D22\u8BCD，\u7A84\u5C4F\u4E0E\u5927\u5B57\u4F53\u4E0B\u4E5F" +
                    "\u4E0D\u80FD\u6324\u6389\u5220\u9664\u6309\u94AE，\u5386\u53F2\u8BB0\u5F55\u4ECD" +
                    "\u53EF\u76F4\u63A5\u641C\u7D22"
            } else {
                "A very long comic title and author search that must leave the entire history delete action visible"
            }
        val suggestion =
            TagSuggestion(
                namespace = "artist",
                tag =
                    if (chinese) {
                        "\u8FD9\u662F\u4E00\u4E2A\u9700\u8981\u6362\u884C\u663E\u793A\u7684\u5F88\u957F" +
                            "\u7684\u6807\u7B7E\u5EFA\u8BAE，\u5728\u7A84\u5C4F\u548C\u5927\u5B57\u4F53\u65F6" +
                            "\u4E5F\u5E94\u5B8C\u6574\u4FDD\u7559\u53EF\u70B9\u51FB\u533A\u57DF"
                    } else {
                        "A long suggested tag that wraps across several lines on a narrow screen with larger text"
                    },
                translation =
                    if (chinese) {
                        "\u8FD9\u6BB5\u8F83\u957F\u7684\u7FFB\u8BD1\u6458\u8981\u4E5F\u5E94\u8BE5\u80FD" +
                            "\u591F\u70B9\u51FB，\u5E76\u4E14\u53EA\u9009\u62E9\u5BF9\u5E94\u7684\u6807\u7B7E" +
                            "\u5EFA\u8BAE"
                    } else {
                        "A translated description that remains part of the same selectable suggestion"
                    },
            )
        val deleteLabel = if (chinese) "\u5220\u9664" else "Delete"
        val clearLabel = if (chinese) "\u6E05\u9664\u641C\u7D22\u5386\u53F2" else "Clear Search History"
        val previousLabel = if (chinese) "\u4E0A\u4E00\u9875" else "Previous"
        val nextLabel = if (chinese) "\u524D\u8FDB" else "Next"
        val deleted = mutableListOf<String>()
        val searched = mutableListOf<String>()
        val copied = mutableListOf<String>()
        val selected = mutableListOf<TagSuggestion>()
        var clears = 0
        var previousClicks = 0
        var nextClicks = 0
        var previousEnabled by mutableStateOf(true)
        var nextEnabled by mutableStateOf(true)

        Locale.setDefault(viewport.locale)
        var imageScene: ImageComposeScene? = null
        try {
            val renderedScene =
                ImageComposeScene(
                    width = viewport.width,
                    height = viewport.height,
                    density = Density(1F, viewport.fontScale),
                    coroutineContext = Dispatchers.Swing,
                ) {
                    CompositionLocalProvider(
                        LocalVisualEffectsEnabled provides false,
                        LocalResourceLocale provides viewport.locale.toString(),
                    ) {
                        MiuixTheme(
                            controller = ThemeController(colorSchemeMode = viewport.theme),
                            textStyles = defaultTextStyles(),
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                SearchHistory(
                                    history = listOf(SearchHistoryEntry(keyword)),
                                    onClear = { clears++ },
                                    onCopy = { copied += it },
                                    onDelete = { deleted += it.keyword },
                                    onSearch = { searched += it.keyword },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                SearchPagination(
                                    page = 12345,
                                    previousEnabled = previousEnabled,
                                    nextEnabled = nextEnabled,
                                    onPrevious = { previousClicks++ },
                                    onNext = { nextClicks++ },
                                )
                                SearchSuggestions(
                                    suggestions = listOf(suggestion),
                                    onSuggestionClick = { selected += it },
                                    modifier = Modifier.weight(1F),
                                )
                            }
                        }
                    }
                }
            imageScene = renderedScene
            val scene = SearchControlTestScene(renderedScene, viewport)
            scene.advanceFrames(12)

            val historyAction = scene.requireTextAction(keyword)
            val historyText = scene.requireText(keyword)
            val deleteAction = scene.requireIconButton(deleteLabel)
            scene.assertVisible(historyAction, "history search")
            scene.assertVisible(historyText, "history text")
            scene.assertTouchSized(deleteAction, deleteLabel)
            assertTrue(
                historyText.boundsInRoot.right <= deleteAction.boundsInRoot.left + 1F,
                "$viewport: long history text overlaps or squeezes its delete action",
            )
            assertTrue(
                deleteAction.boundsInRoot.right <= historyAction.boundsInRoot.right + 1F,
                "$viewport: the delete action escapes the history chip",
            )

            // Hit the touch target away from the small glyph, including all four corners.
            val deleteBounds = deleteAction.boundsInRoot
            for (x in listOf(deleteBounds.left + 8F, deleteBounds.right - 8F)) {
                for (y in listOf(deleteBounds.top + 8F, deleteBounds.bottom - 8F)) {
                    scene.tapAt(Offset(x, y))
                }
            }
            assertEquals(List(4) { keyword }, deleted, "$viewport: the full delete target must receive taps")
            assertTrue(searched.isEmpty(), "$viewport: deleting history must not submit its parent search action")
            assertTrue(copied.isEmpty(), "$viewport: a delete tap must not invoke history long press")
            scene.tapAt(historyText.boundsInRoot.center)
            assertEquals(listOf(keyword), searched, "$viewport: tapping the history text must search exactly once")
            assertEquals(4, deleted.size, "$viewport: tapping history text must not delete it")
            assertTrue(copied.isEmpty(), "$viewport: a history tap must not invoke its copy action")

            val clearAction = scene.requireIconButton(clearLabel)
            scene.assertTouchSized(clearAction, clearLabel)
            scene.tapAt(clearAction.boundsInRoot.center)
            assertEquals(1, clears, "$viewport: clear history must remain directly clickable")
            assertEquals(4, deleted.size, "$viewport: clear history must not delete a single item")
            assertEquals(1, searched.size, "$viewport: clear history must not submit a search")

            val previous = scene.requireIconButton(previousLabel)
            val next = scene.requireIconButton(nextLabel)
            val page = scene.requireText("12345")
            scene.assertTouchSized(previous, previousLabel)
            scene.assertTouchSized(next, nextLabel)
            scene.assertVisible(page, "page number")
            assertTrue(
                previous.boundsInRoot.right <= page.boundsInRoot.left + 1F &&
                    page.boundsInRoot.right <= next.boundsInRoot.left + 1F,
                "$viewport: pagination actions and page number overlap",
            )
            scene.tapAt(previous.boundsInRoot.center)
            assertEquals(1 to 0, previousClicks to nextClicks, "$viewport: Previous invoked the wrong callback")
            scene.tapAt(next.boundsInRoot.center)
            assertEquals(1 to 1, previousClicks to nextClicks, "$viewport: Next invoked the wrong callback")

            previousEnabled = false
            nextEnabled = false
            scene.advanceFrames(3)
            for (label in listOf(previousLabel, nextLabel)) {
                val disabled = scene.requireIconButton(label)
                scene.assertTouchSized(disabled, label)
                assertNotNull(
                    disabled.config.getOrNull(SemanticsProperties.Disabled),
                    "$viewport: $label is not disabled",
                )
                scene.tapAt(disabled.boundsInRoot.center)
            }
            assertEquals(1 to 1, previousClicks to nextClicks, "$viewport: disabled pagination accepted pointer input")
            nextEnabled = true
            scene.advanceFrames(3)
            scene.tapAt(scene.requireIconButton(nextLabel).boundsInRoot.center)
            assertEquals(1 to 2, previousClicks to nextClicks, "$viewport: re-enabled Next did not recover")

            val suggestionAction = scene.requireTextAction(suggestion.tag)
            val suggestionText = scene.requireText(suggestion.tag)
            val summary = scene.requireText("${suggestion.translation} · ${suggestion.namespace}")
            scene.assertTouchSized(suggestionAction, "suggestion")
            scene.assertVisible(suggestionText, "long suggestion title")
            scene.assertVisible(summary, "long suggestion summary")
            for (textNode in listOf(suggestionText, summary)) {
                val actionBounds = suggestionAction.boundsInRoot
                val textBounds = textNode.boundsInRoot
                assertTrue(
                    textBounds.left >= actionBounds.left - 1F && textBounds.right <= actionBounds.right + 1F &&
                        textBounds.top >= actionBounds.top - 1F && textBounds.bottom <= actionBounds.bottom + 1F,
                    "$viewport: suggestion text lies outside its clickable card",
                )
                scene.tapAt(textBounds.center)
            }
            assertEquals(
                listOf(suggestion, suggestion),
                selected,
                "$viewport: title and summary must select the same tag",
            )
            assertEquals(1, searched.size, "$viewport: selecting a suggestion must not activate history")
            assertEquals(1 to 2, previousClicks to nextClicks, "$viewport: selecting a suggestion must not paginate")
        } finally {
            imageScene?.close()
            Locale.setDefault(originalLocale)
        }
    }

private class SearchControlTestScene(
    private val scene: ImageComposeScene,
    private val viewport: SearchControlViewport,
) {
    private var frameTimeNanos = 0L

    suspend fun advanceFrames(count: Int) {
        repeat(count) {
            frameTimeNanos += 16_666_667L
            scene.render(frameTimeNanos).close()
            yield()
        }
    }

    private fun nodes(): List<SemanticsNode> =
        scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.searchControlDescendants() }

    fun requireText(text: String): SemanticsNode {
        val matches = nodes().filter { it.hasSearchControlText(text) }
        assertEquals(1, matches.size, "$viewport: expected one visible text node for '$text'")
        return matches.single()
    }

    fun requireTextAction(text: String): SemanticsNode {
        val matches =
            nodes().filter { node ->
                node.config.getOrNull(SemanticsActions.OnClick) != null &&
                    node.searchControlDescendants().any { it.hasSearchControlText(text) }
            }
        assertEquals(1, matches.size, "$viewport: expected one direct click action containing '$text'")
        return matches.single()
    }

    fun requireIconButton(label: String): SemanticsNode {
        val matches =
            nodes().filter { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.searchControlDescendants().any {
                        it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
                    }
            }
        assertEquals(1, matches.size, "$viewport: expected one directly visible icon button labeled '$label'")
        return matches.single()
    }

    fun assertVisible(node: SemanticsNode, label: String) {
        val bounds = node.boundsInRoot
        assertTrue(bounds.width > 0F && bounds.height > 0F, "$viewport: $label has empty bounds: $bounds")
        assertTrue(
            bounds.left >= 15F && bounds.right <= viewport.width - 15F &&
                bounds.top >= 0F && bounds.bottom <= viewport.height,
            "$viewport: $label extends beyond the content viewport: $bounds",
        )
        assertTrue(
            abs(bounds.width - node.size.width) <= 1F && abs(bounds.height - node.size.height) <= 1F,
            "$viewport: $label is clipped: visible=$bounds, measured=${node.size}",
        )
    }

    fun assertTouchSized(node: SemanticsNode, label: String) {
        assertVisible(node, label)
        assertTrue(
            node.boundsInRoot.width >= 48F && node.boundsInRoot.height >= 48F,
            "$viewport: $label must retain a 48 x 48 dp target: ${node.boundsInRoot}",
        )
    }

    suspend fun tapAt(position: Offset) {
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

private fun SemanticsNode.hasSearchControlText(text: String): Boolean =
    config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true

private fun SemanticsNode.searchControlDescendants(): List<SemanticsNode> =
    buildList {
        add(this@searchControlDescendants)
        children.forEach { addAll(it.searchControlDescendants()) }
    }

private data class SearchControlViewport(
    val width: Int,
    val fontScale: Float,
    val locale: Locale,
    val theme: ColorSchemeMode,
    val height: Int = 1600,
)
