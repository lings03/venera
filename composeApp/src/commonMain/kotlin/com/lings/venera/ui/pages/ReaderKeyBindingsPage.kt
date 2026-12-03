package com.lings.venera.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.also_used_by
import com.lings.venera.generated.resources.auto_page_turning
import com.lings.venera.generated.resources.clear
import com.lings.venera.generated.resources.favorite_this_page
import com.lings.venera.generated.resources.first_page
import com.lings.venera.generated.resources.full_screen
import com.lings.venera.generated.resources.keyboard_shortcuts
import com.lings.venera.generated.resources.last_page
import com.lings.venera.generated.resources.next_chapter
import com.lings.venera.generated.resources.next_page
import com.lings.venera.generated.resources.not_set
import com.lings.venera.generated.resources.press_a_key
import com.lings.venera.generated.resources.previous_chapter
import com.lings.venera.generated.resources.previous_page
import com.lings.venera.generated.resources.replace
import com.lings.venera.generated.resources.restore_default_shortcuts_message
import com.lings.venera.generated.resources.restore_defaults
import com.lings.venera.generated.resources.toggle_reader_controls
import com.lings.venera.platform.AppPlatform
import com.lings.venera.settings.ReaderKeyAction
import com.lings.venera.settings.ReaderKeyChord
import com.lings.venera.settings.readerKeyBindingConflict
import com.lings.venera.settings.readerKeyBindings
import com.lings.venera.settings.withReaderKeyBinding
import com.lings.venera.settings.withoutReaderKeyBindings
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppTopBarActions
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.components.rememberSettingsCoroutineScope
import com.lings.venera.ui.vector
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val ReaderKeyAction.titleResource: StringResource
    get() =
        when (this) {
            ReaderKeyAction.NextPage -> Res.string.next_page
            ReaderKeyAction.PreviousPage -> Res.string.previous_page
            ReaderKeyAction.NextChapter -> Res.string.next_chapter
            ReaderKeyAction.PreviousChapter -> Res.string.previous_chapter
            ReaderKeyAction.FirstPage -> Res.string.first_page
            ReaderKeyAction.LastPage -> Res.string.last_page
            ReaderKeyAction.ToggleFullScreen -> Res.string.full_screen
            ReaderKeyAction.ToggleFavorite -> Res.string.favorite_this_page
            ReaderKeyAction.ToggleControls -> Res.string.toggle_reader_controls
            ReaderKeyAction.ToggleAutoScroll -> Res.string.auto_page_turning
        }

/** A key the user pressed while recording, waiting for confirmation because another action uses it. */
private data class PendingReaderKey(
    val chord: ReaderKeyChord,
    val conflict: ReaderKeyAction,
)

/**
 * Desktop key bindings. Tapping a row records the next key inline in that row; Esc cancels. A key
 * already used elsewhere waits for Replace, which moves it to this action.
 */
