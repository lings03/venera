package com.lings.venera.source

import com.lings.venera.core.AppResult
import com.lings.venera.model.Comic
import com.lings.venera.model.ExplorePageContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** The four stages a source has to get through before a comic can be read. */
enum class SourceCheckStep { Catalog, Details, Pages, Image }

enum class SourceCheckFailureKind { Error, Timeout, Empty }

sealed interface SourceCheckStatus {
    data object Pending : SourceCheckStatus

    data object Running : SourceCheckStatus

    /** [count] is how many comics, chapters or pages were found; [label] is a title or an image format. */
    data class Passed(
        val count: Int? = null,
        val label: String? = null,
    ) : SourceCheckStatus

    /** [message] is the source's own error text; it is empty for timeouts and empty results. */
    data class Failed(
        val message: String,
        val kind: SourceCheckFailureKind = SourceCheckFailureKind.Error,
    ) : SourceCheckStatus

    data object Skipped : SourceCheckStatus
}

data class SourceCheckReport(
    val sourceKey: String,
    val comicId: String? = null,
    val statuses: List<SourceCheckStatus> = SourceCheckStep.entries.map { SourceCheckStatus.Pending },
    val finished: Boolean = false,
) {
    operator fun get(step: SourceCheckStep): SourceCheckStatus = statuses[step.ordinal]

    val failedStep: SourceCheckStep?
        get() = SourceCheckStep.entries.firstOrNull { this[it] is SourceCheckStatus.Failed }

    val passed: Boolean
        get() = finished && statuses.all { it is SourceCheckStatus.Passed || it is SourceCheckStatus.Skipped }
}

/** Downloads one image and verifies its bytes. Returns a short format label on success. */
fun interface SourceImageProbe {
    suspend fun probe(
        sourceKey: String,
        imageKey: String,
        comicId: String,
        chapterId: String,
    ): AppResult<String?>
}

/**
 * Walks a source through catalog, details, page list and first image. A step failing for one sample
 * comic moves on to the next sample, so one broken comic does not fail a healthy source. Cancelling
 * the calling coroutine stops the check; every service call has its own timeout.
 */
