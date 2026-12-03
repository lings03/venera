package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.dark
import com.lings.venera.generated.resources.display
import com.lings.venera.generated.resources.done
import com.lings.venera.generated.resources.follow_system
import com.lings.venera.generated.resources.light
import com.lings.venera.generated.resources.more_settings
import com.lings.venera.generated.resources.night_filter
import com.lings.venera.generated.resources.night_filter_dark_mode_only
import com.lings.venera.generated.resources.night_filter_dim
import com.lings.venera.generated.resources.night_filter_intensity
import com.lings.venera.generated.resources.night_filter_red
import com.lings.venera.generated.resources.night_filter_warm
import com.lings.venera.generated.resources.off
import com.lings.venera.generated.resources.page_margins
import com.lings.venera.generated.resources.reader_background
import com.lings.venera.generated.resources.reader_background_gray
import com.lings.venera.generated.resources.reader_background_sepia
import com.lings.venera.generated.resources.shift_spread_pairing
import com.lings.venera.generated.resources.this_chapter_only
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.MAX_READER_PAGE_MARGIN
import com.lings.venera.ui.components.AppBottomSheet
import com.lings.venera.ui.components.AppDropdownPreference
import com.lings.venera.ui.components.SettingsSlider
import com.lings.venera.ui.components.SettingsSliderState
import com.lings.venera.ui.components.SettingsSwitch
import com.lings.venera.ui.components.rememberSettingsCoroutineScope
import com.lings.venera.ui.components.rememberSettingsSliderState
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

internal val READER_BACKGROUND_VALUES = listOf("system", "light", "dark", "gray", "sepia")
internal val READER_NIGHT_FILTER_VALUES = listOf("off", "warm", "dim", "red")

private val ReaderGrayBackground = Color(0xFF48484A)
private val ReaderSepiaBackground = Color(0xFFF1E7D2)

internal fun readerBackgroundColor(
    mode: String,
    systemInDarkTheme: Boolean,
): Color =
    when (mode) {
        "gray" -> ReaderGrayBackground
        "sepia" -> ReaderSepiaBackground
        else -> if (readerBackgroundIsDark(mode, systemInDarkTheme)) Color.Black else Color.White
    }

/**
 * The colour the page content is multiplied by, or null when the filter draws nothing. Multiplying
 * leaves black ink black and tints paper, so the page keeps its contrast; full intensity is a
 * strong tint rather than a blank screen.
 */
internal fun readerNightFilterColor(
    filter: String,
    intensity: Float,
): Color? {
    val tint =
        when (filter) {
            "warm" -> Color(red = 1F, green = 0.72F, blue = 0.42F)
            "dim" -> Color(red = 0.22F, green = 0.22F, blue = 0.22F)
            "red" -> Color(red = 0.9F, green = 0.16F, blue = 0.1F)
            else -> return null
        }
    val amount = (intensity / 100F).coerceIn(0F, 1F)
    if (amount == 0F) return null
    return lerp(Color.White, tint, amount)
}

internal fun readerNightFilterApplies(
    darkModeOnly: Boolean,
    appInDarkTheme: Boolean,
): Boolean = !darkModeOnly || appInDarkTheme

/** A cheap multiply over the content drawn before it; nothing is re-rendered or re-decoded. */
@Composable
internal fun BoxScope.ReaderNightFilterOverlay(
    settings: AppSettings,
    intensity: () -> Float,
) {
    val appInDarkTheme = MiuixTheme.colorScheme.surface.luminance() < 0.5F
    if (settings.readerNightFilter == "off") return
    if (!readerNightFilterApplies(settings.readerNightFilterDarkModeOnly, appInDarkTheme)) return
    val filter = settings.readerNightFilter
    Spacer(
        modifier =
            Modifier.matchParentSize().drawBehind {
                readerNightFilterColor(filter, intensity())?.let { color ->
                    drawRect(color = color, blendMode = BlendMode.Multiply)
                }
            },
    )
}

/** Slider states the reader also reads while dragging, so the page previews the value live. */
@Stable
internal class ReaderDisplaySliders(
    val nightFilterIntensity: SettingsSliderState,
    val pageMargin: SettingsSliderState,
)

@Composable
internal fun rememberReaderDisplaySliders(settings: AppSettings): ReaderDisplaySliders {
    val scope = rememberSettingsCoroutineScope()
    val intensity = rememberSettingsSliderState(settings.readerNightFilterIntensity.toFloat(), scope)
    val margin = rememberSettingsSliderState(settings.readerPageMargin.toFloat(), scope)
    return remember(intensity, margin) { ReaderDisplaySliders(intensity, margin) }
}

private data class ReaderDisplayValues(
    val background: String,
    val nightFilter: String,
    val nightFilterIntensity: Int,
    val pageMargin: Int,
    val pairingShift: Int,
)

private fun AppSettings.displayValues(pairingShift: Int) =
    ReaderDisplayValues(
        background = readerBackgroundMode,
        nightFilter = readerNightFilter,
        nightFilterIntensity = readerNightFilterIntensity,
        pageMargin = readerPageMargin,
        pairingShift = pairingShift,
    )

/**
 * Quick display controls over the reader. Changes apply as they are made; the close icon restores
 * what the sheet opened with, while confirming or dismissing keeps the changes. No scrim, and the
 * sheet stays short, so the page above shows the result.
 */
