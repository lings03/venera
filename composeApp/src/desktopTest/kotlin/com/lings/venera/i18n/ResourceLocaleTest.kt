package com.lings.venera.i18n

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.application_settings
import com.lings.venera.generated.resources.favorites
import com.lings.venera.generated.resources.home
import com.lings.venera.generated.resources.maintenance
import com.lings.venera.generated.resources.settings
import com.lings.venera.generated.resources.user
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.milliseconds

class ResourceLocaleTest {
    @Test
    fun changingLocaleUpdatesSkippedResourceConsumersWithoutResettingTheirState() =
        runBlocking {
            val originalLocale = Locale.getDefault()
            var locale by mutableStateOf("en_US")
            lateinit var observation: ResourceObservation
            val observe: (ResourceObservation) -> Unit = { observation = it }
            val composition = ResourceComposition(this)
            try {
                Locale.setDefault(Locale.US)
                composition.setContent {
                    CompositionLocalProvider(
                        LocalResourceLocale provides locale,
                        LocalDensity provides Density(1f),
                    ) {
                        SkippableResourceParent(observe)
                    }
                }
                composition.recompose()
                val initial = observation
                assertEquals("Application Settings", initial.labels.first())

                for (nextLocale in listOf(Locale.SIMPLIFIED_CHINESE, Locale.TRADITIONAL_CHINESE, Locale.US)) {
                    // Match AppContainer: apply the platform locale before publishing the change.
                    Locale.setDefault(nextLocale)
                    locale = nextLocale.toString()
                    composition.recompose()

                    val current = observation
                    val expected = resourceLabels.map { getString(it) } + getLocalizedString("Settings")
                    assertEquals(expected, current.labels, "All resource consumers must refresh for $nextLocale")
                    if (nextLocale != Locale.US) {
                        assertNotEquals(initial.labels, current.labels)
                    }
                    assertSame(initial.backStack, current.backStack)
                    assertSame(initial.scrollState, current.scrollState)
                    assertSame(initial.draft, current.draft)
                    assertEquals(listOf("home", "settings", "application-settings"), current.backStack)
                    assertEquals(173, current.scrollState.value)
                    assertEquals("unfinished search", current.draft.value)
                }
            } finally {
                composition.close()
                Locale.setDefault(originalLocale)
            }
        }
}

// These nested scopes receive stable, unchanged inputs, just like scaffolds and navigation rails.
@Composable
private fun SkippableResourceParent(observe: (ResourceObservation) -> Unit) {
    SkippableResourceChild(observe)
}

@Composable
private fun SkippableResourceChild(observe: (ResourceObservation) -> Unit) {
    val backStack = remember { mutableStateListOf("home", "settings", "application-settings") }
    val scrollState = rememberScrollState(173)
    val draft = remember { mutableStateOf("unfinished search") }
    val labels = resourceLabels.map { stringResource(it) } + localizedString("Settings")
    SideEffect { observe(ResourceObservation(labels, backStack, scrollState, draft)) }
}

private class ResourceObservation(
    val labels: List<String>,
    val backStack: List<String>,
    val scrollState: ScrollState,
    val draft: State<String>,
)

private val resourceLabels =
    listOf(
        Res.string.application_settings,
        Res.string.user,
        Res.string.maintenance,
        Res.string.home,
        Res.string.favorites,
        Res.string.settings,
    )

private class ResourceComposition(
    scope: CoroutineScope,
) : AutoCloseable {
    private val frameClock = BroadcastFrameClock()
    private val recomposer = Recomposer(scope.coroutineContext + frameClock)
    private val composition = Composition(EmptyResourceApplier(), recomposer)

    init {
        scope.launch(frameClock) { recomposer.runRecomposeAndApplyChanges() }
    }

    fun setContent(content: @Composable () -> Unit) {
        composition.setContent(content)
    }

    suspend fun recompose() {
        withTimeout(5_000.milliseconds) {
            do {
                Snapshot.sendApplyNotifications()
                yield()
                frameClock.sendFrame(System.nanoTime())
                yield()
            } while (recomposer.hasPendingWork)
        }
    }

    override fun close() {
        composition.dispose()
        recomposer.cancel()
    }
}

private class EmptyResourceApplier : AbstractApplier<Unit>(Unit) {
    override fun insertTopDown(index: Int, instance: Unit) = Unit

    override fun insertBottomUp(index: Int, instance: Unit) = Unit

    override fun remove(index: Int, count: Int) = Unit

    override fun move(from: Int, to: Int, count: Int) = Unit

    override fun onClear() = Unit
}
