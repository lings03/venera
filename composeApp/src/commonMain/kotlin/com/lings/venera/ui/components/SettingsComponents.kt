package com.lings.venera.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import com.lings.venera.core.AppLogger
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.settings_operation_failed
import com.lings.venera.ui.LocalVeneraOverlayBackdrop
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import kotlin.math.roundToInt

/** A settings row whose options open in the shared glass popup. */
@Composable
fun AppDropdownPreference(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    showValue: Boolean = true,
) {
    GlassDropdownPreference(
        onSelectedIndexChange = onSelectedIndexChange,
        items = items,
        selectedIndex = selectedIndex,
        title = title,
        backdrop = LocalVeneraOverlayBackdrop.current,
        modifier = modifier.focusSetting(title),
        enabled = enabled,
        showValue = showValue,
        summary = summary,
    )
}

/** Parameter-order adapter around the native MIUIX [SwitchPreference]. */
@Composable
fun SettingsSwitch(
    title: String,
    summary: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    SwitchPreference(
        modifier = Modifier.focusSetting(title),
        checked = checked,
        onCheckedChange = onCheckedChange,
        title = title,
        summary = summary,
        enabled = enabled,
    )
}

/**
 * State adapter around MIUIX. Remember [state] outside any lazy item so queued edits survive scrolling.
 * [onValueCommitted] must return only after persistence succeeds, or throw on failure.
 */
@Composable
fun SettingsSlider(
    title: String,
    summary: String? = null,
    state: SettingsSliderState,
    valueText: (Float) -> String,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueCommitted: suspend (Float) -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    DisposableEffect(state) {
        onDispose { state.cancelGesture() }
    }

    fun commit(requested: Float) {
        state.commit(normalizeSettingsSliderValue(requested, valueRange, steps), onValueCommitted)
    }
    SliderPreference(
        modifier =
            Modifier
                .focusSetting(title)
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val increment = (valueRange.endInclusive - valueRange.start) / (if (steps > 0) steps + 1 else 100)
                    val forward = if (layoutDirection == LayoutDirection.Rtl) -increment else increment
                    val requested =
                        when (event.key) {
                            Key.DirectionRight -> state.value + forward
                            Key.DirectionLeft -> state.value - forward
                            Key.DirectionUp -> state.value + increment
                            Key.DirectionDown -> state.value - increment
                            Key.MoveHome -> valueRange.start
                            Key.MoveEnd -> valueRange.endInclusive
                            else -> return@onKeyEvent false
                        }
                    commit(requested)
                    true
                }.focusable()
                .clearAndSetSemantics {
                    contentDescription = listOfNotNull(title, summary).joinToString(". ")
                    stateDescription = valueText(state.value)
                    progressBarRangeInfo = ProgressBarRangeInfo(state.value, valueRange, steps)
                    setProgress { requested ->
                        commit(requested)
                        true
                    }
                },
        value = state.value,
        onValueChange = state::preview,
        title = title,
        summary = summary,
        valueText = valueText(state.value),
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = {
            state.finishGesture()
            commit(state.value)
        },
    )
}

/** The page owns this state and its scope, including while a lazy slider item is offscreen. */
@Stable
class SettingsSliderState internal constructor(
    initialValue: Float,
    private val scope: CoroutineScope,
) {
    var value by mutableFloatStateOf(initialValue)
        private set
    private var submittedValue = initialValue
    private var confirmedValue = initialValue
    private var pendingCommits = 0
    private var changingValue = false
    private val commitMutex = Mutex()

    internal fun synchronize(value: Float) {
        if (pendingCommits == 0) {
            if (!changingValue) this.value = value
            submittedValue = value
            confirmedValue = value
        }
    }

    internal fun preview(value: Float) {
        changingValue = true
        this.value = value
    }

    internal fun finishGesture() {
        changingValue = false
    }

    internal fun cancelGesture() {
        changingValue = false
        value = if (pendingCommits == 0) confirmedValue else submittedValue
    }

    internal fun commit(next: Float, save: suspend (Float) -> Unit) {
        value = next
        if (next == submittedValue) return
        submittedValue = next
        pendingCommits++
        scope.launch {
            try {
                commitMutex.withLock {
                    save(next)
                    confirmedValue = next
                }
            } finally {
                pendingCommits--
                if (pendingCommits == 0) {
                    if (!changingValue) value = confirmedValue
                    submittedValue = confirmedValue
                }
            }
        }
    }
}

@Composable
fun rememberSettingsSliderState(value: Float, commitScope: CoroutineScope): SettingsSliderState {
    val state = remember(commitScope) { SettingsSliderState(value, commitScope) }
    LaunchedEffect(state, value) { state.synchronize(value) }
    return state
}

/** Reports failed settings operations without crashing the UI or claiming they succeeded. */
@Composable
fun rememberSettingsCoroutineScope(): CoroutineScope {
    var failure by remember { mutableStateOf<String?>(null) }
    val failureMessage by rememberUpdatedState(stringResource(Res.string.settings_operation_failed))
    AppFeedbackEffect(failure) { failure = null }
    val parentScope = rememberCoroutineScope()
    return remember(parentScope) {
        CoroutineScope(
            parentScope.coroutineContext +
                SupervisorJob(parentScope.coroutineContext[Job]) +
                CoroutineExceptionHandler { _, error ->
                    AppLogger.warning("Settings", "Settings operation failed", error)
                    failure = failureMessage
                },
        )
    }
}

internal fun normalizeSettingsSliderValue(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
): Float {
    val clamped = value.coerceIn(range)
    if (steps == 0) return clamped
    val interval = (range.endInclusive - range.start) / (steps + 1)
    return (range.start + ((clamped - range.start) / interval).roundToInt() * interval).coerceIn(range)
}
