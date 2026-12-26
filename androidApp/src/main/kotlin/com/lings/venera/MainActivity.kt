package com.lings.venera

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import com.lings.venera.platform.AndroidPlatformServices

class MainActivity : FragmentActivity() {
    private lateinit var platformServices: AndroidPlatformServices
    private lateinit var appContainer: AppContainer
    private var firstFrameReady = false
    private var fullyDrawnReported = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { !firstFrameReady }
        super.onCreate(savedInstanceState)
        val session = AndroidAppSession.attach(this)
        platformServices = session.platformServices
        appContainer = session.container
        appContainer.startInitialization()
        platformServices.handleIntent(intent)
        setContent {
            val settings by appContainer.settingsStore.settings.collectAsState()
            val systemDarkTheme = isSystemInDarkTheme()
            val darkTheme =
                when (settings.themeMode) {
                    "light" -> false
                    "dark" -> true
                    else -> systemDarkTheme
                }
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle =
                        SystemBarStyle.auto(
                            Color.TRANSPARENT,
                            Color.TRANSPARENT,
                        ) { darkTheme },
                    navigationBarStyle =
                        SystemBarStyle.auto(
                            Color.TRANSPARENT,
                            Color.TRANSPARENT,
                        ) { darkTheme },
                )
                window.isNavigationBarContrastEnforced = false
                onDispose { }
            }
            VeneraApp(
                platformServices = platformServices,
                providedContainer = appContainer,
                closeContainerOnDispose = false,
                onStartupUiReady = ::onStartupUiReady,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        appContainer.setUiVisible(true)
    }

    override fun onStop() {
        appContainer.setUiVisible(false)
        super.onStop()
    }

    override fun onDestroy() {
        if (::platformServices.isInitialized) platformServices.detach(this)
        super.onDestroy()
    }

    private fun onStartupUiReady(fullyReady: Boolean) {
        // Release the splash for an interactive page, even when the selected tab still needs sources.
        firstFrameReady = true
        if (fullyReady && !fullyDrawnReported) {
            fullyDrawnReported = true
            reportFullyDrawn()
        }
    }

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean =
        (::platformServices.isInitialized && platformServices.handleVolumeKey(event)) ||
            super.onKeyDown(keyCode, event)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        platformServices.handleIntent(intent)
    }
}

/** Process-scoped session. Activity recreation must not close the database or an active scan. */
private class AndroidAppSession private constructor(
    activity: FragmentActivity,
) {
    val platformServices = AndroidPlatformServices(activity)
    val container = AppContainer(platformServices)

    companion object {
        private var current: AndroidAppSession? = null

        fun attach(activity: FragmentActivity): AndroidAppSession {
            val existing = current
            if (existing != null) {
                existing.platformServices.attach(activity)
                return existing
            }
            return AndroidAppSession(activity).also { current = it }
        }
    }
}
