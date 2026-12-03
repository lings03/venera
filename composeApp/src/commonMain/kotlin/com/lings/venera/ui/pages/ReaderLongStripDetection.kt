package com.lings.venera.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.data.ImageDimensions
import com.lings.venera.data.readImageDimensions
import com.lings.venera.data.resolveReaderImageFile
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.switched_to_webtoon
import com.lings.venera.generated.resources.undo
import com.lings.venera.model.ReaderMode
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.canSetComicReaderSettingAutomatically
import com.lings.venera.settings.effectiveReaderSettings
import com.lings.venera.settings.hasScopedReaderSetting
import com.lings.venera.settings.withComicReaderSetting
import com.lings.venera.ui.components.LocalAppFeedback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.getString
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarResult
import kotlin.time.Duration.Companion.milliseconds

internal const val LONG_STRIP_SAMPLE_PAGES = 5
internal const val LONG_STRIP_MIN_RATIO = 2.4F
internal const val LONG_STRIP_SLICE_MAX_RATIO = 0.5F
private const val LONG_STRIP_SAMPLE_TIMEOUT_MILLIS = 4_000L
private const val READER_MODE_KEY = "readerMode"

/**
 * Decides from the first pages' sizes whether a chapter is a long strip. At least four of five
 * samples (all of them below five) must be tall, or the chapter must be cut into equal-width slices
 * that are much wider than tall, a shape no ordinary page or spread has.
 */
internal fun isLongStripComic(
    samples: List<ImageDimensions>,
    pageCount: Int,
): Boolean {
    val valid = samples.filter { it.width > 0 && it.height > 0 }
    val expected = minOf(pageCount, LONG_STRIP_SAMPLE_PAGES)
    if (expected <= 0 || valid.size < minOf(expected, 3)) return false

    fun share(count: Int): Boolean = count * 5 >= valid.size * 4
    val tall = valid.count { it.height.toFloat() / it.width >= LONG_STRIP_MIN_RATIO }
    if (share(tall)) return true
    val widest = valid.maxOf { it.width }
    val equalWidth = widest - valid.minOf { it.width } <= widest / 100
    val slices = valid.count { it.height.toFloat() / it.width <= LONG_STRIP_SLICE_MAX_RATIO }
    return valid.size >= 3 && equalWidth && share(slices)
}

/**
 * Whether the app may switch this comic by itself. A reader mode set for the comic, its source or this
 * device is the user's choice; only the global default may be overridden.
 */
internal fun AppSettings.longStripDetectionApplies(
    comicId: String,
    sourceKey: String,
): Boolean {
    val effective = effectiveReaderSettings(comicId, sourceKey)
    return effective.detectLongStripComics &&
        !ReaderMode.fromStorageValue(effective.readerMode).isContinuousReaderMode() &&
        canSetComicReaderSettingAutomatically(comicId, sourceKey, READER_MODE_KEY) &&
        !hasScopedReaderSetting(sourceKey, READER_MODE_KEY)
}

/**
 * Samples the first pages once per opened comic, after they are loaded, and switches the comic to
 * Webtoon with a comic-scoped override. Undo writes the previous mode as the comic's own choice, so
 * the comic is never examined again and cannot flip back and forth.
 */
@Composable
internal fun ReaderLongStripDetectionEffect(
    container: AppContainer,
    comicId: String?,
    sourceKey: String?,
    chapterId: String?,
    title: String,
    pages: List<String>?,
) {
    val feedback = LocalAppFeedback.current
    val currentPages by rememberUpdatedState(pages)
    val currentChapterId by rememberUpdatedState(chapterId)
    LaunchedEffect(container, comicId, sourceKey) {
        if (comicId == null || sourceKey == null) return@LaunchedEffect
        if (!container.settingsStore.settings.value
                .longStripDetectionApplies(comicId, sourceKey)
        ) {
            return@LaunchedEffect
        }
        val loaded = snapshotFlow { currentPages }.first { it != null }.orEmpty()
        if (loaded.isEmpty()) return@LaunchedEffect
        val samples = sampleReaderImageSizes(container, loaded, sourceKey, comicId, currentChapterId.orEmpty())
        if (!isLongStripComic(samples, loaded.size)) return@LaunchedEffect
        var previousMode: String? = null
        container.settingsStore.update { current ->
            // The user may have chosen a mode while the pages were sampled.
            if (current.longStripDetectionApplies(comicId, sourceKey)) {
                previousMode = current.effectiveReaderSettings(comicId, sourceKey).readerMode
                current.withComicReaderSetting(
                    comicId = comicId,
                    sourceKey = sourceKey,
                    key = READER_MODE_KEY,
                    value = JsonPrimitive(ReaderMode.Webtoon.storageValue),
                    comicTitle = title,
                )
            } else {
                previousMode = null
                current
            }
        }
        val restoreMode = previousMode ?: return@LaunchedEffect
        val result =
            feedback.show(
                message = getString(Res.string.switched_to_webtoon),
                actionLabel = getString(Res.string.undo),
                duration = SnackbarDuration.Long,
            )
        if (result == SnackbarResult.ActionPerformed) {
            container.settingsStore.update { current ->
                current.withComicReaderSetting(comicId, sourceKey, READER_MODE_KEY, JsonPrimitive(restoreMode))
            }
        }
    }
}

/** Header reads of the first pages; the files are the ones the reader is loading anyway. */
private suspend fun sampleReaderImageSizes(
    container: AppContainer,
    pages: List<String>,
    sourceKey: String,
    comicId: String,
    chapterId: String,
): List<ImageDimensions> =
    coroutineScope {
        val samples =
            pages.take(LONG_STRIP_SAMPLE_PAGES).mapIndexed { index, key ->
                async(Dispatchers.IO) {
                    try {
                        val path =
                            resolveReaderImageFile(key, container.fileSystem) {
                                container.imageRepository.prefetchReaderImage(
                                    sourceKey = sourceKey,
                                    imageKey = key,
                                    comicId = comicId,
                                    chapterId = chapterId,
                                    page = index + 1,
                                )
                            } ?: return@async null
                        container.fileSystem.readImageDimensions(path)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        AppLogger.warning("Reader", "Could not read the size of page ${index + 1}", error)
                        null
                    }
                }
            }
        withTimeoutOrNull(LONG_STRIP_SAMPLE_TIMEOUT_MILLIS.milliseconds) { samples.awaitAll() }
        val finished = samples.filter { it.isCompleted && !it.isCancelled }
        samples.forEach { it.cancel() }
        withContext(Dispatchers.Default) { finished.mapNotNull { it.await() } }
    }
