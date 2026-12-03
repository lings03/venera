package com.lings.venera.ui

import com.lings.venera.core.AppLogger
import org.jetbrains.skia.PixelGeometry
import org.jetbrains.skiko.SkiaLayer
import java.awt.Container
import java.awt.RenderingHints
import java.awt.Toolkit

/** Called before the window is displayed and Skiko creates its render surfaces. */
fun configureDesktopTextRendering(window: Container) {
    if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) return
    val layer = window.findTextRenderLayer() ?: return
    runCatching {
        val hints = Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints") as? Map<*, *>
        val geometry =
            when (hints?.get(RenderingHints.KEY_TEXT_ANTIALIASING)) {
                RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HBGR -> PixelGeometry.BGR_H
                RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_VRGB -> PixelGeometry.RGB_V
                RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_VBGR -> PixelGeometry.BGR_V
                else -> PixelGeometry.RGB_H
            }
        configureTextPixelGeometry(layer, geometry)
    }.onFailure { error ->
        AppLogger.warning("Text", "Could not enable Windows subpixel text rendering", error)
    }
}

internal fun configureTextPixelGeometry(layer: SkiaLayer, geometry: PixelGeometry) {
    // ComposeWindow does not expose SkiaLayer's constructor option. UNKNOWN disables LCD
    // glyphs even when the paragraph requests them. Set this before the first surface exists;
    // isolate the bridge so a future Skiko API change falls back to ordinary antialiasing.
    SkiaLayer::class.java
        .getDeclaredField("pixelGeometry")
        .apply { isAccessible = true }
        .set(layer, geometry)
    check(layer.pixelGeometry == geometry)
}

private fun Container.findTextRenderLayer(): SkiaLayer? {
    if (this is SkiaLayer) return this
    return components.firstNotNullOfOrNull { (it as? Container)?.findTextRenderLayer() }
}
