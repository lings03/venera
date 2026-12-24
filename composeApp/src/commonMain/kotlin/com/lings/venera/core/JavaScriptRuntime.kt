package com.lings.venera.core

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.function
import com.dokar.quickjs.evaluate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.reflect.KType
import kotlin.reflect.typeOf

/**
 * QuickJS's job dispatcher only schedules async bindings. Keep create, compile,
 * evaluate and close on the same thread as those bindings across runtimes.
 * Suspended evaluations yield that lane so async bindings can evaluate child runtimes.
 */
internal class JavaScriptRuntime private constructor(
    private val runtime: QuickJs,
) : AutoCloseable {
    private val closing = AtomicBoolean(false)
    private val evaluations = CoroutineScope(SupervisorJob() + JavaScriptDispatcher.dispatcher)
    private val evaluationMutex = Mutex()

    @Volatile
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
                val context =
                    currentCoroutineContext() + evaluation.callbackParent + BindingOwner(this@JavaScriptRuntime)
                val callback = CoroutineScope(context).async { block(args) }
                try {
                    callback.await()
                } finally {
                    callback.cancel()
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
            evaluations.cancel(CancellationException("JavaScript runtime is closed"))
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
        // Run in this runtime's supervised scope and forward caller cancellation separately.
        val evaluation =
            evaluations.async(start = CoroutineStart.LAZY) {
                evaluationMutex.withLock {
                    ensureOpen()
                    val state = Evaluation(currentCoroutineContext().job)
                    activeEvaluation = state
                    try {
                        runtime.block()
                    } finally {
                        activeEvaluation = null
                        withContext(NonCancellable) { state.callbackParent.cancelAndJoin() }
                    }
                }
            }
        // A child Job signals cancellation even when the caller is on the busy JS thread.
        val cancellation = Job(context.job)
        cancellation.invokeOnCompletion { cause ->
            if (cause is CancellationException) cancelEvaluation(evaluation, cause)
        }
        evaluation.invokeOnCompletion { cancellation.complete() }
        return try {
            evaluation.await()
        } finally {
            // Prompt cancellation of await must not let the caller roll back bridge state
            // while the abandoned JavaScript is still completing its bounded cleanup.
            withContext(NonCancellable) { evaluation.join() }
        }
    }

    private fun cancelEvaluation(evaluation: Job, cause: CancellationException) {
        val state = activeEvaluation
        if (state?.job !== evaluation || state.callbackParent.children.none()) {
            evaluation.cancel(cause)
            return
        }
        // QuickJS 1.1 discards pending promise jobs on interrupt. Cancel the host work first
        // so its rejection can run JS catch/finally in the original evaluation session.
        state.callbackParent.cancel(cause)
        // An infinite finally blocks the JS thread, so enforce the deadline elsewhere.
        evaluations.launch(Dispatchers.Default) {
            val finished = withTimeoutOrNull(CANCELLATION_CLEANUP_MILLIS) { evaluation.join() }
            if (finished == null && activeEvaluation === state) close()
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
        val job: Job,
    ) {
        val callbackParent = SupervisorJob(job)
    }

    companion object {
        private const val CANCELLATION_CLEANUP_MILLIS = 1_000L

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
