package com.lings.venera.ui.pages

import com.lings.venera.model.Comment

internal data class CommentReplyTarget(
    val comment: Comment,
    val rootId: String,
)

internal data class ReplyThreadRequestToken(
    val rootId: String,
    val generation: Long,
    val page: Int,
)

internal data class ReplyThreadState(
    val expanded: Boolean = false,
    val items: List<Comment> = emptyList(),
    val page: Int = 0,
    val maxPage: Int? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val endReached: Boolean = false,
    val seenKeys: Set<String> = emptySet(),
    val requestedPages: Set<Int> = emptySet(),
    val generation: Long = 0,
    val activeToken: ReplyThreadRequestToken? = null,
) {
    val canLoadMore: Boolean
        get() = !endReached && (maxPage == null || page < maxPage)
}

internal data class ReplyThreadRequestStart(
    val state: ReplyThreadState,
    val token: ReplyThreadRequestToken,
)

internal fun beginReplyThreadRequest(
    rootId: String,
    current: ReplyThreadState,
    reset: Boolean,
): ReplyThreadRequestStart? {
    if (!reset && (current.loading || !current.canLoadMore)) return null
    val targetPage = if (reset) 1 else current.page + 1
    if (!reset && targetPage in current.requestedPages) return null
    val generation = if (reset) current.generation + 1 else current.generation
    val token = ReplyThreadRequestToken(rootId = rootId, generation = generation, page = targetPage)
    return ReplyThreadRequestStart(
        state =
            current.copy(
                expanded = true,
                items = if (reset) emptyList() else current.items,
                page = if (reset) 0 else current.page,
                maxPage = if (reset) null else current.maxPage,
                loading = true,
                error = null,
                endReached = !reset && current.endReached,
                seenKeys = if (reset) emptySet() else current.seenKeys,
                requestedPages =
                    if (reset) {
                        setOf(targetPage)
                    } else {
                        current.requestedPages + targetPage
                    },
                generation = generation,
                activeToken = token,
            ),
        token = token,
    )
}

internal fun acceptReplyThreadPage(
    current: ReplyThreadState,
    token: ReplyThreadRequestToken,
    incoming: List<Comment>,
    maxPage: Int?,
    blockedWords: List<String>,
): ReplyThreadState {
    if (current.activeToken != token || current.generation != token.generation) return current
    val distinctIncoming = incoming.distinctBy(Comment::paginationKey)
    val unseen = distinctIncoming.filterNot { it.paginationKey() in current.seenKeys }
    val visible = unseen.filterNot { it.isBlockedBy(blockedWords) }
    val resolvedMaxPage = maxPage ?: current.maxPage
    return current.copy(
        items = current.items + visible,
        page = token.page,
        maxPage = resolvedMaxPage,
        loading = false,
        error = null,
        endReached =
            incoming.isEmpty() ||
                unseen.isEmpty() ||
                (resolvedMaxPage != null && token.page >= resolvedMaxPage),
        seenKeys = current.seenKeys + distinctIncoming.map(Comment::paginationKey),
        activeToken = null,
    )
}

internal fun rejectReplyThreadPage(
    current: ReplyThreadState,
    token: ReplyThreadRequestToken,
    error: String,
): ReplyThreadState {
    if (current.activeToken != token || current.generation != token.generation) return current
    return current.copy(
        loading = false,
        error = error,
        requestedPages = current.requestedPages - token.page,
        activeToken = null,
    )
}

internal fun collapseReplyThread(current: ReplyThreadState): ReplyThreadState {
    val activePage = current.activeToken?.page
    return current.copy(
        expanded = false,
        loading = false,
        requestedPages = activePage?.let { current.requestedPages - it } ?: current.requestedPages,
        generation = current.generation + 1,
        activeToken = null,
    )
}

internal fun Map<String, ReplyThreadState>.updateReplyThread(
    rootId: String,
    transform: (ReplyThreadState) -> ReplyThreadState,
): Map<String, ReplyThreadState> {
    val current = this[rootId] ?: ReplyThreadState()
    return this + (rootId to transform(current))
}

internal data class CommentCollections(
    val roots: List<Comment>,
    val threads: Map<String, ReplyThreadState>,
)

internal fun updateCommentCollections(
    roots: List<Comment>,
    threads: Map<String, ReplyThreadState>,
    commentId: String,
    transform: (Comment) -> Comment,
): CommentCollections =
    CommentCollections(
        roots = roots.map { comment -> if (comment.id == commentId) transform(comment) else comment },
        threads =
            threads.mapValues { (_, thread) ->
                thread.copy(
                    items =
                        thread.items.map { comment ->
                            if (comment.id == commentId) transform(comment) else comment
                        },
                )
            },
    )

internal fun replyThreadRootAfterSend(target: CommentReplyTarget?): String? = target?.rootId

internal fun Comment.isBlockedBy(blockedWords: List<String>): Boolean =
    blockedWords.any { word -> word.isNotBlank() && content.contains(word, ignoreCase = true) }
