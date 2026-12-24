package com.lings.venera.core

import com.dokar.quickjs.QuickJsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class JavaScriptRuntimeTest {
    @Test
    fun failedRootDrainsRejectedCallbacksBeforeTheNextEvaluation() =
        runBlocking<Unit> {
            withTimeout(5_000) {
                JavaScriptRuntime.create().use { runtime ->
                    runtime.asyncFunction("pending") {
                        delay(60_000)
                        "unreachable"
                    }
                    assertFailsWith<QuickJsException> {
                        runtime.evaluate<Any?>("pending(); throw new Error('expected')")
                    }
                    assertEquals("recovered", runtime.evaluate<String>("'recovered'"))
                }
            }
        }

    @Test
    fun cancelledJavaScriptCatchAndFinallyFinishBeforeRuntimeReuse() =
        runBlocking<Unit> {
            withTimeout(5_000) {
                JavaScriptRuntime.create().use { runtime ->
                    val entered = CompletableDeferred<Unit>()
                    runtime.asyncFunction("pause") {
                        entered.complete(Unit)
                        delay(60_000)
                    }
                    val evaluation =
                        async {
                            runtime.evaluate<Any?>(
                                """
                                globalThis.result = {caught: false, finished: false};
                                try { await pause(); }
                                catch (_) { result.caught = true; }
                                finally { result.finished = true; }
                                """.trimIndent(),
                            )
                        }
                    entered.await()
                    evaluation.cancelAndJoin()
                    assertTrue(runtime.evaluate<Boolean>("result.caught && result.finished"))
                }
            }
        }

    @Test
    fun cleanupInterruptsInfiniteFinallyAndClosesTheUnusableRuntime() =
        runBlocking<Unit> {
            withTimeout(5_000) {
                JavaScriptRuntime.create().use { runtime ->
                    val entered = CompletableDeferred<Unit>()
                    runtime.asyncFunction("pause") {
                        entered.complete(Unit)
                        delay(60_000)
                    }
                    val evaluation =
                        async {
                            runtime.evaluate<Any?>("try { await pause(); } finally { while (true) {} }")
                        }
                    entered.await()
                    evaluation.cancelAndJoin()
                    assertTrue(evaluation.isCancelled)
                    assertTrue(runtime.isClosed)
                    assertFailsWith<CancellationException> { runtime.evaluate<Any?>("1") }
                    JavaScriptRuntime.create().use { other ->
                        assertEquals("available", other.evaluate<String>("'available'"))
                    }
                }
            }
        }

    @Test
    fun earlyCancellationCannotAttachOldCallbackToTheNextQueuedRoot() =
        runBlocking<Unit> {
            withTimeout(5_000) {
                JavaScriptRuntime.create().use { runtime ->
                    val entered = CompletableDeferred<Unit>()
                    val release = CountDownLatch(1)
                    val staleCalls = AtomicInteger()
                    lateinit var first: Deferred<Any?>
                    runtime.function("checkpoint") {
                        entered.complete(Unit)
                        check(release.await(2, TimeUnit.SECONDS))
                        null
                    }
                    runtime.function("cancelRoot") {
                        first.cancel()
                        null
                    }
                    runtime.asyncFunction("oldCallback") {
                        staleCalls.incrementAndGet()
                        null
                    }
                    try {
                        first =
                            async(Dispatchers.Default) {
                                runtime.evaluate<Any?>("checkpoint(); oldCallback(); cancelRoot();")
                            }
                        entered.await()
                        val second =
                            async(start = CoroutineStart.UNDISPATCHED) {
                                runtime.evaluate<String>("'next'")
                            }
                        release.countDown()
                        first.join()
                        assertTrue(first.isCancelled)
                        assertEquals("next", second.await())
                        assertEquals(0, staleCalls.get())
                    } finally {
                        release.countDown()
                    }
                }
            }
        }

    @Test
    fun evaluationErrorsDoNotCancelTheCaller() =
        runBlocking {
            JavaScriptRuntime.create().use { runtime ->
                assertFailsWith<QuickJsException> { runtime.evaluate<Any?>("throw new Error('expected')") }
                assertEquals("recovered", runtime.evaluate<String>("'recovered'"))
            }
        }

    @Test
    fun rejectedCallbackCanBeCaughtWithoutCancellingOtherCallbacks() =
        runBlocking {
            withTimeout(5_000) {
                JavaScriptRuntime.create().use { runtime ->
                    runtime.asyncFunction("failure") { error("expected") }
                    runtime.asyncFunction("success") {
                        delay(10)
                        "completed"
                    }
                    assertEquals(
                        "caught,completed",
                        runtime.evaluate<String>(
                            "await Promise.all([failure().catch(() => 'caught'), success()]).then(values => values.join(','))",
                        ),
                    )
                    assertEquals("recovered", runtime.evaluate<String>("'recovered'"))
                }
            }
        }

    @Test
    fun confinesRuntimeLifecycleAndBinaryCallbacksToOneNativeThread() =
        runBlocking {
            withTimeout(30_000) {
                val threads = ConcurrentHashMap.newKeySet<Thread>()
                repeat(20) {
                    coroutineScope {
                        (0 until 8)
                            .map { index ->
                                async(Dispatchers.Default) {
                                    JavaScriptRuntime.create().use { runtime ->
                                        runtime.memoryLimit = 16L * 1_024L * 1_024L
                                        runtime.maxStackSize = 512L * 1_024L
                                        assertTrue(runtime.version.isNotBlank())
                                        runtime.function("input") {
                                            threads += Thread.currentThread()
                                            byteArrayOf(index.toByte(), -1)
                                        }
                                        runtime.asyncFunction("compute") {
                                            delay(1)
                                            JavaScriptRuntime.create().use { child ->
                                                child.function("input") {
                                                    threads += Thread.currentThread()
                                                    byteArrayOf(index.toByte(), -1)
                                                }
                                                child.evaluate<ByteArray>("input()")
                                            }
                                        }
                                        val bytecode = runtime.compile("await compute()", "<stress>")
                                        assertContentEquals(
                                            byteArrayOf(index.toByte(), -1),
                                            runtime.evaluate<ByteArray>(bytecode),
                                        )
                                        assertContentEquals(
                                            byteArrayOf(index.toByte(), -1),
                                            runtime.evaluate<ByteArray>("input()"),
                                        )
                                        runtime.gc()
                                    }
                                }
                            }.awaitAll()
                    }
                }
                assertEquals(1, threads.size)
            }
        }

    @Test
    fun permitsSameRuntimeEvaluationInsideAnAsyncBinding() =
        runBlocking {
            withTimeout(5_000) {
                JavaScriptRuntime.create().use { runtime ->
                    runtime.asyncFunction("nested") {
                        delay(1)
                        runtime.evaluate<Long>("40 + 2")
                    }
                    assertEquals(42L, runtime.evaluate<Long>("await nested()"))
                }
            }
        }

    @Test
    fun cancellationInterruptsBusyChildAndBothRuntimesCanBeUsedAgain() =
        runBlocking {
            val parent = JavaScriptRuntime.create()
            val child = JavaScriptRuntime.create()
            try {
                withTimeout(5_000) {
                    val entered = CompletableDeferred<Unit>()
                    child.function("entered") {
                        entered.complete(Unit)
                        null
                    }
                    parent.asyncFunction("compute") {
                        child.evaluate<Any?>("entered(); while (true) {}")
                    }
                    val evaluation = async(Dispatchers.Default) { parent.evaluate<Any?>("await compute()") }
                    entered.await()
                    evaluation.cancelAndJoin()
                    assertEquals(42L, child.evaluate<Long>("40 + 2"))
                    assertEquals(43L, parent.evaluate<Long>("40 + 3"))
                }
            } finally {
                child.close()
                parent.close()
            }
        }

    @Test
    fun closeInterruptsBusyChildAndRejectsLaterEvaluations() =
        runBlocking {
            val parent = JavaScriptRuntime.create()
            val child = JavaScriptRuntime.create()
            try {
                withTimeout(5_000) {
                    val entered = CompletableDeferred<Unit>()
                    child.function("entered") {
                        entered.complete(Unit)
                        null
                    }
                    parent.asyncFunction("compute") {
                        child.evaluate<Any?>("entered(); while (true) {}")
                    }
                    val evaluation = async(Dispatchers.Default) { parent.evaluate<Any?>("await compute()") }
                    entered.await()
                    withContext(Dispatchers.Default) { parent.close() }
                    evaluation.join()
                    assertTrue(evaluation.isCancelled)
                    assertFailsWith<CancellationException> { parent.evaluate<Any?>("1") }
                    assertEquals(7L, child.evaluate<Long>("7"))
                    parent.close()
                }
            } finally {
                child.close()
                parent.close()
            }
        }

    @Test
    fun cancellingOneRootDoesNotCancelTheNextRootOnTheSameRuntime() =
        runBlocking {
            withTimeout(5_000) {
                JavaScriptRuntime.create().use { runtime ->
                    val entered = CompletableDeferred<Unit>()
                    val release = CompletableDeferred<Unit>()
                    runtime.asyncFunction("pause") {
                        entered.complete(Unit)
                        release.await()
                        1
                    }
                    val first = async(Dispatchers.Default) { runtime.evaluate<Any?>("await pause()") }
                    entered.await()
                    val second = async(Dispatchers.Default) { runtime.evaluate<Long>("42") }
                    first.cancelAndJoin()
                    assertEquals(42L, second.await())
                }
            }
        }

    @Test
    fun cancellingQueuedEvaluationLeavesTheActiveBindingAlone() =
        runBlocking<Unit> {
            withTimeout(5_000) {
                JavaScriptRuntime.create().use { runtime ->
                    val entered = CompletableDeferred<Unit>()
                    val release = CompletableDeferred<Unit>()
                    runtime.asyncFunction("pause") {
                        entered.complete(Unit)
                        release.await()
                        "completed"
                    }
                    val active = async { runtime.evaluate<String>("await pause()") }
                    entered.await()
                    val queued =
                        async(start = CoroutineStart.UNDISPATCHED) {
                            runtime.evaluate<Any?>("globalThis.queuedRan = true")
                        }
                    queued.cancelAndJoin()
                    release.complete(Unit)
                    assertEquals("completed", active.await())
                    assertTrue(runtime.evaluate<Boolean>("globalThis.queuedRan === undefined"))
                }
            }
        }

    @Test
    fun closesSuspendedRuntimeFromItsAsyncCallbackWithoutBlockingTheLane() =
        runBlocking<Unit> {
            withTimeout(5_000) {
                val runtime = JavaScriptRuntime.create()
                try {
                    runtime.asyncFunction("stop") {
                        runtime.close()
                        null
                    }
                    assertFailsWith<CancellationException> { runtime.evaluate<Any?>("await stop()") }
                } finally {
                    runtime.close()
                }
            }
        }

    @Test
    fun concurrentCloseAndCancellationCanRepeatedlyDisposeBusyRuntimes() =
        runBlocking {
            withTimeout(15_000) {
                repeat(30) {
                    val runtime = JavaScriptRuntime.create()
                    try {
                        val entered = CompletableDeferred<Unit>()
                        runtime.function("entered") {
                            entered.complete(Unit)
                            null
                        }
                        val evaluation =
                            async(Dispatchers.Default) {
                                runtime.evaluate<Any?>("entered(); while (true) {}")
                            }
                        entered.await()
                        listOf(
                            async(Dispatchers.Default) { evaluation.cancelAndJoin() },
                            async(Dispatchers.Default) { runtime.close() },
                            async(Dispatchers.Default) { runtime.close() },
                        ).awaitAll()
                        assertTrue(evaluation.isCancelled)
                    } finally {
                        runtime.close()
                    }
                }
            }
        }
}
