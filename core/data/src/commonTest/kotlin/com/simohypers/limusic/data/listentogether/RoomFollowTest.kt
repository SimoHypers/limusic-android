package com.simohypers.limusic.data.listentogether

import com.simohypers.limusic.data.listentogether.RoomFollow.Move
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The same players and rooms as desktop's `follow.rs` tests. */
class RoomFollowTest {
    /** A player that takes a while over everything, as a real one does. */
    private class Sim(
        var pos: Double,
        /** Silent until here, ms from the start. */
        var silentTo: Double,
        val load: Double,
        val seek: Double,
    ) {
        /** The audio it has, coming in at four times the speed it plays. */
        var ready = pos
    }

    /** Against a room that plays from [room]: how far off it is every quarter second, and how often it jumped. */
    private fun run(
        follow: RoomFollow,
        s: Sim,
        room: Double,
        secs: Int,
    ): Pair<List<Double>, Int> {
        val offs = mutableListOf<Double>()
        var jumps = 0
        for (i in 0 until secs * 4) {
            val t = i * 250.0
            val target = room + t
            follow.tick(i * 250L, s.pos.toLong(), s.ready.toLong(), target.toLong())?.let { to ->
                jumps++
                // Past what it has, it opens the song again there.
                val past = to > s.ready
                s.silentTo = t + if (past) s.load else s.seek
                if (past) s.ready = to.toDouble()
                s.pos = to.toDouble()
            }
            offs += target - s.pos
            val heard = (t + 250 - s.silentTo).coerceIn(0.0, 250.0)
            s.pos += heard * follow.rate
            s.ready += heard * 4
        }
        return offs to jumps
    }

    @Test
    fun aJoinerIsInStepWithinSecondsAndStays() {
        for ((load, seek) in listOf(300.0 to 100.0, 2400.0 to 350.0, 60.0 to 20.0)) {
            val follow = RoomFollow()
            val (offs, jumps) = run(follow, Sim(follow.aim(Move.LOAD, 60_000).toDouble(), load, load, seek), 60_000.0, 40)
            assertTrue(jumps <= 2, "$jumps jumps, load $load")
            assertTrue(offs.drop(24).all { abs(it) < RoomFollow.JUMP }, "in step after 6 s: $offs")
            assertTrue(offs.drop(48).all { abs(it) <= RoomFollow.NUDGE }, "and exactly so: $offs")
            assertEquals(1.0, follow.rate, "at the song's own speed")

            // It knows its player by now: the next song starts in step.
            val (next, again) = run(follow, Sim(follow.aim(Move.LOAD, 0).toDouble(), load, load, seek), 0.0, 10)
            assertEquals(0, again, "load $load")
            assertTrue(next.drop(20).all { abs(it) <= RoomFollow.NUDGE }, "$next")
        }
    }

    @Test
    fun aConnectionThatCannotKeepUpIsNotSkippedAllTheTime() {
        val follow = RoomFollow()
        var jumps = 0
        var target = 0.0
        var pos = 0.0
        for (i in 0 until 1200) {
            follow.tick(i * 250L, pos.toLong(), Long.MAX_VALUE, target.toLong())?.let {
                jumps++
                pos = it.toDouble()
            }
            // It loses a second in every five.
            if (i % 20 < 16) pos += 250 * follow.rate
            target += 250
        }
        assertTrue(jumps in 5..12, "$jumps jumps in five minutes")
    }

    @Test
    fun aPhoneThatIsVagueAboutWhatIsHeardDoesNotSkipAllTheTime() {
        val follow = RoomFollow()
        var jumps = 0
        var target = 0.0
        var pos = 0.0
        for (i in 0 until 1200) {
            // What it says runs slow for a second and a half, then catches up at once.
            val said = pos + 100 - i % 6 * 25
            follow.tick(i * 250L, said.toLong(), Long.MAX_VALUE, target.toLong())?.let {
                jumps++
                pos = it - 100.0
            }
            pos += 250 * follow.rate
            target += 250
        }
        assertTrue(jumps <= 9, "$jumps jumps in five minutes")
    }

    @Test
    fun aPlayerThatWaitsForDataIsLeftAlone() {
        val follow = RoomFollow()
        for (i in 0L until 40L) assertNull(follow.tick(i * 250, 5_000, 9_500, 9_000))
    }
}
