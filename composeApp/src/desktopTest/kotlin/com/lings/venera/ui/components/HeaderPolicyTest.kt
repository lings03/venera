
package com.lings.venera.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.more_4bab2d
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.vector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.jetbrains.compose.resources.getString
import org.jetbrains.skia.EncodedImageFormat
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Settings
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

class HeaderPolicyTest {
    @Test
    fun overflowKeepsTwoButtonsAndPreservesActionsAndDisabledState() =
        withHeader { header ->
            assertEquals(2, header.buttons().size)
            header.click("Folder")
            assertEquals("folder", header.lastAction)
            header.click(getString(Res.string.more_4bab2d))
            header.frames()
            assertTrue(header.hasText("Sync"))
            assertTrue(header.hasText("Filter"))
            assertTrue(header.hasText("Settings"))
            assertTrue(
                header.nodes().any {
                    it.config.getOrNull(SemanticsProperties.Disabled) != null &&
                        it.headerNodes().any { child -> child.hasLabel("Settings") }
                },
            )
            header.click("Sync")
            header.frames()
            assertEquals("sync", header.lastAction)
            assertFalse(header.hasText("Sync"))
            assertEquals(2, header.buttons().size)
        }

    @Test
    fun titlesAndSubtitlesAvoidControlsOnNarrowScreensAndLargeFonts() {
        for (fontScale in listOf(1f, 1.5f)) {
            withHeader(fontScale) { header ->
                for (navigation in listOf(null, TopBarNavigation.Back, TopBarNavigation.Close)) {
                    header.navigation = navigation
                    header.frames()
                    assertEquals(if (navigation == null) 2 else 3, header.buttons().size)
                    val title = header.compactText("收藏")
                    val subtitle = header.compactText(LONG_SUBTITLE)
                    val controls = header.buttons().map { it.boundsInRoot }
                    for (text in listOf(title, subtitle)) {
                        val bounds = text.boundsInRoot
                        assertTrue(bounds.width > 0f)
                        assertTrue(bounds.left >= 0 && bounds.right <= 320)
                        assertTrue(
                            controls.none { it.overlaps(bounds) },
                            "Text overlaps a header control: $bounds / $controls",
                        )
                    }
                    val layouts = mutableListOf<TextLayoutResult>()
                    val getLayout =
                        assertNotNull(subtitle.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action)
                    assertTrue(getLayout(layouts))
                    assertEquals(1, layouts.single().lineCount)
                    header.snapshot("header-$fontScale-${navigation ?: "root"}")
                }
            }
        }
    }

    @Test
    fun folderAndNestedFilterMenusWorkWithTheSameTwoButtonLimit() =
        withHeader { header ->
            header.nested = true
            header.frames()
            assertEquals(2, header.buttons().size)
            header.click("Folder")
            header.frames()
            header.click("Network folder")
            header.frames()
            assertEquals("network", header.lastAction)
            header.click(getString(Res.string.more_4bab2d))
            header.frames()
            header.click("Filter")
            header.frames()
            header.click("Unread")
            header.frames()
            assertEquals("unread", header.lastAction)
            assertFalse(header.hasText("Unread"))
            assertEquals(2, header.buttons().size)
        }
}

private const val LONG_SUBTITLE = "Network"

private fun withHeader(fontScale: Float = 1f, assertions: suspend (PolicyHeaderScene) -> Unit) =
    runBlocking {
        withContext(Dispatchers.Swing) {
            val header = PolicyHeaderScene(fontScale)
            try {
                header.frames()
                assertions(header)
            } finally {
                header.scene.close()
                header.owner.navigationEventDispatcher.dispose()
            }
        }
    }

