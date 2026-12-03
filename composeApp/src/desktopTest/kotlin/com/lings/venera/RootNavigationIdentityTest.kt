package com.lings.venera

import kotlin.test.Test
import kotlin.test.assertEquals

class RootNavigationIdentityTest {
    @Test
    fun glassDestinationIdentityDoesNotDependOnSelectedRoot() {
        val labels = listOf("Home", "Library", "Explore", "Categories")
        val initial = rootGlassNavigationItems(labels)
        repeat(labels.size) {
            assertEquals(initial, rootGlassNavigationItems(labels))
        }
        assertEquals(labels, initial.map { it.label })
        assertEquals(labels, initial.map { it.contentDescription })
    }
}
