package com.lings.venera.source

import com.lings.venera.core.AppResult
import com.lings.venera.model.COLLECTION_SOURCE_KEY
import com.lings.venera.model.CollectionMember
import com.lings.venera.model.ComicCollection

data class ResolvedComicImage(
    val sourceKey: String,
    val imageKey: String,
    val comicId: String? = null,
    val chapterId: String? = null,
    val sourceVersion: String? = null,
)

interface ComicImageResolver {
    fun resolveImageRequest(
        sourceKey: String,
        imageKey: String,
        comicId: String? = null,
        chapterId: String? = null,
    ): AppResult<ResolvedComicImage>
}

/** Resolve before any cache lookup, source version lookup or callback ownership is established. */
fun ComicSourceService.resolveImageRequest(
    sourceKey: String,
    imageKey: String,
    comicId: String? = null,
    chapterId: String? = null,
): AppResult<ResolvedComicImage> =
    when {
        this is ComicImageResolver -> resolveImageRequest(sourceKey, imageKey, comicId, chapterId)
        isVirtualComicImage(sourceKey, imageKey) -> AppResult.Failure("Collection image resolver is unavailable")
        else -> AppResult.Success(ResolvedComicImage(sourceKey, imageKey, comicId, chapterId))
    }

fun isVirtualComicImage(sourceKey: String, imageKey: String): Boolean =
    sourceKey == COLLECTION_SOURCE_KEY || imageKey.startsWith(COLLECTION_COVER_PREFIX)

fun collectionCoverReference(collectionId: String, member: CollectionMember): String =
    "$COLLECTION_COVER_PREFIX$collectionId:${member.id}"

fun collectionCoverReference(collection: ComicCollection): String =
    collection.members
        .firstOrNull()
        ?.let { collectionCoverReference(collection.id, it) }
        .orEmpty()

internal const val COLLECTION_COVER_PREFIX = "venera-collection-cover:"
