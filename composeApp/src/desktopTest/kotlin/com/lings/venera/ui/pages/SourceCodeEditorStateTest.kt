package com.lings.venera.ui.pages

import com.lings.venera.core.AppResult
import com.lings.venera.model.ComicSourceInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceCodeEditorStateTest {
    @Test
    fun savingCapturesOneDraftAndBlocksRepeatSaveEditsAndBackUntilCommitted() =
        runBlocking {
            val finishSave = CompletableDeferred<Unit>()
            var writes = 0
            var submitted = ""
            var backCount = 0
            val state =
                SourceCodeEditorState(
                    scope = this,
                    readCode = { AppResult.Success("original") },
                    writeCode = {
                        writes++
                        submitted = it
                        finishSave.await()
                        AppResult.Success(source)
                    },
                    fallbackError = "Failed",
                )
            state.load()
            yield()
            assertFalse(state.canSave)
            state.edit("changed")
            state.save()
            state.save()
            state.edit("must not replace the in-flight draft")
            state.requestBack { backCount++ }
            assertTrue(state.saving)
            assertFalse(state.confirmDiscard)
            assertEquals(0, backCount)
            yield()
            assertEquals(1, writes)
            assertEquals("changed", submitted)
            assertEquals("changed", state.code)
            finishSave.complete(Unit)
            yield()
            assertTrue(state.saved)
            assertFalse(state.saving)
            assertFalse(state.hasChanges)
            state.requestBack { backCount++ }
            assertEquals(1, backCount)
        }

    @Test
    fun failedSaveKeepsDraftAndDiscardCanBeCancelledBeforeRetry() =
        runBlocking {
            var succeeds = false
            var backCount = 0
            val state =
                SourceCodeEditorState(
                    scope = this,
                    readCode = { AppResult.Success("original") },
                    writeCode = {
                        if (succeeds) AppResult.Success(source) else AppResult.Failure("Invalid source key")
                    },
                    fallbackError = "Failed",
                )
            state.load()
            yield()
            state.edit("draft")
            state.save()
            yield()
            assertEquals("Invalid source key", state.saveError)
            assertEquals("draft", state.code)
            assertTrue(state.hasChanges)
            assertFalse(state.saved)
            assertFalse(state.saving)
            state.requestBack { backCount++ }
            assertTrue(state.confirmDiscard)
            assertFalse(state.canSave)
            state.save()
            state.cancelDiscard()
            assertTrue(state.canSave)
            assertEquals(0, backCount)
            succeeds = true
            state.save()
            yield()
            assertNull(state.saveError)
            assertTrue(state.saved)
            assertFalse(state.hasChanges)
        }

    @Test
    fun revertingToLoadedCodeRemovesDirtyStateAndDiscardDoesNotSave() =
        runBlocking {
            var writes = 0
            var backCount = 0
            val state =
                SourceCodeEditorState(
                    this,
                    readCode = { AppResult.Success("original") },
                    writeCode = {
                        writes++
                        AppResult.Success(source)
                    },
                    fallbackError = "Failed",
                )
            state.load()
            yield()
            state.edit("draft")
            state.edit("original")
            assertFalse(state.hasChanges)
            state.edit("draft")
            state.requestBack { backCount++ }
            state.discardAndLeave { backCount++ }
            assertEquals(1, backCount)
            assertEquals(0, writes)
            assertFalse(state.confirmDiscard)
        }

    @Test
    fun loadFailureIsRetryableAndDoesNotExposeAnEditableEmptyFile() =
        runBlocking {
            var reads = 0
            val state =
                SourceCodeEditorState(
                    this,
                    readCode = {
                        reads++
                        if (reads == 1) error("Disk unavailable") else AppResult.Success("recovered")
                    },
                    writeCode = { error("Must not save an unread source") },
                    fallbackError = "Failed",
                )
            state.load()
            state.load()
            yield()
            assertEquals(1, reads)
            assertEquals("Disk unavailable", state.loadError)
            assertFalse(state.loading)
            assertFalse(state.hasLoaded)
            state.edit("discard this")
            assertEquals("", state.code)
            state.load()
            yield()
            assertNull(state.loadError)
            assertTrue(state.hasLoaded)
            assertEquals("recovered", state.code)
            assertFalse(state.hasChanges)
        }

    @Test
    fun unexpectedSaveExceptionClearsBusyAndKeepsChangesAvailableForRetry() =
        runBlocking {
            val state =
                SourceCodeEditorState(
                    this,
                    readCode = { AppResult.Success("original") },
                    writeCode = { throw IllegalStateException("Disk is full") },
                    fallbackError = "Failed",
                )
            state.load()
            yield()
            state.edit("draft")
            state.save()
            yield()
            assertEquals("Disk is full", state.saveError)
            assertFalse(state.saving)
            assertTrue(state.canSave)
            assertTrue(state.hasChanges)
            assertFalse(state.saved)
        }

    @Test
    fun cancellingPendingSaveNeverCreatesAUserFacingErrorOrMarksDraftSaved() =
        runBlocking {
            val job = Job()
            val scope = CoroutineScope(coroutineContext + job)
            val started = CompletableDeferred<Unit>()
            val state =
                SourceCodeEditorState(
                    scope,
                    readCode = { AppResult.Success("original") },
                    writeCode = {
                        started.complete(Unit)
                        CompletableDeferred<Unit>().await()
                        AppResult.Success(source)
                    },
                    fallbackError = "Failed",
                )
            try {
                state.load()
                yield()
                state.edit("draft")
                state.save()
                started.await()
                job.cancelAndJoin()
                assertFalse(state.saving)
                assertNull(state.saveError)
                assertFalse(state.saved)
                assertTrue(state.hasChanges)
            } finally {
                job.cancelAndJoin()
            }
        }

    @Test
    fun cancellationWrappedByServiceResultIsNotDisplayedAsSaveFailure() =
        runBlocking {
            val state =
                SourceCodeEditorState(
                    this,
                    readCode = { AppResult.Success("original") },
                    writeCode = { AppResult.Failure("Cancelled", CancellationException("Cancelled")) },
                    fallbackError = "Failed",
                )
            state.load()
            yield()
            state.edit("draft")
            state.save()
            yield()
            assertNull(state.saveError)
            assertFalse(state.saving)
            assertTrue(state.hasChanges)
            assertFalse(state.saved)
        }

    private val source = ComicSourceInfo("fixture", "Fixture", "2.0.0", "fixture.js")
}
