package com.lings.venera.ui

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.FontSmoothing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import org.jetbrains.skia.PixelGeometry
import org.jetbrains.skiko.SkiaLayer
import java.awt.Container
import java.awt.GraphicsEnvironment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopTextRenderingTest {
    @Test
    fun composeWindowIsConfiguredBeforeItCreatesNativeSurfaces() =
        runBlocking(Dispatchers.Swing) {
            if (!System.getProperty("os.name").startsWith("Windows") ||
                GraphicsEnvironment.isHeadless()
            ) {
                return@runBlocking
            }
            val window = ComposeWindow()
            try {
                assertFalse(window.isDisplayable)
                configureDesktopTextRendering(window)

                fun layers(container: Container): List<SkiaLayer> =
                    if (container is SkiaLayer) {
                        listOf(
                            container,
                        )
                    } else {
                        container.components.filterIsInstance<Container>().flatMap(::layers)
                    }
                val renderLayers = layers(window)
                assertTrue(renderLayers.isNotEmpty())
                assertTrue(renderLayers.all { it.pixelGeometry != PixelGeometry.UNKNOWN })
            } finally {
                window.dispose()
            }
        }

    @OptIn(ExperimentalTextApi::class)
    @Test
    fun windowsTypographyRequestsSubpixelGlyphsForEveryThemeStyle() {
        if (!System.getProperty("os.name").startsWith("Windows")) return
        val styles = veneraTextStyles()
        val all =
            listOf(
                styles.main,
                styles.paragraph,
                styles.body1,
                styles.body2,
                styles.button,
                styles.footnote1,
                styles.footnote2,
                styles.headline1,
                styles.headline2,
                styles.subtitle,
                styles.title1,
                styles.title2,
                styles.title3,
                styles.title4,
            )
        all.forEach { style ->
            val rasterization = style.platformStyle!!.paragraphStyle!!.fontRasterizationSettings
            assertEquals(FontSmoothing.SubpixelAntiAlias, rasterization.smoothing)
            assertTrue(rasterization.subpixelPositioning)
        }
    }

    @Test
    fun currentSkikoBridgeSetsDisplayPixelGeometryBeforeSurfaceCreation() =
        runBlocking(Dispatchers.Swing) {
            val layer = SkiaLayer()
            try {
                assertEquals(PixelGeometry.UNKNOWN, layer.pixelGeometry)
                configureTextPixelGeometry(layer, PixelGeometry.RGB_H)
                assertEquals(PixelGeometry.RGB_H, layer.pixelGeometry)
                configureTextPixelGeometry(layer, PixelGeometry.BGR_H)
                assertEquals(PixelGeometry.BGR_H, layer.pixelGeometry)
            } finally {
                layer.dispose()
            }
        }
}
