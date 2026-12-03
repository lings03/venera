package com.lings.venera.data

import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.getOrNull
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.DownloadState
import com.lings.venera.model.DownloadTask
import com.lings.venera.model.LocalComic
import com.lings.venera.network.NetworkClient
import com.lings.venera.network.NetworkRequest
import com.lings.venera.platform.DownloadForegroundStatus
import com.lings.venera.platform.PickedFile
import com.lings.venera.platform.PlatformServices
import com.lings.venera.settings.SettingsStore
import com.lings.venera.source.ComicSourceService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import kotlin.random.Random
import kotlin.time.Clock

class DownloadManager(
    private val fileSystem: FileSystem,
    private val repository: DownloadsRepository,
    private val localComicsRepository: LocalComicsRepository,
    private val sourceService: ComicSourceService,
    private val imageRepository: ImageRepository,
    private val settingsStore: SettingsStore,
    private val localLibrary: LocalLibrary,
    private val platformServices: PlatformServices,
    private val networkClient: NetworkClient,
    private val archiveService: ArchiveService,
    private val pageRetryDelaysMillis: List<Long> = PAGE_RETRY_DELAYS_MILLIS,
) : AutoCloseable {
    private val supervisorJob = SupervisorJob()
    private val scope = CoroutineScope(supervisorJob + Dispatchers.Default)
    private val pendingDetails = mutableMapOf<String, ComicDetails>()

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var activeTaskId: String? = null
    private val runGate = DownloadRunGate()
    private val cancellationDispositions = mutableMapOf<String, CancellationDisposition>()
    private val requeueMutations = mutableMapOf<String, (DownloadTask) -> DownloadTask>()
    private val mutableSpeedBytesPerSecond = MutableStateFlow(0L)

    val tasks: Flow<List<DownloadTask>> = repository.items
    val speedBytesPerSecond: StateFlow<Long> = mutableSpeedBytesPerSecond.asStateFlow()

    fun initialize() {
        // A process can be terminated between two progress updates. Keep those tasks recoverable.
        repository.pauseInterrupted(now())
    }

    fun onAppResumed() {
        val active = activeTaskId?.let(repository::get)
        if (activeJob?.isActive == true && active?.state == DownloadState.Running) {
            updateForeground(active)
        } else {
            scheduleNext()
        }
    }

    fun enqueue(
        details: ComicDetails,
        chapterIds: List<String>,
    ): String {
        requireOriginalDownloadSource(details.sourceKey)
        require(chapterIds.isNotEmpty()) { "Select at least one chapter" }
        val existing =
            repository
                .allNow()
                .firstOrNull { task ->
                    task.comicId == details.comicId && task.sourceKey == details.sourceKey &&
                        !task.isArchive &&
                        task.state !in setOf(DownloadState.Completed, DownloadState.Cancelled)
                }
        if (existing != null) {
            rememberDetails(existing.taskId, details)
            requestActiveCancellation(existing.taskId, CancellationDisposition.Requeue) { task ->
                task.copy(chapters = (task.chapters + chapterIds).distinct())
            }
            val latest = repository.get(existing.taskId) ?: existing
            repository.put(
                latest.copy(
                    chapters = (latest.chapters + chapterIds).distinct(),
                    state = DownloadState.Queued,
                    errorMessage = null,
                    updatedAt = now(),
                ),
            )
            scheduleNext()
            return existing.taskId
        }
        val taskId = randomId()
        val timestamp = now()
        val task =
            DownloadTask(
                taskId = taskId,
                comicId = details.comicId,
                sourceKey = details.sourceKey,
                title = details.title,
                cover = details.cover,
                chapters = chapterIds,
                state = DownloadState.Queued,
                createdAt = timestamp,
                updatedAt = timestamp,
            )
        repository.put(task)
        rememberDetails(taskId, details)
        scheduleNext()
        return taskId
    }

    fun enqueueArchive(
        details: ComicDetails,
        url: String,
    ): String {
        requireOriginalDownloadSource(details.sourceKey)
        require(url.isNotBlank()) { "The archive URL is empty" }
        require(localComicsRepository.get(details.comicId, details.sourceKey) == null) {
            "The comic is already in the local library"
        }
        val existing =
            repository
                .allNow()
                .firstOrNull { task ->
                    task.comicId == details.comicId && task.sourceKey == details.sourceKey && task.isArchive &&
                        task.state !in setOf(DownloadState.Completed, DownloadState.Cancelled)
                }
        if (existing != null) {
            rememberDetails(existing.taskId, details)
            requestActiveCancellation(existing.taskId, CancellationDisposition.Requeue) { task ->
                task.copy(chapters = listOf(ARCHIVE_TASK_PREFIX + url))
            }
            val latest = repository.get(existing.taskId) ?: existing
            repository.put(
                latest.copy(
                    chapters = listOf(ARCHIVE_TASK_PREFIX + url),
                    state = DownloadState.Queued,
                    errorMessage = null,
                    updatedAt = now(),
                ),
            )
            scheduleNext()
            return existing.taskId
        }
        val taskId = randomId()
        val timestamp = now()
        repository.put(
            DownloadTask(
                taskId = taskId,
                comicId = details.comicId,
                sourceKey = details.sourceKey,
                title = details.title,
                cover = details.cover,
                chapters = listOf(ARCHIVE_TASK_PREFIX + url),
                state = DownloadState.Queued,
                createdAt = timestamp,
                updatedAt = timestamp,
            ),
        )
        rememberDetails(taskId, details)
        scheduleNext()
        return taskId
    }

    fun resume(taskId: String) {
        val task = repository.get(taskId) ?: return
        if (task.state !in setOf(DownloadState.Paused, DownloadState.Failed, DownloadState.Queued)) return
        requestActiveCancellation(taskId, CancellationDisposition.Requeue)
        repository.get(taskId)?.let { latest ->
            repository.put(latest.copy(state = DownloadState.Queued, errorMessage = null, updatedAt = now()))
        }
        scheduleNext()
    }

    fun pause(taskId: String) {
        requestActiveCancellation(taskId, CancellationDisposition.Pause)
        repository.get(taskId)?.let { latest ->
            repository.put(latest.copy(state = DownloadState.Paused, updatedAt = now()))
        }
        scheduleNext()
    }

    fun cancel(taskId: String) {
        forgetDetails(taskId)
        val wasActive = requestActiveCancellation(taskId, CancellationDisposition.Cancel)
        repository.get(taskId)?.let { latest ->
            repository.put(latest.copy(state = DownloadState.Cancelled, updatedAt = now()))
        }
        if (!wasActive) cleanupArchiveFile(taskId)
        scheduleNext()
    }

    fun remove(taskId: String) {
        forgetDetails(taskId)
        val wasActive = requestActiveCancellation(taskId, CancellationDisposition.Remove)
        repository.remove(taskId)
        if (!wasActive) cleanupArchiveFile(taskId)
        scheduleNext()
    }

    fun pauseAll() {
        val active = activeTaskId
        val tasks =
            repository
                .allNow()
                .filter { task -> task.state == DownloadState.Running || task.state == DownloadState.Queued }
        if (active != null) requestActiveCancellation(active, CancellationDisposition.Pause)
        tasks.forEach { task ->
            repository.get(task.taskId)?.let { latest ->
                repository.put(latest.copy(state = DownloadState.Paused, updatedAt = now()))
            }
        }
    }

    suspend fun pauseAllAndAwait() {
        val running = activeJob
        pauseAll()
        running?.cancelAndJoin()
    }

    fun resumeAll() {
        val tasks =
            repository
                .allNow()
                .filter { task -> task.state == DownloadState.Paused || task.state == DownloadState.Failed }
        activeTaskId?.let { taskId ->
            if (tasks.any { task -> task.taskId == taskId }) {
                requestActiveCancellation(taskId, CancellationDisposition.Requeue)
            }
        }
        tasks.forEach { task ->
            repository.get(task.taskId)?.let { latest ->
                repository.put(latest.copy(state = DownloadState.Queued, errorMessage = null, updatedAt = now()))
            }
        }
        scheduleNext()
    }

    fun clearFinished() {
        repository.clearFinished()
    }

    fun moveToFirst(taskId: String) {
        val task = repository.get(taskId) ?: return
        if (task.state !in setOf(DownloadState.Queued, DownloadState.Paused, DownloadState.Failed)) return
        val firstOrder = repository.allNow().minOfOrNull(DownloadTask::createdAt) ?: task.createdAt
        val updated =
            task.copy(
                state = DownloadState.Queued,
                errorMessage = null,
                createdAt = firstOrder - 1,
                updatedAt = now(),
            )
        activeTaskId?.let { currentId ->
            requestActiveCancellation(currentId, CancellationDisposition.Requeue) { current ->
                if (currentId == taskId) current.copy(createdAt = updated.createdAt) else current
            }
            repository.get(currentId)?.let { current ->
                repository.put(current.copy(state = DownloadState.Queued, updatedAt = now()))
            }
        }
        val latest = repository.get(taskId) ?: task
        repository.put(
            latest.copy(
                state = DownloadState.Queued,
                errorMessage = null,
                createdAt = updated.createdAt,
                updatedAt = now(),
            ),
        )
        scheduleNext()
    }

    private fun requestActiveCancellation(
        taskId: String,
        disposition: CancellationDisposition,
        requeueMutation: ((DownloadTask) -> DownloadTask)? = null,
    ): Boolean =
        synchronized(this) {
            if (activeTaskId != taskId) return@synchronized false
            // From here on the running coroutine may still report progress, but it no longer owns the task.
            runGate.invalidate()
            cancellationDispositions[taskId] = disposition
            if (disposition == CancellationDisposition.Requeue) {
                val previous = requeueMutations[taskId]
                requeueMutations[taskId] =
                    when {
                        previous == null -> requeueMutation ?: { task -> task }
                        requeueMutation == null -> previous
                        else -> { task -> requeueMutation(previous(task)) }
                    }
            } else {
                requeueMutations.remove(taskId)
            }
            activeJob?.cancel()
            true
        }

    private fun rememberDetails(
        taskId: String,
        details: ComicDetails,
    ) {
        synchronized(this) { pendingDetails[taskId] = details }
    }

    private fun takeDetails(taskId: String): ComicDetails? =
        synchronized(this) { pendingDetails.remove(taskId) }

    private fun forgetDetails(taskId: String) {
        synchronized(this) { pendingDetails.remove(taskId) }
    }

    @Synchronized
    private fun scheduleNext() {
        if (activeTaskId != null) return
        val next =
            repository
                .allNow()
                .filter { task -> task.state == DownloadState.Queued }
                .minByOrNull(DownloadTask::createdAt) ?: return
        activeTaskId = next.taskId
        val token = runGate.start()
        val job =
            scope.launchSafely(next.taskId, token) {
                val latest = repository.get(next.taskId) ?: return@launchSafely
                requireOriginalDownloadSource(latest.sourceKey)
                val details =
                    takeDetails(next.taskId)
                        ?: sourceService.loadDetails(latest.sourceKey, latest.comicId).getOrNull()
                        ?: error("Unable to reload comic details")
                val archiveUrl = latest.archiveUrl
                if (archiveUrl == null) {
                    download(latest, details, token)
                } else {
                    downloadArchive(latest, details, archiveUrl, token)
                }
            }
        activeJob = job
        job.start()
    }

    private suspend fun download(
        originalTask: DownloadTask,
        details: ComicDetails,
        token: Long,
    ) = withContext(Dispatchers.Default) {
        var task = originalTask.copy(state = DownloadState.Running, errorMessage = null, updatedAt = now())
        putIfCurrent(token, task)
        val foregroundEnabled = platformServices.ensureDownloadNotificationPermission()
        if (foregroundEnabled) updateForegroundIfCurrent(token, task)
        val existingComic = localComicsRepository.get(details.comicId, details.sourceKey)
        val directory =
            originalTask.directory?.toPath()
                ?: existingComic?.let(localLibrary::comicDirectory)
                ?: (localLibrary.rootDirectory / sanitizePathSegment("${details.title}_${details.comicId.take(12)}"))
        fileSystem.createDirectories(directory)
        val coverName = downloadCover(details, directory).ifBlank { existingComic?.cover.orEmpty() }
        val downloadedChapters = existingComic?.downloadedChapters.orEmpty().toMutableSet()

        val selectedChapters =
            originalTask.chapters.ifEmpty {
                details.chapters
                    ?.groups
                    .orEmpty()
                    .flatMap { group -> group.chapters.map { chapter -> chapter.id } }
                    .ifEmpty { listOf("") }
            }
        val chapterPages = linkedMapOf<String, List<String>>()
        selectedChapters.forEach { chapterId ->
            val pages =
                sourceService.loadPages(details.sourceKey, details.comicId, chapterId).getOrNull()
                    ?: error("Failed to load chapter $chapterId")
            chapterPages[chapterId] = pages
        }
        val total = chapterPages.values.sumOf(List<String>::size).toLong()
        task = task.copy(totalItems = total, directory = directory.toString(), updatedAt = now())
        putIfCurrent(token, task)
        if (foregroundEnabled) updateForegroundIfCurrent(token, task)

        fun chapterDirectoryOf(chapterId: String): Path =
            if (chapterId.isBlank()) directory else directory / sanitizePathSegment(chapterId)

        // Only valid page files count. Leftover .part files and error pages saved as images are
        // removed, so a retry downloads exactly the pages that are still missing.
        val existingPages =
            chapterPages.mapValues { (chapterId, pages) ->
                fileSystem.existingValidPages(chapterDirectoryOf(chapterId), pages.size)
            }
        var completed = existingPages.values.sumOf { pages -> pages.size }.toLong()
        task = task.copy(completedItems = completed, updatedAt = now())
        putIfCurrent(token, task)
        var speedWindowStartedAt = now()
        var speedWindowBytes = 0L
        var consecutiveFailures = 0
        var missingPages = 0
        var hasLocalContent = existingComic != null
        val parallelism =
            settingsStore.settings.value.downloadThreads
                .coerceIn(1, 16)
        val semaphore = Semaphore(parallelism)
        for ((chapterId, pages) in chapterPages) {
            val chapterDirectory = chapterDirectoryOf(chapterId)
            fileSystem.createDirectories(chapterDirectory)
            val present = existingPages.getValue(chapterId)
            var chapterMissing = 0
            coroutineScope {
                pages
                    .mapIndexedNotNull { index, imageKey ->
                        if (index in present) return@mapIndexedNotNull null
                        async(Dispatchers.Default) {
                            semaphore.withPermit {
                                // A failed page does not cancel its siblings; it is only counted as missing.
                                val result =
                                    downloadPageWithRetry(
                                        details = details,
                                        chapterId = chapterId,
                                        imageKey = imageKey,
                                        page = index + 1,
                                        targetBase = chapterDirectory / pageFileBaseName(index),
                                    )
                                synchronized(this@DownloadManager) {
                                    val failure = result.exceptionOrNull()
                                    if (failure != null) {
                                        chapterMissing++
                                        consecutiveFailures++
                                        if (consecutiveFailures >= MAX_CONSECUTIVE_PAGE_FAILURES) {
                                            throw SourceUnavailableException(consecutiveFailures, failure)
                                        }
                                    } else {
                                        consecutiveFailures = 0
                                        completed++
                                        speedWindowBytes += result.getOrDefault(0L)
                                        val currentTime = now()
                                        val elapsed = currentTime - speedWindowStartedAt
                                        val speedDue = elapsed >= SPEED_UPDATE_INTERVAL_MILLIS
                                        if (speedDue && runGate.isCurrent(token)) {
                                            mutableSpeedBytesPerSecond.value =
                                                speedWindowBytes * 1_000L / elapsed.coerceAtLeast(1L)
                                            speedWindowStartedAt = currentTime
                                            speedWindowBytes = 0L
                                        }
                                        task = task.copy(completedItems = completed, updatedAt = currentTime)
                                        putIfCurrent(token, task)
                                        if (foregroundEnabled && speedDue) updateForegroundIfCurrent(token, task)
                                    }
                                }
                            }
                        }
                    }.awaitAll()
            }
            missingPages += chapterMissing
            // A chapter with missing pages stays "not downloaded"; the next run fills in the gaps.
            if (chapterMissing > 0) continue
            hasLocalContent = true
            if (chapterId.isNotBlank()) downloadedChapters += chapterId
            putLocalComicIfCurrent(token, details, directory, coverName, downloadedChapters, existingComic)
        }

        if (hasLocalContent) {
            putLocalComicIfCurrent(token, details, directory, coverName, downloadedChapters, existingComic)
        }
        val finished =
            if (missingPages > 0) {
                task.copy(
                    state = DownloadState.Failed,
                    completedItems = completed,
                    errorMessage = missingPagesErrorMessage(missingPages),
                    updatedAt = now(),
                )
            } else {
                task.copy(state = DownloadState.Completed, completedItems = total, updatedAt = now())
            }
        putIfCurrent(token, finished)
    }

    private fun putLocalComicIfCurrent(
        token: Long,
        details: ComicDetails,
        directory: Path,
        coverName: String,
        downloadedChapters: Set<String>,
        existingComic: LocalComic?,
    ) {
        runGate.ifCurrent(token) {
            localComicsRepository.put(
                details.toLocalComic(
                    directory = localLibrary.storedDirectory(directory),
                    coverName = coverName,
                    downloadedChapters = downloadedChapters.toList(),
                    createdAt = existingComic?.createdAt ?: now(),
                ),
            )
        }
    }

    private suspend fun downloadPageWithRetry(
        details: ComicDetails,
        chapterId: String,
        imageKey: String,
        page: Int,
        targetBase: Path,
    ): Result<Long> {
        var lastFailure: Throwable? = null
        for (attempt in 0..pageRetryDelaysMillis.size) {
            if (attempt > 0) delay(pageRetryDelaysMillis[attempt - 1])
            try {
                return Result.success(downloadPage(details, chapterId, imageKey, page, targetBase))
            } catch (throwable: CancellationException) {
                throw throwable
            } catch (throwable: Throwable) {
                // A paused task can surface as an I/O error from the cancelled call; stop instead of retrying.
                currentCoroutineContext().ensureActive()
                lastFailure = throwable
            }
        }
        AppLogger.warning(
            "Download",
            "Page $page of ${details.title} ($chapterId) is missing after ${pageRetryDelaysMillis.size + 1} attempts",
            lastFailure,
        )
        return Result.failure(lastFailure ?: IllegalStateException("Failed to load image $page"))
    }

    private suspend fun downloadArchive(
        originalTask: DownloadTask,
        details: ComicDetails,
        url: String,
        token: Long,
    ) = withContext(Dispatchers.Default) {
        var task = originalTask.copy(state = DownloadState.Running, errorMessage = null, updatedAt = now())
        putIfCurrent(token, task)
        val foregroundEnabled = platformServices.ensureDownloadNotificationPermission()
        if (foregroundEnabled) updateForegroundIfCurrent(token, task)
        val temporary = archiveFile(originalTask.taskId)
        fileSystem.createDirectories(temporary.parent!!)
        var downloaded = if (fileSystem.exists(temporary)) fileSystem.metadata(temporary).size ?: 0L else 0L
        val alreadyComplete = task.totalItems in 1L..downloaded
        if (!alreadyComplete) {
            var output: okio.BufferedSink? = null
            var speedWindowStartedAt = now()
            var speedWindowBytes = 0L
            // The response callback opens the sink; use() here would capture the initial null.
            @Suppress("ConvertTryFinallyToUseCall")
            try {
                networkClient.stream(
                    request =
                        NetworkRequest(
                            url = url,
                            headers = if (downloaded > 0L) mapOf("Range" to "bytes=$downloaded-") else emptyMap(),
                            timeoutMillis = ARCHIVE_DOWNLOAD_TIMEOUT_MILLIS,
                        ),
                    onResponse = { response ->
                        require(response.status in 200..299) { "Download failed (HTTP ${response.status})" }
                        val append = downloaded > 0L && response.status == 206
                        if (!append) {
                            if (fileSystem.exists(temporary)) fileSystem.delete(temporary)
                            downloaded = 0L
                        }
                        output =
                            if (append) {
                                fileSystem.appendingSink(temporary).buffer()
                            } else {
                                fileSystem.sink(temporary).buffer()
                            }
                        task =
                            task.copy(
                                completedItems = downloaded,
                                totalItems = response.totalBytes ?: 0L,
                                updatedAt = now(),
                            )
                        putIfCurrent(token, task)
                        if (foregroundEnabled) updateForegroundIfCurrent(token, task)
                    },
                    onBytes = { buffer, byteCount ->
                        output?.write(buffer, 0, byteCount)
                        downloaded += byteCount
                        speedWindowBytes += byteCount
                        val currentTime = now()
                        val elapsed = currentTime - speedWindowStartedAt
                        if (elapsed >= SPEED_UPDATE_INTERVAL_MILLIS) {
                            mutableSpeedBytesPerSecond.value =
                                speedWindowBytes * 1_000L / elapsed.coerceAtLeast(1L)
                            speedWindowStartedAt = currentTime
                            speedWindowBytes = 0L
                            task = task.copy(completedItems = downloaded, updatedAt = currentTime)
                            putIfCurrent(token, task)
                            if (foregroundEnabled) updateForegroundIfCurrent(token, task)
                        }
                    },
                )
            } finally {
                output?.close()
            }
        }
        val actualSize = fileSystem.metadata(temporary).size ?: downloaded
        require(actualSize > 0L) { "The downloaded archive is empty" }
        if (task.totalItems > 0L) {
            require(actualSize >= task.totalItems) { "The archive download ended before all bytes were received" }
        }
        task = task.copy(completedItems = actualSize, totalItems = actualSize, updatedAt = now())
        putIfCurrent(token, task)
        if (foregroundEnabled) updateForegroundIfCurrent(token, task)
        val imported =
            archiveService.importDownloadedComic(
                PickedFile(
                    name = url.substringBefore('?').substringAfterLast('/').ifBlank { "archive.zip" },
                    path = temporary,
                ),
                details,
            )
        val comic =
            when (imported) {
                is AppResult.Success -> imported.value
                is AppResult.Failure -> throw imported.throwable ?: IllegalStateException(imported.message)
            }
        if (fileSystem.exists(temporary)) fileSystem.delete(temporary)
        putIfCurrent(
            token,
            task.copy(
                state = DownloadState.Completed,
                completedItems = actualSize,
                totalItems = actualSize,
                directory = localLibrary.comicDirectory(comic).toString(),
                updatedAt = now(),
            ),
        )
    }

    private suspend fun downloadPage(
        details: ComicDetails,
        chapterId: String,
        imageKey: String,
        page: Int,
        targetBase: Path,
    ): Long {
        val cached =
            when (
                val loaded =
                    imageRepository.loadDownloadImage(details.sourceKey, imageKey, details.comicId, chapterId, page)
            ) {
                is AppResult.Success -> loaded.value.toPath()
                is AppResult.Failure -> throw loaded.throwable ?: IllegalStateException(loaded.message)
            }
        val extension = cached.name.substringAfterLast('.', "jpg")
        val target = targetBase.parent!! / "${targetBase.name}.$extension"
        val temporary = target.parent!! / "${target.name}.part"
        if (fileSystem.exists(temporary)) fileSystem.delete(temporary)
        fileSystem.copy(cached, temporary)
        val check = fileSystem.checkImageFile(temporary)
        if (check is ImageBytesCheck.Rejected) {
            fileSystem.delete(temporary)
            throw InvalidImageDataException(check.reason)
        }
        if (fileSystem.exists(target)) fileSystem.delete(target)
        fileSystem.atomicMove(temporary, target)
        return fileSystem.metadata(target).size ?: 0L
    }

    private suspend fun downloadCover(
        details: ComicDetails,
        directory: Path,
    ): String {
        if (details.cover.isBlank()) return ""
        return runCatching {
            val cached =
                imageRepository.loadThumbnail(details.sourceKey, details.cover, details.comicId).getOrNull()?.toPath()
                    ?: error("Failed to load cover")
            val extension = cached.name.substringAfterLast('.', "jpg")
            val fileName = "cover.$extension"
            if (fileSystem.exists(directory / fileName)) fileSystem.delete(directory / fileName)
            fileSystem.copy(cached, directory / fileName)
            fileName
        }.onFailure { throwable ->
            AppLogger.warning("Download", "Failed to download cover for ${details.title}", throwable)
        }.getOrDefault("")
    }

    private fun CoroutineScope.launchSafely(
        taskId: String,
        token: Long,
        block: suspend () -> Unit,
    ): Job =
        launch(start = CoroutineStart.LAZY) {
            try {
                block()
            } catch (_: CancellationException) {
                // The explicit pause/cancel action owns the persisted state.
            } catch (throwable: Throwable) {
                AppLogger.error("Download", "Download $taskId failed", throwable)
                runGate.ifCurrent(token) {
                    repository.get(taskId)?.let { task ->
                        repository.put(
                            task.copy(
                                state = DownloadState.Failed,
                                errorMessage = throwable.message ?: throwable::class.simpleName,
                                updatedAt = now(),
                            ),
                        )
                    }
                }
            } finally {
                val cancellation =
                    synchronized(this@DownloadManager) {
                        runGate.finish(token)
                        val disposition = cancellationDispositions.remove(taskId)
                        val requeueMutation = requeueMutations.remove(taskId)
                        if (activeTaskId == taskId) {
                            activeTaskId = null
                            activeJob = null
                            mutableSpeedBytesPerSecond.value = 0L
                            platformServices.updateDownloadForeground(null)
                        }
                        disposition to requeueMutation
                    }
                when (cancellation.first) {
                    CancellationDisposition.Pause -> {
                        repository.get(taskId)?.let { task ->
                            repository.put(task.copy(state = DownloadState.Paused, updatedAt = now()))
                        }
                    }

                    CancellationDisposition.Requeue -> {
                        repository.get(taskId)?.let { task ->
                            val updated = cancellation.second?.invoke(task) ?: task
                            repository.put(
                                updated.copy(
                                    state = DownloadState.Queued,
                                    errorMessage = null,
                                    updatedAt = now(),
                                ),
                            )
                        }
                    }

                    CancellationDisposition.Cancel -> {
                        repository.get(taskId)?.let { task ->
                            repository.put(task.copy(state = DownloadState.Cancelled, updatedAt = now()))
                        }
                        cleanupArchiveFile(taskId)
                    }

                    CancellationDisposition.Remove -> {
                        repository.remove(taskId)
                        cleanupArchiveFile(taskId)
                    }

                    null -> {
                        val persisted = repository.get(taskId)
                        if (persisted == null || persisted.state == DownloadState.Cancelled) {
                            cleanupArchiveFile(taskId)
                        }
                    }
                }
                scheduleNext()
            }
        }

    override fun close() {
        platformServices.updateDownloadForeground(null)
        activeTaskId?.let { taskId -> requestActiveCancellation(taskId, CancellationDisposition.Pause) }
        repository
            .allNow()
            .filter { task -> task.state == DownloadState.Running || task.state == DownloadState.Queued }
            .forEach { task ->
                repository.put(task.copy(state = DownloadState.Paused, updatedAt = now()))
            }
        scope.cancel()
    }

    suspend fun closeAndJoin() {
        close()
        supervisorJob.join()
    }

    private fun updateForeground(task: DownloadTask) {
        platformServices.updateDownloadForeground(
            DownloadForegroundStatus(
                title = task.title,
                completedItems = task.completedItems,
                totalItems = task.totalItems,
                queuedTasks =
                    repository.allNow().count { value ->
                        value.state == DownloadState.Queued || value.state == DownloadState.Running
                    },
                speedBytesPerSecond = mutableSpeedBytesPerSecond.value,
            ),
        )
    }

    private fun putIfCurrent(
        token: Long,
        task: DownloadTask,
    ) {
        runGate.ifCurrent(token) { repository.put(task) }
    }

    private fun updateForegroundIfCurrent(
        token: Long,
        task: DownloadTask,
    ) {
        if (runGate.isCurrent(token)) updateForeground(task)
    }

    private fun archiveFile(taskId: String): Path =
        platformServices.paths.cacheDirectory / "archive_downloads" / "$taskId.part"

    private fun cleanupArchiveFile(taskId: String) {
        val file = archiveFile(taskId)
        runCatching {
            if (fileSystem.exists(file)) fileSystem.delete(file)
        }.onFailure { throwable ->
            AppLogger.warning("Download", "Could not remove the temporary archive $taskId", throwable)
        }
    }
}

