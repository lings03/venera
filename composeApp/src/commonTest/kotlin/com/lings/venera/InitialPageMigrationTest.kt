package com.lings.venera

import kotlin.test.Test
import kotlin.test.assertEquals

class InitialPageMigrationTest {
    @Test
    fun mapsLegacyInitialPagesToComposeDestinations() {
        assertEquals(0, initialRootIndex("0"))
        assertEquals(1, initialRootIndex("1"))
        assertEquals(2, initialRootIndex("2"))
        assertEquals(3, initialRootIndex("3"))
        assertEquals(0, initialRootIndex("invalid"))
    }
}
