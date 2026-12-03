package com.lings.venera.settings

import com.lings.venera.model.Comic
import com.lings.venera.model.ComicDetails
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BlockedTagsTest {
    @Test
    fun plainRuleMatchesWholeTagCaseInsensitively() {
        assertTrue(BlockedTags.matches("Netorare", "netorare"))
        assertFalse(BlockedTags.matches("net", "netorare"))
        assertFalse(BlockedTags.matches("", "netorare"))
    }

    @Test
    fun plainRuleMatchesAnyNamespace() {
        assertTrue(BlockedTags.matches("guro", "female:Guro"))
        assertFalse(BlockedTags.matches("female", "female:guro"))
    }

    @Test
    fun namespacedRuleNeedsNamespace() {
        assertTrue(BlockedTags.matches("female:guro", "FEMALE:guro"))
        assertFalse(BlockedTags.matches("male:guro", "female:guro"))
        assertFalse(BlockedTags.matches("female:guro", "guro"))
    }

    @Test
    fun trailingWildcardIsPrefixOnly() {
        assertTrue(BlockedTags.matches("ntr*", "ntr-route"))
        assertTrue(BlockedTags.matches("female:g*", "female:guro"))
        assertFalse(BlockedTags.matches("*", "anything"))
        assertFalse(BlockedTags.matches("female:*", "female:guro"))
        assertFalse(BlockedTags.matches("tr*", "ntr"))
    }

    @Test
    fun detailsMatchNamespaceMapEntries() {
        val details =
            ComicDetails(
                comicId = "1",
                sourceKey = "s",
                title = "t",
                cover = "",
                tags = mapOf("Artist" to listOf("Foo"), "Tags" to listOf("Guro")),
            )
        assertEquals("guro", details.blockedTagRule(listOf("x", "guro")))
        assertEquals("artist:foo", details.blockedTagRule(listOf("artist:foo")))
        assertNull(details.blockedTagRule(listOf("bar")))
    }

    @Test
    fun listFilteringKeepsOrderAndUntaggedComics() {
        val comics =
            listOf(
                Comic("1", "s", "a", "", tags = listOf("guro")),
                Comic("2", "s", "b", ""),
                Comic("3", "s", "c", "", tags = listOf("female:Guro", "x")),
                Comic("4", "s", "d", "", tags = listOf("fluff")),
            )
        assertEquals(listOf("2", "4"), comics.withoutBlockedTags(listOf("guro")).map { it.id })
        assertEquals(comics, comics.withoutBlockedTags(emptyList()))
    }
}
