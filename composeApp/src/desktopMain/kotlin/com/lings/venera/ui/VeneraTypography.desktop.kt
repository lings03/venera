package com.lings.venera.ui

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.FontHinting
import androidx.compose.ui.text.FontRasterizationSettings
import androidx.compose.ui.text.FontSmoothing
import androidx.compose.ui.text.PlatformParagraphStyle
import androidx.compose.ui.text.PlatformTextStyle

@OptIn(ExperimentalTextApi::class)
internal actual fun platformTextStyle(): PlatformTextStyle? =
    if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
        PlatformTextStyle(
            spanStyle = null,
            paragraphStyle =
                PlatformParagraphStyle(
                    FontRasterizationSettings(
                        smoothing = FontSmoothing.SubpixelAntiAlias,
                        hinting = FontHinting.Normal,
                        subpixelPositioning = true,
                        autoHintingForced = false,
                    ),
                ),
        )
    } else {
        null
    }
