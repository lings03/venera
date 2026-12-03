package com.lings.venera.model

import com.lings.venera.core.AppJson
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicCollectionModelsTest {
    private val member =
        CollectionMember(
            "00000000-0000-4000-8000-000000000001",
            ComicReference(ComicKey("漫画:|/" + "long".repeat(100), "source_a"), "Title", "cover"),
            snapshot = CollectionMemberSnapshot("Title", "cover", chapters = listOf(CachedMemberChapter("01", "One"))),
        )

    @Test
    fun chapterTokensAreFixedLengthAndNeverDependOnOrderOrLabels() {
        val token = collectionChapterId(member, "chapter:|/" + "long".repeat(100))
        assertEquals(68, token.length)
        assertTrue(Regex("cc1_[0-9a-f]{64}").matches(token))
        assertEquals(token, collectionChapterId(member.copy(label = "Renamed"), "chapter:|/" + "long".repeat(100)))
        assertNotEquals(token, collectionChapterId(member, "chapter:|/" + "long".repeat(100) + "2"))
        assertNotEquals(
            token,
            collectionChapterId(
                member.copy(
                    reference =
                        member.reference.copy(
                            key = member.reference.key.copy(sourceKey = "source_b"),
                        ),
                ),
                "chapter:|/" + "long".repeat(100),
            ),
        )
        val restored = AppJson.decodeFromString<CollectionMember>(AppJson.encodeToString(member))
        assertEquals(collectionChapterId(member, "01"), collectionChapterId(restored, "01"))
    }

    @Test
    fun normalizationRejectsNestedDuplicatesAndRetiredIdentities() {
        val otherId = "00000000-0000-4000-8000-000000000002"
        val collection =
            ComicCollection(
                "10000000-0000-4000-8000-000000000001",
                "Book",
                listOf(
                    member,
                    member.copy(id = otherId),
                    member.copy(
                        id = "00000000-0000-4000-8000-000000000003",
                        reference =
                            member.reference.copy(
                                key = ComicKey("nested", COLLECTION_SOURCE_KEY),
                            ),
                    ),
                ),
                1,
            )
        assertEquals(listOf(member), normalizeComicCollections(listOf(collection)).single().members)
        assertTrue(
            normalizeComicCollections(listOf(collection.copy(retiredMemberIds = listOf(member.id, otherId))))
                .single()
                .members
                .isEmpty(),
        )
    }

    @Test
    fun signatureDetectsNonMaximumDateChaptersAndIgnoresLabelsAndReordering() {
        val older =
            member.copy(
                id = "00000000-0000-4000-8000-000000000002",
                reference =
                    member.reference.copy(
                        key = ComicKey("older", "source_b"),
                    ),
                snapshot = member.snapshot!!.copy(updateTime = "2025-01-01"),
            )
        val collection =
            ComicCollection(
                "10000000-0000-4000-8000-000000000001",
                "Book",
                listOf(
                    member.copy(snapshot = member.snapshot!!.copy(updateTime = "2026-10-01")),
                    older,
                ),
                1,
            )
        val signature = collectionFollowSignature(collection)
        assertEquals(
            signature,
            collectionFollowSignature(
                collection.copy(
                    name = "Renamed",
                    members = collection.members.reversed().map { it.copy(label = "Changed") },
                ),
            ),
        )
        assertNotEquals(
            signature,
            collectionFollowSignature(
                collection.copy(
                    members =
                        listOf(
                            collection.members.first(),
                            older.copy(
                                snapshot =
                                    older.snapshot!!.copy(
                                        chapters = older.snapshot.chapters + CachedMemberChapter("02", "Two"),
                                    ),
                            ),
                        ),
                ),
            ),
        )
        assertNull(collectionFollowSignature(collection.copy(members = listOf(member.copy(snapshot = null)))))
    }
}
