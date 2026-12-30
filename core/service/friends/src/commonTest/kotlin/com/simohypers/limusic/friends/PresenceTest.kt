package com.simohypers.limusic.friends

import kotlin.test.Test
import kotlin.test.assertEquals

private val nothing = emptyList<String>()

/** A presence with a clock of its own; each step says what went out as a short word. */
private class Phone {
    val p = Presence()
    var now = 1_000_000L

    init {
        p.open(true)
        p.playing(true, now)
    }

    /** Lets [secs] pass, waking up exactly when the presence asks to be woken. */
    fun wait(secs: Int): List<String> {
        val end = now + secs * 1000L
        val out = mutableListOf<String>()
        while (true) {
            val (say, wait) = p.step(now)
            when (say) {
                is ClientMessage.Song -> out += say.track.id
                is ClientMessage.Stopped -> out += if (say.forget) "forget" else "stop"
                is ClientMessage.Idle -> out += if (say.on) "idle" else "back"
                null -> now = wait?.let { now + it }?.takeIf { it <= end } ?: break
                else -> error("$say")
            }
        }
        now = end
        return out
    }

    fun song(id: String?) = p.song(id?.let { FriendTrack(it, "T", "A") }, now)

    fun playing(on: Boolean) = p.playing(on, now)
}

class PresenceTest {
    @Test
    fun heldBackNothingNewGoesOut() {
        val d = Phone()
        d.song("a")
        assertEquals(listOf("a"), d.wait(20))
        d.p.hold(true)
        d.p.hold(false)
        assertEquals(nothing, d.wait(30))
        d.p.hold(true)
        d.song("b")
        assertEquals(listOf("stop"), d.wait(300))
        d.p.hold(false)
        assertEquals(listOf("b"), d.wait(1))
    }

    @Test
    fun aSongCountsAfterThreeSecondsHeard() {
        val d = Phone()
        d.song("a")
        assertEquals(nothing, d.wait(2))
        assertEquals(listOf("a"), d.wait(1))
        // The same one again (repeat) says nothing.
        d.song("a")
        assertEquals(nothing, d.wait(300))
        // Skipping through songs: what friends see stays, but not for ever.
        repeat(29) {
            d.song("b")
            assertEquals(nothing, d.wait(1))
            d.song("c")
            assertEquals(nothing, d.wait(1))
        }
        d.song("d")
        assertEquals(listOf("stop"), d.wait(2))
        assertEquals(listOf("d"), d.wait(1))
    }

    @Test
    fun pausedSecondsDoNotCountAndALongPauseEndsIt() {
        val d = Phone()
        d.song("a")
        d.wait(1)
        d.playing(false)
        assertEquals(nothing, d.wait(590))
        d.playing(true)
        assertEquals(nothing, d.wait(1))
        assertEquals(listOf("a"), d.wait(1))
        d.playing(false)
        assertEquals(nothing, d.wait(59))
        d.playing(true)
        assertEquals(nothing, d.wait(59), "back in time, and the minute starts over")
        d.playing(false)
        assertEquals(listOf("stop"), d.wait(60))
        d.playing(true)
        assertEquals(listOf("a"), d.wait(0), "it was heard already")
    }

    @Test
    fun idleIsTenMinutesWithoutMusicOrATouch() {
        val d = Phone()
        d.song("a")
        assertEquals(listOf("a"), d.wait(3000))
        d.playing(false)
        assertEquals(listOf("stop"), d.wait(599))
        d.p.used(d.now)
        assertEquals(nothing, d.wait(599))
        assertEquals(listOf("idle"), d.wait(1))
        assertEquals(nothing, d.wait(3000))
        d.p.connected()
        assertEquals(nothing, d.wait(5), "the new socket's first message said so")
        d.p.used(d.now)
        assertEquals(listOf("back"), d.wait(5))
        assertEquals(listOf("idle"), d.wait(600))
        d.playing(true)
        assertEquals(listOf("back", "a"), d.wait(5))
    }

    @Test
    fun whatFriendsNeverHearAbout() {
        val d = Phone()
        d.song("a")
        d.wait(20)
        // A song on the phone: friends see that the last one ended and nothing about this one.
        d.song(null)
        assertEquals(listOf("stop"), d.wait(300))

        d.song("e")
        assertEquals(listOf("e"), d.wait(30))
        // Sharing off, invisible or the last friend gone, and back again: the song on is told once more.
        d.p.open(false)
        assertEquals(listOf("forget"), d.wait(300))
        d.song("f")
        assertEquals(nothing, d.wait(300))
        d.p.open(true)
        assertEquals(listOf("f"), d.wait(1))

        // Invisible looks like leaving: the last song stays, until sharing goes off too.
        d.p.open(false, keep = true)
        assertEquals(listOf("stop"), d.wait(300))
        d.p.open(false, keep = true)
        assertEquals(nothing, d.wait(300))
        d.p.open(false)
        assertEquals(listOf("forget"), d.wait(300))
        d.p.open(false)
        assertEquals(nothing, d.wait(300))

        // Off, on and invisible in one go, before anything was sent: the last song still goes.
        d.p.open(true)
        d.p.open(false)
        d.p.open(true)
        d.p.open(false, keep = true)
        assertEquals(listOf("forget"), d.wait(300))
    }

    @Test
    fun aNewSocketHearsTheSongAgain() {
        val d = Phone()
        d.song("a")
        assertEquals(listOf("a"), d.wait(20))
        d.p.connected()
        assertEquals(listOf("a"), d.wait(0))
        // Sharing went off while there was no socket: the first thing the next one hears.
        d.p.open(false)
        d.p.connected()
        assertEquals(listOf("forget"), d.wait(300))
    }

    @Test
    fun everyoneDoesNotComeBackAtOnce() {
        assertEquals(0, pauseBefore(0, 0.0))
        assertEquals(20_000, pauseBefore(0, 1.0))
        assertEquals(2_000, pauseBefore(1, 0.5))
        assertEquals(4_000, pauseBefore(3, 0.0))
        assertEquals(300_000, pauseBefore(40, 0.5))
        assertEquals(450_000, pauseBefore(40, 1.0))
    }
}
