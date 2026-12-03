package com.lings.venera.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.key_space
import com.lings.venera.model.ReaderMode
import com.lings.venera.settings.ReaderKeyChord
import com.lings.venera.settings.ReaderTapZones
import org.jetbrains.compose.resources.stringResource

internal fun ReaderMode.isContinuousReaderMode(): Boolean =
    this == ReaderMode.ContinuousTopToBottom ||
        this == ReaderMode.ContinuousLeftToRight ||
        this == ReaderMode.ContinuousRightToLeft ||
        this == ReaderMode.Webtoon

internal fun ReaderMode.isVerticalReaderMode(): Boolean =
    this == ReaderMode.GalleryTopToBottom || this == ReaderMode.ContinuousTopToBottom || this == ReaderMode.Webtoon

internal fun ReaderMode.isRightToLeftReaderMode(): Boolean =
    this == ReaderMode.GalleryRightToLeft || this == ReaderMode.ContinuousRightToLeft

internal fun readerNavigationDirection(next: Boolean): ReaderNavigationDirection =
    if (next) ReaderNavigationDirection.Next else ReaderNavigationDirection.Previous

/** Runtime tap layouts for the reader's two axes; readers pick one by their own orientation. */
@Immutable
internal data class ReaderTapLayouts(
    val horizontal: ReaderTapZones = ReaderTapZones(),
    val vertical: ReaderTapZones = ReaderTapZones(top = "previous", bottom = "next", left = "none", right = "none"),
) {
    fun forAxis(vertical: Boolean): ReaderTapZones = if (vertical) this.vertical else horizontal
}

internal val LocalReaderTapLayouts = staticCompositionLocalOf { ReaderTapLayouts() }

/** Recreates [content] when [keys] change, like [key], and gives the readers inside their tap layouts. */
@Composable
internal fun ReaderTapLayoutKey(
    layouts: ReaderTapLayouts,
    vararg keys: Any?,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalReaderTapLayouts provides layouts) {
        key(keys.toList()) { content() }
    }
}

/** Portable names for the keys a reader binding may use, in the order shown nowhere but kept stable. */
private val READER_KEY_NAMES: List<Pair<Key, String>> =
    buildList {
        listOf(
            Key.A,
            Key.B,
            Key.C,
            Key.D,
            Key.E,
            Key.F,
            Key.G,
            Key.H,
            Key.I,
            Key.J,
            Key.K,
            Key.L,
            Key.M,
            Key.N,
            Key.O,
            Key.P,
            Key.Q,
            Key.R,
            Key.S,
            Key.T,
            Key.U,
            Key.V,
            Key.W,
            Key.X,
            Key.Y,
            Key.Z,
        ).forEachIndexed { index, key -> add(key to ('A' + index).toString()) }
        listOf(
            Key.Zero,
            Key.One,
            Key.Two,
            Key.Three,
            Key.Four,
            Key.Five,
            Key.Six,
            Key.Seven,
            Key.Eight,
            Key.Nine,
        ).forEachIndexed { index, key -> add(key to index.toString()) }
        listOf(
            Key.F1,
            Key.F2,
            Key.F3,
            Key.F4,
            Key.F5,
            Key.F6,
            Key.F7,
            Key.F8,
            Key.F9,
            Key.F10,
            Key.F11,
            Key.F12,
        ).forEachIndexed { index, key -> add(key to "F${index + 1}") }
        listOf(
            Key.NumPad0,
            Key.NumPad1,
            Key.NumPad2,
            Key.NumPad3,
            Key.NumPad4,
            Key.NumPad5,
            Key.NumPad6,
            Key.NumPad7,
            Key.NumPad8,
            Key.NumPad9,
        ).forEachIndexed { index, key -> add(key to "Num$index") }
        addAll(
            listOf(
                Key.Spacebar to "Space",
                Key.Enter to "Enter",
                Key.NumPadEnter to "Enter",
                Key.Tab to "Tab",
                Key.Backspace to "Backspace",
                Key.Delete to "Delete",
                Key.Insert to "Insert",
                Key.MoveHome to "Home",
                Key.MoveEnd to "End",
                Key.PageUp to "PageUp",
                Key.PageDown to "PageDown",
                Key.DirectionLeft to ReaderKeyChord.KEY_LEFT,
                Key.DirectionRight to ReaderKeyChord.KEY_RIGHT,
                Key.DirectionUp to ReaderKeyChord.KEY_UP,
                Key.DirectionDown to ReaderKeyChord.KEY_DOWN,
                Key.Minus to "Minus",
                Key.NumPadSubtract to "Minus",
                Key.Equals to "Equals",
                Key.Plus to "Plus",
                Key.NumPadAdd to "Plus",
                Key.LeftBracket to "LeftBracket",
                Key.RightBracket to "RightBracket",
                Key.Backslash to "Backslash",
                Key.Semicolon to "Semicolon",
                Key.Apostrophe to "Apostrophe",
                Key.Comma to "Comma",
                Key.Period to "Period",
                Key.Slash to "Slash",
                Key.Grave to "Grave",
            ),
        )
    }

private val READER_KEYS_BY_CODE = READER_KEY_NAMES.associate { (key, name) -> key.keyCode to name }

private val MODIFIER_KEYS =
    setOf(
        Key.CtrlLeft,
        Key.CtrlRight,
        Key.ShiftLeft,
        Key.ShiftRight,
        Key.AltLeft,
        Key.AltRight,
        Key.MetaLeft,
        Key.MetaRight,
    )

internal fun Key.isReaderModifierKey(): Boolean = this in MODIFIER_KEYS

internal fun KeyEvent.readerKeyChord(): ReaderKeyChord? {
    val name = READER_KEYS_BY_CODE[key.keyCode] ?: return null
    return ReaderKeyChord(
        key = name,
        ctrl = isCtrlPressed,
        shift = isShiftPressed,
        alt = isAltPressed,
        meta = isMetaPressed,
    )
}

private val READER_KEY_SYMBOLS =
    mapOf(
        ReaderKeyChord.KEY_LEFT to "←",
        ReaderKeyChord.KEY_RIGHT to "→",
        ReaderKeyChord.KEY_UP to "↑",
        ReaderKeyChord.KEY_DOWN to "↓",
        "PageUp" to "PgUp",
        "PageDown" to "PgDn",
        "Backspace" to "⌫",
        "Minus" to "-",
        "Equals" to "=",
        "Plus" to "+",
        "LeftBracket" to "[",
        "RightBracket" to "]",
        "Backslash" to "\\",
        "Semicolon" to ";",
        "Apostrophe" to "'",
        "Comma" to ",",
        "Period" to ".",
        "Slash" to "/",
        "Grave" to "`",
    )

@Composable
internal fun ReaderKeyChord.displayLabel(macOS: Boolean): String {
    val keyLabel =
        when (key) {
            "Space" -> stringResource(Res.string.key_space)
            else -> READER_KEY_SYMBOLS[key] ?: key
        }
    return buildList {
        if (ctrl) add(if (macOS) "⌃" else "Ctrl")
        if (alt) add(if (macOS) "⌥" else "Alt")
        if (shift) add(if (macOS) "⇧" else "Shift")
        if (meta) add(if (macOS) "⌘" else "Win")
        add(keyLabel)
    }.joinToString(if (macOS) "" else "+")
}
