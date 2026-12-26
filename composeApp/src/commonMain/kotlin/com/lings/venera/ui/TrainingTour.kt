package com.lings.venera.ui

import androidx.compose.runtime.withFrameNanos
import com.lings.venera.AppContainer
import com.lings.venera.core.AppResult
import com.lings.venera.model.COLLECTION_SOURCE_KEY
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicReference
import com.lings.venera.model.newCollectionMember
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import okio.Path
import kotlin.time.TimeSource

/**
 * Walks the app through the pages people open most. The desktop release build runs it during the
 * JVM AOT training run, so the cache shipped with the app already holds what those pages load and
 * how their code is used; each page's first open after a cold start no longer starts from scratch.
 */
class TrainingTour(
    /** A folder of page images imported as a local comic, so its details page and the reader are covered. */
    val sampleComicDirectory: Path,
    val report: (String) -> Unit,
    /** Called with the failure, or `null` once every page has been visited. */
    val onFinished: (Throwable?) -> Unit,
)

internal suspend fun TrainingTour.walkThrough(
    container: AppContainer,
    rootCount: Int,
    selectRoot: (Int) -> Unit,
    navigate: (AppRoute) -> Unit,
    back: () -> Unit,
) {
    val failure =
        try {
            visitPages(container, rootCount, selectRoot, navigate, back)
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (throwable: Throwable) {
            throwable
        }
    onFinished(failure)
}

private suspend fun TrainingTour.visitPages(
    container: AppContainer,
    rootCount: Int,
    selectRoot: (Int) -> Unit,
    navigate: (AppRoute) -> Unit,
    back: () -> Unit,
) {
    // Times the page's first composition and draw, which is where a cold JVM loads and interprets its code.
    suspend fun open(
        label: String,
        action: () -> Unit,
    ) {
        val started = TimeSource.Monotonic.markNow()
        action()
        repeat(2) { withFrameNanos {} }
        report("$label: ${started.elapsedNow().inWholeMilliseconds} ms")
        delay(PAGE_SETTLE_MILLIS)
    }

    suspend fun close() {
        back()
        delay(PAGE_SETTLE_MILLIS)
    }

    container.sourcesReady.first { ready -> ready }
    delay(PAGE_SETTLE_MILLIS)
    for (root in 1 until rootCount) open("Root $root") { selectRoot(root) }
    open("Root 0") { selectRoot(0) }

    for (route in tourRoutes) {
        open(route.toString().substringBefore('(')) { navigate(route) }
        close()
    }

    val comic =
        when (
            val imported =
                container.archiveService.importDirectories(
                    directory = sampleComicDirectory,
                    multiple = false,
                    copyToLibrary = false,
                )
        ) {
            is AppResult.Success -> imported.value.singleOrNull()
            is AppResult.Failure -> error("Could not import the sample comic: ${imported.message}")
        } ?: error("The sample comic was not imported")
    open("LocalComics with a comic") { navigate(AppRoute.LocalComics) }
    open("LocalDetails") { navigate(AppRoute.LocalDetails(comic)) }
    open("LocalReader") { navigate(AppRoute.LocalReader(comic)) }
    delay(READER_SETTLE_MILLIS)
    repeat(3) { close() }

    // A collection backed by the sample exercises the regular details and reader screens offline.
    val member = newCollectionMember(ComicReference(comic.key, comic.title, ""))
    val collection = container.collectionRepository.create("Training", listOf(member)).trainingValue()
    val details = container.sourceService.loadDetails(COLLECTION_SOURCE_KEY, collection.id).trainingValue()
    val chapter = checkNotNull(details.chapters?.all?.firstOrNull()) { "The sample collection has no chapters" }
    open("Details") {
        navigate(AppRoute.Details(Comic(details.comicId, details.sourceKey, details.title, details.cover)))
    }
    open("Reader") { navigate(AppRoute.Reader(details, chapter.id)) }
    delay(READER_SETTLE_MILLIS)
    repeat(2) { close() }
}

private fun <T> AppResult<T>.trainingValue(): T =
    when (this) {
        is AppResult.Success -> value
        is AppResult.Failure -> throw IllegalStateException(message, throwable)
    }

private val tourRoutes =
    listOf(
        AppRoute.Search(),
        AppRoute.Settings,
        AppRoute.GeneralSettings,
        AppRoute.AppearanceSettings,
        AppRoute.ReaderSettings,
        AppRoute.NetworkSettings,
        AppRoute.ContentSettings,
        AppRoute.Sources,
        AppRoute.SourceRepositories,
        AppRoute.History,
        AppRoute.ReadLater,
        AppRoute.FollowUpdates,
        AppRoute.Collections,
        AppRoute.FavoriteFolders,
        AppRoute.LocalComics,
        AppRoute.ImageFavorites,
        AppRoute.Downloads,
        AppRoute.ReadingStatistics,
        AppRoute.Backup,
        AppRoute.ComicArchive,
        AppRoute.About,
    )

private const val PAGE_SETTLE_MILLIS = 800L
private const val READER_SETTLE_MILLIS = 1_500L
