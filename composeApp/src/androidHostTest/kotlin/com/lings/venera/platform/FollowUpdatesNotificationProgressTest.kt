package com.lings.venera.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class FollowUpdatesNotificationProgressTest {
    @Test
    fun unknownAndEmptyTotalsAreIndeterminate() {
        assertEquals(FollowUpdatesNotificationProgress(0, true), followUpdatesNotificationProgress(null, null))
        assertEquals(FollowUpdatesNotificationProgress(0, true), followUpdatesNotificationProgress(0, 0))
    }

    @Test
    fun progressIsClampedAndScaledWithoutIntegerOverflow() {
        assertEquals(FollowUpdatesNotificationProgress(50, false), followUpdatesNotificationProgress(1, 2))
        assertEquals(FollowUpdatesNotificationProgress(0, false), followUpdatesNotificationProgress(-1, 2))
        assertEquals(FollowUpdatesNotificationProgress(100, false), followUpdatesNotificationProgress(3, 2))
        assertEquals(
            FollowUpdatesNotificationProgress(100, false),
            followUpdatesNotificationProgress(Int.MAX_VALUE, Int.MAX_VALUE),
        )
    }
}
