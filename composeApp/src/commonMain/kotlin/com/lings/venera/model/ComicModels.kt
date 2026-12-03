package com.lings.venera.model

import com.lings.venera.core.array
import com.lings.venera.core.boolean
import com.lings.venera.core.double
import com.lings.venera.core.int
import com.lings.venera.core.obj
import com.lings.venera.core.string
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.time.Instant

@Serializable
data class ComicKey(
    val id: String,
    val sourceKey: String,
)

@Serializable
data class Comic(
    val id: String,
    val sourceKey: String,
    val title: String,
    val cover: String,
    val subtitle: String = "",
    val tags: List<String> = emptyList(),
    val description: String = "",
    val maxPage: Int? = null,
    val language: String? = null,
    val favoriteId: String? = null,
    val stars: Double? = null,
) {
    @Transient
    val key = ComicKey(id = id, sourceKey = sourceKey)

    companion object {
        fun fromJson(json: JsonObject, sourceKey: String): Comic =
            Comic(
                id = json.string("id").orEmpty(),
                sourceKey = sourceKey,
                title = json.string("title").orEmpty(),
                cover = json.string("cover").orEmpty(),
                subtitle = json.string("subtitle", "subTitle").orEmpty(),
                tags = json.array("tags").toStrings(),
                description = json.string("description").orEmpty(),
                maxPage = json.int("maxPage"),
                language = json.string("language"),
                favoriteId = json.string("favoriteId"),
                stars = json.double("stars"),
            )
    }
}

@Serializable
data class Comment(
    val userName: String,
    val content: String,
    val avatar: String? = null,
    val time: String? = null,
    val replyCount: Int? = null,
    val id: String? = null,
    val score: Int? = null,
    val isLiked: Boolean? = null,
    val voteStatus: Int? = null,
) {
    companion object {
        fun fromJson(json: JsonObject): Comment =
            Comment(
                userName = json.string("userName").orEmpty(),
                content = json.string("content").orEmpty(),
                avatar = json.string("avatar"),
                time = json["time"].formatTime(),
                replyCount = json.int("replyCount"),
                id = json.string("id"),
                score = json.int("score"),
                isLiked = json.boolean("isLiked"),
                voteStatus = json.int("voteStatus"),
            )
    }
}

@Serializable
data class ComicChapter(
    val id: String,
    val title: String,
    val group: String? = null,
)

@Serializable
data class ComicChapters(
    val groups: List<ChapterGroup>,
) {
    @Serializable
    data class ChapterGroup(
        val title: String,
        val chapters: List<ComicChapter>,
    )

    @Transient
    val all: List<ComicChapter> = groups.flatMap(ChapterGroup::chapters)

    val isGrouped: Boolean
        get() = groups.size > 1 || groups.singleOrNull()?.title?.isNotEmpty() == true

    operator fun get(id: String): ComicChapter? = all.firstOrNull { it.id == id }

    companion object {
        fun fromJson(element: JsonElement?): ComicChapters? {
            val root = element as? JsonObject ?: return null
            val flatChapters = JsonObject(root.filterValues { value -> value !is JsonObject }).toChapters(null)
            val namedGroups =
                root.mapNotNull { (groupName, groupValue) ->
                    val chapters = (groupValue as? JsonObject)?.toChapters(groupName).orEmpty()
                    ChapterGroup(title = groupName, chapters = chapters).takeIf { chapters.isNotEmpty() }
                }
            val groupedChapterIds = namedGroups.flatMap { group -> group.chapters.map(ComicChapter::id) }.toSet()
            val ungroupedChapters = flatChapters.filterNot { chapter -> chapter.id in groupedChapterIds }
            val groups =
                buildList {
                    if (ungroupedChapters.isNotEmpty()) {
                        add(ChapterGroup(title = "", chapters = ungroupedChapters))
                    }
                    addAll(namedGroups)
                }
            return ComicChapters(groups)
        }

        private fun JsonObject.toChapters(group: String?): List<ComicChapter> =
            map { (id, value) ->
                ComicChapter(
                    id = id,
                    title = (value as? JsonPrimitive)?.contentOrNull ?: value.toString(),
                    group = group,
                )
            }
    }
}

