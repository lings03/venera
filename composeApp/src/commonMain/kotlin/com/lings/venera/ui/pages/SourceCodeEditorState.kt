package com.lings.venera.ui.pages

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
    var code by mutableStateOf("")
        private set
    private var savedCode by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set
    var saveError by mutableStateOf<String?>(null)
        private set
    var saved by mutableStateOf(false)
        private set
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
                        code = result.value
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
        code = value
        saveError = null
        saved = false
    }

    fun save() {
        if (!canSave) return
        // Set synchronously, before launching, so rapid taps cannot submit two writes.
        saving = true
        saveError = null
        saved = false
        val submittedCode = code
        scope.launch {
            try {
                val result = writeCode(submittedCode)
                currentCoroutineContext().ensureActive()
                when (result) {
                    is AppResult.Success -> {
                        savedCode = submittedCode
                        saved = true
                    }

                    is AppResult.Failure -> {
                        if (result.throwable is CancellationException) throw result.throwable
                        saveError = result.message.ifBlank { fallbackError }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                saveError = throwable.message?.takeIf { it.isNotBlank() } ?: fallbackError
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
