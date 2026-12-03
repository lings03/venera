package com.lings.venera.settings

/** Reader commands that can be bound to keys on desktop. */
enum class ReaderKeyAction(
    val storageKey: String,
) {
    NextPage("nextPage"),
    PreviousPage("previousPage"),
    NextChapter("nextChapter"),
    PreviousChapter("previousChapter"),
    FirstPage("firstPage"),
    LastPage("lastPage"),
    ToggleFullScreen("toggleFullScreen"),
    ToggleFavorite("toggleFavorite"),
    ToggleControls("toggleControls"),
    ToggleAutoScroll("toggleAutoScroll"),
}

/**
 * A key with modifiers, stored as `Ctrl+Shift+Alt+Meta+Key`. [key] is a portable name such as `Space`,
 * `Right` or `F12`, not a platform key code, so a binding means the same on every desktop platform.
 */
data class ReaderKeyChord(
    val key: String,
    val ctrl: Boolean = false,
    val shift: Boolean = false,
    val alt: Boolean = false,
    val meta: Boolean = false,
) {
    val storageValue: String
        get() =
            buildList {
                if (ctrl) add(CTRL)
                if (shift) add(SHIFT)
                if (alt) add(ALT)
                if (meta) add(META)
                add(key)
            }.joinToString("+")

    /** Arrow keys turn pages along the reading axis and follow right-to-left reading. */
    val isHorizontalArrow: Boolean get() = !hasModifiers && (key == KEY_LEFT || key == KEY_RIGHT)

    val isVerticalArrow: Boolean get() = !hasModifiers && (key == KEY_UP || key == KEY_DOWN)

    val isArrow: Boolean get() = isHorizontalArrow || isVerticalArrow

    private val hasModifiers: Boolean get() = ctrl || shift || alt || meta

    companion object {
        const val CTRL = "Ctrl"
        const val SHIFT = "Shift"
        const val ALT = "Alt"
        const val META = "Meta"
        const val KEY_LEFT = "Left"
        const val KEY_RIGHT = "Right"
        const val KEY_UP = "Up"
        const val KEY_DOWN = "Down"

        fun parse(value: String): ReaderKeyChord? {
            val parts = value.split('+').map(String::trim)
            // "Ctrl++" would split into empty parts; keys are named, so "+" itself is "Plus".
            if (parts.any(String::isEmpty)) return null
            val key = parts.last()
            val modifiers = parts.dropLast(1).map(String::lowercase).toSet()
            if (modifiers.any { it !in MODIFIER_NAMES }) return null
            if (key.lowercase() in MODIFIER_NAMES) return null
            return ReaderKeyChord(
                key = key,
                ctrl = "ctrl" in modifiers,
                shift = "shift" in modifiers,
                alt = "alt" in modifiers,
                meta = "meta" in modifiers,
            )
        }

        private val MODIFIER_NAMES = setOf("ctrl", "shift", "alt", "meta")
    }
}

/** Defaults reproduce the reader's original fixed keys. */
val DEFAULT_READER_KEY_BINDINGS: Map<ReaderKeyAction, List<ReaderKeyChord>> =
    mapOf(
        ReaderKeyAction.NextPage to
            listOf(
                ReaderKeyChord("Space"),
                ReaderKeyChord(ReaderKeyChord.KEY_RIGHT),
                ReaderKeyChord(ReaderKeyChord.KEY_DOWN),
            ),
        ReaderKeyAction.PreviousPage to
            listOf(ReaderKeyChord(ReaderKeyChord.KEY_LEFT), ReaderKeyChord(ReaderKeyChord.KEY_UP)),
        ReaderKeyAction.NextChapter to listOf(ReaderKeyChord("PageDown")),
        ReaderKeyAction.PreviousChapter to listOf(ReaderKeyChord("PageUp")),
        ReaderKeyAction.FirstPage to listOf(ReaderKeyChord("Home")),
        ReaderKeyAction.LastPage to listOf(ReaderKeyChord("End")),
        ReaderKeyAction.ToggleFullScreen to listOf(ReaderKeyChord("F12")),
        ReaderKeyAction.ToggleFavorite to listOf(ReaderKeyChord("B")),
        ReaderKeyAction.ToggleControls to emptyList(),
        ReaderKeyAction.ToggleAutoScroll to emptyList(),
    )

internal const val READER_KEY_BINDINGS_PER_ACTION = 4

/**
 * Effective bindings. [overrides] holds only actions the user changed, so new defaults still reach
 * people who never edited the list; an empty list is an explicit "no key".
 */
fun readerKeyBindings(overrides: Map<String, List<String>>): Map<ReaderKeyAction, List<ReaderKeyChord>> =
    ReaderKeyAction.entries.associateWith { action ->
        overrides[action.storageKey]
            ?.mapNotNull(ReaderKeyChord::parse)
            ?.distinct()
            ?: DEFAULT_READER_KEY_BINDINGS[action].orEmpty()
    }

fun readerKeyActionFor(
    chord: ReaderKeyChord,
    bindings: Map<ReaderKeyAction, List<ReaderKeyChord>>,
): ReaderKeyAction? = ReaderKeyAction.entries.firstOrNull { action -> chord in bindings[action].orEmpty() }

/** The other action that already uses [chord], if adding it to [action] would take it away. */
fun readerKeyBindingConflict(
    bindings: Map<ReaderKeyAction, List<ReaderKeyChord>>,
    action: ReaderKeyAction,
    chord: ReaderKeyChord,
): ReaderKeyAction? = readerKeyActionFor(chord, bindings)?.takeIf { it != action }

/** Adds [chord] to [action] and removes it from whichever action used it before. */
fun withReaderKeyBinding(
    overrides: Map<String, List<String>>,
    action: ReaderKeyAction,
    chord: ReaderKeyChord,
): Map<String, List<String>> {
    val bindings = readerKeyBindings(overrides)
    val updated =
        bindings.mapValues { (current, chords) ->
            when {
                current == action -> (chords - chord + chord).takeLast(READER_KEY_BINDINGS_PER_ACTION)
                chord in chords -> chords - chord
                else -> chords
            }
        }
    return overridesFor(updated)
}

fun withoutReaderKeyBindings(
    overrides: Map<String, List<String>>,
    action: ReaderKeyAction,
): Map<String, List<String>> = overridesFor(readerKeyBindings(overrides) + (action to emptyList()))

/** Stores only the actions that differ from the defaults. */
private fun overridesFor(bindings: Map<ReaderKeyAction, List<ReaderKeyChord>>): Map<String, List<String>> =
    bindings
        .filter { (action, chords) -> chords != DEFAULT_READER_KEY_BINDINGS[action].orEmpty() }
        .map { (action, chords) -> action.storageKey to chords.map(ReaderKeyChord::storageValue) }
        .toMap()

/** Page direction for a page action pressed with [chord], or null when the key does not apply here. */
internal fun readerKeyPageDirectionIsForward(
    action: ReaderKeyAction,
    chord: ReaderKeyChord,
    vertical: Boolean,
    rightToLeft: Boolean,
): Boolean? {
    val forward =
        when (action) {
            ReaderKeyAction.NextPage -> true
            ReaderKeyAction.PreviousPage -> false
            else -> return null
        }
    return when {
        chord.isHorizontalArrow -> if (vertical) null else forward != rightToLeft
        chord.isVerticalArrow -> if (vertical) forward else null
        else -> forward
    }
}
