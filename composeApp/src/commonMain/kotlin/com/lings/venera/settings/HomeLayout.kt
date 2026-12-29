package com.lings.venera.settings

internal enum class HomeSection(
    val key: String,
) {
    Continue("continue"),
    History("history"),
    ReadLater("readLater"),
    Local("localComics"),
}

internal enum class HomeMode(
    val key: String,
) {
    Covers("covers"),
    TextOnly("text"),
    Hidden("hidden"),
}

internal fun Map<String, String>.homeMode(section: HomeSection): HomeMode =
    when (get(section.key)) {
        HomeMode.TextOnly.key -> HomeMode.TextOnly
        HomeMode.Hidden.key -> HomeMode.Hidden
        else -> HomeMode.Covers
    }

// Only commit edited sections. Unknown preferences from newer clients survive a round trip.
internal fun Map<String, String>.withHomeEdits(edits: Map<HomeSection, HomeMode>): Map<String, String> =
    if (edits.isEmpty()) {
        this
    } else {
        toMutableMap().apply {
            edits.forEach { (section, mode) ->
                if (mode == HomeMode.Covers) remove(section.key) else put(section.key, mode.key)
            }
        }
    }
