package com.lings.venera.ui.pages

import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsPageLogicTest {
    @Test
    fun builtInAndInvalidColorsAreDisplayedAsDefault() {
        listOf("white", "invalid").forEach { color ->
            assertEquals(
                "Default",
                activeThemeColorTranslationKey(
                    color = color,
                    dynamicColorEnabled = false,
                    supportsDynamicColors = true,
                ),
            )
        }
    }

    @Test
    fun defaultColorRemainsEffectiveWhenDynamicColorIsUnavailable() {
        assertEquals(
            "Default",
            activeThemeColorTranslationKey(
                color = "white",
                dynamicColorEnabled = true,
                supportsDynamicColors = false,
            ),
        )
    }

    @Test
    fun dynamicColorReplacesTheStoredManualColorWhenSupported() {
        assertEquals(
            "Dynamic color",
            activeThemeColorTranslationKey(
                color = "red",
                dynamicColorEnabled = true,
                supportsDynamicColors = true,
            ),
        )
    }

    @Test
    fun manualColorRemainsEffectiveWhenDynamicColorIsUnavailable() {
        assertEquals(
            "Red",
            activeThemeColorTranslationKey(
                color = "red",
                dynamicColorEnabled = true,
                supportsDynamicColors = false,
            ),
        )
    }

    @Test
    fun legacySystemColorIsDisplayedAsBlue() {
        assertEquals(
            "Blue",
            activeThemeColorTranslationKey(
                color = "system",
                dynamicColorEnabled = false,
                supportsDynamicColors = true,
            ),
        )
    }
}
