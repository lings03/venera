package com.lings.venera.ui

import com.lings.venera.model.LocalComic

/** Resolve imported comics before any shared detail callback can send them to a remote source. */
internal fun AppRoute.resolveLocalComicDetails(
    findLocalComic: (comicId: String, sourceKey: String) -> LocalComic?,
): AppRoute {
    if (this !is AppRoute.Details || comic.sourceKey != "local") return this

    val local = findLocalComic(comic.id, comic.sourceKey)?.takeIf { it.key == comic.key }
    // History and favorites can outlive an imported book. Keep stale entries out of remote details.
    return local?.let { AppRoute.LocalDetails(it) } ?: AppRoute.LocalComics
}
