package com.lings.venera.ui.pages

import com.lings.venera.model.DownloadState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DownloadPrimaryActionTest {
    @Test
    fun activeTasksOfferPause() {
        assertEquals(DownloadPrimaryAction.Pause, downloadPrimaryAction(DownloadState.Running))
        assertEquals(DownloadPrimaryAction.Pause, downloadPrimaryAction(DownloadState.Queued))
    }

    @Test
    fun pausedTasksResumeAndFailedTasksRetry() {
        assertEquals(DownloadPrimaryAction.Resume, downloadPrimaryAction(DownloadState.Paused))
        assertEquals(DownloadPrimaryAction.Retry, downloadPrimaryAction(DownloadState.Failed))
    }

    @Test
    fun finishedTasksDoNotOfferAnInapplicablePrimaryAction() {
        assertNull(downloadPrimaryAction(DownloadState.Completed))
        assertNull(downloadPrimaryAction(DownloadState.Cancelled))
    }
}
