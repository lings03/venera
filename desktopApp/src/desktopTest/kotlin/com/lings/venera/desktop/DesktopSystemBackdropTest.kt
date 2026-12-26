package com.lings.venera.desktop

import androidx.compose.ui.awt.ComposeWindow
import java.awt.GraphicsEnvironment
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class DesktopSystemBackdropTest {
    @Test
    fun disablingTheMacBackdropLeavesTheRenderingLayerOpaque() {
        if (GraphicsEnvironment.isHeadless()) return
        SwingUtilities.invokeAndWait {
            val window = ComposeWindow()
            val controller = DesktopSystemBackdropController(DesktopHostPlatform.MacOS, enabled = false)
            try {
                controller.install(window)
                assertFalse(assertNotNull(window.findSkiaLayer()).transparency)
                assertFalse(controller.isActive)
            } finally {
                controller.detach(window)
                window.dispose()
            }
        }
    }

    @Test
    fun nativeBackdropsPrepareTheTransparentSkiaLayerBeforeWindowCreation() {
        if (GraphicsEnvironment.isHeadless()) return
        SwingUtilities.invokeAndWait {
            for (platform in DesktopHostPlatform.entries) {
                val window = ComposeWindow()
                val controller = DesktopSystemBackdropController(platform)
                try {
                    val layer = assertNotNull(window.findSkiaLayer())
                    assertFalse(layer.transparency)
                    controller.install(window)
                    assertEquals(platform != DesktopHostPlatform.Other, layer.transparency, platform.name)
                } finally {
                    controller.detach(window)
                    window.dispose()
                }
            }
        }
    }
}
