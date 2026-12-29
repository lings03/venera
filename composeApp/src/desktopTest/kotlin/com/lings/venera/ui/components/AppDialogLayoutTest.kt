
package com.lings.venera.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.lings.venera.ui.LocalVisualEffectsEnabled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AppDialogLayoutTest {
    @Test
    fun longContentKeepsActionsReadableAndClickable() =
        runBlocking {
            val viewports =
                listOf(
                    DialogViewport(width = 320, height = 640, fontScale = 1.6F),
                    DialogViewport(width = 640, height = 400, fontScale = 1.4F),
                )
            viewports.forEach { viewport ->
                var confirmations = 0
                var dismissals = 0
                withDialogScene(
                    viewport = viewport,
                    content = {
                        AppDialog(
                            show = true,
                            title = "Review imported configuration",
                            dismissText = DISMISS_LABEL,
                            confirmText = CONFIRM_LABEL,
                            onDismissRequest = { dismissals++ },
                            onConfirm = { confirmations++ },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                repeat(20) { index ->
                                    Text(
                                        "Option ${index + 1}: This explanation wraps in a narrow window " +
                                            "and must remain scrollable without covering the dialog actions.",
                                    )
                                }
                            }
                        }
                    },
                ) { scene ->
                    val confirm = scene.requireVisibleButton(CONFIRM_LABEL, viewport)
                    val dismiss = scene.requireVisibleButton(DISMISS_LABEL, viewport)
                    assertReadableLabel(confirm, CONFIRM_LABEL)
                    assertReadableLabel(dismiss, DISMISS_LABEL)

                    val scrollableBody =
                        scene.nodes().firstOrNull { node ->
                            node.config
                                .getOrNull(SemanticsProperties.VerticalScrollAxisRange)
                                ?.maxValue()
                                ?.let { it > 0F } == true && node.boundsInRoot.height > 0F
                        }
                    assertNotNull(scrollableBody, "$viewport: the long dialog body must have a scroll viewport")
                    val actionTop = minOf(confirm.boundsInRoot.top, dismiss.boundsInRoot.top)
                    assertTrue(
                        scrollableBody.boundsInRoot.bottom <= actionTop + 1F,
                        "$viewport: the scrollable body overlaps the action area",
                    )

                    scene.tap(confirm)
                    assertEquals(1, confirmations, "$viewport: the visible confirmation button did not receive a tap")
                    assertEquals(0, dismissals, "$viewport: tapping confirmation dismissed the dialog instead")
                    scene.tap(dismiss)
                    assertEquals(1, dismissals, "$viewport: the visible dismissal button did not receive a tap")
                    assertEquals(1, confirmations, "$viewport: tapping dismissal invoked confirmation")
                }
            }
        }

    @Test
    fun customLazyBodyHasBoundedHeightAndCanReachItsLastItem() =
        runBlocking {
            val viewport = DialogViewport(width = 320, height = 480, fontScale = 1.6F)
            val listState = LazyListState()
            var confirmations = 0
            var dismissals = 0
            withDialogScene(
                viewport = viewport,
                content = {
                    AppDialog(
                        show = true,
                        title = "Choose an option",
                        dismissText = "Cancel",
                        confirmText = "Confirm",
                        scrollable = false,
                        onDismissRequest = { dismissals++ },
                        onConfirm = { confirmations++ },
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth().weight(1F, fill = false),
                        ) {
                            items(40) { index ->
                                Text(
                                    text = "Option ${index + 1}",
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                )
                            }
                        }
                    }
                },
            ) { scene ->
                assertTrue(
                    listState.layoutInfo.viewportSize.height in 1..viewport.height,
                    "The custom LazyColumn must receive a nonzero, bounded height",
                )
                assertTrue(listState.canScrollForward, "The list fixture must exceed the available dialog body height")
                listState.scrollToItem(39)
                scene.advanceFrames(12)

                val lastItem = scene.nodes().single { it.hasText("Option 40") }
                assertFullyVisible(lastItem, viewport, "last list item")
                val confirm = scene.requireVisibleButton("Confirm", viewport)
                val dismiss = scene.requireVisibleButton("Cancel", viewport)
                assertTrue(
                    lastItem.boundsInRoot.bottom <= minOf(confirm.boundsInRoot.top, dismiss.boundsInRoot.top) + 1F,
                    "The last list item is covered by the fixed dialog actions",
                )
                scene.tap(confirm)
                scene.tap(dismiss)
                assertEquals(1, confirmations)
                assertEquals(1, dismissals)
            }
        }
}