@Serializable
data class ComicDetails(
    val comicId: String,
    val sourceKey: String,
    val title: String,
    val cover: String,
    val subtitle: String = "",
    val description: String = "",
    val tags: Map<String, List<String>> = emptyMap(),
    val chapters: ComicChapters? = null,
    val thumbnails: List<String> = emptyList(),
    val recommendations: List<Comic> = emptyList(),
    val isFavorite: Boolean? = null,
    val subId: String? = null,
    val isLiked: Boolean? = null,
    val likesCount: Int? = null,
    val commentCount: Int? = null,
    val uploader: String? = null,
    val uploadTime: String? = null,
    val updateTime: String? = null,
    val url: String? = null,
    val stars: Double? = null,
    val maxPage: Int? = null,
    val comments: List<Comment> = emptyList(),
    val collectionMemberStates: List<CollectionMemberState> = emptyList(),
) {
    @Transient
    val key = ComicKey(id = comicId, sourceKey = sourceKey)

    val plainTags: List<String>
        get() = tags.flatMap { (namespace, values) -> values.map { "$namespace:$it" } }

    fun firstAuthor(
        authorNamespaces: Set<String> =
            setOf("author", "authors", "artist", "artists", "\u4f5c\u8005", "\u753b\u5e08"),
    ): String? =
        tags.entries
            .firstOrNull { it.key.lowercase() in authorNamespaces }
            ?.value
            ?.firstOrNull()

    /**
     * The follow-update marker for this comic: a normalized calendar date, or a composite
     * `"<time>|<suffix>"` marker (MangaDex style, e.g. `2026-08-26T10:00:00+00:00|chapter|en`) kept
     * verbatim once its time prefix is valid, so a changed suffix is still detected as an update.
     */
    fun findUpdateTime(): String? {
        val candidate =
            updateTime
                ?: tags.entries
                    .firstOrNull { (namespace, values) ->
                        namespace.lowercase() in UPDATE_TIME_NAMESPACES && values.isNotEmpty()
                    }?.value
                    ?.firstOrNull()
                ?: return null
        return candidate.comicUpdateTimeMarker()
    }

    companion object {
        fun fromJson(
            json: JsonObject,
            comicId: String,
            sourceKey: String,
        ): ComicDetails =
            ComicDetails(
                comicId = comicId,
                sourceKey = sourceKey,
                title = json.string("title").orEmpty(),
                cover = json.string("cover").orEmpty(),
                subtitle = json.string("subtitle", "subTitle").orEmpty(),
                description = json.string("description").orEmpty(),
                tags = json.obj("tags").toTagMap(),
                chapters = ComicChapters.fromJson(json["chapters"]),
                thumbnails = json.array("thumbnails").toStrings(),
                recommendations =
                    json.array("recommend").orEmpty().mapNotNull {
                        (it as? JsonObject)?.let { item -> Comic.fromJson(item, sourceKey) }
                    },
                isFavorite = json.boolean("isFavorite"),
                subId = json.string("subId"),
                isLiked = json.boolean("isLiked"),
                likesCount = json.int("likesCount"),
                commentCount = json.int("commentCount") ?: json.int("commentsCount"),
                uploader = json.string("uploader"),
                uploadTime = json.string("uploadTime"),
                updateTime = json.string("updateTime"),
                url = json.string("url"),
                stars = json.double("stars"),
                maxPage = json.int("maxPage"),
                comments =
                    json.array("comments").orEmpty().mapNotNull {
                        (it as? JsonObject)?.let(Comment::fromJson)
                    },
            )

        private fun JsonObject?.toTagMap(): Map<String, List<String>> =
            this
                ?.mapValues { (_, value) ->
                    when (value) {
                        is JsonArray -> value.toStrings()
                        is JsonPrimitive -> listOfNotNull(value.contentOrNull)
                        else -> emptyList()
                    }
                }.orEmpty()

        private val UPDATE_TIME_NAMESPACES =
            setOf(
                "\u66f4\u65b0",
                "\u6700\u5f8c\u66f4\u65b0",
                "\u6700\u540e\u66f4\u65b0",
                "update",
                "last update",
            )
    }
}

