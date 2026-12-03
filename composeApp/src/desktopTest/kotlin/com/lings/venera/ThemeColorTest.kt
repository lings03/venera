package com.lings.venera

import androidx.compose.ui.graphics.Color
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.normalized
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ThemeColorTest {
    @Test
    fun defaultSettingsUseTheBuiltInSystemTheme() {
        val settings = AppSettings().normalized()

        assertEquals(
            ColorSchemeMode.System,
            resolveThemeColorSchemeMode(settings.themeMode, settings.color, settings.dynamicColorEnabled),
        )
        assertNull(resolveThemeKeyColor(settings.color, settings.dynamicColorEnabled, dynamicColorSeed = null))
        assertFalse(usesMonetColors(settings.color, settings.dynamicColorEnabled))
    }

    @Test
    fun defaultColorsRespectBuiltInLightDarkAndSystemModes() {
        val modes =
            mapOf(
                "light" to ColorSchemeMode.Light,
                "dark" to ColorSchemeMode.Dark,
                "system" to ColorSchemeMode.System,
            )
        for (color in listOf("white", "invalid")) {
            modes.forEach { (themeMode, expectedMode) ->
                assertEquals(
                    expectedMode,
                    resolveThemeColorSchemeMode(themeMode, color, dynamicColorEnabled = false),
                    "$color / $themeMode",
                )
            }
            assertNull(
                resolveThemeKeyColor(color, dynamicColorEnabled = false, dynamicColorSeed = 0xFF6573A6.toInt()),
                color,
            )
            assertFalse(usesMonetColors(color, dynamicColorEnabled = false), color)
        }
    }

    @Test
    fun explicitManualColorsKeepTheirMonetPalettes() {
        val colors =
            mapOf(
                "red" to Color(0xFFE5484D),
                "pink" to Color(0xFFE93D82),
                "purple" to Color(0xFF8E4EC6),
                "green" to Color(0xFF30A46C),
                "orange" to Color(0xFFF76B15),
                "blue" to Color(0xFF3482FF),
                "system" to Color(0xFF3482FF),
            )
        val modes =
            mapOf(
                "light" to ColorSchemeMode.MonetLight,
                "dark" to ColorSchemeMode.MonetDark,
                "system" to ColorSchemeMode.MonetSystem,
            )
        colors.forEach { (color, expectedColor) ->
            assertEquals(
                expectedColor,
                resolveThemeKeyColor(color, dynamicColorEnabled = false, dynamicColorSeed = null),
                color,
            )
            assertTrue(usesMonetColors(color, dynamicColorEnabled = false), color)
            modes.forEach { (themeMode, expectedMode) ->
                assertEquals(
                    expectedMode,
                    resolveThemeColorSchemeMode(themeMode, color, dynamicColorEnabled = false),
                    "$color / $themeMode",
                )
            }
        }
    }

    @Test
    fun dynamicColorUsesThePlatformSeed() {
        val seed = 0xFF6573A6.toInt()

        assertEquals(
            Color(seed),
            resolveThemeKeyColor(
                manualColor = "red",
                dynamicColorEnabled = true,
                dynamicColorSeed = seed,
            ),
        )
    }

    @Test
    fun manualColorIsUsedWhenDynamicColorIsDisabled() {
        assertEquals(
            Color(0xFFE5484D),
            resolveThemeKeyColor(
                manualColor = "red",
                dynamicColorEnabled = false,
                dynamicColorSeed = 0xFF6573A6.toInt(),
            ),
        )
    }

    @Test
    fun unavailableDynamicSeedFallsBackToThePlatformPalette() {
        assertNull(
            resolveThemeKeyColor(
                manualColor = "red",
                dynamicColorEnabled = true,
                dynamicColorSeed = null,
            ),
        )
        assertEquals(
            ColorSchemeMode.MonetSystem,
            resolveThemeColorSchemeMode("system", "white", dynamicColorEnabled = true),
        )
        assertTrue(usesMonetColors("white", dynamicColorEnabled = true))
    }

    @Test
    fun dynamicColorsRespectTheSelectedLightDarkAndSystemModes() {
        mapOf(
            "light" to ColorSchemeMode.MonetLight,
            "dark" to ColorSchemeMode.MonetDark,
            "system" to ColorSchemeMode.MonetSystem,
        ).forEach { (themeMode, expectedMode) ->
            assertEquals(
                expectedMode,
                resolveThemeColorSchemeMode(themeMode, "white", dynamicColorEnabled = true),
                themeMode,
            )
        }
    }
}
