package com.simohypers.limusic.listentogether

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ServerClockTest {
    @Test
    fun extrapolatesFromTheAssumedServerTime() {
        var elapsedRealtime = 1_000L
        val clock = ServerClock { elapsedRealtime }

        assertNull(clock.now())
        assertEquals(500L, clock.positionAt(500L, 10_000L, isPlaying = true))

        clock.assumeServerTime(10_065L)
        assertEquals(10_065L, clock.now())
        assertEquals(565L, clock.positionAt(500L, 10_000L, isPlaying = true))

        elapsedRealtime += 100L
        assertEquals(10_165L, clock.now())
        assertEquals(665L, clock.positionAt(500L, 10_000L, isPlaying = true))
        assertEquals(500L, clock.positionAt(500L, 10_000L, isPlaying = false))
        // A time in the future never rewinds the position.
        assertEquals(500L, clock.positionAt(500L, 20_000L, isPlaying = true))
    }

    @Test
    fun aClockSetWrongGivesWayToTheServers() {
        var elapsedRealtime = 1_000L
        val clock = ServerClock { elapsedRealtime }
        fun reads(phoneIsAheadBy: Long): Long {
            clock.assumeServerTime(100_000L + phoneIsAheadBy)
            elapsedRealtime += 80L
            clock.heard(100_000L)
            return clock.positionAt(500L, 100_000L, isPlaying = true)
        }
        assertEquals(580L, reads(0), "a right clock keeps the time the message took")
        assertEquals(500L, reads(30_000))
        assertEquals(500L, reads(-30_000))
        elapsedRealtime += 2_000L
        assertEquals(2_500L, clock.positionAt(500L, 100_000L, isPlaying = true), "and it runs on from there")

        // A first one five seconds late sets the clock back until the next one; a later one doesn't.
        clock.assumeServerTime(100_000L)
        clock.heard(95_000L)
        clock.heard(100_000L)
        assertEquals(100_000L, clock.now())
        clock.heard(97_000L)
        assertEquals(100_000L, clock.now(), "slow messages leave it alone")
    }
}
