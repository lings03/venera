package com.lings.venera.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.data.READING_STATS_FLUSH_INTERVAL_MILLIS
import com.lings.venera.data.ReadingSessionTracker
import com.lings.venera.data.ReadingStatEntry
import com.lings.venera.ui.LocalNavigationPageVisible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

private class ReadingTrackerSession(
    val comicId: String,
    val sourceKey: String,
) {
    val tracker = ReadingSessionTracker()
}

/**
 * Records active reading time for the open comic. Time counts while this reader is the visible page,
 * the app is in the foreground, pages are shown and tracking is not paused, and only within the idle
 * timeout of the last interaction. Batches are written every [READING_STATS_FLUSH_INTERVAL_MILLIS]
 * and when reading stops, never per page turn.
 *
 * Returns the callback to report an interaction; [readerActivity] wires pointer input to it.
 */
@Composable
internal fun rememberReadingTimeTracker(
    container: AppContainer,
    comicId: String?,
    sourceKey: String?,
    title: String,
    cover: String,
    chapterId: String?,
    currentPage: Int,
    readerReady: Boolean,
): () -> Unit {
    val settings by container.settingsStore.settings.collectAsState()
    val pageVisible = LocalNavigationPageVisible.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val session =
        remember(comicId, sourceKey) {
            if (comicId.isNullOrBlank() ||
                sourceKey.isNullOrBlank()
            ) {
                null
            } else {
                ReadingTrackerSession(comicId, sourceKey)
            }
        }
    val latestTitle by rememberUpdatedState(title)
    val latestCover by rememberUpdatedState(cover)
    val active =
        session != null && readerReady && pageVisible && !settings.readingStatisticsPaused &&
            lifecycleState.isAtLeast(Lifecycle.State.STARTED)

    fun drainEntries(session: ReadingTrackerSession): List<ReadingStatEntry> {
        val now = currentTimeMillis()
        return session.tracker.drain().map { delta ->
            ReadingStatEntry(
                day = delta.day.toString(),
                comicId = session.comicId,
                sourceKey = session.sourceKey,
                title = latestTitle,
                cover = latestCover.takeUnless { it.startsWith("data:") }.orEmpty(),
                durationMs = delta.durationMs,
                pagesRead = delta.pagesRead,
                lastReadTime = now,
            )
        }
    }

    fun write(entries: List<ReadingStatEntry>) {
        if (entries.isEmpty()) return
        runCatching { container.database.readingStats.add(entries) }
            .onFailure { AppLogger.warning("ReadingStats", "Could not record reading time", it) }
    }

    if (session != null) {
        LaunchedEffect(session, active) {
            session.tracker.setActive(active, currentTimeMillis())
            if (!active) {
                write(drainEntries(session))
                return@LaunchedEffect
            }
            while (true) {
                delay(READING_STATS_FLUSH_INTERVAL_MILLIS.milliseconds)
                session.tracker.advance(currentTimeMillis())
                val entries = drainEntries(session)
                withContext(Dispatchers.Default) { write(entries) }
            }
        }
        LaunchedEffect(session, active, chapterId, currentPage) {
            if (active) session.tracker.onPageViewed(chapterId.orEmpty() to currentPage, currentTimeMillis())
        }
        DisposableEffect(session) {
            onDispose {
                session.tracker.setActive(false, currentTimeMillis())
                write(drainEntries(session))
            }
        }
    }
    return remember(session) {
        val report: () -> Unit = { session?.tracker?.onInteraction(currentTimeMillis()) }
        report
    }
}

/** Reports every pointer event, including hover and wheel, without consuming it. */
internal fun Modifier.readerActivity(onActivity: () -> Unit): Modifier =
    pointerInput(onActivity) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial)
                onActivity()
            }
        }
    }

private fun currentTimeMillis(): Long = Clock.System.now().toEpochMilliseconds()
