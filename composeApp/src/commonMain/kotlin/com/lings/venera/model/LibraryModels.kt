package com.lings.venera.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

@Serializable
data class HistoryItem(
    val comicId: String,
    val sourceKey: String,
    val title: String,
    val cover: String,
    val subtitle: String? = null,
    val updatedAt: Long,
    val chapterIndex: Int = 0,
    val pageIndex: Int = 0,
    val chapterId: String? = null,
    val readChapterIds: Set<String> = emptySet(),
    val maxPage: Int? = null,
    val chapterGroup: Int? = null,
) {
    @Transient
    val key = ComicKey(comicId, sourceKey)
}

@Serializable
data class FavoriteFolder(
    val name: String,
    val displayOrder: Long,
    val itemCount: Long = 0,
    val sourceKey: String? = null,
    val sourceFolder: String? = null,
)

@Serializable
data class FavoriteItem(
    val folderName: String,
    val comicId: String,
    val sourceKey: String,
    val title: String,
    val cover: String,
    val subtitle: String? = null,
    val author: String? = null,
    val tags: List<String> = emptyList(),
    val translatedTags: String? = null,
    val createdAt: Long,
    val displayOrder: Long,
    val lastUpdateTime: String? = null,
    val hasNewUpdate: Boolean = false,
    val lastCheckTime: Long? = null,
    /** Chapter IDs seen by the last follow-update check; null until a source has reported chapters. */
    val lastUpdateChapters: List<String>? = null,
) {
    @Transient
    val key = ComicKey(comicId, sourceKey)
}

@Serializable
data class LocalComic(
    val comicId: String,
    val title: String,
    val subtitle: String,
    val tags: List<String>,
    val directory: String,
    val chapters: JsonObject,
    val cover: String,
    val comicType: Int,
    val downloadedChapters: List<String>,
    val createdAt: Long,
    val sourceKey: String = "local",
) {
    @Transient
    val key = ComicKey(comicId, sourceKey)
}

@Serializable
data class ReadLaterItem(
    val comicId: String,
    val sourceKey: String,
    val title: String,
    val cover: String,
    val subtitle: String? = null,
    val addedAt: Long,
)

@Serializable
data class ImageFavorite(
    val comicId: String,
    val sourceKey: String,
    val title: String,
    val subtitle: String? = null,
    val author: String? = null,
    val tags: List<String> = emptyList(),
    val translatedTags: String? = null,
    val createdAt: Long,
    val maxPage: Int? = null,
    val chapters: JsonArray = JsonArray(emptyList()),
    val other: JsonObject = JsonObject(emptyMap()),
)

@Serializable
enum class DownloadState {
    Queued,
    Running,
    Paused,
    Completed,
    Failed,
    Cancelled,
}

@Serializable
data class DownloadTask(
    val taskId: String,
    val comicId: String,
    val sourceKey: String,
    val title: String,
    val cover: String,
    val chapters: List<String>,
    val state: DownloadState,
    val completedItems: Long = 0,
    val totalItems: Long = 0,
    val errorMessage: String? = null,
    val directory: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

enum class ReaderMode(
    val storageValue: String,
) {
    GalleryLeftToRight("galleryLeftToRight"),
    GalleryRightToLeft("galleryRightToLeft"),
    GalleryTopToBottom("galleryTopToBottom"),
    ContinuousTopToBottom("continuousTopToBottom"),
    ContinuousLeftToRight("continuousLeftToRight"),
    ContinuousRightToLeft("continuousRightToLeft"),
    Webtoon("webtoon"),
    ;

    companion object {
        fun fromStorageValue(value: String): ReaderMode =
            entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) } ?: GalleryLeftToRight
    }
}

enum class ReaderPreloadScope(
    val storageValue: String,
) {
    CurrentChapter("currentChapter"),
    PreviousChapter("previousChapter"),
    NextChapter("nextChapter"),
    PreviousAndNextChapters("previousAndNextChapters"),
    ;

    companion object {
        fun fromStorageValue(value: String): ReaderPreloadScope =
            entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) } ?: PreviousAndNextChapters
    }
}
