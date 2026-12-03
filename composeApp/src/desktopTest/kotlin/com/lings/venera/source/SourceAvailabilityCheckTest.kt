package com.lings.venera.source

import com.lings.venera.core.AppResult
import com.lings.venera.model.CategoryDefinition
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicChapters
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicPage
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.ExplorePageContent
import com.lings.venera.model.ExplorePageDefinition
import com.lings.venera.model.ExploreSection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SourceAvailabilityCheckTest {
    @Test
    fun allStepsPass() =
        runBlocking {
            val service = FakeService(comicsPerPage = listOf(listOf("a", "b"), listOf("c")))
            val report = checker(service).check(KEY)
            assertTrue(report.passed)
            assertEquals(SourceCheckStatus.Passed(count = 3), report[SourceCheckStep.Catalog])
            assertEquals(SourceCheckStatus.Passed(count = 2, label = "title-a"), report[SourceCheckStep.Details])
            assertEquals(SourceCheckStatus.Passed(count = 3), report[SourceCheckStep.Pages])
            assertEquals(SourceCheckStatus.Passed(label = "PNG"), report[SourceCheckStep.Image])
            assertEquals(listOf("a"), service.detailCalls)
            assertEquals("ch1", service.pageChapters.single())
        }

    @Test
    fun updatesStreamInOrder() =
        runBlocking {
            val seen = mutableListOf<SourceCheckReport>()
            checker(FakeService()).check(KEY) { seen += it }
            assertEquals(SourceCheckStatus.Running, seen.first()[SourceCheckStep.Catalog])
            assertTrue(seen.any { it[SourceCheckStep.Image] == SourceCheckStatus.Running })
            assertTrue(seen.last().finished)
            assertTrue(seen.dropLast(1).none { it.finished })
        }

    @Test
    fun catalogFailureSkipsTheRest() =
        runBlocking {
            val service = FakeService(exploreError = "boom")
            val report = checker(service).check(KEY)
            assertEquals(SourceCheckStep.Catalog, report.failedStep)
            assertEquals(SourceCheckStatus.Failed("boom"), report[SourceCheckStep.Catalog])
            assertEquals(
                listOf(SourceCheckStatus.Skipped, SourceCheckStatus.Skipped, SourceCheckStatus.Skipped),
                report.statuses.drop(1),
            )
            assertTrue(service.detailCalls.isEmpty())
        }

    @Test
    fun emptyCatalogFails() =
        runBlocking {
            val report = checker(FakeService(comicsPerPage = listOf(emptyList()))).check(KEY)
            assertEquals(SourceCheckStatus.Failed("", SourceCheckFailureKind.Empty), report[SourceCheckStep.Catalog])
        }

    @Test
    fun exploreStopsAtThreePagesAndToleratesOneBrokenPage() =
        runBlocking {
            val service =
                FakeService(
                    comicsPerPage = listOf(listOf("a"), listOf("b"), listOf("c"), listOf("d")),
                    brokenExplorePages = setOf(0),
                )
            val report = checker(service).check(KEY)
            assertTrue(report.passed)
            assertEquals(listOf(0, 1, 2), service.exploreCalls)
            assertEquals(SourceCheckStatus.Passed(count = 2), report[SourceCheckStep.Catalog])
        }

    @Test
    fun sourceWithoutExploreFallsBackToCategory() =
        runBlocking {
            val service = FakeService(explorePages = emptyList(), categoryIds = listOf("x", "y"))
            val report = checker(service).check(KEY)
            assertTrue(report.passed)
            assertEquals(listOf("x"), service.detailCalls)
            assertEquals(0, service.searchCalls.get())
        }

    @Test
    fun sourceWithoutExploreOrCategoryFallsBackToSearch() =
        runBlocking {
            val service = FakeService(explorePages = emptyList(), categoryIds = null, searchIds = listOf("s"))
            val report = checker(service).check(KEY)
            assertTrue(report.passed)
            assertEquals(listOf("s"), service.detailCalls)
        }

    @Test
    fun detailsFailureTriesNextSamples() =
        runBlocking {
            val service =
                FakeService(comicsPerPage = listOf(listOf("a", "b", "c", "d")), brokenDetails = setOf("a", "b"))
            val report = checker(service).check(KEY)
            assertTrue(report.passed)
            assertEquals(listOf("a", "b", "c"), service.detailCalls)
        }

    @Test
    fun detailsFailureAfterThreeSamplesIsReported() =
        runBlocking {
            val service =
                FakeService(
                    comicsPerPage = listOf(listOf("a", "b", "c", "d")),
                    brokenDetails = setOf("a", "b", "c", "d"),
                )
            val report = checker(service).check(KEY)
            assertEquals(listOf("a", "b", "c"), service.detailCalls)
            assertEquals(SourceCheckStep.Details, report.failedStep)
            assertEquals(SourceCheckStatus.Failed("details c"), report[SourceCheckStep.Details])
            assertEquals(SourceCheckStatus.Skipped, report[SourceCheckStep.Pages])
            assertEquals(SourceCheckStatus.Skipped, report[SourceCheckStep.Image])
            assertTrue(report.finished)
        }

    @Test
    fun pagesFailureTriesNextSample() =
        runBlocking {
            val service = FakeService(comicsPerPage = listOf(listOf("a", "b")), brokenPages = setOf("a"))
            val report = checker(service).check(KEY)
            assertTrue(report.passed)
            assertEquals(listOf("a", "b"), service.detailCalls)
        }

    @Test
    fun pagesFailureIsReportedWithImageSkipped() =
        runBlocking {
            val service = FakeService(comicsPerPage = listOf(listOf("a")), brokenPages = setOf("a"))
            val report = checker(service).check(KEY)
            assertEquals(SourceCheckStep.Pages, report.failedStep)
            assertEquals(SourceCheckStatus.Failed("pages a"), report[SourceCheckStep.Pages])
            assertEquals(SourceCheckStatus.Skipped, report[SourceCheckStep.Image])
            assertIs<SourceCheckStatus.Passed>(report[SourceCheckStep.Details])
            Unit
        }

    @Test
    fun emptyPageListFails() =
        runBlocking {
            val service = FakeService(comicsPerPage = listOf(listOf("a")), emptyPages = true)
            val report = checker(service).check(KEY)
            assertEquals(SourceCheckStatus.Failed("", SourceCheckFailureKind.Empty), report[SourceCheckStep.Pages])
        }

    @Test
    fun imageFailureTriesNextSampleThenReports() =
        runBlocking {
            val probed = mutableListOf<String>()
            val probe =
                SourceImageProbe { _, _, comicId, _ ->
                    probed += comicId
                    if (comicId == "b") AppResult.Success("JPG") else AppResult.Failure("not an image")
                }
            val service = FakeService(comicsPerPage = listOf(listOf("a", "b")))
            assertTrue(SourceAvailabilityChecker(service, probe).check(KEY).passed)
            assertEquals(listOf("a", "b"), probed)

            val failing =
                SourceAvailabilityChecker(
                    FakeService(comicsPerPage = listOf(listOf("a", "b", "c"))),
                    { _, _, _, _ -> AppResult.Failure("bad bytes") },
                )
            val report = failing.check(KEY)
            assertEquals(SourceCheckStep.Image, report.failedStep)
            assertEquals(SourceCheckStatus.Failed("bad bytes"), report[SourceCheckStep.Image])
        }

    @Test
    fun furthestFailureIsReported() =
        runBlocking {
            // "a" fails at details, "b" gets to pages: the pages error is the useful one.
            val service =
                FakeService(
                    comicsPerPage = listOf(listOf("a", "b")),
                    brokenDetails = setOf("a"),
                    brokenPages = setOf("b"),
                )
            val report = checker(service).check(KEY)
            assertEquals(SourceCheckStep.Pages, report.failedStep)
            assertIs<SourceCheckStatus.Passed>(report[SourceCheckStep.Details])
            Unit
        }

    @Test
    fun customComicSkipsCatalogAndTestsOnlyThatComic() =
        runBlocking {
            val service = FakeService(brokenDetails = setOf("mine"))
            val report = checker(service).check(KEY, comicId = " mine ")
            assertEquals(SourceCheckStatus.Skipped, report[SourceCheckStep.Catalog])
            assertEquals(listOf("mine"), service.detailCalls)
            assertEquals(0, service.exploreCalls.size)
            assertEquals(SourceCheckStep.Details, report.failedStep)
            assertEquals("mine", report.comicId)
        }

    @Test
    fun comicWithoutChaptersReadsWithEmptyChapterId() =
        runBlocking {
            val service = FakeService(chapterless = true)
            assertTrue(checker(service).check(KEY).passed)
            assertEquals(listOf(""), service.pageChapters)
        }

    @Test
    fun slowStepTimesOut() =
        runBlocking {
            val service = FakeService(detailsDelayMillis = 10_000)
            val report = SourceAvailabilityChecker(service, OK_PROBE, stepTimeoutMillis = 50).check(KEY)
            assertEquals(SourceCheckStep.Details, report.failedStep)
            assertEquals(SourceCheckStatus.Failed("", SourceCheckFailureKind.Timeout), report[SourceCheckStep.Details])
        }

    @Test
    fun slowCatalogTimesOut() =
        runBlocking {
            val service = FakeService(exploreDelayMillis = 10_000)
            val report = SourceAvailabilityChecker(service, OK_PROBE, stepTimeoutMillis = 50).check(KEY)
            assertEquals(SourceCheckStatus.Failed("", SourceCheckFailureKind.Timeout), report[SourceCheckStep.Catalog])
        }

    @Test
    fun thrownExceptionBecomesFailure() =
        runBlocking {
            val service = FakeService(throwInDetails = true)
            val report = checker(service).check(KEY)
            assertEquals(SourceCheckStatus.Failed("kaput"), report[SourceCheckStep.Details])
        }

    @Test
    fun cancellationPropagates() =
        runBlocking {
            val started = CompletableDeferred<Unit>()
            val service = FakeService(onExplore = { started.complete(Unit) })
            val job = async { checker(service).check(KEY) }
            withTimeout(5_000) { started.await() }
            job.cancel()
            var cancelled = false
            try {
                withTimeout(5_000) { job.await() }
            } catch (_: CancellationException) {
                cancelled = true
            }
            assertTrue(cancelled)
            assertTrue(service.exploreCancelled.get())
            assertEquals(0, service.detailCalls.size)
        }

    @Test
    fun checkAllRunsTwoAtATime() =
        runBlocking {
            val service = FakeService(exploreDelayMillis = 80)
            val reports = checker(service).checkAll(listOf("s1", "s2", "s3", "s4", "s5"))
            assertEquals(5, reports.size)
            assertTrue(reports.values.all { it.finished && it.passed })
            assertEquals(2, service.maxConcurrentExplores.get())
        }

    private fun checker(service: ComicSourceService) =
        SourceAvailabilityChecker(
            service,
            OK_PROBE,
            stepTimeoutMillis = 5_000,
        )

    private companion object {
        const val KEY = "test"
        val OK_PROBE = SourceImageProbe { _, _, _, _ -> AppResult.Success("PNG") }
    }
}