private suspend fun withDialogScene(
    viewport: DialogViewport,
    content: @Composable () -> Unit,
    assertions: suspend (DialogTestScene) -> Unit,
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
                        controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light),
                        textStyles = defaultTextStyles(),
                    ) {
                        AppUiHost(content = content)
                    }
                }
            }
        try {
            val testScene = DialogTestScene(scene)
            testScene.advanceFrames(90)
            assertions(testScene)
        } finally {
            scene.close()
        }
    }
}

private class DialogTestScene(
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

    fun nodes(): List<SemanticsNode> =
        scene.semanticsOwners.flatMap { owner -> owner.unmergedRootSemanticsNode.descendantsIncludingSelf() }

    fun requireVisibleButton(
        label: String,
        viewport: DialogViewport,
    ): SemanticsNode {
        val buttons =
            nodes().filter { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                    node.config.getOrNull(SemanticsActions.OnClick) != null &&
                    node.descendantsIncludingSelf().any { it.hasText(label) }
            }
        assertEquals(1, buttons.size, "$viewport: expected one actionable button with label '$label'")
        return buttons.single().also { assertFullyVisible(it, viewport, label) }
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

private fun assertFullyVisible(
    node: SemanticsNode,
    viewport: DialogViewport,
    label: String,
) {
    val bounds = node.boundsInRoot
    assertTrue(bounds.width > 0F && bounds.height > 0F, "$viewport: '$label' has no visible bounds: $bounds")
    assertTrue(
        bounds.left >= -1F && bounds.top >= -1F &&
            bounds.right <= viewport.width + 1F && bounds.bottom <= viewport.height + 1F,
        "$viewport: '$label' falls outside the window: $bounds",
    )
    assertTrue(
        abs(bounds.width - node.size.width) <= 1F && abs(bounds.height - node.size.height) <= 1F,
        "$viewport: '$label' is clipped: visible=$bounds, measured=${node.size}",
    )
}

private fun assertReadableLabel(
    button: SemanticsNode,
    label: String,
) {
    val layouts = mutableListOf<TextLayoutResult>()
    button.descendantsIncludingSelf().forEach { node ->
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { getLayout ->
            assertTrue(getLayout(layouts))
        }
    }
    val labelLayouts = layouts.filter { it.layoutInput.text.text == label }
    assertTrue(labelLayouts.isNotEmpty(), "No text layout was available for '$label'")
    labelLayouts.forEach { observed ->
        val layout = observed.atMeasuredWidth()
        assertEquals(observed.lineCount, layout.lineCount, "The reported line breaks differ for '$label'")
        assertTrue(
            layout.multiParagraph.height <= observed.size.height + 1F,
            "The button label '$label' exceeds its measured height",
        )
        repeat(layout.lineCount) { line ->
            val left = layout.getLineLeft(line)
            val right = layout.getLineRight(line)
            assertTrue(
                left >= -1F && right <= observed.size.width + 1F,
                "Line ${line + 1} of '$label' exceeds width ${observed.size.width}: [$left, $right]",
            )
            assertFalse(layout.isLineEllipsized(line), "The button label '$label' is ellipsized")
        }
        assertEquals(label.length, layout.getLineEnd(layout.lineCount - 1), "The label '$label' is incomplete")
        repeat((layout.lineCount - 1).coerceAtLeast(0)) { line ->
            val end = layout.getLineEnd(line, visibleEnd = true)
            val splitsWord = end in 1 until label.length && label[end - 1].isLetter() && label[end].isLetter()
            assertFalse(splitsWord, "The button label '$label' wraps inside a word on line ${line + 1}")
        }
    }
}

private fun TextLayoutResult.atMeasuredWidth(): TextLayoutResult {
    // BasicText's plain-string semantics reuses the incoming maxWidth when rebuilding MultiParagraph,
    // even when its rendered node is narrower. Check glyphs at the node's measured width instead.
    val input = layoutInput
    return TextMeasurer(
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
        constraints = input.constraints.copy(minWidth = size.width, maxWidth = size.width),
    )
}

private fun SemanticsNode.hasText(text: String): Boolean =
    config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true

private fun SemanticsNode.descendantsIncludingSelf(): List<SemanticsNode> =
    buildList {
        add(this@descendantsIncludingSelf)
        children.forEach { addAll(it.descendantsIncludingSelf()) }
    }

private data class DialogViewport(
    val width: Int,
    val height: Int,
    val fontScale: Float,
)

private const val DISMISS_LABEL = "Keep editing"
private const val CONFIRM_LABEL = "Save changes"
