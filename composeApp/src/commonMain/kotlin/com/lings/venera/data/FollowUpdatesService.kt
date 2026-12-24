package com.lings.venera.data

import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.collectionFollowSignature
import com.lings.venera.model.comicUpdateTimeMarker
import com.lings.venera.model.isCollectionSource
import com.lings.venera.settings.ImplicitDataStore
import com.lings.venera.settings.SettingsStore
import com.lings.venera.source.ComicSourceService
import com.lings.venera.source.comicSourceHttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

data class FollowUpdatesReport(
    val checked: Int,
    val updated: Int,
    val failed: Int,
    /** Comics skipped because their source answered HTTP 429; they stay due for the next check. */
    val rateLimited: Int = 0,
)

data class FollowUpdateProgress(
    val current: Int,
    val total: Int,
    val comic: FavoriteItem,
    val updated: Boolean,
    val error: String? = null,
)

val FavoriteItem.isUnavailableForFollowUpdates: Boolean
    get() = lastCheckTime == UNAVAILABLE_FOLLOW_UPDATE_CHECK_TIME

class FollowUpdatesService(
    private val favorites: FavoritesRepository,
    private val sourceService: ComicSourceService,
    private val settingsStore: SettingsStore,
    private val implicitDataStore: ImplicitDataStore,
    private val collectionRepository: ComicCollectionRepository? = null,
    private val itemTimeout: Duration = 30.seconds,
) {
    private val operationMutex = Mutex()
    private val rateLimits = FollowUpdateRateLimits(implicitDataStore)
    private val mutableChecking = MutableStateFlow(false)

    val checking = mutableChecking.asStateFlow()

    suspend fun checkNow(
        onlyIfDue: Boolean = false,
        onProgress: (FollowUpdateProgress) -> Unit = {},
    ): AppResult<FollowUpdatesReport> =
        withContext(Dispatchers.Default) {
            if (!operationMutex.tryLock()) {
                return@withContext AppResult.Failure("An update check is already running")
            }
            try {
                val settings = settingsStore.settings.value
                if (!settings.followUpdateScope().isEnabled) {
                    return@withContext AppResult.Failure("Select folders to follow updates first")
                }
                val currentTime = now()
                val items =
                    favorites.followedItemsNow(settings).filter {
                        !onlyIfDue || it.isDueForFollowUpdates(currentTime, settings.followUpdateIntervalHours())
                    }
                if (onlyIfDue && items.isEmpty()) {
                    return@withContext AppResult.Success(FollowUpdatesReport(0, 0, 0))
                }
                checkItems(items, onProgress)
            } finally {
                operationMutex.unlock()
            }
        }

    suspend fun checkOne(
        comicId: String,
        sourceKey: String,
        onProgress: (FollowUpdateProgress) -> Unit = {},
    ): AppResult<FollowUpdatesReport> =
        withContext(Dispatchers.Default) {
            operationMutex.withLock {
                val settings = settingsStore.settings.value
                if (!settings.followUpdateScope().isEnabled) {
                    return@withLock AppResult.Failure("Select folders to follow updates first")
                }
                val item =
                    favorites
                        .followedItemsNow(settings)
                        .firstOrNull { favorite -> favorite.comicId == comicId && favorite.sourceKey == sourceKey }
                        ?: return@withLock AppResult.Failure("The comic was not found in the followed folders")
                checkItems(listOf(item), onProgress)
            }
        }

    private suspend fun checkItems(
        items: List<FavoriteItem>,
        onProgress: (FollowUpdateProgress) -> Unit,
    ): AppResult<FollowUpdatesReport> {
        val checkableItems = items.filterNot { item -> item.isUnavailableForFollowUpdates }
        if (checkableItems.isNotEmpty()) mutableChecking.value = true
        return try {
            var updated = 0
            var failed = 0
            var rateLimited = 0
            // Sources that answered HTTP 429 in this batch, or are still backing off, are not requested again.
            val limitedSources = mutableSetOf<String>()
            checkableItems.forEachIndexed { index, item ->
                currentCoroutineContext().ensureActive()
                reportProgress(onProgress, FollowUpdateProgress(index, checkableItems.size, item, false))
                if (item.sourceKey in limitedSources || rateLimits.isBackingOff(item.sourceKey, now())) {
                    limitedSources += item.sourceKey
                    rateLimited++
                    // lastCheckTime stays untouched, so the comic remains due once the backoff ends.
                    reportProgress(
                        onProgress,
                        FollowUpdateProgress(index + 1, checkableItems.size, item, false, RATE_LIMITED_MESSAGE),
                    )
                    return@forEachIndexed
                }
                // The source holds the shared JS engine until loadInfo returns. Bound the whole
                // check, including retries, so a stalled promise cannot block the rest of the queue.
                val result =
                    withTimeoutOrNull(itemTimeout) { loadDetailsWithRetry(item) }
                        ?: AppResult.Failure("Timed out checking ${item.sourceKey} after $itemTimeout")
                // Some source adapters wrap failures. Never persist a cancelled request as a failure.
                currentCoroutineContext().ensureActive()
                if (result is AppResult.Failure && result.isRateLimitedFailure()) {
                    limitedSources += item.sourceKey
                    rateLimited++
                    val backoff = rateLimits.recordRateLimit(item.sourceKey, now())
                    AppLogger.warning(
                        "FollowUpdates",
                        "${item.sourceKey} is rate limited; skipping it for ${backoff.durationMillis / 60_000} min",
                    )
                    reportProgress(
                        onProgress,
                        FollowUpdateProgress(index + 1, checkableItems.size, item, false, result.message),
                    )
                    return@forEachIndexed
                }
                when (result) {
                    is AppResult.Success -> {
                        rateLimits.reset(item.sourceKey)
                        val details = result.value
                        val latest = details.findUpdateTime()
                        val collectionCheck =
                            if (isCollectionSource(item.sourceKey)) collectionCheck(item.comicId, details) else null
                        // Collections keep their member signature; chapter IDs only apply to ordinary comics.
                        val chapterIds =
                            if (collectionCheck == null) details.chapters?.all?.map { it.id } else null
                        val checkedAt = now()
                        val copies =
                            favorites.updateExistingCopies(item.comicId, item.sourceKey) { copy ->
                                val oldUpdate = copy.lastUpdateTime.comicUpdateTimeMarker()
                                val decision =
                                    followUpdateDecision(
                                        previousChapterIds = copy.lastUpdateChapters,
                                        currentChapterIds = chapterIds,
                                        latestUpdateTime = latest,
                                        previousUpdateTime = oldUpdate,
                                    )
                                val sourceChanged = collectionCheck?.hasNewUpdate ?: decision.sourceChanged
                                val hasNew = copy.hasNewUpdate || sourceChanged
                                copy.copy(
                                    title = details.title.ifBlank { copy.title },
                                    cover = details.cover.ifBlank { copy.cover },
                                    subtitle = details.subtitle.takeIf(String::isNotBlank) ?: copy.subtitle,
                                    author = details.firstAuthor() ?: copy.author,
                                    tags = details.followUpdateTags(),
                                    lastUpdateTime = latest ?: copy.lastUpdateTime,
                                    hasNewUpdate = hasNew,
                                    lastCheckTime = checkedAt,
                                    lastUpdateChapters = decision.chapterBaseline,
                                )
                            }
                        val newlyUpdated = !item.hasNewUpdate && copies.any { it.hasNewUpdate }
                        if (newlyUpdated) updated++
                        // Commit every surviving favorite copy before consuming the collection baseline.
                        // A failed/cancelled settings write must never hide an already discovered update.
                        var error = collectionCheck?.error
                        if (copies.isNotEmpty() && collectionCheck?.signatureToRecord != null) {
                            currentCoroutineContext().ensureActive()
                            when (
                                val saved =
                                    requireNotNull(collectionRepository).recordFollowSignature(
                                        item.comicId,
                                        collectionCheck.signatureToRecord,
                                    )
                            ) {
                                is AppResult.Success -> {
                                    Unit
                                }

                                is AppResult.Failure -> {
                                    if (saved.throwable is CancellationException) throw saved.throwable
                                    currentCoroutineContext().ensureActive()
                                    error = listOfNotNull(error, saved.message).joinToString("; ")
                                }
                            }
                        }
                        if (error != null) {
                            failed++
                            AppLogger.warning("FollowUpdates", "Failed to fully check ${item.title}: $error")
                        }
                        val current = copies.distinctFollowUpdateItems().firstOrNull() ?: item
                        reportProgress(
                            onProgress,
                            FollowUpdateProgress(index + 1, checkableItems.size, current, newlyUpdated, error),
                        )
                    }

                    is AppResult.Failure -> {
                        failed++
                        val checkedAt = now()
                        val unavailable =
                            if (isCollectionSource(item.sourceKey)) {
                                // A member's 404 never makes the whole collection permanently unavailable.
                                collectionRepository != null && collectionRepository.find(item.comicId) == null
                            } else {
                                result.isUnavailableComicFailure()
                            }
                        val copies =
                            favorites.updateExistingCopies(item.comicId, item.sourceKey) { copy ->
                                if (unavailable) {
                                    copy.copy(
                                        hasNewUpdate = false,
                                        lastCheckTime = UNAVAILABLE_FOLLOW_UPDATE_CHECK_TIME,
                                    )
                                } else {
                                    // Do not reactivate an already unavailable copy on a transient error.
                                    copy.copy(
                                        lastCheckTime =
                                            if (copy.isUnavailableForFollowUpdates) {
                                                copy.lastCheckTime
                                            } else {
                                                checkedAt
                                            },
                                    )
                                }
                            }
                        val failedItem = copies.distinctFollowUpdateItems().firstOrNull() ?: item
                        AppLogger.warning("FollowUpdates", "Failed to check ${item.title}: ${result.message}")
                        reportProgress(
                            onProgress,
                            FollowUpdateProgress(
                                index + 1,
                                checkableItems.size,
                                failedItem,
                                false,
                                result.message,
                            ),
                        )
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            implicitDataStore.put(LAST_CHECK_KEY, JsonPrimitive(now()))
            val checked = checkableItems.size - rateLimited
            AppLogger.info(
                "FollowUpdates",
                "Checked $checked comics; found $updated updates, $failed failed, $rateLimited rate limited",
            )
            AppResult.Success(FollowUpdatesReport(checked, updated, failed, rateLimited))
        } finally {
            if (checkableItems.isNotEmpty()) mutableChecking.value = false
        }
    }

    private fun collectionCheck(comicId: String, details: ComicDetails): CollectionFollowCheck {
        val repository =
            collectionRepository ?: return CollectionFollowCheck(error = "Collection update tracking is unavailable")
        val collection =
            repository.find(comicId)
                ?: return CollectionFollowCheck(error = "Collection was deleted during the update check")
        val signature =
            collectionFollowSignature(collection)
                ?: return CollectionFollowCheck(error = "No collection member details are ready to check for updates")
        val failedMembers = details.collectionMemberStates.filter { !it.available || it.error != null }
        return CollectionFollowCheck(
            // The first usable snapshot is a baseline, not an update. Ordinary detail refreshes
            // never advance it, so changes discovered outside this service are still reported.
            hasNewUpdate = collection.lastFollowSignature != null && signature != collection.lastFollowSignature,
            signatureToRecord = signature.takeIf { it != collection.lastFollowSignature },
            error =
                if (failedMembers.isEmpty()) {
                    null
                } else {
                    "Could not refresh ${failedMembers.size} collection member(s); cached details were used"
                },
        )
    }

    private suspend fun loadDetailsWithRetry(item: FavoriteItem): AppResult<ComicDetails> {
        val source =
            sourceService.sources.value.firstOrNull { value -> value.key == item.sourceKey }
                ?: return AppResult.Failure("Comic source not found: ${item.sourceKey}")
        if (!source.enabled) return AppResult.Failure("Comic source is disabled: ${source.name}")
        var lastFailure: AppResult.Failure? = null
        repeat(MAX_CHECK_ATTEMPTS) { attempt ->
            currentCoroutineContext().ensureActive()
            when (val result = sourceService.loadDetails(item.sourceKey, item.comicId)) {
                is AppResult.Success -> {
                    return result
                }

                is AppResult.Failure -> {
                    if (result.throwable is CancellationException) throw result.throwable
                    currentCoroutineContext().ensureActive()
                    lastFailure = result
                    // Retrying a 429 only deepens the rate limit; the caller backs off the whole source.
                    if (result.isUnavailableComicFailure() || result.isRateLimitedFailure()) return result
                    if (attempt + 1 < MAX_CHECK_ATTEMPTS) delay(CHECK_RETRY_DELAY_MILLIS.milliseconds)
                }
            }
        }
        return checkNotNull(lastFailure)
    }

    suspend fun hasDueItems(): Boolean =
        withContext(Dispatchers.Default) {
            val settings = settingsStore.settings.value
            if (!settings.followUpdateScope().isEnabled) return@withContext false
            val currentTime = now()
            favorites.followedItemsNow(settings).any {
                it.isDueForFollowUpdates(currentTime, settings.followUpdateIntervalHours()) &&
                    !rateLimits.isBackingOff(it.sourceKey, currentTime)
            }
        }

    private fun reportProgress(
        callback: (FollowUpdateProgress) -> Unit,
        progress: FollowUpdateProgress,
    ) {
        try {
            callback(progress)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (throwable: Throwable) {
            AppLogger.warning("FollowUpdates", "A progress listener failed", throwable)
        }
    }
}

internal data class FollowUpdateDecision(
    val sourceChanged: Boolean,
    /** The chapter IDs to store after this check; unchanged when the source reported no chapters. */
    val chapterBaseline: List<String>?,
)

/**
 * With a stored chapter baseline, only a chapter ID missing from it counts as an update; a changed
 * update time alone does not. The first chapter list is recorded silently and that check falls back
 * to comparing update times, as does any check whose source reports no chapters.
 */
internal fun followUpdateDecision(
    previousChapterIds: List<String>?,
    currentChapterIds: List<String>?,
    latestUpdateTime: String?,
    previousUpdateTime: String?,
): FollowUpdateDecision {
    val timeChanged = !latestUpdateTime.isNullOrBlank() && latestUpdateTime != previousUpdateTime
    val current =
        currentChapterIds?.distinct()?.takeIf(List<String>::isNotEmpty)
            ?: return FollowUpdateDecision(timeChanged, previousChapterIds)
    if (previousChapterIds == null) return FollowUpdateDecision(timeChanged, current)
    val baseline = previousChapterIds.toSet()
    return FollowUpdateDecision(current.any { it !in baseline }, current)
}

private data class CollectionFollowCheck(
    val hasNewUpdate: Boolean = false,
    val signatureToRecord: String? = null,
    val error: String? = null,
)

private fun ComicDetails.followUpdateTags(): List<String> =
    tags.flatMap { (namespace, values) ->
        if (namespace.lowercase() in FOLLOW_UPDATE_IGNORED_TAG_NAMESPACES) {
            emptyList()
        } else {
            values.map { tag -> "$namespace:$tag" }
        }
    }

private fun now(): Long = Clock.System.now().toEpochMilliseconds()

private fun AppResult.Failure.isUnavailableComicFailure(): Boolean =
    throwable.comicSourceHttpStatusCode() in UNAVAILABLE_HTTP_STATUS_CODES ||
        isUnavailableFollowUpdateFailureMessage(message)

internal fun isUnavailableFollowUpdateFailureMessage(message: String): Boolean {
    val primaryMessage =
        message
            .lineSequence()
            .firstOrNull()
            ?.trim()
            .orEmpty()
    return UNAVAILABLE_COMIC_FAILURE_MARKERS.any { marker -> primaryMessage.contains(marker, ignoreCase = true) } ||
        UNAVAILABLE_HTTP_STATUS_PATTERNS.any { pattern -> pattern.containsMatchIn(primaryMessage) }
}

private const val LAST_CHECK_KEY = "follow_updates_last_check"
private const val RATE_LIMITED_MESSAGE = "The comic source is rate limited; checks resume after the backoff"
private const val MAX_CHECK_ATTEMPTS = 3
private const val CHECK_RETRY_DELAY_MILLIS = 2_000L
private const val UNAVAILABLE_FOLLOW_UPDATE_CHECK_TIME = Long.MAX_VALUE
private val UNAVAILABLE_HTTP_STATUS_CODES = setOf(404, 410)
private val UNAVAILABLE_HTTP_STATUS_PATTERNS =
    listOf(
        Regex(
            """(?i)\bhttp(?:/\d(?:\.\d)?)?(?:\s+(?:status(?:\s+code)?|code|error))?\s*[:=]?\s*(?:404|410)\b""",
        ),
        Regex(
            """(?i)\b(?:response\s+)?status(?:\s+code)?["']?\s*[:=]?\s*["']?(?:404|410)\b""",
        ),
        Regex("""(?i)^\s*(?:error\s*[:=-]\s*)?(?:404\s+not\s+found|410\s+gone)\b"""),
        Regex("""(?i)\b(?:request|response)\s+(?:failed|error)\s*[:=-]\s*(?:404|410)\b"""),
        Regex("""^\s*(?:404|410)\s*$"""),
    )
private val UNAVAILABLE_COMIC_FAILURE_MARKERS =
    listOf(
        "\u6f2b\u753b\u4e0d\u5b58\u5728\u6216\u5df2\u88ab\u5220\u9664",
        "\u6f2b\u756b\u4e0d\u5b58\u5728\u6216\u5df2\u88ab\u522a\u9664",
        "comic does not exist or has been deleted",
        "comic doesn't exist or has been deleted",
        "manga does not exist or has been deleted",
        "manga doesn't exist or has been deleted",
    )
private val FOLLOW_UPDATE_IGNORED_TAG_NAMESPACES = setOf("author", "artist", "time")