private class PolicyHeaderScene(
    fontScale: Float,
) {
    var navigation by mutableStateOf<TopBarNavigation?>(null)
    var nested by mutableStateOf(false)
    var lastAction = ""
    val owner =
        object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }
    private var time = 0L
    val scene =
        ImageComposeScene(320, 640, Density(1f, fontScale), coroutineContext = Dispatchers.Swing) {
            CompositionLocalProvider(
                LocalVisualEffectsEnabled provides false,
                LocalNavigationEventDispatcherOwner provides owner,
            ) {
                MiuixTheme(controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light)) {
                    AppUiHost {
                        PageScaffold(
                            title = "收藏",
                            subtitle = LONG_SUBTITLE,
                            navigation = navigation,
                            onBack = { lastAction = "back" },
                            actions = {
                                val folder =
                                    appMenuItem(
                                        text = "Folder",
                                        icon = MiuixIcons.Symbol.Folder.vector,
                                        onClick = { lastAction = "folder" },
                                    )
                                val sync =
                                    appMenuItem(
                                        text = "Sync",
                                        icon = MiuixIcons.Symbol.Refresh.vector,
                                        onClick = { lastAction = "sync" },
                                    )
                                val filter =
                                    appMenuItem(
                                        text = "Filter",
                                        icon = MiuixIcons.Symbol.Filter.vector,
                                        onClick = { lastAction = "filter" },
                                    )
                                val settings =
                                    appMenuItem(
                                        text = "Settings",
                                        icon = MiuixIcons.Symbol.Settings.vector,
                                        enabled = false,
                                        onClick = { lastAction = "settings" },
                                    )
                                if (nested) {
                                    AppTopBarActions(
                                        actions =
                                            listOf(
                                                folder.copy(
                                                    children =
                                                        listOf(
                                                            appMenuItem(
                                                                "Network folder",
                                                                MiuixIcons.Symbol.Folder.vector,
                                                                onClick = { lastAction = "network" },
                                                            ),
                                                        ),
                                                ),
                                            ),
                                        menuEntries =
                                            listOf(
                                                DropdownEntry(
                                                    items =
                                                        listOf(
                                                            filter.copy(
                                                                children =
                                                                    listOf(
                                                                        appMenuItem(
                                                                            text = "Unread",
                                                                            icon = MiuixIcons.Symbol.Filter.vector,
                                                                            onClick = { lastAction = "unread" },
                                                                        ),
                                                                    ),
                                                            ),
                                                            sync,
                                                        ),
                                                ),
                                            ),
                                    )
                                } else {
                                    AppTopBarActions(actions = listOf(folder, sync, filter, settings))
                                }
                            },
                        ) {}
                    }
                }
            }
        }

    suspend fun frames() {
        repeat(80) {
            time += 16_666_667L
            scene.render(time).close()
            yield()
        }
    }

    fun nodes(): List<SemanticsNode> = scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.headerNodes() }

    fun buttons(): List<SemanticsNode> = nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Button }

    fun hasText(text: String): Boolean =
        nodes().any { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any {
                it.text ==
                    text
            } ==
                true
        }

    fun compactText(text: String): SemanticsNode =
        nodes()
            .filter {
                it.boundsInRoot.width > 0f && it.boundsInRoot.height > 0f &&
                    it.config.getOrNull(SemanticsProperties.Text)?.any { value -> value.text == text } == true
            }.minBy { it.boundsInRoot.width }

    fun click(label: String) {
        val target =
            nodes()
                .filter { node ->
                    node.config.getOrNull(SemanticsActions.OnClick)?.action != null &&
                        node.headerNodes().any { it.hasLabel(label) }
                }.minByOrNull { it.boundsInRoot.width * it.boundsInRoot.height }
        checkNotNull(target) { "Missing action $label: ${nodes().map { it.config }}" }
        assertTrue(assertNotNull(target.config.getOrNull(SemanticsActions.OnClick)?.action).invoke())
    }

    fun snapshot(name: String) {
        val image = scene.render(time + 1)
        val data = requireNotNull(image.encodeToData(EncodedImageFormat.PNG))
        val directory = Path.of("build", "test-artifacts", "header-policy")
        Files.createDirectories(directory)
        Files.write(directory.resolve("$name.png"), data.bytes)
        data.close()
        image.close()
    }
}

private fun SemanticsNode.headerNodes(): List<SemanticsNode> = listOf(this) + children.flatMap { it.headerNodes() }

private fun SemanticsNode.hasLabel(label: String): Boolean =
    config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true ||
        config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
