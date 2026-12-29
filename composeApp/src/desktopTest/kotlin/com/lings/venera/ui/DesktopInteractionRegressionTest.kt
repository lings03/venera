package com.lings.venera.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.lings.venera.DesktopNavigationLayout
import com.lings.venera.DesktopNavigationShell
import com.lings.venera.ui.components.AppUiHost
import com.lings.venera.ui.pages.ReaderCommentsNavigation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.jetbrains.skia.EncodedImageFormat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopInteractionRegressionTest {
    @Test
    fun railStaysLegibleAgainstTheOppositeDesktopAppearanceWhenTheThemeChanges() =
        runBlocking {
            var dark by mutableStateOf(false)
            val sequoiaBackdrop = Color(0xFF2F3136)
            var desktop by mutableStateOf(sequoiaBackdrop)
            var effects by mutableStateOf(true)
            var foreground = Color.Unspecified
            withDesktopScene({
                val mode = if (dark) ColorSchemeMode.Dark else ColorSchemeMode.Light
                MiuixTheme(controller = remember(mode) { ThemeController(colorSchemeMode = mode) }) {
                    foreground = MiuixTheme.colorScheme.onSurfaceContainer
                    CompositionLocalProvider(
                        LocalWindowFrameActive provides true,
                        LocalWindowFrameRounded provides true,
                        LocalWindowBackdropEnabled provides effects,
                        LocalVisualEffectsEnabled provides effects,
                    ) {
                        Box(Modifier.fillMaxSize().background(desktop).background(windowChromeMaterialColor(effects))) {
                            AppUiHost {
                                DesktopNavigationShell(
                                    selectedRoot = 0,
                                    onSelectedRoot = {},
                                    navigate = {},
                                    initiallyExpanded = false,
                                    showNavigationRail = true,
                                ) {
                                    Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface))
                                }
                            }
                        }
                    }
                }
            }) { scene ->
                for (backdrop in listOf(sequoiaBackdrop, Color.Black, Color.White)) {
                    desktop = backdrop
                    dark = backdrop == Color.White
                    scene.advance()
                    val frame = scene.pixels()
                    val material = Color(frame.getRGB(4, 4))
                    val background = material.luminance()
                    val ink = foreground.compositeOver(material).luminance()
                    val ratio = (maxOf(ink, background) + 0.05F) / (minOf(ink, background) + 0.05F)
                    assertTrue(ratio >= 4.5F, "Rail contrast was $ratio over $backdrop")
                    assertEquals(dark, ink > background)
                    // Also sample the actual unselected controls. A library change
                    // could make them ignore the expected theme colour altogether.
                    var legiblePixels = 0
                    for (y in 180 until 300) {
                        for (x in 8 until 72) {
                            val pixel = Color(frame.getRGB(x, y)).luminance()
                            val actual = (maxOf(pixel, background) + 0.05F) / (minOf(pixel, background) + 0.05F)
                            if (actual >= 4.5F && (pixel > background) == dark) legiblePixels++
                        }
                    }
                    assertTrue(legiblePixels >= 32, "Unselected navigation controls are missing or unreadable")
                    System.getenv("VENERA_UI_GALLERY")?.takeIf { it.isNotBlank() }?.let { path ->
                        val directory = File(path).apply { mkdirs() }
                        ImageIO.write(frame, "png", File(directory, "rail-${backdrop.toArgb()}.png"))
                    }
                }
                effects = false
                scene.advance()
                val opaque = scene.pixels().getRGB(4, 4)
                desktop = Color.Black
                scene.advance()
                assertEquals(opaque, scene.pixels().getRGB(4, 4))
            }
        }

    @Test
    fun desktopRailAndRoundedPageCornersExposeTheWindowBackdrop() =
        runBlocking {
            val backdrop = Color(0xFF327AAA)
            val page = Color(0xFFEEEEEE)
            withDesktopScene({
                CompositionLocalProvider(
                    LocalWindowFrameActive provides true,
                    LocalWindowFrameRounded provides true,
                    LocalWindowBackdropEnabled provides true,
                    LocalVisualEffectsEnabled provides true,
                ) {
                    Box(Modifier.fillMaxSize().background(backdrop)) {
                        AppUiHost {
                            DesktopNavigationShell(
                                selectedRoot = 0,
                                onSelectedRoot = {},
                                navigate = {},
                                initiallyExpanded = true,
                                showNavigationRail = true,
                            ) {
                                Box(Modifier.fillMaxSize().background(page))
                            }
                        }
                    }
                }
            }) { scene ->
                val pixels = scene.pixels()
                assertEquals(backdrop.toArgb(), pixels.getRGB(4, 4), "The rail must expose the title bar material")
                assertEquals(backdrop.toArgb(), pixels.getRGB(1279, 0), "The page corner must expose the frame")
                assertEquals(page.toArgb(), pixels.getRGB(1260, 20), "The page itself must stay opaque")
            }
        }

    @Test
    fun readerImmersionDoesNotRecreateRailOrRetainedPages() =
        runBlocking {
            var showRail by mutableStateOf(true)
            var railCreations = 0
            var pageCreations = 0
            var disposals = 0
            withDesktopScene({
                DesktopNavigationLayout(
                    showNavigationRail = showRail,
                    navigationRail = {
                        remember { railCreations++ }
                        DisposableEffect(Unit) { onDispose { disposals++ } }
                        Box(Modifier.width(180.dp))
                    },
                ) {
                    remember { pageCreations++ }
                    DisposableEffect(Unit) { onDispose { disposals++ } }
                    Box(Modifier.fillMaxSize())
                }
            }) { scene ->
                repeat(3) {
                    showRail = false
                    scene.advance()
                    showRail = true
                    scene.advance()
                }
                assertEquals(1, railCreations)
                assertEquals(1, pageCreations)
                assertEquals(0, disposals)
            }
            assertEquals(2, disposals)
        }

    @Test
    fun commentsNavigateWithKeysAndGuttersButTextEditingAndCenterClicksStayLocal() =
        runBlocking {
            for (rtl in listOf(false, true)) {
                var previous = 0
                var next = 0
                var centerClicks = 0
                val text = TextFieldState("editable comment")
                withDesktopScene({
                    ReaderCommentsNavigation(
                        active = true,
                        onPrevious = { previous++ },
                        onNext = { next++ },
                        rightToLeft = rtl,
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Box(Modifier.fillMaxSize().clickable { centerClicks++ }) {
                            BasicTextField(
                                state = text,
                                modifier = Modifier.align(Alignment.Center).size(240.dp, 48.dp).background(Color.White),
                            )
                        }
                    }
                }) { scene ->
                    scene.key(Key.DirectionLeft)
                    assertEquals(if (rtl) 0 else 1, previous, scene.focusedSemantics())
                    assertEquals(if (rtl) 1 else 0, next)
                    scene.key(Key.DirectionRight)
                    assertEquals(1, previous)
                    assertEquals(1, next)
                    scene.click(20F, 250F)
                    scene.click(1260F, 250F)
                    assertEquals(2, previous)
                    assertEquals(2, next)
                    assertEquals(0, centerClicks)
                    scene.click(500F, 100F)
                    assertEquals(1, centerClicks)
                    scene.click(640F, 300F)
                    scene.key(Key.DirectionLeft)
                    scene.key(Key.DirectionRight)
                    assertEquals(2, previous, "Text cursor movement must not leave comments")
                    assertEquals(2, next, "Text cursor movement must not advance the chapter")
                }
            }
        }
}

