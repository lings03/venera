package com.lings.venera.data

import com.lings.venera.model.CollectionChapterOrigin
import com.lings.venera.model.ComicChapters
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.LocalComic
import com.lings.venera.settings.sourceChapterGroups
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

/** This check is independent of source installation, login and network availability. */
internal fun collectionLocalPages(
    origin: CollectionChapterOrigin,
    localComics: LocalComicsRepository,
    localLibrary: LocalLibrary,
): List<String> {
    val local = localComicForChapter(origin, localComics) ?: return emptyList()
    return localLibrary.pages(local, origin.chapterId.takeIf { it.isNotEmpty() }).map(Path::toString)
}

/** Validate just the one file. Reader images must not enumerate their entire chapter on the UI thread. */
internal fun collectionLocalImage(
    origin: CollectionChapterOrigin,
    imageKey: String,
    localComics: LocalComicsRepository,
    localLibrary: LocalLibrary,
    fileSystem: FileSystem,
): Boolean {
    val local = localComicForChapter(origin, localComics) ?: return false
    val path = runCatching { imageKey.toPath().normalized() }.getOrNull() ?: return false
    val base = localLibrary.comicDirectory(local)
    val directory =
        (
            if (origin.chapterId.isEmpty()) {
                base
            } else {
                base /
                    sanitizePathSegment(
                        origin.chapterId,
                    )
            }
        ).normalized()
    if (path.parent != directory || path.name.startsWith('.')) return false
    if (origin.chapterId.isEmpty() && path.name.startsWith("cover.", ignoreCase = true)) return false
    if (path.name.substringAfterLast('.', "").lowercase() !in
        setOf("jpg", "jpeg", "jpe", "png", "webp", "gif", "avif", "bmp")
    ) {
        return false
    }
    return fileSystem.metadataOrNull(path)?.isRegularFile == true
}

private fun localComicForChapter(origin: CollectionChapterOrigin, localComics: LocalComicsRepository): LocalComic? {
    val local = localComics.get(origin.key.id, origin.key.sourceKey) ?: return null
    val chapterless = local.sourceChapterGroups().flatMap { it.chapters }.isEmpty()
    if (origin.chapterId.isEmpty()) {
        if (!chapterless) return null
    } else if (origin.chapterId !in local.downloadedChapters) {
        // Older imports use an empty download list to mean all declared chapters. Still require
        // both a matching original chapter and real nonempty pages, rather than trusting metadata.
        val legacyImported =
            local.downloadedChapters.isEmpty() &&
                local.sourceChapterGroups().any { group -> group.chapters.any { it.id == origin.chapterId } }
        if (!legacyImported) return null
    }
    return local
}

internal fun LocalComic.collectionLocalDetails(): ComicDetails =
    ComicDetails(
        comicId = comicId,
        sourceKey = sourceKey,
        title = title,
        // Never persist a device-specific absolute cover path in library definitions.
        cover = "",
        subtitle = subtitle,
        chapters = ComicChapters(sourceChapterGroups()),
    )
