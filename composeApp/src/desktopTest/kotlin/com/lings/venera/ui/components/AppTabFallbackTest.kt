
package com.lings.venera.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.jetbrains.skia.EncodedImageFormat
import top.yukonga.miuix.kmp.glass.GlassTabRowDefaults
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AppTabFallbackTest {
    @Test
    fun sourceTabsRemainVisiblyPaintedWithoutABlurBackdrop() =
        runBlocking {
            withContext(Dispatchers.Swing) {
                for (width in listOf(320, 840)) {
                    for (mode in listOf(ColorSchemeMode.Light, ColorSchemeMode.Dark)) {
                        val expectedColors = mutableMapOf<String, Int>()
                        val scene =
                            ImageComposeScene(width, 100, Density(1F), coroutineContext = Dispatchers.Swing) {
                                MiuixTheme(
                                    controller = ThemeController(colorSchemeMode = mode),
                                    textStyles = defaultTextStyles(),
                                ) {
                                    val colors = GlassTabRowDefaults.neutralColors()
                                    expectedColors["All"] = colors.selectedContentColor.toArgb()
                                    expectedColors["Source"] = colors.contentColor.toArgb()
                                    CompositionLocalProvider(LocalAppTabSurfaceAlpha provides 0F) {
                                        Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface)) {
                                            AppTabRow(listOf("All", "Source"), 0, {})
                                        }
                                    }
                                }
                            }
                        try {
                            repeat(12) { index ->
                                scene.render((index + 1) * 16_666_667L).close()
                                yield()
                            }
                            val image = scene.render(220_000_000L)
                            val encoded = assertNotNull(image.encodeToData(EncodedImageFormat.PNG))
                            val pixels = ImageIO.read(ByteArrayInputStream(encoded.bytes))
                            encoded.close()
                            image.close()
                            val nodes = scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.tabDescendants() }
                            expectedColors.forEach { (label, expected) ->
                                val node =
                                    nodes.single {
                                        it.config.getOrNull(SemanticsProperties.Text)?.any { text ->
                                            text.text == label
                                        } == true
                                    }
                                val bounds = node.boundsInRoot
                                var painted = 0
                                for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
                                    for (x in bounds.left.toInt() until bounds.right.toInt()) {
                                        val pixel = pixels.getRGB(x, y)
                                        if (listOf(0, 8, 16).all { shift ->
                                                abs((pixel shr shift and 255) - (expected shr shift and 255)) < 24
                                            }
                                        ) {
                                            painted++
                                        }
                                    }
                                }
                                assertTrue(painted > 8, "$width/$mode: '$label' exists in semantics but is invisible")
                            }
                        } finally {
                            scene.close()
                        }
                    }
                }
            }
        }
}

private fun SemanticsNode.tabDescendants(): List<SemanticsNode> =
    buildList {
        add(this@tabDescendants)
        children.forEach { addAll(it.tabDescendants()) }
    }
