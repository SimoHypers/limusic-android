package com.simohypers.limusic.listentogether

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ServerClockTest {
    private var now = 0L
    private val clock = ServerClock { now }

    private fun ping(
        sent: Long,
        back: Long,
        stamp: Long,
    ) {
        now = sent
        clock.asked()
        now = back
        clock.answered(stamp)
    }

    @Test
    fun theRoomIsWhereTheServerSaysWhateverTheWayThereTook() {
        assertNull(clock.place())
        assertNull(clock.now())
        assertEquals(500L, clock.positionAt(500L, 10_000L, isPlaying = true), "no server time yet")
        ping(sent = 0, back = 80, stamp = 0)
        assertEquals(40L, clock.oneWay())

        // The server's clock reads 1,000,000 at our 0. Stamped at 100, here 40 ms later.
        now = 140
        clock.sentAt(1_000_100)
        clock.heard(5_000, 1_000_100, playing = true)
        assertEquals(RoomPlace(5_040, true), clock.place())
        assertEquals(5_040, clock.positionAt(5_000, 1_000_100, isPlaying = true))
        assertEquals(5_000, clock.positionAt(5_000, 1_000_100, isPlaying = false))
        // A second on, and a message held up for 700 ms changes nothing.
        now = 1_840
        clock.sentAt(1_001_100)
        clock.heard(6_000, 1_001_100, playing = true)
        assertEquals(6_740L, clock.place()?.position)
        // One without a stamp is from just now.
        now = 2_000
        clock.heard(30_000, 0, playing = true)
        assertEquals(30_040L, clock.place()?.position)
        // Paused stands still.
        now = 3_000
        clock.heard(31_000, 0, playing = false)
        now = 9_000
        assertEquals(RoomPlace(31_000, false), clock.place())
        assertEquals(1_009_040, clock.arrival())
        clock.newRoom()
        assertNull(clock.place())
    }

    @Test
    fun pingsThatSayTheServersTimeNeedNoOtherMessage() {
        clock.said(1_000, playing = true)
        ping(sent = 0, back = 900, stamp = 1_000_850)
        ping(sent = 1_000, back = 1_040, stamp = 1_001_020)
        now = 2_000
        assertEquals(1_002_020, clock.arrival(), "the slow one is passed over")
        assertEquals(RoomPlace(3_000, true), clock.place(), "what was said before stands")
        clock.heard(50_000, 1_001_500, playing = true)
        assertEquals(50_500L, clock.place()?.position)
        // Another server after a new connection: its first word counts, though it is behind.
        clock.reconnected()
        clock.sentAt(500_000)
        assertEquals(500_000L, clock.now())
    }
}