/**
 * Hands out one token per task run. Only the current run may persist progress or a final state, so
 * a coroutine that keeps running after pause or cancel cannot overwrite the user's action.
 */
internal class DownloadRunGate {
    private var sequence = 0L
    private var current = NO_RUN

    @Synchronized
    fun start(): Long {
        sequence++
        current = sequence
        return sequence
    }

    @Synchronized
    fun invalidate() {
        current = NO_RUN
    }

    @Synchronized
    fun finish(token: Long) {
        if (current == token) current = NO_RUN
    }

    @Synchronized
    fun isCurrent(token: Long): Boolean = token != NO_RUN && current == token

    /** Runs [block] under the gate lock, so [invalidate] cannot interleave with the write. */
    @Synchronized
    fun <T> ifCurrent(
        token: Long,
        block: () -> T,
    ): T? = if (isCurrent(token)) block() else null

    private companion object {
        const val NO_RUN = 0L
    }
}

private class SourceUnavailableException(
    failures: Int,
    cause: Throwable,
) : IllegalStateException("$failures pages failed in a row: ${cause.message ?: cause::class.simpleName}", cause)

/**
 * Returns the indexes of pages in [directory] that already hold a valid image. Partial `.part`
 * files and files that are not images are deleted so the next run downloads them again.
 */
