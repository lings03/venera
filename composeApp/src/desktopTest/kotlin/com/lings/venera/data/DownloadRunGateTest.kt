package com.lings.venera.data

import com.lings.venera.model.DownloadState
import com.lings.venera.model.DownloadTask
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DownloadRunGateTest {
    @Test
    fun onlyTheCurrentRunMayWrite() {
        val gate = DownloadRunGate()
        val first = gate.start()
        assertTrue(gate.isCurrent(first))
        assertEquals("written", gate.ifCurrent(first) { "written" })

        // Pause or cancel invalidates the run before the task state is changed.
        gate.invalidate()
        assertFalse(gate.isCurrent(first))
        assertNull(gate.ifCurrent(first) { "stale" })

        val second = gate.start()
        assertTrue(second != first)
        assertFalse(gate.isCurrent(first))
        // A stale run finishing late does not release the newer run.
        gate.finish(first)
        assertTrue(gate.isCurrent(second))
        gate.finish(second)
        assertFalse(gate.isCurrent(second))
    }

    @Test
    fun missingPageCountIsReadOnlyFromItsOwnMarker() {
        val task =
            DownloadTask(
                taskId = "t",
                comicId = "c",
                sourceKey = "s",
                title = "Title",
                cover = "",
                chapters = emptyList(),
                state = DownloadState.Failed,
                createdAt = 0L,
                updatedAt = 0L,
            )
        assertEquals(3, task.copy(errorMessage = missingPagesErrorMessage(3)).missingPageCount)
        assertNull(task.copy(errorMessage = "HTTP 500").missingPageCount)
        assertNull(task.copy(errorMessage = missingPagesErrorMessage(0)).missingPageCount)
        assertNull(task.missingPageCount)
    }
}
