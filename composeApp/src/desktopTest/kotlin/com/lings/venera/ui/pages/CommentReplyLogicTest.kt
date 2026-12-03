package com.lings.venera.ui.pages

import com.lings.venera.model.Comment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommentReplyLogicTest {
    @Test
    fun threadsKeepIndependentExpansionAndRequests() {
        var threads = emptyMap<String, ReplyThreadState>()
        val first = beginReplyThreadRequest("root-a", ReplyThreadState(), reset = true)!!
        threads = threads.updateReplyThread("root-a") { first.state }
        threads = threads.updateReplyThread("root-b") { it.copy(expanded = true) }

        assertTrue(threads.getValue("root-a").loading)
        assertTrue(threads.getValue("root-b").expanded)
        assertFalse(threads.getValue("root-b").loading)
    }

    @Test
    fun staleAndDuplicateResponsesDoNotReplaceTheActiveGeneration() {
        val oldRequest = beginReplyThreadRequest("root", ReplyThreadState(), reset = true)!!
        val refreshed = beginReplyThreadRequest("root", oldRequest.state, reset = true)!!
        val staleResult =
            acceptReplyThreadPage(
                current = refreshed.state,
                token = oldRequest.token,
                incoming = listOf(comment("stale")),
                maxPage = 1,
                blockedWords = emptyList(),
            )
        val currentResult =
            acceptReplyThreadPage(
                current = staleResult,
                token = refreshed.token,
                incoming = listOf(comment("fresh"), comment("fresh")),
                maxPage = 1,
                blockedWords = emptyList(),
            )

        assertTrue(staleResult.loading)
        assertEquals(listOf("fresh"), currentResult.items.mapNotNull(Comment::id))
    }

    @Test
    fun paginationDeduplicatesAndFiltersBlockedReplies() {
        val first = beginReplyThreadRequest("root", ReplyThreadState(), reset = true)!!
        val firstPage =
            acceptReplyThreadPage(
                current = first.state,
                token = first.token,
                incoming = listOf(comment("one"), comment("blocked", "contains spoiler")),
                maxPage = 3,
                blockedWords = listOf("spoiler"),
            )
        val second = beginReplyThreadRequest("root", firstPage, reset = false)!!
        val secondPage =
            acceptReplyThreadPage(
                current = second.state,
                token = second.token,
                incoming = listOf(comment("one"), comment("two")),
                maxPage = 3,
                blockedWords = listOf("spoiler"),
            )

        assertEquals(listOf("one", "two"), secondPage.items.mapNotNull(Comment::id))
        assertEquals(setOf("one", "blocked", "two"), secondPage.seenKeys)
    }

    @Test
    fun failedPageCanBeRetried() {
        val firstRequest = beginReplyThreadRequest("root", ReplyThreadState(), reset = true)!!
        val firstPage =
            acceptReplyThreadPage(
                current = firstRequest.state,
                token = firstRequest.token,
                incoming = listOf(comment("one")),
                maxPage = 3,
                blockedWords = emptyList(),
            )
        val secondRequest = beginReplyThreadRequest("root", firstPage, reset = false)!!
        val failed = rejectReplyThreadPage(secondRequest.state, secondRequest.token, "offline")
        val retry = beginReplyThreadRequest("root", failed, reset = false)

        assertFalse(failed.loading)
        assertEquals("offline", failed.error)
        assertTrue(retry != null)
        assertEquals(2, retry.token.page)
        assertEquals(secondRequest.token.generation, retry.token.generation)
    }

    @Test
    fun collapseInvalidatesAnInFlightResponse() {
        val request = beginReplyThreadRequest("root", ReplyThreadState(), reset = true)!!
        val collapsed = collapseReplyThread(request.state)
        val lateResponse =
            acceptReplyThreadPage(
                current = collapsed,
                token = request.token,
                incoming = listOf(comment("late")),
                maxPage = 1,
                blockedWords = emptyList(),
            )

        assertFalse(collapsed.expanded)
        assertFalse(collapsed.loading)
        assertEquals(emptyList(), lateResponse.items)
        assertTrue(collapsed.generation > request.token.generation)
    }

    @Test
    fun nestedVoteUpdateOnlyChangesTheMatchingReply() {
        val roots = listOf(comment("root"))
        val threads =
            mapOf(
                "root" to
                    ReplyThreadState(
                        items = listOf(comment("reply-a"), comment("reply-b")),
                    ),
            )
        val updated =
            updateCommentCollections(roots, threads, "reply-b") { current ->
                current.copy(score = 7, voteStatus = 1)
            }

        assertNull(updated.roots.single().score)
        assertNull(
            updated.threads
                .getValue("root")
                .items
                .first()
                .score,
        )
        assertEquals(
            7,
            updated.threads
                .getValue("root")
                .items
                .last()
                .score,
        )
    }

    @Test
    fun sendRefreshKeepsNestedReplyAttachedToItsRoot() {
        val root = comment("root")
        val nested = comment("nested")

        assertNull(replyThreadRootAfterSend(null))
        assertEquals(
            "root",
            replyThreadRootAfterSend(CommentReplyTarget(comment = root, rootId = "root")),
        )
        assertEquals(
            "root",
            replyThreadRootAfterSend(CommentReplyTarget(comment = nested, rootId = "root")),
        )
    }

    private fun comment(
        id: String,
        content: String = id,
    ): Comment = Comment(userName = id, content = content, id = id)
}