private class FakeService(
    private val comicsPerPage: List<List<String>> = listOf(listOf("a")),
    explorePages: List<ExplorePageDefinition>? = null,
    private val brokenExplorePages: Set<Int> = emptySet(),
    private val exploreError: String? = null,
    private val categoryIds: List<String>? = null,
    private val searchIds: List<String> = emptyList(),
    private val brokenDetails: Set<String> = emptySet(),
    private val brokenPages: Set<String> = emptySet(),
    private val emptyPages: Boolean = false,
    private val chapterless: Boolean = false,
    private val throwInDetails: Boolean = false,
    private val detailsDelayMillis: Long = 0,
    private val exploreDelayMillis: Long = 0,
    private val onExplore: (suspend () -> Unit)? = null,
) : ComicSourceService by unsupported() {
    val detailCalls = mutableListOf<String>()
    val pageChapters = mutableListOf<String>()
    val exploreCalls = mutableListOf<Int>()
    val searchCalls = AtomicInteger()
    val exploreCancelled =
        java.util.concurrent.atomic
            .AtomicBoolean(false)
    val maxConcurrentExplores = AtomicInteger()
    private val activeExplores = AtomicInteger()

    private val definitions =
        explorePages ?: comicsPerPage.indices.map { ExplorePageDefinition("p$it", "singlePageWithMultiPart", it) }

    override val sources =
        MutableStateFlow(
            listOf("test", "s1", "s2", "s3", "s4", "s5").map { key ->
                ComicSourceInfo(key, key, "1", "$key.js", explorePages = definitions, hasSearch = true)
            },
        )

    override suspend fun explore(
        sourceKey: String,
        pageIndex: Int,
        page: Int,
        next: String?,
    ): AppResult<ExplorePageContent> {
        val active = activeExplores.incrementAndGet()
        maxConcurrentExplores.updateAndGet { maxOf(it, active) }
        try {
            synchronized(exploreCalls) { exploreCalls += pageIndex }
            if (onExplore != null) {
                onExplore.invoke()
                try {
                    awaitCancellation()
                } catch (cancelled: CancellationException) {
                    exploreCancelled.set(true)
                    throw cancelled
                }
            }
            if (exploreDelayMillis > 0) delay(exploreDelayMillis)
            exploreError?.let { return AppResult.Failure(it) }
            if (pageIndex in brokenExplorePages) return AppResult.Failure("explore $pageIndex")
            val ids = comicsPerPage.getOrElse(pageIndex) { emptyList() }
            return AppResult.Success(
                ExplorePageContent(
                    sections = listOf(ExploreSection("s", ids.take(1).map(::comic))),
                    comics = ids.drop(1).map(::comic),
                ),
            )
        } finally {
            activeExplores.decrementAndGet()
        }
    }

    override suspend fun category(
        sourceKey: String,
        refresh: Boolean,
    ): AppResult<CategoryDefinition> {
        if (categoryIds == null) return AppResult.Failure("no category")
        val target =
            com.lings.venera.model.PageJumpTarget(
                sourceKey,
                "category",
                kotlinx.serialization.json.JsonObject(
                    mapOf("category" to kotlinx.serialization.json.JsonPrimitive("c")),
                ),
            )
        return AppResult.Success(
            CategoryDefinition(
                "c",
                listOf(
                    com.lings.venera.model.CategoryPart(
                        "p",
                        "fixed",
                        listOf(
                            com.lings.venera.model
                                .CategoryItem("c", target),
                        ),
                    ),
                ),
            ),
        )
    }

    override suspend fun categoryComics(
        sourceKey: String,
        category: String,
        parameter: String?,
        options: List<String>,
        page: Int,
    ): AppResult<ComicPage> = AppResult.Success(ComicPage(categoryIds.orEmpty().map(::comic)))

    override suspend fun search(
        sourceKey: String,
        keyword: String,
        options: List<String>,
        page: Int,
        next: String?,
    ): AppResult<ComicPage> {
        searchCalls.incrementAndGet()
        return AppResult.Success(ComicPage(searchIds.map(::comic)))
    }

    override suspend fun loadDetails(
        sourceKey: String,
        comicId: String,
    ): AppResult<ComicDetails> {
        synchronized(detailCalls) { detailCalls += comicId }
        if (detailsDelayMillis > 0) delay(detailsDelayMillis)
        if (throwInDetails) throw IllegalStateException("kaput")
        if (comicId in brokenDetails) return AppResult.Failure("details $comicId")
        val chapters =
            if (chapterless) {
                null
            } else {
                ComicChapters(
                    listOf(ComicChapters.ChapterGroup("", listOf(ComicChapter("ch1", "1"), ComicChapter("ch2", "2")))),
                )
            }
        return AppResult.Success(ComicDetails(comicId, sourceKey, "title-$comicId", "", chapters = chapters))
    }

    override suspend fun loadPages(
        sourceKey: String,
        comicId: String,
        chapterId: String,
    ): AppResult<List<String>> {
        synchronized(pageChapters) { pageChapters += chapterId }
        if (comicId in brokenPages) return AppResult.Failure("pages $comicId")
        return AppResult.Success(if (emptyPages) emptyList() else listOf("p1", "p2", "p3"))
    }

    private fun comic(id: String) = Comic(id = id, sourceKey = "test", title = id, cover = "")
}

private inline fun <reified T> unsupported(): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
        error("Unexpected ${T::class.simpleName} operation: ${method.name}")
    } as T
