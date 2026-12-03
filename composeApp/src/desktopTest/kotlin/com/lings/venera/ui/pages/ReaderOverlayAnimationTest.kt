package com.lings.venera.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.yield
import org.jetbrains.skia.EncodedImageFormat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ReaderOverlayAnimationTest {
    @Test
    fun topBarGradientExtendsBeyondItsBoundsThroughoutTheSlide() =
        runBlocking(Dispatchers.Swing) {
            var visible by mutableStateOf(false)
            val scene =
                ImageComposeScene(640, 480, density = Density(1F), coroutineContext = Dispatchers.Swing) {
                    MiuixTheme(controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light)) {
                        Box(Modifier.fillMaxSize().background(Color(0xFF204080))) {
                            ReaderControlOverlays(
                                visible = visible,
                                title = "Animation test",
                                backdrop = null,
                                currentPage = 1,
                                pageCount = 10,
                                rightToLeft = false,
                                actions = emptyList(),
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
                    }
                }
            try {
                var time = 0L
                repeat(4) {
                    time += 16_666_667L
                    scene.render(time).close()
                    yield()
                }
                visible = true
                for (frame in 1..50) {
                    time += 16_666_667L
                    Snapshot.sendApplyNotifications()
                    scene.render(time).use { rendered ->
                        if (frame in listOf(8, 12, 18, 50)) {
                            val title =
                                scene.semanticsOwners
                                    .flatMap { it.unmergedRootSemanticsNode.descendants() }
                                    .first { node ->
                                        node.config.getOrNull(SemanticsProperties.Text)?.any {
                                            it.text ==
                                                "Animation test"
                                        } ==
                                            true &&
                                            node.boundsInRoot.height > 0F
                                    }
                            val sampleY = (title.boundsInRoot.center.y + 28F + 2F).roundToInt().coerceIn(0, 479)
                            assertNotNull(rendered.encodeToData(EncodedImageFormat.PNG)).use { encoded ->
                                val pixels = ByteArrayInputStream(encoded.bytes).use(ImageIO::read)
                                val red = pixels.getRGB(200, sampleY) shr 16 and 255
                                assertTrue(red > 36, "Header gradient clipped during frame $frame at y=$sampleY: $red")
                                System.getenv("VENERA_TEST_SCREENSHOT_DIR")?.let { directory ->
                                    val path = Path.of(directory)
                                    Files.createDirectories(path)
                                    Files.write(path.resolve("reader-controls-enter-$frame.png"), encoded.bytes)
                                }
                            }
                        }
                    }
                    yield()
                }
            } finally {
                scene.close()
            }
        }
}

private fun SemanticsNode.descendants(): List<SemanticsNode> = listOf(this) + children.flatMap { it.descendants() }