internal fun FileSystem.existingValidPages(
    directory: Path,
    pageCount: Int,
): Set<Int> {
    if (pageCount <= 0 || !exists(directory)) return emptySet()
    val candidates =
        list(directory)
            .mapNotNull { path ->
                val index = path.name.pageIndexOrNull() ?: return@mapNotNull null
                if (index in 0 until pageCount) index to path else null
            }.sortedWith(compareBy({ it.first }, { it.second.name.endsWith(PART_SUFFIX) }, { it.second.name }))
    val present = mutableSetOf<Int>()
    candidates.forEach { (index, path) ->
        val partial = path.name.endsWith(PART_SUFFIX)
        val valid = !partial && runCatching { checkImageFile(path) }.getOrNull() is ImageBytesCheck.Accepted
        when {
            valid -> {
                present += index
            }

            // A second valid copy of a page is left alone; only broken files are removed.
            else -> {
                runCatching { delete(path) }.onFailure { throwable ->
                    AppLogger.warning("Download", "Could not remove the incomplete page $path", throwable)
                }
            }
        }
    }
    return present
}

private fun String.pageIndexOrNull(): Int? {
    val prefix = substringBefore('.', "")
    if (prefix.length != 5 || !prefix.all(Char::isDigit)) return null
    return prefix.toInt() - 1
}

