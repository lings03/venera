package com.lings.venera.ui.pages

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lings.venera.core.AppResult
import com.lings.venera.model.ComicSourceInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Keeps the loaded baseline separate from the draft and owns one operation at a time. */
@Stable
internal class SourceCodeEditorState(
    private val scope: CoroutineScope,
    private val readCode: suspend () -> AppResult<String>,
    private val writeCode: suspend (String) -> AppResult<ComicSourceInfo>,
    private val fallbackError: String,
) {
    val codeField = TextFieldState()
    val code: String get() = codeField.text.toString()
    private var savedCode by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set
    private var failedSave by mutableStateOf<Pair<String, String>?>(null)
    private var didSave by mutableStateOf(false)
    val saveError: String? get() = failedSave?.takeIf { it.first == code }?.second
    val saved: Boolean get() = didSave && !hasChanges
    var confirmDiscard by mutableStateOf(false)
        private set

    val hasLoaded: Boolean get() = savedCode != null
    val hasChanges: Boolean get() = savedCode != null && code != savedCode
    val canSave: Boolean get() = hasChanges && code.isNotBlank() && !loading && !saving && !confirmDiscard

    fun load() {
        if (loading || saving || hasLoaded) return
        loading = true
        loadError = null
        scope.launch {
            try {
                val result = readCode()
                currentCoroutineContext().ensureActive()
                when (result) {
                    is AppResult.Success -> {
                        codeField.setTextAndPlaceCursorAtEnd(result.value)
                        savedCode = result.value
                    }

                    is AppResult.Failure -> {
                        if (result.throwable is CancellationException) throw result.throwable
                        loadError = result.message.ifBlank { fallbackError }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                loadError = throwable.message?.takeIf { it.isNotBlank() } ?: fallbackError
            } finally {
                loading = false
            }
        }
    }

    fun edit(value: String) {
        if (!hasLoaded || loading || saving || confirmDiscard) return
        codeField.setTextAndPlaceCursorAtEnd(value)
        failedSave = null
        didSave = false
    }

    fun save() {
        if (!canSave) return
        // Set synchronously, before launching, so rapid taps cannot submit two writes.
        saving = true
        failedSave = null
        didSave = false
        val submittedCode = code
        scope.launch {
            try {
                val result = writeCode(submittedCode)
                currentCoroutineContext().ensureActive()
                when (result) {
                    is AppResult.Success -> {
                        savedCode = submittedCode
                        didSave = true
                    }

                    is AppResult.Failure -> {
                        if (result.throwable is CancellationException) throw result.throwable
                        failedSave = submittedCode to result.message.ifBlank { fallbackError }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                failedSave = submittedCode to (throwable.message?.takeIf { it.isNotBlank() } ?: fallbackError)
            } finally {
                saving = false
            }
        }
    }

    fun requestBack(onBack: () -> Unit) {
        if (saving) return
        if (hasChanges) confirmDiscard = true else onBack()
    }

    fun cancelDiscard() {
        confirmDiscard = false
    }

    fun discardAndLeave(onBack: () -> Unit) {
        if (!confirmDiscard || saving) return
        confirmDiscard = false
        onBack()
    }
}
