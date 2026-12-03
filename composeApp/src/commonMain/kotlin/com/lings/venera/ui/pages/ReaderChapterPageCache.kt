package com.lings.venera.ui.pages

import com.lings.venera.core.AppResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A definition-scoped cache: an obsolete reader cannot keep serving removed collection members. */
internal class ReaderChapterPageCache(
    private val isCurrent: () -> Boolean = { true },
    private val loader: suspend (String) -> AppResult<List<String>>,
) {
    private val lock = Any()
    private val pages = mutableMapOf<String, List<String>>()
    private val chapterLocks = mutableMapOf<String, Mutex>()

    fun cached(chapterId: String): List<String>? =
        if (isCurrent()) synchronized(lock) { pages[chapterId] } else null

    suspend fun load(chapterId: String): AppResult<List<String>> {
        if (!isCurrent()) return AppResult.Failure("Collection definition changed. Choose a chapter again.")
        cached(chapterId)?.let { return AppResult.Success(it) }
        val chapterLock = synchronized(lock) { chapterLocks.getOrPut(chapterId) { Mutex() } }
        return chapterLock.withLock {
            if (!isCurrent()) {
                return@withLock AppResult.Failure(
                    "Collection definition changed. Choose a chapter again.",
                )
            }
            cached(chapterId)?.let { return@withLock AppResult.Success(it) }
            val result = loader(chapterId)
            if (!isCurrent()) {
                return@withLock AppResult.Failure(
                    "Collection definition changed. Choose a chapter again.",
                )
            }
            if (result is AppResult.Success) synchronized(lock) { pages[chapterId] = result.value }
            result
        }
    }
}