private fun pageFileBaseName(index: Int): String = (index + 1).toString().padStart(5, '0')

internal fun missingPagesErrorMessage(count: Int): String = "$MISSING_PAGES_ERROR_PREFIX$count"

/** Pages the last run could not download, or null when the task did not end that way. */
val DownloadTask.missingPageCount: Int?
    get() =
        errorMessage
            ?.takeIf { message -> message.startsWith(MISSING_PAGES_ERROR_PREFIX) }
            ?.removePrefix(MISSING_PAGES_ERROR_PREFIX)
            ?.toIntOrNull()
            ?.takeIf { count -> count > 0 }

private const val PART_SUFFIX = ".part"

private enum class CancellationDisposition {
    Pause,
    Requeue,
    Cancel,
    Remove,
}

private val DownloadTask.archiveUrl: String?
    get() =
        chapters
            .singleOrNull()
            ?.takeIf { value ->
                value.startsWith(ARCHIVE_TASK_PREFIX)
            }?.removePrefix(ARCHIVE_TASK_PREFIX)

private val DownloadTask.isArchive: Boolean
    get() = archiveUrl != null

private fun ComicDetails.toLocalComic(
    directory: String,
    coverName: String,
    downloadedChapters: List<String>,
    createdAt: Long,
): LocalComic =
    LocalComic(
        comicId = comicId,
        sourceKey = sourceKey,
        title = title,
        subtitle = subtitle,
        tags = plainTags,
        directory = directory,
        chapters = chapters.toJsonObject(),
        cover = coverName,
        comicType = dartStringHash(sourceKey),
        downloadedChapters = downloadedChapters.distinct(),
        createdAt = createdAt,
    )