private suspend fun withDesktopScene(content: @Composable () -> Unit, block: suspend (DesktopTestScene) -> Unit) =
    withContext(Dispatchers.Swing) {
        val scene =
            ImageComposeScene(1280, 600, density = Density(1F), coroutineContext = Dispatchers.Swing) {
                MiuixTheme(controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light)) { content() }
            }
        try {
            val controls = DesktopTestScene(scene)
            controls.advance()
            block(controls)
        } finally {
            scene.close()
        }
    }

private class DesktopTestScene(
    private val scene: ImageComposeScene,
) {
    private var time = 0L

    fun pixels() =
        scene.render(time + 1).use { image ->
            checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { encoded ->
                ImageIO.read(ByteArrayInputStream(encoded.bytes))
            }
        }

    fun focusedSemantics(): String {
        fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)
        return scene.semanticsOwners
            .flatMap { nodes(it.unmergedRootSemanticsNode) }
            .filter { it.config.getOrNull(SemanticsProperties.Focused) == true }
            .joinToString { "${it.boundsInRoot}: ${it.config}" }
    }

    suspend fun advance() {
        repeat(12) {
            time += 16_666_667L
            Snapshot.sendApplyNotifications()
            scene.render(time).close()
            yield()
        }
    }

    @OptIn(InternalComposeUiApi::class)
    suspend fun key(key: Key) {
        scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        advance()
    }

    suspend fun click(x: Float, y: Float) {
        scene.sendPointerEvent(PointerEventType.Press, Offset(x, y), type = PointerType.Mouse)
        scene.sendPointerEvent(PointerEventType.Release, Offset(x, y), type = PointerType.Mouse)
        advance()
    }
}
