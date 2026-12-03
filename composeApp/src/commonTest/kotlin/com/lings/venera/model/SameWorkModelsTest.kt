package com.lings.venera.model

import com.lings.venera.core.AppJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SameWorkModelsTest {
    private val a = ComicReference(ComicKey("same:id", "a"), "One", "cached-a", sourceName = "Source A")
    private val b = ComicReference(ComicKey("same:id", "b"), "One", "cached-b", sourceName = "Source B")
    private val c = ComicReference(ComicKey("same:id", "c"), "One", "cached-c", sourceName = "Source C")

    @Test
    fun pairsAreSymmetricButNeverTransitive() {
        val ab = SameWorkLink(a, b, 1)
        val ac = SameWorkLink(a, c, 2)
        assertEquals(ab.id, SameWorkLink(b, a, 3).id)
        val links = normalizeSameWorkLinks(listOf(ab, ac, SameWorkLink(b, a, 3)))
        assertEquals(listOf(ab, ac), links)
        assertEquals(listOf(a), links.mapNotNull { it.other(b.key) })
        assertEquals(listOf(a), links.mapNotNull { it.other(c.key) })
        assertNull(ab.other(c.key))
        assertEquals(listOf(ac), links.filterNot { it.id == ab.id })
    }

    @Test
    fun compoundKeysDoNotCollideOnDelimitersEscapesUnicodeOrLongIds() {
        val left = ComicKey("b:c", "a")
        val right = ComicKey("c", "a:b")
        assertNotEquals(comicReferenceKey(left), comicReferenceKey(right))
        assertEquals("[\"源\\\"\\n\",\"作品\\\\:id\"]", comicReferenceKey(ComicKey("作品\\:id", "源\"\n")))
        val long = "章节".repeat(1000)
        assertNotEquals(
            sameWorkPairKey(ComicKey(long + "a", "a"), b.key),
            sameWorkPairKey(ComicKey(long + "b", "a"), b.key),
        )
    }

    @Test
    fun selfBlankAndSameSourcePairsAreRejectedWithoutRemovingAbsentSourceMetadata() {
        assertFalse(isValidSameWorkPair(a.key, a.key))
        assertFalse(isValidSameWorkPair(a.key, a.key.copy(id = "different")))
        assertFalse(isValidSameWorkPair(a.key, b.key.copy(id = " ")))
        assertTrue(isValidSameWorkPair(a.key, b.key))
        val link = SameWorkLink(a, b, 1)
        val restored =
            AppJson.decodeFromString(
                SameWorkLink.serializer(),
                AppJson.encodeToString(SameWorkLink.serializer(), link),
            )
        assertEquals(link, restored)
        assertEquals(listOf(link), normalizeSameWorkLinks(listOf(link, SameWorkLink(a, a, 2))))
    }
}
