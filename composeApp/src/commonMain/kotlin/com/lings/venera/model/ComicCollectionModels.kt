package com.lings.venera.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okio.ByteString.Companion.encodeUtf8
import java.util.UUID

const val COLLECTION_SOURCE_KEY = "__venera_collections__"

fun isCollectionSource(sourceKey: String): Boolean = sourceKey == COLLECTION_SOURCE_KEY

@Serializable
data class ComicCollection(
    val id: String,
    val name: String,
    val members: List<CollectionMember> = emptyList(),
    val createdAt: Long,
    val revision: Long = 0,
    val lastFollowSignature: String? = null,
    val retiredMemberIds: List<String> = emptyList(),
) {
    val key: ComicKey get() = ComicKey(id, COLLECTION_SOURCE_KEY)
}

@Serializable
data class CollectionMember(
    val id: String,
    val reference: ComicReference,
    val label: String = "",
    val snapshot: CollectionMemberSnapshot? = null,
) {
    val displayName: String get() = label.ifBlank { reference.title }
}

@Serializable
data class CachedMemberChapter(
    val id: String,
    val title: String,
    val group: String? = null,
    val groupIndex: Int = 0,
)

/** Null snapshot means unknown, rather than a successful chapterless comic. */
@Serializable
data class CollectionMemberSnapshot(
    val title: String,
    val cover: String,
    val subtitle: String = "",
    val chapters: List<CachedMemberChapter>,
    val chapterless: Boolean = false,
    val updateTime: String? = null,
    // Removed source chapters retain their identity for history and verified offline downloads only.
    val retainedChapters: List<CachedMemberChapter> = emptyList(),
)

data class CollectionChapterOrigin(
    val collectionId: String,
    val memberId: String,
    val reference: ComicReference,
    val chapter: CachedMemberChapter,
    val retained: Boolean,
) {
    val key: ComicKey get() = reference.key
    val chapterId: String get() = chapter.id
}

@Serializable
data class CollectionMemberState(
    val memberId: String,
    val available: Boolean,
    val locallyAvailable: Boolean = false,
    val error: String? = null,
)

fun newCollectionMember(reference: ComicReference, label: String = ""): CollectionMember =
    CollectionMember(UUID.randomUUID().toString(), reference, label)

fun collectionChapterId(member: CollectionMember, originalChapterId: String): String =
    "cc1_" +
        JsonArray(
            listOf(member.id, member.reference.key.sourceKey, member.reference.key.id, originalChapterId)
                .map(::JsonPrimitive),
        ).toString().encodeUtf8().sha256().hex()

fun ComicDetails.collectionSnapshot(): CollectionMemberSnapshot {
    val originals = chapters?.all.orEmpty()
    return CollectionMemberSnapshot(
        title = title,
        cover = cover,
        subtitle = subtitle,
        chapters =
            if (originals.isEmpty()) {
                listOf(CachedMemberChapter("", title))
            } else {
                chapters!!
                    .groups
                    .flatMapIndexed { index, group ->
                        group.chapters.map { CachedMemberChapter(it.id, it.title, group.title, index) }
                    }.distinctBy { it.id }
            },
        chapterless = originals.isEmpty(),
        updateTime = findUpdateTime(),
    )
}

fun isValidCollectionMember(member: CollectionMember): Boolean =
    isCollectionUuid(member.id) &&
        member.reference.key.id
            .isNotBlank() &&
        member.reference.key.sourceKey
            .isNotBlank() && !isCollectionSource(member.reference.key.sourceKey)

fun normalizeComicCollections(collections: List<ComicCollection>): List<ComicCollection> =
    collections.filter { isCollectionUuid(it.id) && it.name.isNotBlank() }.distinctBy { it.id }.map { collection ->
        val retired = collection.retiredMemberIds.filter(::isCollectionUuid).distinct()
        collection.copy(
            revision = collection.revision.coerceAtLeast(0),
            members =
                collection.members
                    .filter { isValidCollectionMember(it) && it.id !in retired }
                    .distinctBy { it.id }
                    .distinctBy { it.reference.key }
                    .map { member -> member.copy(snapshot = member.snapshot?.normalized()) },
            retiredMemberIds = retired,
        )
    }

/** Metadata labels and ordering are deliberately excluded from update detection. */
fun collectionFollowSignature(collection: ComicCollection): String? {
    val known = collection.members.filter { it.snapshot != null }
    if (known.isEmpty()) return null
    return JsonArray(
        known.sortedBy { it.id }.map { member ->
            val snapshot = requireNotNull(member.snapshot)
            JsonArray(
                listOf(
                    JsonPrimitive(member.id),
                    JsonPrimitive(member.reference.key.sourceKey),
                    JsonPrimitive(member.reference.key.id),
                    JsonPrimitive(snapshot.updateTime.comicUpdateTimeMarker().orEmpty()),
                    JsonArray(
                        snapshot.chapters
                            .map { it.id }
                            .sorted()
                            .map(::JsonPrimitive),
                    ),
                ),
            )
        },
    ).toString().encodeUtf8().sha256().hex()
}

internal fun isCollectionUuid(id: String): Boolean =
    Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$").matches(id)

internal fun CollectionMemberSnapshot.normalized(): CollectionMemberSnapshot {
    val current = chapters.filter { it.id.isNotBlank() || (chapterless && it.id.isEmpty()) }.distinctBy { it.id }
    val currentIds = current.map { it.id }.toSet()
    return copy(
        chapters = current,
        retainedChapters = retainedChapters.distinctBy { it.id }.filterNot { it.id in currentIds },
    )
}
