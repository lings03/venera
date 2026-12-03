package com.lings.venera.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** Original identity plus display-only metadata. Metadata never determines a relationship. */
@Serializable
data class ComicReference(
    val key: ComicKey,
    val title: String,
    val cover: String,
    val subtitle: String = "",
    val sourceName: String = "",
) {
    fun toComic(): Comic = Comic(key.id, key.sourceKey, title, cover, subtitle)
}

/** One explicitly confirmed, undirected pair. It is deliberately not an equivalence class. */
@Serializable
data class SameWorkLink(
    val first: ComicReference,
    val second: ComicReference,
    val createdAt: Long,
) {
    val id: String
        get() = sameWorkPairKey(first.key, second.key)

    fun other(key: ComicKey): ComicReference? =
        when (key) {
            first.key -> second
            second.key -> first
            else -> null
        }
}

fun comicReferenceKey(key: ComicKey): String =
    JsonArray(listOf(JsonPrimitive(key.sourceKey), JsonPrimitive(key.id))).toString()

fun sameWorkPairKey(first: ComicKey, second: ComicKey): String =
    JsonArray(listOf(comicReferenceKey(first), comicReferenceKey(second)).sorted().map(::JsonPrimitive)).toString()

fun Comic.toReference(sourceName: String = ""): ComicReference =
    ComicReference(key, title, cover, subtitle, sourceName)

fun ComicDetails.toReference(sourceName: String = ""): ComicReference =
    ComicReference(key, title, cover, subtitle, sourceName)

fun isValidSameWorkPair(first: ComicKey, second: ComicKey): Boolean =
    first.id.isNotBlank() && first.sourceKey.isNotBlank() &&
        second.id.isNotBlank() && second.sourceKey.isNotBlank() &&
        first != second && first.sourceKey != second.sourceKey

/** Do not discard links merely because either source is currently absent or disabled. */
fun normalizeSameWorkLinks(links: List<SameWorkLink>): List<SameWorkLink> =
    links.filter { isValidSameWorkPair(it.first.key, it.second.key) }.distinctBy(SameWorkLink::id)
