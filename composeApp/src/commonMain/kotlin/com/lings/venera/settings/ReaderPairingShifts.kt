package com.lings.venera.settings

/*
 * A pairing shift describes the pages of one chapter, not a reading preference, so it is stored
 * per comic and chapter outside the reader-setting scopes and syncs with the Reading category: a
 * spread fixed on one device stays fixed on the others.
 */

fun AppSettings.readerPairingShift(
    comicId: String?,
    sourceKey: String?,
    chapterId: String?,
): Int {
    if (comicId == null || sourceKey == null) return 0
    return readerPairingShifts[readerPairingComicKey(comicId, sourceKey)]?.get(chapterId.orEmpty()) ?: 0
}

fun AppSettings.withReaderPairingShift(
    comicId: String,
    sourceKey: String,
    chapterId: String?,
    shift: Int,
): AppSettings {
    val comicKey = readerPairingComicKey(comicId, sourceKey)
    val chapterKey = chapterId.orEmpty()
    val chapters = readerPairingShifts[comicKey].orEmpty()
    val updatedChapters = if (shift.mod(2) == 1) chapters + (chapterKey to 1) else chapters - chapterKey
    // Re-inserting moves the comic to the end, so trimming keeps the most recently changed comics.
    val others = readerPairingShifts - comicKey
    val updated = if (updatedChapters.isEmpty()) others else others + (comicKey to updatedChapters)
    return copy(readerPairingShifts = updated.normalizePairingShifts())
}

/** Only shifted chapters are stored; the map stays bounded because a snapshot carries all of it. */
internal fun Map<String, Map<String, Int>>.normalizePairingShifts(): Map<String, Map<String, Int>> {
    val cleaned =
        mapValues { (_, chapters) -> chapters.filterValues { it == 1 } }
            .filter { (comicKey, chapters) -> comicKey.isNotBlank() && chapters.isNotEmpty() }
    return if (cleaned.size <= MAX_READER_PAIRING_SHIFT_COMICS) {
        cleaned
    } else {
        cleaned.entries
            .toList()
            .takeLast(MAX_READER_PAIRING_SHIFT_COMICS)
            .associate { it.key to it.value }
    }
}

private fun readerPairingComicKey(
    comicId: String,
    sourceKey: String,
): String = "$comicId@$sourceKey"

internal const val MAX_READER_PAIRING_SHIFT_COMICS = 500
