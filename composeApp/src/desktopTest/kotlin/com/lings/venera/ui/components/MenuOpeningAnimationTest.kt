package com.lings.venera.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.vector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.yield
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MenuOpeningAnimationTest {
    @Test
    fun anchoredAndTransformMenusAnimateOnFirstOpenAndReopen() =
        runBlocking(Dispatchers.Swing) {
            for (transform in listOf(false, true)) {
                val owner =
                    object : NavigationEventDispatcherOwner {
                        override val navigationEventDispatcher = NavigationEventDispatcher()
                    }
                val input = DirectNavigationEventInput().also { owner.navigationEventDispatcher.addInput(it) }
                val scene =
                    ImageComposeScene(640, 480, density = Density(1F), coroutineContext = Dispatchers.Swing) {
                        CompositionLocalProvider(
                            LocalNavigationEventDispatcherOwner provides owner,
                            LocalVisualEffectsEnabled provides false,
                            LocalVeneraActionBar provides transform,
                        ) {
                            MiuixTheme(controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light)) {
                                AppUiHost {
                                    Box(Modifier.fillMaxSize()) {
                                        AppMenuButton(
                                            entries =
                                                listOf(
                                                    DropdownEntry(
                                                        items =
                                                            listOf(
                                                                DropdownItem(text = "First action", onClick = {}),
                                                                DropdownItem(text = "Second action", onClick = {}),
                                                            ),
                                                    ),
                                                ),
                                            modifier = Modifier.align(Alignment.TopEnd).padding(24.dp),
                                        ) {
                                            Icon(MiuixIcons.Symbol.More.vector, contentDescription = "Open menu")
                                        }
                                    }
                                }
                            }
                        }
                    }
                try {
                    var time = 0L

                    suspend fun frame() {
                        time += 16_666_667L
                        Snapshot.sendApplyNotifications()
                        scene.render(time).close()
                        yield()
                    }

                    fun menuNode(): SemanticsNode? =
                        scene.menuNodes().firstOrNull { node ->
                            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "First action" } == true
                        }
                    repeat(6) { frame() }
                    repeat(2) { cycle ->
                        val trigger =
                            assertNotNull(
                                scene.menuNodes().firstOrNull { node ->
                                    "Open menu" in
                                        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                                },
                            )
                        val center = trigger.boundsInRoot.center
                        scene.sendPointerEvent(PointerEventType.Press, center, type = PointerType.Mouse)
                        scene.sendPointerEvent(PointerEventType.Release, center, type = PointerType.Mouse)
                        val opening = mutableListOf<Rect>()
                        repeat(80) { index ->
                            frame()
                            if (index < 20) menuNode()?.boundsInRoot?.let(opening::add)
                        }
                        val settled = assertNotNull(menuNode()).boundsInRoot
                        assertTrue(
                            opening.any { bounds ->
                                bounds.width > 0F && bounds.height > 0F &&
                                    (bounds.width < settled.width - 2F || bounds.height < settled.height - 2F)
                            },
                            "Menu opened at full size: transform=$transform cycle=$cycle early=$opening final=$settled",
                        )
                        input.backCompleted()
                        repeat(5) { frame() }
                        assertNotNull(menuNode(), "Closing menu disappeared before its animation")
                        repeat(75) { frame() }
                        assertNull(menuNode())
                    }
                } finally {
                    scene.close()
                    owner.navigationEventDispatcher.dispose()
                }
            }
        }
}

private fun ImageComposeScene.menuNodes(): List<SemanticsNode> {
    fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)
    return semanticsOwners.flatMap { nodes(it.unmergedRootSemanticsNode) }
}
