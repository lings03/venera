package com.lings.venera.data

import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

enum class FollowUpdatesTaskPhase {
    Idle,
    Starting,
    Running,
    Cancelling,
    Completed,
    Cancelled,
    Failed,
}

data class FollowUpdatesTaskState(
    val phase: FollowUpdatesTaskPhase = FollowUpdatesTaskPhase.Idle,
    val progress: FollowUpdateProgress? = null,
    val report: FollowUpdatesReport? = null,
    val error: String? = null,
) {
    val isActive: Boolean
        get() =
            phase == FollowUpdatesTaskPhase.Starting ||
                phase == FollowUpdatesTaskPhase.Running ||
                phase == FollowUpdatesTaskPhase.Cancelling
}

/** A single, application-owned check. A page or dialog only observes it; neither owns its lifetime. */
class FollowUpdatesTask(
    private val execute: suspend (String?, Boolean, (FollowUpdateProgress) -> Unit) -> AppResult<FollowUpdatesReport>,
    private val hasDueItems: suspend () -> Boolean = { false },
    private val beginForeground: suspend ((String?) -> Unit) -> Unit = {},
    private val updateForeground: (FollowUpdatesTaskState) -> Unit = {},
    private val endForeground: suspend (FollowUpdatesTaskState) -> Unit = {},
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val operation = Mutex()
    private val mutableState = MutableStateFlow(FollowUpdatesTaskState())
    val state = mutableState.asStateFlow()

    private class Run {
        @Volatile
        var job: Job? = null
        val stop = MutableStateFlow<Stop?>(null)
        val finished = CompletableDeferred<Unit>()
    }

    private data class Stop(
        val reason: String?,
    )

    @Volatile
    private var currentRun: Run? = null

    @Volatile
    private var closed = false

    /** Returns false immediately when a check is already starting, running, or stopping. */
    fun start(folder: String? = null): Boolean {
        if (closed || !operation.tryLock()) return false
        launchCheck(folder, onlyIfDue = false)
        return true
    }

    /** Idle polls keep the previous result and never start a foreground notification. */
    suspend fun startIfDue(): Boolean {
        if (closed || !operation.tryLock()) return false
        var started = false
        try {
            if (!hasDueItems() || closed) return false
            currentCoroutineContext().ensureActive()
            launchCheck(folder = null, onlyIfDue = true)
            started = true
            return true
        } finally {
            if (!started) operation.unlock()
        }
    }

    // The Gradle compiler requires this opt-in for ATOMIC; the IDE currently reports it as redundant.
    @OptIn(DelicateCoroutinesApi::class)
    private fun launchCheck(folder: String?, onlyIfDue: Boolean) {
        val run = Run()
        currentRun = run
        mutableState.value = FollowUpdatesTaskState(phase = FollowUpdatesTaskPhase.Starting)
        val next =
            scope.launch(start = CoroutineStart.ATOMIC) {
                var terminal = FollowUpdatesTaskState(phase = FollowUpdatesTaskPhase.Cancelled)
                try {
                    coroutineContext.ensureActive()
                    if (closed || run.stop.value != null) throw CancellationException("Update check stopped")
                    beginForeground { reason -> stop(run, reason) }
                    coroutineContext.ensureActive()
                    if (run.stop.value != null) throw CancellationException("Update check stopped")
                    publish(mutableState.value.copy(phase = FollowUpdatesTaskPhase.Running))
                    val executionJob = coroutineContext[Job]
                    val result =
                        execute(folder, onlyIfDue) { progress ->
                            if (executionJob?.isActive == true && run.stop.value == null) {
                                publish(mutableState.value.copy(progress = progress))
                            }
                        }
                    coroutineContext.ensureActive()
                    if (run.stop.value != null) throw CancellationException("Update check stopped")
                    terminal =
                        when (result) {
                            is AppResult.Success -> {
                                mutableState.value.copy(
                                    phase = FollowUpdatesTaskPhase.Completed,
                                    report = result.value,
                                )
                            }

                            is AppResult.Failure -> {
                                mutableState.value.copy(
                                    phase = FollowUpdatesTaskPhase.Failed,
                                    error = result.message,
                                )
                            }
                        }
                } catch (_: CancellationException) {
                    val reason = run.stop.value?.reason
                    terminal =
                        mutableState.value.copy(
                            phase =
                                if (reason ==
                                    null
                                ) {
                                    FollowUpdatesTaskPhase.Cancelled
                                } else {
                                    FollowUpdatesTaskPhase.Failed
                                },
                            error = reason,
                        )
                } catch (throwable: Throwable) {
                    AppLogger.warning("FollowUpdates", "Could not check followed comics", throwable)
                    terminal =
                        mutableState.value.copy(
                            phase = FollowUpdatesTaskPhase.Failed,
                            error = throwable.message ?: "Update check failed",
                        )
                } finally {
                    // Keep the task active until the service is actually stopped. A quick restart cannot
                    // let the previous task's cleanup remove the new task's notification.
                    withContext(NonCancellable) {
                        runCatching { endForeground(terminal) }.onFailure { throwable ->
                            AppLogger.warning("FollowUpdates", "Could not finish progress notification", throwable)
                        }
                        mutableState.value = terminal
                        operation.unlock()
                        run.finished.complete(Unit)
                    }
                }
            }
        run.job = next
        if (run.stop.value != null || closed) next.cancel()
    }

    fun cancel() {
        currentRun?.let { stop(it, null) }
    }

    private fun stop(run: Run, reason: String?) {
        if (currentRun !== run || !mutableState.value.isActive || !run.stop.compareAndSet(null, Stop(reason))) return
        val cancelling = mutableState.value.copy(phase = FollowUpdatesTaskPhase.Cancelling)
        mutableState.value = cancelling
        try {
            updateForeground(cancelling)
        } catch (throwable: Throwable) {
            AppLogger.warning("FollowUpdates", "Could not update cancellation notification", throwable)
        } finally {
            run.job?.cancel()
        }
    }

    private fun publish(value: FollowUpdatesTaskState) {
        mutableState.value = value
        updateForeground(value)
    }

    suspend fun closeAndJoin() {
        closed = true
        val run = currentRun
        cancel()
        run?.finished?.await()
        scope.cancel()
    }

    fun close() {
        closed = true
        cancel()
        scope.cancel()
    }
}
