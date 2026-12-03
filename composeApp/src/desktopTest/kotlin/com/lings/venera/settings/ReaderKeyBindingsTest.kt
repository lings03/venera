package com.lings.venera.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReaderKeyBindingsTest {
    private val defaults = readerKeyBindings(emptyMap())

    @Test
    fun defaultsMatchTheOriginalKeys() {
        assertEquals(ReaderKeyAction.NextPage, readerKeyActionFor(ReaderKeyChord("Space"), defaults))
        assertEquals(ReaderKeyAction.PreviousPage, readerKeyActionFor(ReaderKeyChord("Left"), defaults))
        assertEquals(ReaderKeyAction.NextChapter, readerKeyActionFor(ReaderKeyChord("PageDown"), defaults))
        assertEquals(ReaderKeyAction.PreviousChapter, readerKeyActionFor(ReaderKeyChord("PageUp"), defaults))
        assertEquals(ReaderKeyAction.FirstPage, readerKeyActionFor(ReaderKeyChord("Home"), defaults))
        assertEquals(ReaderKeyAction.LastPage, readerKeyActionFor(ReaderKeyChord("End"), defaults))
        assertEquals(ReaderKeyAction.ToggleFullScreen, readerKeyActionFor(ReaderKeyChord("F12"), defaults))
        assertEquals(ReaderKeyAction.ToggleFavorite, readerKeyActionFor(ReaderKeyChord("B"), defaults))
        assertTrue(defaults.getValue(ReaderKeyAction.ToggleControls).isEmpty())
    }

    @Test
    fun modifiersMustMatchExactly() {
        val bindings =
            readerKeyBindings(
                withReaderKeyBinding(emptyMap(), ReaderKeyAction.ToggleControls, ReaderKeyChord("M", ctrl = true)),
            )
        assertEquals(ReaderKeyAction.ToggleControls, readerKeyActionFor(ReaderKeyChord("M", ctrl = true), bindings))
        assertNull(readerKeyActionFor(ReaderKeyChord("M"), bindings))
        assertNull(readerKeyActionFor(ReaderKeyChord("M", ctrl = true, shift = true), bindings))
        assertNull(readerKeyActionFor(ReaderKeyChord("B", alt = true), bindings))
    }

    @Test
    fun chordsRoundTripThroughStorage() {
        val chord = ReaderKeyChord("K", ctrl = true, shift = true, alt = true, meta = true)
        assertEquals("Ctrl+Shift+Alt+Meta+K", chord.storageValue)
        assertEquals(chord, ReaderKeyChord.parse(chord.storageValue))
        assertEquals(ReaderKeyChord("K", shift = true), ReaderKeyChord.parse("shift + K"))
        assertNull(ReaderKeyChord.parse("Ctrl+"))
        assertNull(ReaderKeyChord.parse("Hyper+K"))
        assertNull(ReaderKeyChord.parse("Shift"))
    }

    @Test
    fun bindingAKeyMovesItFromTheOtherAction() {
        val conflict = readerKeyBindingConflict(defaults, ReaderKeyAction.ToggleControls, ReaderKeyChord("B"))
        assertEquals(ReaderKeyAction.ToggleFavorite, conflict)
        val overrides = withReaderKeyBinding(emptyMap(), ReaderKeyAction.ToggleControls, ReaderKeyChord("B"))
        val bindings = readerKeyBindings(overrides)
        assertEquals(listOf(ReaderKeyChord("B")), bindings[ReaderKeyAction.ToggleControls])
        assertEquals(emptyList(), bindings[ReaderKeyAction.ToggleFavorite])
        // Untouched actions keep following the defaults instead of being frozen into the overrides.
        assertEquals(setOf("toggleControls", "toggleFavorite"), overrides.keys)
        assertNull(readerKeyBindingConflict(bindings, ReaderKeyAction.ToggleControls, ReaderKeyChord("B")))
    }

    @Test
    fun addingKeepsExistingKeysAndCapsTheList() {
        var overrides = emptyMap<String, List<String>>()
        listOf("N", "J", "Enter").forEach { key ->
            overrides = withReaderKeyBinding(overrides, ReaderKeyAction.NextPage, ReaderKeyChord(key))
        }
        val next = readerKeyBindings(overrides).getValue(ReaderKeyAction.NextPage)
        assertEquals(READER_KEY_BINDINGS_PER_ACTION, next.size)
        assertEquals(ReaderKeyChord("Enter"), next.last())
        assertEquals(ReaderKeyAction.NextPage, readerKeyActionFor(ReaderKeyChord("J"), readerKeyBindings(overrides)))
    }

    @Test
    fun clearingAndRestoringDefaults() {
        val cleared = withoutReaderKeyBindings(emptyMap(), ReaderKeyAction.NextPage)
        assertNull(readerKeyActionFor(ReaderKeyChord("Space"), readerKeyBindings(cleared)))
        val restored = withReaderKeyBinding(cleared, ReaderKeyAction.NextPage, ReaderKeyChord("Space"))
        assertEquals(listOf(ReaderKeyChord("Space")), readerKeyBindings(restored)[ReaderKeyAction.NextPage])
        assertEquals(
            defaults,
            readerKeyBindings(
                AppSettings(readerKeyBindings = mapOf("bogus" to listOf("X"))).normalized().readerKeyBindings,
            ),
        )
    }

    @Test
    fun arrowKeysFollowTheReadingAxis() {
        val right = ReaderKeyChord("Right")
        val down = ReaderKeyChord("Down")
        assertEquals(
            true,
            readerKeyPageDirectionIsForward(ReaderKeyAction.NextPage, right, vertical = false, rightToLeft = false),
        )
        assertEquals(
            false,
            readerKeyPageDirectionIsForward(ReaderKeyAction.NextPage, right, vertical = false, rightToLeft = true),
        )
        assertEquals(
            true,
            readerKeyPageDirectionIsForward(
                ReaderKeyAction.PreviousPage,
                ReaderKeyChord("Left"),
                vertical = false,
                rightToLeft = true,
            ),
        )
        assertNull(
            readerKeyPageDirectionIsForward(ReaderKeyAction.NextPage, right, vertical = true, rightToLeft = false),
        )
        assertNull(
            readerKeyPageDirectionIsForward(ReaderKeyAction.NextPage, down, vertical = false, rightToLeft = false),
        )
        assertEquals(
            true,
            readerKeyPageDirectionIsForward(ReaderKeyAction.NextPage, down, vertical = true, rightToLeft = false),
        )
        // Other keys and modified arrows mean exactly what they are bound to.
        assertEquals(
            true,
            readerKeyPageDirectionIsForward(
                ReaderKeyAction.NextPage,
                ReaderKeyChord("Space"),
                vertical = false,
                rightToLeft = true,
            ),
        )
        assertEquals(
            true,
            readerKeyPageDirectionIsForward(
                ReaderKeyAction.NextPage,
                ReaderKeyChord("Right", shift = true),
                vertical = true,
                rightToLeft = true,
            ),
        )
        assertNull(
            readerKeyPageDirectionIsForward(ReaderKeyAction.FirstPage, right, vertical = false, rightToLeft = false),
        )
    }

    @Test
    fun keyBindingsStayOnThisDevice() {
        assertTrue("readerKeyBindings" in SyncExclusions.excludedFields(""))
    }
}
