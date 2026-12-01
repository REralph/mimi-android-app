package com.example.a2

import com.example.a2.link.LINK_CONNECTED_WINDOW_MILLIS
import com.example.a2.link.linkConnected
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Whether the jelly phone on the Calendar's top row says the phone is connected to the PC: the link must be running and the PC heard from in the last two minutes. */
class LinkStatusTest {
    private val now = 10_000_000L

    @Test fun connectedWhileTheLinkRunsAndThePcAskedRecently() {
        assertTrue(linkConnected(running = true, lastSyncMillis = now - 5_000, nowMillis = now))
        assertTrue(linkConnected(true, now, now), "just this moment")
    }

    @Test fun theWindowIsTwoMinutesAndItsEdgeCounts() {
        assertTrue(linkConnected(true, now - LINK_CONNECTED_WINDOW_MILLIS, now), "exactly two minutes ago still counts")
        assertFalse(linkConnected(true, now - LINK_CONNECTED_WINDOW_MILLIS - 1, now), "a moment longer and it doesn't")
    }

    @Test fun notConnectedWhenTheLinkIsNotRunningOrThePcHasNeverAsked() {
        assertFalse(linkConnected(running = false, lastSyncMillis = now - 1_000, nowMillis = now), "the link is off")
        assertFalse(linkConnected(running = true, lastSyncMillis = null, nowMillis = now), "the PC hasn't asked yet")
    }

    @Test fun aMomentInTheFutureIsNotConnected() {
        assertFalse(linkConnected(true, now + 1, now), "the clock was set back: nothing to trust")
    }

    @Test fun aCustomWindowIsUsed() {
        assertTrue(linkConnected(true, now - 9_000, now, windowMillis = 10_000))
        assertFalse(linkConnected(true, now - 11_000, now, windowMillis = 10_000))
    }
}