private fun com.lings.venera.model.ComicChapters?.toJsonObject(): JsonObject {
    if (this == null) return JsonObject(emptyMap())
    if (!isGrouped) {
        return buildJsonObject {
            all.forEach { chapter -> put(chapter.id, JsonPrimitive(chapter.title)) }
        }
    }
    return buildJsonObject {
        groups.forEach { group ->
            put(
                group.title,
                buildJsonObject {
                    group.chapters.forEach { chapter -> put(chapter.id, JsonPrimitive(chapter.title)) }
                },
            )
        }
    }
}

private fun randomId(): String =
    Random.nextBytes(16).joinToString("") { byte -> (byte.toInt() and 0xFF).toString(16).padStart(2, '0') }

private fun now(): Long = Clock.System.now().toEpochMilliseconds()

internal fun requireOriginalDownloadSource(sourceKey: String) {
    require(sourceKey != com.lings.venera.model.COLLECTION_SOURCE_KEY) {
        "Download collections through their original comic tasks"
    }
}

private const val SPEED_UPDATE_INTERVAL_MILLIS = 500L
private const val MAX_CONSECUTIVE_PAGE_FAILURES = 5
private const val MISSING_PAGES_ERROR_PREFIX = "venera:missing-pages:"
private val PAGE_RETRY_DELAYS_MILLIS = listOf(1_000L, 3_000L)
private const val ARCHIVE_DOWNLOAD_TIMEOUT_MILLIS = 30L * 60L * 1_000L
internal const val ARCHIVE_TASK_PREFIX = "venera:archive:"
