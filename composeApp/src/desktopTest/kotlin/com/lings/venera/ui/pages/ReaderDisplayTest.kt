package com.lings.venera.ui.pages

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.lings.venera.core.AppJson
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.MAX_READER_PAIRING_SHIFT_COMICS
import com.lings.venera.settings.SyncExclusionCategory
import com.lings.venera.settings.SyncExclusions
import com.lings.venera.settings.effectiveReaderSettings
import com.lings.venera.settings.normalized
import com.lings.venera.settings.readerPairingShift
import com.lings.venera.settings.withComicReaderSettingsEnabled
import com.lings.venera.settings.withReaderPairingShift
import com.lings.venera.settings.withReaderSetting
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReaderDisplayTest {
    @Test
    fun backgroundKeepsStoredModesAndAddsGrayAndSepia() {
        assertEquals(Color.White, readerBackgroundColor("system", systemInDarkTheme = false))
        assertEquals(Color.Black, readerBackgroundColor("system", systemInDarkTheme = true))
        assertEquals(Color.White, readerBackgroundColor("light", systemInDarkTheme = true))
        assertEquals(Color.Black, readerBackgroundColor("dark", systemInDarkTheme = false))
        assertTrue(readerBackgroundColor("gray", systemInDarkTheme = false).luminance() < 0.5F)
        assertTrue(readerBackgroundColor("sepia", systemInDarkTheme = true).luminance() >= 0.5F)
        assertEquals("sepia", AppSettings(readerBackgroundMode = "Sepia").normalized().readerBackgroundMode)
        assertEquals("gray", AppSettings(readerBackgroundMode = "gray").normalized().readerBackgroundMode)
        assertEquals("system", AppSettings(readerBackgroundMode = "purple").normalized().readerBackgroundMode)
        assertEquals(READER_BACKGROUND_VALUES.size, READER_BACKGROUND_VALUES.toSet().size)
    }

    @Test
    fun nightFilterMultipliesTowardsItsTintAndDrawsNothingWhenOff() {
        assertNull(readerNightFilterColor("off", 100F))
        assertNull(readerNightFilterColor("warm", 0F))
        assertNull(readerNightFilterColor("unknown", 50F))
        val warm = checkNotNull(readerNightFilterColor("warm", 40F))
        assertEquals(1F, warm.red, 0.001F)
        assertTrue(warm.blue < warm.green && warm.green < 1F)
        assertEquals(1F, warm.alpha)
        val dim = checkNotNull(readerNightFilterColor("dim", 100F))
        assertEquals(dim.red, dim.blue, 0.001F)
        assertTrue(dim.red > 0F, "Full intensity must not black out the page")
        val red = checkNotNull(readerNightFilterColor("red", 100F))
        assertTrue(red.red > red.green * 4)
        assertEquals(readerNightFilterColor("warm", 100F), readerNightFilterColor("warm", 250F))
        assertTrue(readerNightFilterApplies(darkModeOnly = false, appInDarkTheme = false))
        assertFalse(readerNightFilterApplies(darkModeOnly = true, appInDarkTheme = false))
        assertTrue(readerNightFilterApplies(darkModeOnly = true, appInDarkTheme = true))
    }

    @Test
    fun displaySettingsNormalizeAndFollowTheActiveScope() {
        val normalized =
            AppSettings(
                readerNightFilter = "WARM",
                readerNightFilterIntensity = 140,
                readerPageMargin = -3,
            ).normalized()
        assertEquals("warm", normalized.readerNightFilter)
        assertEquals(100, normalized.readerNightFilterIntensity)
        assertEquals(0, normalized.readerPageMargin)
        assertEquals("off", AppSettings(readerNightFilter = "blue").normalized().readerNightFilter)
        assertTrue(AppSettings().readerWidePageAlone)

        val scoped =
            AppSettings()
                .withComicReaderSettingsEnabled("c", "s", enabled = true)
                .withReaderSetting("readerPageMargin", JsonPrimitive(8), "c", "s")
                .withReaderSetting("readerNightFilter", JsonPrimitive("dim"), "c", "s")
        assertEquals(0, scoped.readerPageMargin)
        assertEquals(8, scoped.effectiveReaderSettings("c", "s").readerPageMargin)
        assertEquals("dim", scoped.effectiveReaderSettings("c", "s").readerNightFilter)
        assertEquals("off", scoped.effectiveReaderSettings("other", "s").readerNightFilter)
    }

    @Test
    fun pairingShiftIsStoredPerComicAndChapterAndOnlyWhenShifted() {
        val shifted =
            AppSettings()
                .withReaderPairingShift("https://x/a@b", "src", "ch1", 1)
                .withReaderPairingShift("https://x/a@b", "src", null, 1)
        assertEquals(1, shifted.readerPairingShift("https://x/a@b", "src", "ch1"))
        assertEquals(1, shifted.readerPairingShift("https://x/a@b", "src", null))
        assertEquals(0, shifted.readerPairingShift("https://x/a@b", "src", "ch2"))
        assertEquals(0, shifted.readerPairingShift("https://x/a@b", "other", "ch1"))
        assertEquals(0, shifted.readerPairingShift(null, "src", "ch1"))
        assertEquals(mapOf("https://x/a@b@src" to mapOf("ch1" to 1, "" to 1)), shifted.readerPairingShifts)

        val cleared =
            shifted
                .withReaderPairingShift("https://x/a@b", "src", "ch1", 0)
                .withReaderPairingShift("https://x/a@b", "src", null, 0)
        assertEquals(emptyMap(), cleared.readerPairingShifts)
        assertEquals(
            emptyMap(),
            AppSettings(readerPairingShifts = mapOf("a@s" to mapOf("c" to 0), "" to mapOf("c" to 1)))
                .normalized()
                .readerPairingShifts,
        )
    }

    @Test
    fun pairingShiftsStayBoundedAndKeepTheMostRecentComics() {
        var settings = AppSettings()
        repeat(MAX_READER_PAIRING_SHIFT_COMICS + 5) { index ->
            settings = settings.withReaderPairingShift("comic$index", "s", "c", 1)
        }
        // The oldest comic moves to the end once it is changed again.
        settings = settings.withReaderPairingShift("comic5", "s", "d", 1)
        assertEquals(MAX_READER_PAIRING_SHIFT_COMICS, settings.readerPairingShifts.size)
        assertEquals(0, settings.readerPairingShift("comic0", "s", "c"))
        assertEquals(1, settings.readerPairingShift("comic5", "s", "d"))
        assertEquals(1, settings.readerPairingShift("comic${MAX_READER_PAIRING_SHIFT_COMICS + 4}", "s", "c"))
    }

    @Test
    fun newDisplayFieldsSyncWithReadingAndCanBeExcludedTogether() {
        val fields =
            setOf(
                "readerNightFilter",
                "readerNightFilterIntensity",
                "readerNightFilterDarkModeOnly",
                "readerPageMargin",
                "readerWidePageAlone",
                "readerPairingShifts",
            )
        val encoded = AppJson.encodeToJsonElement(AppSettings.serializer(), AppSettings()).jsonObject
        assertTrue(encoded.keys.containsAll(fields))
        assertTrue(SyncExclusionCategory.Reading.fields.containsAll(fields))
        assertTrue(fields.none { it in SyncExclusions.alwaysExcludedFields })
        val excluded = SyncExclusions.setSelected("", SyncExclusionCategory.Reading, true)
        assertTrue(SyncExclusions.excludedFields(excluded).containsAll(fields))
    }
}