@Composable
fun ReaderKeyBindingsPage(
    container: AppContainer,
    onBack: () -> Unit,
    initialRecording: ReaderKeyAction? = null,
    initialPendingKey: ReaderKeyChord? = null,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val bindings = remember(settings.readerKeyBindings) { readerKeyBindings(settings.readerKeyBindings) }
    val scope = rememberSettingsCoroutineScope()
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val macOS = container.platformServices.platform == AppPlatform.MacOS
    var recording by remember { mutableStateOf(initialRecording) }
    var pending by remember {
        mutableStateOf(
            initialRecording?.let { action ->
                initialPendingKey?.let { chord ->
                    readerKeyBindingConflict(bindings, action, chord)?.let { PendingReaderKey(chord, it) }
                }
            },
        )
    }
    var confirmReset by remember { mutableStateOf(false) }

    fun stopRecording() {
        recording = null
        pending = null
    }

    fun save(
        action: ReaderKeyAction,
        chord: ReaderKeyChord,
    ) {
        stopRecording()
        scope.launch {
            container.settingsStore.update { current ->
                current.copy(readerKeyBindings = withReaderKeyBinding(current.readerKeyBindings, action, chord))
            }
        }
    }

    fun clear(action: ReaderKeyAction) {
        stopRecording()
        scope.launch {
            container.settingsStore.update { current ->
                current.copy(readerKeyBindings = withoutReaderKeyBindings(current.readerKeyBindings, action))
            }
        }
    }

    LaunchedEffect(recording) {
        if (recording != null) focusRequester.requestFocus()
    }
    AppConfirmDialog(
        show = confirmReset,
        title = stringResource(Res.string.restore_defaults),
        message = stringResource(Res.string.restore_default_shortcuts_message),
        confirmText = stringResource(Res.string.restore_defaults),
        destructive = true,
        onDismissRequest = { confirmReset = false },
        onConfirm = {
            confirmReset = false
            stopRecording()
            scope.launch { container.settingsStore.update { it.copy(readerKeyBindings = emptyMap()) } }
        },
    )
    PageScaffold(
        title = stringResource(Res.string.keyboard_shortcuts),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
        actions = {
            AppTopBarActions(
                menuEntries =
                    listOf(
                        DropdownEntry(
                            items =
                                listOf(
                                    appMenuItem(
                                        text = stringResource(Res.string.restore_defaults),
                                        icon = MiuixIcons.Symbol.Reset.vector,
                                        enabled = settings.readerKeyBindings.isNotEmpty(),
                                        onClick = { confirmReset = true },
                                    ),
                                ),
                        ),
                    ),
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier =
                Modifier
                    .fillMaxSize()
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        val action = recording ?: return@onPreviewKeyEvent false
                        // While recording, every key belongs to the recorder, including Tab.
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                        if (event.key == Key.Escape) {
                            stopRecording()
                            return@onPreviewKeyEvent true
                        }
                        if (event.key.isReaderModifierKey()) return@onPreviewKeyEvent true
                        val chord = event.readerKeyChord() ?: return@onPreviewKeyEvent true
                        when {
                            chord in bindings[action].orEmpty() -> {
                                stopRecording()
                            }

                            else -> {
                                val conflict = readerKeyBindingConflict(bindings, action, chord)
                                if (conflict == null) {
                                    save(action, chord)
                                } else {
                                    pending = PendingReaderKey(chord, conflict)
                                }
                            }
                        }
                        true
                    }.focusable(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ReaderKeyAction.entries.forEach { action ->
                        val isRecording = recording == action
                        ReaderKeyBindingRow(
                            title = stringResource(action.titleResource),
                            chords = bindings[action].orEmpty(),
                            recording = isRecording,
                            pending = pending.takeIf { isRecording },
                            macOS = macOS,
                            onClick = {
                                if (isRecording) {
                                    stopRecording()
                                } else {
                                    pending = null
                                    recording = action
                                }
                            },
                            onClear = { clear(action) },
                            onReplace = { chord -> save(action, chord) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderKeyBindingRow(
    title: String,
    chords: List<ReaderKeyChord>,
    recording: Boolean,
    pending: PendingReaderKey?,
    macOS: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit,
    onReplace: (ReaderKeyChord) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val summary =
        when {
            pending != null -> stringResource(Res.string.also_used_by, stringResource(pending.conflict.titleResource))
            recording -> stringResource(Res.string.press_a_key)
            else -> null
        }
    BasicComponent(
        title = title,
        summary = summary,
        summaryColor =
            BasicComponentDefaults.summaryColor(
                color = if (pending != null) colors.error else colors.primary,
            ),
        holdDownState = recording,
        onClick = onClick,
        endActions = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    pending != null -> {
                        ReaderKeyCap(pending.chord.displayLabel(macOS), highlighted = true)
                        AppInlineAction(
                            text = stringResource(Res.string.replace),
                            onClick = { onReplace(pending.chord) },
                            tone = AppActionTone.Primary,
                        )
                    }

                    chords.isEmpty() && !recording -> {
                        Text(
                            text = stringResource(Res.string.not_set),
                            style = MiuixTheme.textStyles.body2,
                            color = colors.onSurfaceVariantActions,
                        )
                    }

                    else -> {
                        chords.forEach { chord -> ReaderKeyCap(chord.displayLabel(macOS), highlighted = false) }
                        if (recording && chords.isNotEmpty()) {
                            AppInlineAction(
                                text = stringResource(Res.string.clear),
                                onClick = onClear,
                                tone = AppActionTone.Destructive,
                            )
                        }
                    }
                }
            }
        },
    )
}

/** A key drawn as a small keycap, so a list of bindings reads as keys rather than words. */
@Composable
private fun ReaderKeyCap(
    label: String,
    highlighted: Boolean,
) {
    val colors = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier =
            Modifier
                .widthIn(min = 30.dp)
                .background(
                    if (highlighted) colors.primary.copy(alpha = 0.12F) else colors.onSurface.copy(alpha = 0.06F),
                    shape,
                ).border(
                    1.dp,
                    if (highlighted) colors.primary.copy(alpha = 0.6F) else colors.onSurface.copy(alpha = 0.1F),
                    shape,
                ).padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            color = if (highlighted) colors.primary else colors.onSurfaceSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
