package com.lings.venera.ui.components

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsSliderStateTest {
    @Test
    fun aPreviousSaveCompletingDuringAnotherDragDoesNotDiscardTheDraft() =
        runBlocking {
            withSliderState { state, _ ->
                val first = CompletableDeferred<Unit>()
                val second = CompletableDeferred<Unit>()
                state.commit(2F) { first.await() }
                state.preview(3F)
                first.complete(Unit)
                state.synchronize(2F)
                assertEquals(3F, state.value)
                state.finishGesture()
                state.commit(state.value) { second.await() }
                assertEquals(3F, state.value)
                second.complete(Unit)
                assertEquals(3F, state.value)
            }
        }

    @Test
    fun removingAndRecreatingTheViewKeepsOneQueueAndTheLatestEdit() =
        runBlocking {
            withSliderState { state, _ ->
                val gates = List(3) { CompletableDeferred<Unit>() }
                val writes = mutableListOf<Float>()
                var persisted = 1F
                val save: suspend (Float) -> Unit = { next ->
                    val index = writes.size
                    writes += next
                    gates[index].await()
                    persisted = next
                }
                state.commit(2F, save)
                state.commit(3F, save)
                state.cancelGesture()
                // A recreated lazy item reuses the page's state while the durable value is still old.
                state.synchronize(persisted)
                assertEquals(3F, state.value)
                state.commit(4F, save)
                assertEquals(listOf(2F), writes)
                gates.forEach { it.complete(Unit) }
                assertEquals(listOf(2F, 3F, 4F), writes)
                assertEquals(4F, persisted)
                assertEquals(4F, state.value)
            }
        }

    @Test
    fun failedLastSaveReturnsToTheLastSuccessfulValueAndAllowsRetry() =
        runBlocking {
            withSliderState { state, failures ->
                val first = CompletableDeferred<Unit>()
                state.commit(2F) { first.await() }
                state.commit(3F) { throw IllegalStateException("Simulated second save failure") }
                first.complete(Unit)
                assertEquals(1, failures.size)
                assertEquals(2F, state.value)
                state.commit(4F) { }
                assertEquals(4F, state.value)
            }
        }
}

private fun withSliderState(block: (SettingsSliderState, MutableList<Throwable>) -> Unit) {
    val failures = mutableListOf<Throwable>()
    val scope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.Unconfined + CoroutineExceptionHandler { _, error -> failures += error },
        )
    try {
        block(SettingsSliderState(1F, scope), failures)
    } finally {
        scope.cancel()
    }
}
