package com.lings.venera.data

import com.lings.venera.core.AppResult
import com.lings.venera.model.FavoriteItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class FollowUpdatesTaskTest {
    @Test
    fun startsForegroundBeforeWorkAndIgnoresRepeatedStarts() =
        runBlocking {
            val ready = CompletableDeferred<Unit>()
            val finish = CompletableDeferred<Unit>()
            val events = mutableListOf<String>()
            var executions = 0
            val task =
                task(
                    execute = { folder, progress ->
                        assertEquals("Selected folder", folder)
                        executions++
                        events += "execute"
                        progress(progress(1, 4))
                        finish.await()
                        AppResult.Success(FollowUpdatesReport(4, 2, 1))
                    },
                    begin = {
                        events += "foreground"
                        ready.await()
                    },
                    end = { events += "end" },
                )
            try {
                assertTrue(task.start("Selected folder"))
                assertFalse(task.start())
                assertEquals(0, executions)
                assertEquals(FollowUpdatesTaskPhase.Starting, task.state.value.phase)
                ready.complete(Unit)
                assertEquals(1, executions)
                assertEquals(
                    1,
                    task.state.value.progress
                        ?.current,
                )
                assertFalse(task.start())
                // An observer/dialog can disappear without affecting the application-owned job.
                assertEquals(FollowUpdatesTaskPhase.Running, task.state.value.phase)
                finish.complete(Unit)
                assertEquals(FollowUpdatesTaskPhase.Completed, task.state.value.phase)
                assertEquals(FollowUpdatesReport(4, 2, 1), task.state.value.report)
                assertEquals(listOf("foreground", "execute", "end"), events)
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun cancellationStopsRealWorkKeepsProgressAndAllowsRetry() =
        runBlocking {
            var executions = 0
            var stopped = 0
            var endState: FollowUpdatesTaskState? = null
            val task =
                task(
                    execute = { _, progress ->
                        executions++
                        if (executions > 1) return@task AppResult.Success(FollowUpdatesReport(0, 0, 0))
                        try {
                            progress(progress(2, 10))
                            awaitCancellation()
                        } finally {
                            stopped++
                        }
                    },
                    end = { endState = it },
                )
            try {
                task.start()
                task.cancel()
                val state = task.awaitTerminal()
                assertEquals(1, stopped)
                assertEquals(FollowUpdatesTaskPhase.Cancelled, state.phase)
                assertEquals(2, state.progress?.current)
                assertEquals(state, endState)
                assertTrue(task.start())
                assertEquals(FollowUpdatesTaskPhase.Completed, task.awaitTerminal().phase)
                assertEquals(2, executions)
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun cancellingDuringForegroundStartupNeverStartsNetworkWork() =
        runBlocking {
            var executions = 0
            var ends = 0
            val task =
                task(
                    execute = { _, _ ->
                        executions++
                        AppResult.Success(FollowUpdatesReport(1, 0, 0))
                    },
                    begin = { awaitCancellation() },
                    end = { ends++ },
                )
            try {
                task.start()
                task.cancel()
                assertEquals(FollowUpdatesTaskPhase.Cancelled, task.awaitTerminal().phase)
                assertEquals(0, executions)
                assertEquals(1, ends)
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun foregroundFailureIsVisibleAndDoesNotRunUnprotectedWork() =
        runBlocking {
            var executed = false
            val task =
                task(
                    execute = { _, _ ->
                        executed = true
                        AppResult.Success(FollowUpdatesReport(0, 0, 0))
                    },
                    begin = { error("Foreground service unavailable") },
                )
            try {
                task.start()
                assertFalse(executed)
                assertEquals(FollowUpdatesTaskPhase.Failed, task.awaitTerminal().phase)
                assertEquals("Foreground service unavailable", task.state.value.error)
                assertTrue(task.start())
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun timeoutCancelsWorkAndPreservesItsFailureReason() =
        runBlocking {
            var stop: ((String?) -> Unit)? = null
            var cancelled = false
            val task =
                task(
                    execute = { _, _ ->
                        try {
                            awaitCancellation()
                        } finally {
                            cancelled = true
                        }
                    },
                    begin = { stop = it },
                )
            try {
                task.start()
                assertNotNull(stop).invoke("The system stopped this check")
                val state = task.awaitTerminal()
                assertTrue(cancelled)
                assertEquals(FollowUpdatesTaskPhase.Failed, state.phase)
                assertEquals("The system stopped this check", state.error)
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun sourceFailureAndThrownFailureAreBothTerminalAndRetryable() =
        runBlocking {
            var attempt = 0
            val task =
                task(execute = { _, _ ->
                    attempt++
                    when (attempt) {
                        1 -> AppResult.Failure("Network error")
                        2 -> error("Storage error")
                        else -> AppResult.Success(FollowUpdatesReport(0, 0, 0))
                    }
                })
            try {
                assertTrue(task.start())
                assertEquals("Network error", task.awaitTerminal().error)
                assertTrue(task.start())
                assertEquals("Storage error", task.awaitTerminal().error)
                assertTrue(task.start())
                assertEquals(FollowUpdatesReport(0, 0, 0), task.awaitTerminal().report)
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun shutdownCancelsRunningWorkAndRejectsNewStarts() =
        runBlocking {
            val task = task(execute = { _, _ -> awaitCancellation() })
            task.start()
            task.closeAndJoin()
            assertEquals(FollowUpdatesTaskPhase.Cancelled, task.state.value.phase)
            assertFalse(task.start())
        }

    @Test
    fun doesNotAllowRestartUntilForegroundCleanupHasFinished() =
        runBlocking {
            val cleanedUp = CompletableDeferred<Unit>()
            val task =
                task(
                    execute = { _, _ -> AppResult.Success(FollowUpdatesReport(0, 0, 0)) },
                    end = { cleanedUp.await() },
                )
            try {
                task.start()
                assertTrue(task.state.value.isActive)
                assertFalse(task.start())
                cleanedUp.complete(Unit)
                assertEquals(FollowUpdatesTaskPhase.Completed, task.awaitTerminal().phase)
                assertTrue(task.start())
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun anOldNotificationCannotCancelTheNextCheck() =
        runBlocking {
            val callbacks = mutableListOf<(String?) -> Unit>()
            val task =
                task(
                    execute = { _, _ -> awaitCancellation() },
                    begin = { callbacks += it },
                )
            try {
                task.start()
                val oldCancel = callbacks.single()
                task.cancel()
                task.awaitTerminal()
                task.start()
                oldCancel(null)
                assertTrue(task.state.value.isActive)
                callbacks.last()(null)
                assertEquals(FollowUpdatesTaskPhase.Cancelled, task.awaitTerminal().phase)
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun concurrentManualAndAutomaticStartsLaunchOnlyOneCheck() =
        runBlocking {
            val task = task(execute = { _, _ -> awaitCancellation() }, hasDueItems = { true })
            try {
                val starts =
                    List(32) { index ->
                        async(Dispatchers.Default) { if (index % 2 == 0) task.start() else task.startIfDue() }
                    }.awaitAll()
                assertEquals(1, starts.count { it })
                task.cancel()
                assertEquals(FollowUpdatesTaskPhase.Cancelled, task.awaitTerminal().phase)
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun automaticCheckUsesTheSameForegroundProgressCancellationAndRetry() =
        runBlocking {
            val foregroundReady = CompletableDeferred<Unit>()
            val events = mutableListOf<String>()
            val modes = mutableListOf<Boolean>()
            val updates = mutableListOf<FollowUpdatesTaskState>()
            var stopFromNotification: ((String?) -> Unit)? = null
            var ended: FollowUpdatesTaskState? = null
            val task =
                FollowUpdatesTask(
                    execute = { _, onlyIfDue, report ->
                        events += "execute"
                        modes += onlyIfDue
                        report(progress(2, 5))
                        awaitCancellation()
                    },
                    hasDueItems = { true },
                    beginForeground = {
                        events += "foreground"
                        stopFromNotification = it
                        foregroundReady.await()
                    },
                    updateForeground = { updates += it },
                    endForeground = { ended = it },
                    scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
                )
            try {
                assertTrue(task.startIfDue())
                assertEquals(listOf("foreground"), events)
                assertEquals(FollowUpdatesTaskPhase.Starting, task.state.value.phase)
                assertFalse(task.start())
                assertFalse(task.startIfDue())
                foregroundReady.complete(Unit)
                assertEquals(listOf("foreground", "execute"), events)
                assertEquals(listOf(true), modes)
                assertEquals(2, updates.last().progress?.current)
                assertNotNull(stopFromNotification).invoke(null)
                assertEquals(FollowUpdatesTaskPhase.Cancelled, task.awaitTerminal().phase)
                assertEquals(task.state.value, ended)
                assertEquals(2, ended?.progress?.current)
                assertTrue(task.start())
                assertEquals(listOf(true, false), modes)
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun idlePollsPreserveResultsAndDoNotPostForegroundNotifications() =
        runBlocking {
            var foregroundStarts = 0
            var executions = 0
            val task =
                task(
                    execute = { _, _ ->
                        executions++
                        AppResult.Success(FollowUpdatesReport(4, 2, 0))
                    },
                    hasDueItems = { false },
                    begin = { foregroundStarts++ },
                )
            try {
                assertFalse(task.startIfDue())
                assertEquals(FollowUpdatesTaskPhase.Idle, task.state.value.phase)
                assertEquals(0, foregroundStarts)
                assertTrue(task.start())
                val result = task.awaitTerminal()
                repeat(3) { assertFalse(task.startIfDue()) }
                assertEquals(result, task.state.value)
                assertEquals(1, foregroundStarts)
                assertEquals(1, executions)
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun automaticCheckSurvivesItsPollingCallerLeavingTheForeground() =
        runBlocking {
            val finish = CompletableDeferred<Unit>()
            val started = CompletableDeferred<Unit>()
            var ended = false
            val task =
                task(
                    execute = { _, report ->
                        report(progress(1, 3))
                        finish.await()
                        AppResult.Success(FollowUpdatesReport(3, 1, 0))
                    },
                    hasDueItems = { true },
                    end = { ended = true },
                )
            try {
                val polling =
                    launch {
                        assertTrue(task.startIfDue())
                        started.complete(Unit)
                        awaitCancellation()
                    }
                started.await()
                polling.cancelAndJoin()
                assertEquals(FollowUpdatesTaskPhase.Running, task.state.value.phase)
                assertFalse(ended)
                finish.complete(Unit)
                assertEquals(FollowUpdatesReport(3, 1, 0), task.awaitTerminal().report)
                assertTrue(ended)
            } finally {
                task.closeAndJoin()
            }
        }

    @Test
    fun cancellingADueLookupReleasesTheGateWithoutStartingANotification() =
        runBlocking {
            val entered = CompletableDeferred<Unit>()
            var foregroundStarts = 0
            val task =
                task(
                    execute = { _, _ -> AppResult.Success(FollowUpdatesReport(0, 0, 0)) },
                    hasDueItems = {
                        entered.complete(Unit)
                        awaitCancellation()
                    },
                    begin = { foregroundStarts++ },
                )
            try {
                val polling = launch { task.startIfDue() }
                entered.await()
                assertFalse(task.start())
                polling.cancelAndJoin()
                assertEquals(FollowUpdatesTaskPhase.Idle, task.state.value.phase)
                assertEquals(0, foregroundStarts)
                assertTrue(task.start())
                assertEquals(FollowUpdatesTaskPhase.Completed, task.awaitTerminal().phase)
                assertEquals(1, foregroundStarts)
            } finally {
                task.closeAndJoin()
            }
        }

    private fun task(
        execute: suspend (String?, (FollowUpdateProgress) -> Unit) -> AppResult<FollowUpdatesReport>,
        hasDueItems: suspend () -> Boolean = { false },
        begin: suspend ((String?) -> Unit) -> Unit = {},
        end: suspend (FollowUpdatesTaskState) -> Unit = {},
    ) = FollowUpdatesTask(
        execute = { folder, _, progress -> execute(folder, progress) },
        hasDueItems = hasDueItems,
        beginForeground = begin,
        endForeground = end,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
    )

    private suspend fun FollowUpdatesTask.awaitTerminal(): FollowUpdatesTaskState =
        withTimeout(5_000.milliseconds) { state.first { !it.isActive } }

    private fun progress(current: Int, total: Int) =
        FollowUpdateProgress(
            current = current,
            total = total,
            comic = FavoriteItem("Folder", "id", "source", "Comic", "", createdAt = 0, displayOrder = 0),
            updated = false,
        )
}