@Composable
internal fun ReaderDisplaySheet(
    show: Boolean,
    settings: AppSettings,
    sliders: ReaderDisplaySliders,
    pagedMode: Boolean,
    pairingAvailable: Boolean,
    pairingShift: Int,
    onSetting: suspend (key: String, value: JsonPrimitive) -> Unit,
    onPairingShift: suspend (Int) -> Unit,
    onMoreSettings: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val scope = rememberSettingsCoroutineScope()
    val opened = remember(show) { settings.displayValues(pairingShift) }

    fun update(key: String, value: JsonPrimitive) {
        scope.launch { onSetting(key, value) }
    }

    fun revert() {
        val current = settings.displayValues(pairingShift)
        scope.launch {
            if (current.background != opened.background) {
                onSetting("readerBackgroundMode", JsonPrimitive(opened.background))
            }
            if (current.nightFilter != opened.nightFilter) {
                onSetting("readerNightFilter", JsonPrimitive(opened.nightFilter))
            }
            if (current.nightFilterIntensity != opened.nightFilterIntensity) {
                onSetting("readerNightFilterIntensity", JsonPrimitive(opened.nightFilterIntensity))
            }
            if (current.pageMargin != opened.pageMargin) {
                onSetting("readerPageMargin", JsonPrimitive(opened.pageMargin))
            }
            if (current.pairingShift != opened.pairingShift) onPairingShift(opened.pairingShift)
        }
        onDismiss()
    }

    AppBottomSheet(
        show = show,
        title = stringResource(Res.string.display),
        onDismissRequest = onDismiss,
        dismissText = stringResource(Res.string.cancel),
        onDismissClick = ::revert,
        confirmText = stringResource(Res.string.done),
        onConfirm = onDismiss,
        enableWindowDim = false,
    ) {
        AppDropdownPreference(
            title = stringResource(Res.string.reader_background),
            items = readerBackgroundLabels(),
            selectedIndex = READER_BACKGROUND_VALUES.indexOf(settings.readerBackgroundMode).coerceAtLeast(0),
            onSelectedIndexChange = { index ->
                update("readerBackgroundMode", JsonPrimitive(READER_BACKGROUND_VALUES[index]))
            },
        )
        ReaderNightFilterPreferences(
            settings = settings,
            intensityState = sliders.nightFilterIntensity,
            onSetting = onSetting,
            update = ::update,
            showDarkModeOnly = false,
        )
        if (pagedMode) {
            ReaderPageMarginPreference(sliders.pageMargin, summary = null, onSetting = onSetting)
        }
        if (pairingAvailable) {
            SettingsSwitch(
                title = stringResource(Res.string.shift_spread_pairing),
                summary = stringResource(Res.string.this_chapter_only),
                checked = pairingShift == 1,
            ) { shifted -> scope.launch { onPairingShift(if (shifted) 1 else 0) } }
        }
        if (onMoreSettings != null) {
            ArrowPreference(
                title = stringResource(Res.string.more_settings),
                onClick = {
                    onDismiss()
                    onMoreSettings()
                },
            )
        }
    }
}

@Composable
internal fun readerBackgroundLabels(): List<String> =
    listOf(
        stringResource(Res.string.follow_system),
        stringResource(Res.string.light),
        stringResource(Res.string.dark),
        stringResource(Res.string.reader_background_gray),
        stringResource(Res.string.reader_background_sepia),
    )

/**
 * Filter, and its intensity once a filter is chosen. The dark-mode condition is set once, so the
 * quick sheet leaves it to the full settings and stays short.
 */
@Composable
internal fun ReaderNightFilterPreferences(
    settings: AppSettings,
    intensityState: SettingsSliderState,
    onSetting: suspend (key: String, value: JsonPrimitive) -> Unit,
    update: (key: String, value: JsonPrimitive) -> Unit,
    showDarkModeOnly: Boolean = true,
) {
    AppDropdownPreference(
        title = stringResource(Res.string.night_filter),
        items =
            listOf(
                stringResource(Res.string.off),
                stringResource(Res.string.night_filter_warm),
                stringResource(Res.string.night_filter_dim),
                stringResource(Res.string.night_filter_red),
            ),
        selectedIndex = READER_NIGHT_FILTER_VALUES.indexOf(settings.readerNightFilter).coerceAtLeast(0),
        onSelectedIndexChange = { index ->
            update("readerNightFilter", JsonPrimitive(READER_NIGHT_FILTER_VALUES[index]))
        },
    )
    if (settings.readerNightFilter == "off") return
    SettingsSlider(
        title = stringResource(Res.string.night_filter_intensity),
        state = intensityState,
        valueText = { value -> "${value.roundToInt()}%" },
        valueRange = 0F..100F,
        steps = 19,
        onValueCommitted = { value ->
            onSetting("readerNightFilterIntensity", JsonPrimitive(value.roundToInt()))
        },
    )
    if (!showDarkModeOnly) return
    SettingsSwitch(
        title = stringResource(Res.string.night_filter_dark_mode_only),
        checked = settings.readerNightFilterDarkModeOnly,
    ) { enabled -> update("readerNightFilterDarkModeOnly", JsonPrimitive(enabled)) }
}

@Composable
internal fun ReaderPageMarginPreference(
    state: SettingsSliderState,
    summary: String?,
    onSetting: suspend (key: String, value: JsonPrimitive) -> Unit,
) {
    SettingsSlider(
        title = stringResource(Res.string.page_margins),
        summary = summary,
        state = state,
        valueText = { value -> "${value.roundToInt()}%" },
        valueRange = 0F..MAX_READER_PAGE_MARGIN.toFloat(),
        steps = MAX_READER_PAGE_MARGIN - 1,
        onValueCommitted = { value -> onSetting("readerPageMargin", JsonPrimitive(value.roundToInt())) },
    )
}
