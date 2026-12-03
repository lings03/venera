package com.lings.venera.ui.pages

import com.lings.venera.model.Comic

internal data class PaginationRequestKey(
    val page: Int,
    val next: String?,
)

internal class PaginationRequestGuard {
    private val requested = mutableSetOf<PaginationRequestKey>()

    fun tryAcquire(
        page: Int,
        next: String?,
    ): Boolean = requested.add(PaginationRequestKey(page, next))

    fun reset() = requested.clear()
}

internal fun hasNovelComics(
    existing: Iterable<Comic>,
    incoming: Iterable<Comic>,
): Boolean {
    val existingKeys = existing.mapTo(mutableSetOf(), Comic::key)
    return incoming.any { comic -> comic.key !in existingKeys }
}

internal fun canContinuePagination(
    targetPage: Int,
    receivedContent: Boolean,
    hasNovelContent: Boolean,
    usesNext: Boolean,
    next: String?,
    previousNext: String?,
    maxPage: Int?,
): Boolean =
    receivedContent && hasNovelContent &&
        if (usesNext) {
            next != null && next != previousNext
        } else {
            maxPage?.let { max -> targetPage < max } ?: true
        }
