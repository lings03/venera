package com.lings.venera.core

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsException
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.function
import com.dokar.quickjs.evaluate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.reflect.KType
import kotlin.reflect.typeOf

/**
 * QuickJS 1.0.9 shares JNI class references and an instance count across runtimes. Its
 * per-instance locks do not protect those globals, and its job dispatcher only schedules
 * async bindings, not create/compile/evaluate/close. Keep every native entry on one lane.
 * Suspended evaluations yield that lane so async bindings can evaluate child runtimes.
 */
internal class JavaScriptRuntime private constructor(
    private val runtime: QuickJs,
) : AutoCloseable {
    private val closing = AtomicBoolean(false)
    private val evaluations = ConcurrentHashMap.newKeySet<Job>()
    private val evaluationMutex = Mutex()
    private var activeEvaluation: Evaluation? = null

    val isClosed: Boolean get() = closing.get()

    val version: String get() = nativeCall { version }

    var memoryLimit: Long
        get() = nativeCall { memoryLimit }
        set(value) = nativeCall { memoryLimit = value }

    var maxStackSize: Long
        get() = nativeCall { maxStackSize }
        set(value) = nativeCall { maxStackSize = value }

    fun function(name: String, block: (Array<Any?>) -> Any?) {
        nativeCall { function(name) { block(it) } }
    }

    fun asyncFunction(name: String, block: suspend (Array<Any?>) -> Any?) {
        nativeCall {
            asyncFunction(name) { args ->
                // QuickJS launches host callbacks in a detached scope. Link our callback
                // to the evaluation too, so cancellation reaches a busy child runtime.
                val evaluation = activeEvaluation ?: throw CancellationException("Evaluation has finished")
                val callbackJob = currentCoroutineContext().job
                evaluation.callbacks += callbackJob
                callbackJob.invokeOnCompletion { evaluation.callbacks -= callbackJob }
                val supervisor = SupervisorJob(evaluation.callbackParent)
                val context =
                    currentCoroutineContext().minusKey(Job) + supervisor + BindingOwner(this@JavaScriptRuntime)
                val callback = CoroutineScope(context).async { block(args) }
                try {
                    callback.await()
                } finally {
                    supervisor.cancel()
                }
            }
        }
    }

    fun compile(code: String, filename: String): ByteArray = nativeCall { compile(code, filename) }

    suspend inline fun <reified T> evaluate(code: String, filename: String = "main.js"): T =
        evaluate(code, filename, typeOf<T>())

    suspend inline fun <reified T> evaluate(bytecode: ByteArray): T = evaluate(bytecode, typeOf<T>())

    suspend fun <T> evaluate(code: String, filename: String, type: KType): T =
        evaluation { evaluate(code = code, type = type, filename = filename) }

    suspend fun <T> evaluate(bytecode: ByteArray, type: KType): T =
        evaluation { evaluate(bytecode = bytecode, type = type) }

    fun gc() {
        nativeCall { gc() }
    }

    override fun close() {
        if (!closing.compareAndSet(false, true)) return
        try {
            evaluations.forEach { it.cancel(CancellationException("JavaScript runtime is closed")) }
            // This interrupt is deliberately off-lane: busy JS cannot service a queued close.
            // QuickJS protects interruptState with a separate lock and the native interrupt
            // uses atomics; it does not touch the shared JNI class references.
            runtime.interruptEvaluation()
            JavaScriptDispatcher.blocking { runtime.close() }
        } catch (throwable: Throwable) {
            closing.set(runtime.isClosed)
            throw throwable
        }
    }

    private fun <T> nativeCall(block: QuickJs.() -> T): T =
        JavaScriptDispatcher.blocking {
            ensureOpen()
            runtime.block()
        }

    private suspend fun <T> evaluation(block: suspend QuickJs.() -> T): T {
        val context = currentCoroutineContext()
        if (context[BindingOwner]?.runtime === this) {
            // Same-runtime async callbacks may legitimately reenter evaluate. Retain the
            // library's evaluation session in that case so its root mutex is not relocked.
            return withContext(JavaScriptDispatcher.dispatcher) {
                ensureOpen()
                runtime.block()
            }
        }
        // A different runtime must not inherit QuickJS's private EvaluationSession: doing
        // so skips its root lock and cancellation interrupt and mixes native result handles.
        // A fresh scope keeps parent cancellation while dropping that private context key.
        // Failures must reach the caller through await, not cancel its Job before its
        // normal try/catch (or JavaScript promise rejection handling) can recover.
        val supervisor = SupervisorJob(context.job)
        val evaluation =
            CoroutineScope(supervisor + JavaScriptDispatcher.dispatcher).async(start = CoroutineStart.LAZY) {
                evaluationMutex.withLock {
                    ensureOpen()
                    val state = Evaluation(currentCoroutineContext().job)
                    activeEvaluation = state
                    try {
                        runtime.block()
                    } catch (failure: Exception) {
                        finishFailedEvaluation(state, failure)
                        throw failure
                    } finally {
                        state.callbackParent.cancel()
                        activeEvaluation = null
                    }
                }
            }
        evaluations += evaluation
        evaluation.invokeOnCompletion { evaluations -= evaluation }
        return try {
            evaluation.await()
        } finally {
            supervisor.cancel()
            // Prompt cancellation of await must not let the caller roll back bridge state
            // while the abandoned JavaScript is still completing its bounded cleanup.
            withContext(NonCancellable) { evaluation.join() }
        }
    }

    private suspend fun finishFailedEvaluation(state: Evaluation, failure: Exception) {
        state.callbackParent.cancel()
        if (isClosed) return
        withContext(NonCancellable) {
            try {
                withTimeout(FAILED_EVALUATION_CLEANUP_MILLIS) {
                    while (true) {
                        // Async bindings already dispatched by JNI must first attach to the
                        // old, cancelled callback parent. Keep the root gate until they exit.
                        yield()
                        currentCoroutineContext().ensureActive()
                        if (isClosed) return@withTimeout
                        state.callbacks.toList().joinAll()
                        if (isClosed) return@withTimeout
                        try {
                            // QuickJS releases a cancelled result before its callbacks deliver
                            // their JS rejections. Drain those jobs now, in a fresh raw session,
                            // so they cannot become an unrelated next evaluation's exception.
                            runtime.evaluate<Any?>("void 0", "<failed-evaluation-cleanup>")
                            return@withTimeout
                        } catch (_: QuickJsException) {
                            // Only abandoned-session JS errors are discarded. The original
                            // user error/cancellation is rethrown after this bounded cleanup.
                            currentCoroutineContext().ensureActive()
                        } catch (_: CancellationException) {
                            // A cancelled binding rejects with its CancellationException. When no
                            // JS handler remains (e.g. a pending setTimeout), it resurfaces here as
                            // an unhandled rejection of the abandoned work, not as a cleanup failure.
                            // ensureActive still reports this cleanup's own timeout.
                            currentCoroutineContext().ensureActive()
                        }
                    }
                }
            } catch (cleanupFailure: Exception) {
                failure.addSuppressed(cleanupFailure)
                AppLogger.warning("JavaScript", "Could not finish failed JavaScript; runtime closed", cleanupFailure)
                try {
                    close()
                } catch (closeFailure: Exception) {
                    failure.addSuppressed(closeFailure)
                }
            }
        }
    }

    private fun ensureOpen() {
        if (closing.get()) throw CancellationException("JavaScript runtime is closed")
    }

    private class BindingOwner(
        val runtime: JavaScriptRuntime,
    ) : AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<BindingOwner>
    }

    private class Evaluation(
        parent: Job,
    ) {
        val callbackParent = SupervisorJob(parent)
        val callbacks = ConcurrentHashMap.newKeySet<Job>()
    }

    companion object {
        private const val FAILED_EVALUATION_CLEANUP_MILLIS = 1_000L

        fun create(): JavaScriptRuntime =
            JavaScriptDispatcher.blocking {
                JavaScriptRuntime(QuickJs.create(JavaScriptDispatcher.dispatcher))
            }
    }
}

private object JavaScriptDispatcher {
    @Volatile
    private var thread: Thread? = null

    // Process-wide, shared by source, compute and image runtimes. One instance must never
    // shut this dispatcher down while other runtimes still have callbacks to deliver.
    val dispatcher =
        Executors
            .newSingleThreadExecutor { runnable ->
                Thread(runnable, "Venera-QuickJS").apply {
                    isDaemon = true
                    thread = this
                }
            }.asCoroutineDispatcher()

    fun <T> blocking(block: () -> T): T =
        if (Thread.currentThread() === thread) block() else runBlocking(dispatcher) { block() }
}