class SourceAvailabilityChecker(
    private val service: ComicSourceService,
    private val imageProbe: SourceImageProbe,
    private val stepTimeoutMillis: Long = DEFAULT_STEP_TIMEOUT_MILLIS,
    private val maxExplorePages: Int = MAX_EXPLORE_PAGES,
    private val maxSamples: Int = MAX_SAMPLES,
) {
    /** With [comicId] the catalog step is skipped and only that comic is tested. */
    suspend fun check(
        sourceKey: String,
        comicId: String? = null,
        onUpdate: (SourceCheckReport) -> Unit = {},
    ): SourceCheckReport {
        val customId = comicId?.trim()?.takeIf(String::isNotEmpty)
        val statuses = MutableList<SourceCheckStatus>(SourceCheckStep.entries.size) { SourceCheckStatus.Pending }

        fun report(finished: Boolean = false) = SourceCheckReport(sourceKey, customId, statuses.toList(), finished)

        fun finish(): SourceCheckReport = report(finished = true).also(onUpdate)

        fun set(
            step: SourceCheckStep,
            status: SourceCheckStatus,
        ) {
            statuses[step.ordinal] = status
            onUpdate(report())
        }

        val samples: List<String>
        if (customId != null) {
            statuses[SourceCheckStep.Catalog.ordinal] = SourceCheckStatus.Skipped
            samples = listOf(customId)
        } else {
            set(SourceCheckStep.Catalog, SourceCheckStatus.Running)
            when (val catalog = collectSamples(sourceKey)) {
                is Attempt.Ok -> {
                    samples = catalog.value
                    set(SourceCheckStep.Catalog, SourceCheckStatus.Passed(count = samples.size))
                }

                is Attempt.Fail -> {
                    statuses[SourceCheckStep.Catalog.ordinal] = catalog.toStatus()
                    skipFrom(statuses, SourceCheckStep.Details)
                    return finish()
                }
            }
        }

        var best: List<SourceCheckStatus>? = null
        var bestFailure = -1
        for (sample in samples.take(maxSamples)) {
            for (index in SourceCheckStep.Details.ordinal..SourceCheckStep.Image.ordinal) {
                statuses[index] = SourceCheckStatus.Pending
            }
            val failedAt = checkSample(sourceKey, sample, ::set) ?: return finish()
            // The attempt that got furthest says the most; on a tie the latest error wins.
            if (failedAt.ordinal >= bestFailure) {
                bestFailure = failedAt.ordinal
                best = statuses.toList()
            }
        }
        best?.forEachIndexed { index, status -> statuses[index] = status }
        if (bestFailure >= 0) {
            skipFrom(statuses, SourceCheckStep.entries.getOrNull(bestFailure + 1) ?: return finish())
        }
        return finish()
    }

    /** Checks the sources [concurrency] at a time; [onUpdate] receives every source's latest report. */
    suspend fun checkAll(
        sourceKeys: List<String>,
        concurrency: Int = BATCH_CONCURRENCY,
        onUpdate: (Map<String, SourceCheckReport>) -> Unit = {},
    ): Map<String, SourceCheckReport> {
        val reports = MutableStateFlow(sourceKeys.associateWith { SourceCheckReport(it) })
        val permits = Semaphore(concurrency.coerceAtLeast(1))
        onUpdate(reports.value)
        coroutineScope {
            for (key in sourceKeys) {
                launch {
                    permits.withPermit {
                        check(key) { update ->
                            reports.update { it + (key to update) }
                            onUpdate(reports.value)
                        }
                    }
                }
            }
        }
        return reports.value
    }

    /** Returns the step that failed, or null when every step passed. */
    private suspend fun checkSample(
        sourceKey: String,
        comicId: String,
        set: (SourceCheckStep, SourceCheckStatus) -> Unit,
    ): SourceCheckStep? {
        set(SourceCheckStep.Details, SourceCheckStatus.Running)
        val details =
            when (val result = guarded { service.loadDetails(sourceKey, comicId) }) {
                is Attempt.Ok -> {
                    result.value
                }

                is Attempt.Fail -> {
                    set(SourceCheckStep.Details, result.toStatus())
                    return SourceCheckStep.Details
                }
            }
        val chapters = details.chapters?.all.orEmpty()
        set(
            SourceCheckStep.Details,
            SourceCheckStatus.Passed(
                count = chapters.size.takeIf { it > 0 },
                label = details.title.takeIf(String::isNotBlank),
            ),
        )
        // A comic without chapters is read with an empty chapter ID.
        val chapterId = chapters.firstOrNull()?.id.orEmpty()

        set(SourceCheckStep.Pages, SourceCheckStatus.Running)
        val pages =
            when (val result = guarded { service.loadPages(sourceKey, comicId, chapterId) }) {
                is Attempt.Ok -> {
                    if (result.value.isEmpty()) {
                        set(SourceCheckStep.Pages, SourceCheckStatus.Failed("", SourceCheckFailureKind.Empty))
                        return SourceCheckStep.Pages
                    }
                    result.value
                }

                is Attempt.Fail -> {
                    set(SourceCheckStep.Pages, result.toStatus())
                    return SourceCheckStep.Pages
                }
            }
        set(SourceCheckStep.Pages, SourceCheckStatus.Passed(count = pages.size))

        set(SourceCheckStep.Image, SourceCheckStatus.Running)
        return when (val result = guarded { imageProbe.probe(sourceKey, pages.first(), comicId, chapterId) }) {
            is Attempt.Ok -> {
                set(SourceCheckStep.Image, SourceCheckStatus.Passed(label = result.value))
                null
            }

            is Attempt.Fail -> {
                set(SourceCheckStep.Image, result.toStatus())
                SourceCheckStep.Image
            }
        }
    }

    private suspend fun collectSamples(sourceKey: String): Attempt<List<String>> {
        val info = service.sources.value.firstOrNull { it.key == sourceKey }
        val attempts = mutableListOf<suspend () -> Attempt<List<Comic>>>()
        val explorePages = info?.explorePages.orEmpty().take(maxExplorePages)
        if (explorePages.isNotEmpty()) {
            explorePages.forEach { page ->
                attempts += { guarded { service.explore(sourceKey, page.index) }.map(ExplorePageContent::allComics) }
            }
        } else {
            attempts += { categoryComics(sourceKey) }
            if (info?.hasSearch != false) {
                SEARCH_KEYWORDS.forEach { keyword ->
                    attempts += { guarded { service.search(sourceKey, keyword) }.map { it.comics } }
                }
            }
        }
        val pages = mutableListOf<List<String>>()
        var firstFailure: Attempt.Fail? = null
        var answered = false
        for (attempt in attempts) {
            when (val result = attempt()) {
                is Attempt.Ok -> {
                    answered = true
                    result.value
                        .map(Comic::id)
                        .filter(String::isNotBlank)
                        .distinct()
                        .takeIf(List<String>::isNotEmpty)
                        ?.let(pages::add)
                }

                is Attempt.Fail -> {
                    if (firstFailure == null) firstFailure = result
                }
            }
            // Without explore pages the category and search fallbacks are alternatives: stop at the first hit.
            if (explorePages.isEmpty() && pages.isNotEmpty()) break
        }
        // One comic from every page first, so the samples come from different places.
        val ids = (pages.mapNotNull(List<String>::firstOrNull) + pages.flatMap { it.drop(1) }).distinct()
        return when {
            ids.isNotEmpty() -> Attempt.Ok(ids)
            answered || firstFailure == null -> Attempt.Fail("", SourceCheckFailureKind.Empty)
            else -> firstFailure
        }
    }

    private suspend fun categoryComics(sourceKey: String): Attempt<List<Comic>> {
        val definition =
            when (val result = guarded { service.category(sourceKey) }) {
                is Attempt.Ok -> result.value
                is Attempt.Fail -> return result
            }
        val target =
            definition.parts
                .flatMap { it.categories }
                .map { it.target }
                .firstOrNull { (it.attributes["category"] as? JsonPrimitive)?.contentOrNull != null }
                ?: return Attempt.Fail("", SourceCheckFailureKind.Empty)
        val category = (target.attributes["category"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val parameter = (target.attributes["param"] as? JsonPrimitive)?.contentOrNull
        return guarded { service.categoryComics(sourceKey, category, parameter) }.map { it.comics }
    }

    private suspend fun <T> guarded(block: suspend () -> AppResult<T>): Attempt<T> {
        val result =
            try {
                withTimeoutOrNull(stepTimeoutMillis) { block() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                return Attempt.Fail(throwable.message ?: throwable::class.simpleName.orEmpty())
            } ?: return Attempt.Fail("", SourceCheckFailureKind.Timeout)
        return when (result) {
            is AppResult.Success -> Attempt.Ok(result.value)
            is AppResult.Failure -> Attempt.Fail(result.message)
        }
    }

    private fun skipFrom(
        statuses: MutableList<SourceCheckStatus>,
        from: SourceCheckStep,
    ) {
        for (index in from.ordinal until statuses.size) {
            if (statuses[index] !is SourceCheckStatus.Failed) statuses[index] = SourceCheckStatus.Skipped
        }
    }

    private sealed interface Attempt<out T> {
        data class Ok<T>(
            val value: T,
        ) : Attempt<T>

        data class Fail(
            val message: String,
            val kind: SourceCheckFailureKind = SourceCheckFailureKind.Error,
        ) : Attempt<Nothing> {
            fun toStatus() = SourceCheckStatus.Failed(message, kind)
        }
    }

    private fun <T, R> Attempt<T>.map(transform: (T) -> R): Attempt<R> =
        when (this) {
            is Attempt.Ok -> Attempt.Ok(transform(value))
            is Attempt.Fail -> this
        }

    companion object {
        const val DEFAULT_STEP_TIMEOUT_MILLIS = 30_000L
        const val MAX_EXPLORE_PAGES = 3
        const val MAX_SAMPLES = 3
        const val BATCH_CONCURRENCY = 2
        private val SEARCH_KEYWORDS = listOf("a")
    }
}

private fun ExplorePageContent.allComics(): List<Comic> = sections.flatMap { it.comics } + comics
