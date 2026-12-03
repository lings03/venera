package com.lings.venera.source

import com.lings.venera.core.AppLogger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

data class SourceUiAction(
    val text: String,
    val style: String = "text",
)

sealed interface SourceUiEvent {
    val id: Long

    data class Message(
        override val id: Long,
        val message: String,
    ) : SourceUiEvent

    data class Dialog(
        override val id: Long,
        val title: String,
        val content: String,
        val actions: List<SourceUiAction>,
        internal val response: CompletableDeferred<Int?> = CompletableDeferred(),
    ) : SourceUiEvent

    data class Input(
        override val id: Long,
        val title: String,
        val image: Any? = null,
        internal val response: CompletableDeferred<String?> = CompletableDeferred(),
    ) : SourceUiEvent

    data class Select(
        override val id: Long,
        val title: String,
        val options: List<String>,
        val initialIndex: Int? = null,
        internal val response: CompletableDeferred<Int?> = CompletableDeferred(),
    ) : SourceUiEvent

    data class WebVerification(
        override val id: Long,
        val url: String,
        internal val response: CompletableDeferred<Boolean> = CompletableDeferred(),
    ) : SourceUiEvent

    data class LoadingStarted(
        override val id: Long,
        internal val onCancel: (() -> Unit)?,
    ) : SourceUiEvent

    data class LoadingFinished(
        override val id: Long,
    ) : SourceUiEvent

    data class Dismissed(
        override val id: Long,
    ) : SourceUiEvent
}

class SourceUiController {
    private val mutableEvents = MutableSharedFlow<SourceUiEvent>(extraBufferCapacity = 64)
    private var nextId = 1L
    private var attachedConsumers = 0

    val events: SharedFlow<SourceUiEvent> = mutableEvents.asSharedFlow()

    fun attach() {
        attachedConsumers++
    }

    fun detach() {
        attachedConsumers = (attachedConsumers - 1).coerceAtLeast(0)
    }

    fun showMessage(message: String) {
        if (message.isBlank()) return
        if (!hasConsumer()) {
            AppLogger.info("ComicSource", message)
            return
        }
        mutableEvents.tryEmit(SourceUiEvent.Message(newId(), message))
    }

    suspend fun showDialog(
        title: String,
        content: String,
        actions: List<SourceUiAction>,
    ): Int? {
        if (!hasConsumer()) return null
        val event = SourceUiEvent.Dialog(newId(), title, content, actions)
        return awaitResponse(event, event.response)
    }

    suspend fun showInput(
        title: String,
        image: Any?,
    ): String? {
        if (!hasConsumer()) return null
        val event = SourceUiEvent.Input(newId(), title, image)
        return awaitResponse(event, event.response)
    }

    suspend fun showSelect(
        title: String,
        options: List<String>,
        initialIndex: Int?,
    ): Int? {
        if (!hasConsumer()) return null
        val event = SourceUiEvent.Select(newId(), title, options, initialIndex)
        return awaitResponse(event, event.response)
    }

    suspend fun verifyWeb(url: String): Boolean {
        if (!hasConsumer()) return false
        val event = SourceUiEvent.WebVerification(newId(), url)
        return awaitResponse(event, event.response) == true
    }

    fun showLoading(onCancel: (() -> Unit)?): Long {
        val id = newId()
        if (hasConsumer()) mutableEvents.tryEmit(SourceUiEvent.LoadingStarted(id, onCancel))
        return id
    }

    fun cancelLoading(id: Long) {
        if (hasConsumer()) mutableEvents.tryEmit(SourceUiEvent.LoadingFinished(id))
    }

    fun cancelLoadingByUser(event: SourceUiEvent.LoadingStarted) {
        if (event.onCancel == null) return
        runCatching(event.onCancel).onFailure { throwable ->
            AppLogger.warning("ComicSource", "Failed to run a loading cancellation callback", throwable)
        }
        cancelLoading(event.id)
    }

    fun respond(
        event: SourceUiEvent,
        value: Any?,
    ) {
        when (event) {
            is SourceUiEvent.Dialog -> event.response.complete(value as? Int)
            is SourceUiEvent.Input -> event.response.complete(value as? String)
            is SourceUiEvent.Select -> event.response.complete(value as? Int)
            is SourceUiEvent.WebVerification -> event.response.complete(value as? Boolean ?: false)
            else -> Unit
        }
    }

    fun dismiss(event: SourceUiEvent) {
        respond(event, null)
    }

    private suspend fun <T> awaitResponse(
        event: SourceUiEvent,
        response: CompletableDeferred<T>,
    ): T? =
        try {
            mutableEvents.emit(event)
            withTimeoutOrNull(SOURCE_UI_TIMEOUT_MILLIS.milliseconds) { response.await() }
        } finally {
            if (!response.isCompleted) {
                response.cancel()
                mutableEvents.tryEmit(SourceUiEvent.Dismissed(event.id))
            }
        }

    private fun hasConsumer(): Boolean = attachedConsumers > 0

    private fun newId(): Long = nextId++
}

private const val SOURCE_UI_TIMEOUT_MILLIS = 5L * 60L * 1_000L