/**
 * The display date of an update time. For a composite `"<time>|<suffix>"` marker only the time prefix
 * is read; use [comicUpdateTimeMarker] when comparing markers.
 */
internal fun String?.normalizedComicUpdateDate(): String? {
    val time = this?.substringBefore(COMPOSITE_UPDATE_TIME_SEPARATOR) ?: return null
    val segments =
        time
            .trim()
            .substringBefore(' ')
            .substringBefore('T')
            .split('-')
    if (segments.size != 3) return null
    val year = segments[0].toIntOrNull()?.takeIf { value -> value in 2000..3000 } ?: return null
    val month = segments[1].toIntOrNull() ?: return null
    val day = segments[2].toIntOrNull() ?: return null
    return runCatching { LocalDate(year, month, day).toString() }.getOrNull()
}

/**
 * The comparable follow-update marker: a composite `"<time>|<suffix>"` value is returned unchanged
 * when its time prefix is valid; any other value is normalized to its calendar date.
 */
internal fun String?.comicUpdateTimeMarker(): String? {
    val value = this ?: return null
    val date = value.normalizedComicUpdateDate() ?: return null
    return if (COMPOSITE_UPDATE_TIME_SEPARATOR in value) value else date
}

/** Shows only the date of a composite update marker; other values are shown as stored. */
internal fun String.displayComicUpdateTime(): String =
    if (COMPOSITE_UPDATE_TIME_SEPARATOR in this) normalizedComicUpdateDate() ?: substringBefore('|') else this

private const val COMPOSITE_UPDATE_TIME_SEPARATOR = '|'

@Serializable
data class PageJumpTarget(
    val sourceKey: String,
    val page: String,
    val attributes: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class ImageLoadingConfig(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    val bodyBytes: ByteArray? = null,
    val cacheKey: String? = null,
    val timeoutMillis: Long? = null,
    val responseCallbackId: String? = null,
    val loadFailedCallbackId: String? = null,
    val modifyImageScript: String? = null,
) {
    override fun equals(other: Any?): Boolean =
        this === other ||
            (
                other is ImageLoadingConfig &&
                    url == other.url &&
                    method == other.method &&
                    headers == other.headers &&
                    body == other.body &&
                    bodyBytes.contentEquals(other.bodyBytes) &&
                    cacheKey == other.cacheKey &&
                    timeoutMillis == other.timeoutMillis &&
                    responseCallbackId == other.responseCallbackId &&
                    loadFailedCallbackId == other.loadFailedCallbackId &&
                    modifyImageScript == other.modifyImageScript
            )

    override fun hashCode(): Int {
        var result = url.hashCode()
        result = 31 * result + method.hashCode()
        result = 31 * result + headers.hashCode()
        result = 31 * result + body.hashCode()
        result = 31 * result + bodyBytes.contentHashCode()
        result = 31 * result + cacheKey.hashCode()
        result = 31 * result + timeoutMillis.hashCode()
        result = 31 * result + responseCallbackId.hashCode()
        result = 31 * result + loadFailedCallbackId.hashCode()
        result = 31 * result + modifyImageScript.hashCode()
        return result
    }
}

private fun JsonArray?.toStrings(): List<String> =
    this?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

private fun JsonElement?.formatTime(): String? {
    val primitive = this as? JsonPrimitive ?: return null
    val number = primitive.contentOrNull?.toLongOrNull() ?: return primitive.contentOrNull
    val milliseconds = if (number < 10_000_000_000L) number * 1_000L else number
    return runCatching {
        Instant
            .fromEpochMilliseconds(milliseconds)
            .toString()
            .replace('T', ' ')
            .substringBefore('.')
            .removeSuffix("Z")
    }.getOrElse { primitive.contentOrNull }
}
