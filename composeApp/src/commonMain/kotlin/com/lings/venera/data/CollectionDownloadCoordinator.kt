package com.lings.venera.data

import com.lings.venera.core.AppResult
import com.lings.venera.model.CollectionChapterOrigin
import com.lings.venera.model.ComicReference
import com.lings.venera.source.ComicSourceService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CollectionDownloadQueued(
    val reference: ComicReference,
    val taskId: String,
    val chapterIds: List<String>,
)

data class CollectionDownloadSkipped(
    val reference: ComicReference,
    val chapterIds: List<String>,
)

data class CollectionDownloadFailure(
    val reference: ComicReference?,
    val message: String,
)

data class CollectionDownloadReport(
    val queued: List<CollectionDownloadQueued>,
    val skipped: List<CollectionDownloadSkipped>,
    val failures: List<CollectionDownloadFailure>,
)

/** Enqueues normal original-comic tasks only. Their lifetime is independent of subsequent edits. */
class CollectionDownloadCoordinator(
    private val collections: ComicCollectionRepository,
    private val sourceService: ComicSourceService,
    private val localComics: LocalComicsRepository,
    private val localLibrary: LocalLibrary,
    private val downloadManager: DownloadManager,
) {
    suspend fun enqueue(
        collectionId: String,
        chapterIds: List<String>,
    ): AppResult<CollectionDownloadReport> =
        withContext(Dispatchers.IO) {
            collectionResult {
                requireNotNull(collections.find(collectionId)) { "Collection was deleted or is unavailable" }
                require(chapterIds.isNotEmpty()) { "Select at least one chapter" }
                val queued = mutableListOf<CollectionDownloadQueued>()
                val skipped = mutableListOf<CollectionDownloadSkipped>()
                val failures = mutableListOf<CollectionDownloadFailure>()
                val origins =
                    chapterIds.distinct().mapNotNull { token ->
                        when (val resolved = collections.resolveChapter(collectionId, token)) {
                            is AppResult.Success -> {
                                token to resolved.value
                            }

                            is AppResult.Failure -> {
                                failures += CollectionDownloadFailure(null, resolved.message)
                                null
                            }
                        }
                    }
                origins.groupBy { it.second.key }.values.forEach { members ->
                    val reference = members.first().second.reference
                    try {
                        val local = mutableListOf<String>()
                        val pending = mutableListOf<Pair<String, CollectionChapterOrigin>>()
                        members.forEach { (token, _) ->
                            // The preflight result is not authority if a member was removed meanwhile.
                            when (val resolved = collections.resolveChapter(collectionId, token)) {
                                is AppResult.Failure -> {
                                    failures +=
                                        CollectionDownloadFailure(reference, resolved.message)
                                }

                                is AppResult.Success -> {
                                    val origin = resolved.value
                                    when {
                                        collectionLocalPages(origin, localComics, localLibrary).isNotEmpty() -> {
                                            local +=
                                                origin.chapterId
                                        }

                                        origin.retained -> {
                                            failures +=
                                                CollectionDownloadFailure(
                                                    reference,
                                                    "A selected chapter was removed and is not downloaded",
                                                )
                                        }

                                        origin.key.sourceKey == "local" -> {
                                            failures +=
                                                CollectionDownloadFailure(
                                                    reference,
                                                    "Local chapter files are unavailable",
                                                )
                                        }

                                        else -> {
                                            pending += token to origin
                                        }
                                    }
                                }
                            }
                        }
                        if (local.isNotEmpty()) skipped += CollectionDownloadSkipped(reference, local.distinct())
                        if (pending.isEmpty()) return@forEach
                        check(
                            sourceService.sources.value.any {
                                it.key == reference.key.sourceKey && it.enabled
                            },
                        ) { "Original source is unavailable" }
                        val details =
                            when (val result = sourceService.loadDetails(reference.key.sourceKey, reference.key.id)) {
                                is AppResult.Success -> result.value
                                is AppResult.Failure -> throw result.throwable ?: IllegalStateException(result.message)
                            }
                        check(details.key == reference.key) { "Original source returned a different comic" }
                        val available =
                            details.chapters
                                ?.all
                                ?.map { it.id }
                                .orEmpty()
                                .ifEmpty { listOf("") }
                                .toSet()
                        val selected =
                            pending
                                .mapNotNull { (token, previous) ->
                                    when (val result = collections.resolveChapter(collectionId, token)) {
                                        is AppResult.Failure -> {
                                            failures += CollectionDownloadFailure(reference, result.message)
                                            null
                                        }

                                        is AppResult.Success -> {
                                            val current = result.value
                                            if (current.key != previous.key || current.memberId != previous.memberId ||
                                                current.retained ||
                                                current.chapterId !in available
                                            ) {
                                                failures +=
                                                    CollectionDownloadFailure(
                                                        reference,
                                                        "A selected chapter is no longer available",
                                                    )
                                                null
                                            } else {
                                                current.chapterId
                                            }
                                        }
                                    }
                                }.distinct()
                        if (selected.isNotEmpty()) {
                            queued +=
                                CollectionDownloadQueued(
                                    reference,
                                    downloadManager.enqueue(details, selected),
                                    selected,
                                )
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        failures += CollectionDownloadFailure(reference, error.message.orEmpty())
                    }
                }
                CollectionDownloadReport(queued, skipped, failures)
            }
        }
}
