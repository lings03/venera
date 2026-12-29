
package com.lings.venera.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.lings.venera.ui.LocalVisualEffectsEnabled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.jetbrains.skia.EncodedImageFormat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertTrue

class TopAppBarRenderingTest {
    @Test
    fun emptyCompactPageDoesNotShowButtonSurfacesByDefault() =
        renderHeader { header ->
            val pixels = header.pixels("empty-top")
            // Keep both probes clear of the centred title and the 12 dp test icon.
            val y = header.contentTop / 2 + 12
            assertTrue(distance(pixels.getRGB(364, y), pixels.getRGB(120, y)) < 2)
        }

    @Test
    fun compactHeaderGradientOnlyAppearsAfterScrolling() =
        renderHeader { header ->
            header.showContent = true
            header.topBarColor = Color.White
            header.frames()
            val top = header.pixels("gradient-top")
            // Sample outside the title and buttons, with a contrasting page behind the band.
            val page = top.getRGB(32, 160)
            assertTrue(distance(top.getRGB(32, 16), page) < 2, "The band must be transparent at the top")
            header.listState.scrollToItem(0, 16)
            header.frames()
            val scrolled = header.pixels("gradient-scrolled")
            assertTrue(brightness(scrolled.getRGB(32, 16)) > brightness(page) + 10)
            header.listState.scrollToItem(0)
            header.frames()
            val returned = header.pixels("gradient-returned")
            assertTrue(distance(returned.getRGB(32, 16), page) < 2, "The band must fade out on return")
        }

    @Test
    fun buttonSurfacesFollowListScrollAndDisappearWhenReturningToTopOrClearingContent() =
        renderHeader { header ->
            header.showContent = true
            header.frames()
            val top = header.pixels("list-top")
            header.listState.scrollToItem(5)
            header.frames()
            val scrolled = header.pixels("list-scrolled")
            assertTrue(distance(top.getRGB(364, 40), scrolled.getRGB(364, 40)) > 12)
            header.listState.scrollToItem(0)
            header.frames()
            val returned = header.pixels("list-returned")
            assertTrue(distance(top.getRGB(364, 40), returned.getRGB(364, 40)) < 2)
            header.listState.scrollToItem(5)
            header.frames()
            header.showContent = false
            header.frames()
            val cleared = header.pixels("list-cleared")
            assertTrue(distance(top.getRGB(364, 40), cleared.getRGB(364, 40)) < 2)
        }

    @Test
    fun floatingButtonShadowExtendsBelowHeaderWithoutAHardCut() =
        renderHeader { header ->
            header.forceScrolled = true
            header.frames()
            val pixels = header.pixels("shadow-overflow")
            // Compare the actual bottom edge with the same row clear of the button.
            // MIUIX can change the compact bar height independently of the button.
            for (y in (header.contentTop - 1)..(header.contentTop + 4)) {
                assertTrue(
                    brightness(pixels.getRGB(364, y)) < brightness(pixels.getRGB(120, y)) - 0.5,
                    "Button shadow was clipped at y=$y, header height ${header.contentTop}",
                )
            }
        }

    @Test
    fun glassSamplesAndBlursTheContentScrollingBehindTheHeader() =
        renderHeader { header ->
            header.effects = true
            header.showContent = true
            header.pattern = Color.Red
            header.frames()
            header.listState.scrollToItem(5)
            header.frames()
            val red = header.pixels("glass-red")
            header.pattern = Color.Blue
            header.frames()
            val blue = header.pixels("glass-blue")
            assertTrue(
                distance(red.getRGB(364, 40), blue.getRGB(364, 40)) > 10,
                "The button must respond to a change in the actual page backdrop",
            )
            val backgroundDetail = edgeContrast(blue, 150)
            val glassDetail = edgeContrast(blue, 40)
            assertTrue(backgroundDetail > 50, "The source pattern must contain sharp edges")
            assertTrue(glassDetail < backgroundDetail / 4, "The button must blur the source pattern")
            header.effects = false
            header.frames()
            val fallback = header.pixels("glass-disabled")
            header.pattern = Color.Red
            header.frames()
            val fallbackRed = header.pixels("glass-disabled-red")
            assertTrue(distance(fallback.getRGB(364, 40), fallbackRed.getRGB(364, 40)) < 2)
        }
}

private fun renderHeader(assertions: suspend (HeaderScene) -> Unit) =
    runBlocking {
        withContext(Dispatchers.Swing) {
            val header = HeaderScene()
            try {
                header.frames()
                assertions(header)
            } finally {
                header.scene.close()
            }
        }
    }

private class HeaderScene {
    val listState = LazyListState()
    var contentTop = 0
        private set
    var showContent by mutableStateOf(false)
    var forceScrolled by mutableStateOf<Boolean?>(null)
    var effects by mutableStateOf(false)
    var pattern by mutableStateOf<Color?>(null)
    private var time = 0L
    private val background = Color(0xFFE8E8E8)
    var topBarColor by mutableStateOf(background)
    val scene =
        ImageComposeScene(400, 700, Density(1f), coroutineContext = Dispatchers.Swing) {
            MiuixTheme(controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light)) {
                CompositionLocalProvider(LocalVisualEffectsEnabled provides effects) {
                    PageScaffold(
                        title = "Header",
                        onBack = {},
                        containerColor = background,
                        topBarColor = topBarColor,
                        navigation = null,
                        isContentScrolled = forceScrolled ?: if (showContent) listState.canScrollBackward else null,
                        actions = {
                            VeneraIconButton(onClick = {}) {
                                Box(Modifier.size(12.dp).background(Color.Black))
                            }
                        },
                    ) { padding ->
                        contentTop = padding.calculateTopPadding().value.roundToInt()
                        if (showContent) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = padding,
                            ) {
                                items(50) {
                                    Box(
                                        Modifier.fillMaxWidth().height(80.dp).drawBehind {
                                            val color = pattern
                                            if (color != null) {
                                                drawRect(Color.White)
                                                for (x in 0 until size.width.toInt() step 8) {
                                                    drawRect(color, Offset(x.toFloat(), 0f), Size(4f, size.height))
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }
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

    fun pixels(name: String): BufferedImage {
        val image = scene.render(time + 1)
        val encoded = requireNotNull(image.encodeToData(EncodedImageFormat.PNG))
        val directory = Path.of("build", "test-artifacts", "top-app-bar")
        Files.createDirectories(directory)
        Files.write(directory.resolve("$name.png"), encoded.bytes)
        val pixels = ImageIO.read(ByteArrayInputStream(encoded.bytes))
        encoded.close()
        image.close()
        return pixels
    }
}

private fun distance(a: Int, b: Int): Int =
    listOf(0, 8, 16).sumOf { shift -> abs((a shr shift and 255) - (b shr shift and 255)) }

private fun brightness(pixel: Int): Double = listOf(0, 8, 16).map { pixel shr it and 255 }.average()

private fun edgeContrast(pixels: BufferedImage, y: Int): Double =
    (356 until 372).map { distance(pixels.getRGB(it, y), pixels.getRGB(it + 1, y)) }.average()
