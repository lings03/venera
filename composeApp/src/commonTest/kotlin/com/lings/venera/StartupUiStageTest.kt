package com.lings.venera

import com.lings.venera.platform.AppPlatform
import kotlin.test.Test
import kotlin.test.assertEquals

class StartupUiStageTest {
    @Test
    fun sourceTabsReleaseOnlyTheAndroidSplashWhileWaitingForSources() {
        val ready = AppStartupState.Ready()
        for (root in 2..3) {
            assertEquals(StartupUiStage.Interactive, startupUiStage(ready, root, false, AppPlatform.Android))
            assertEquals(StartupUiStage.Waiting, startupUiStage(ready, root, false, AppPlatform.Windows))
            assertEquals(StartupUiStage.FullyReady, startupUiStage(ready, root, true, AppPlatform.Android))
            assertEquals(StartupUiStage.FullyReady, startupUiStage(ready, root, true, AppPlatform.Windows))
        }
    }

    @Test
    fun androidWaitsForCoreStartupAndAllowsRetryWithoutReportingFullyDrawn() {
        val android = AppPlatform.Android
        assertEquals(StartupUiStage.Waiting, startupUiStage(AppStartupState.Idle, 0, false, android))
        assertEquals(StartupUiStage.Waiting, startupUiStage(AppStartupState.Loading, 2, true, android))
        val failed = AppStartupState.Failed("failed", IllegalStateException())
        assertEquals(StartupUiStage.Interactive, startupUiStage(failed, 0, false, android))
        for (root in 0..1) {
            assertEquals(StartupUiStage.FullyReady, startupUiStage(AppStartupState.Ready(), root, false, android))
        }
    }
}
