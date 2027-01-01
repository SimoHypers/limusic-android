package com.simohypers.limusic.domain.mediaservice

import com.simohypers.limusic.domain.mediaservice.Offtopic.Part
import com.simohypers.limusic.domain.utils.MusicVideoType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Desktop's `offtopic.rs` tests, minus its position ticks: the phone asks its player. */
class OfftopicTest {
    /** `v` starts playing, with [parts] known. */
    private fun heard(vararg parts: Part) =
        Offtopic().apply {
            assertTrue(toAsk("v"))
            answered("v", parts.toList())
        }

    /** Plays from [from] to [to] in a track of [secs], four looks a second. Every jump made, as (from, to). */
    private fun Offtopic.play(
        from: Double,
        to: Double,
        secs: Double = 240.0,
    ): List<Pair<Double, Double>> {
        val jumps = mutableListOf<Pair<Double, Double>>()
        var pos = from
        while (pos < to) {
            val at = skip("v", pos, secs)
            if (at != null) {
                jumps += pos to at
                // What the player says of the jump, as of any other.
                wentTo(at)
            }
            pos = at ?: (pos + 0.25)
        }
        return jumps
    }

    @Test
    fun aPartIsSkippedOnceWhereverItIs() {
        val o = heard(Part(0.0, 12.0), Part(100.0, 130.0), Part(200.0, 239.8))
        // The end part leaves the track its own end.
        assertEquals(listOf(0.0 to 12.0, 100.0 to 130.0, 200.0 to 239.5), o.play(0.0, 239.9))
        assertEquals(81.5, o.skipped)
        // Back in front of one by hand: once is once.
        o.wentTo(95.0)
        assertEquals(emptyList(), o.play(95.0, 140.0))
    }

    @Test
    fun goingIntoAPartByHandPlaysIt() {
        val o = heard(Part(0.0, 12.0), Part(100.0, 130.0))
        o.wentTo(110.0)
        assertEquals(emptyList(), o.play(110.0, 140.0))
        // Previous rewinds to 0, and the intro it lands in plays too: a second press goes back.
        o.wentTo(0.0)
        assertEquals(emptyList(), o.play(0.0, 20.0))
        // Also when the answer comes after.
        val late = Offtopic()
        late.toAsk("v")
        late.wentTo(105.0)
        late.answered("v", listOf(Part(100.0, 130.0)))
        assertEquals(emptyList(), late.play(105.0, 140.0))
    }

    @Test
    fun aLateAnswerSkipsWhatIsLeftAndAFailedOneNothing() {
        val o = Offtopic()
        assertTrue(o.toAsk("v"))
        assertFalse(o.toAsk("v"), "one request is out")
        assertEquals(emptyList(), o.play(0.0, 3.0))
        o.answered("v", listOf(Part(0.0, 12.0)))
        assertEquals(listOf(3.0 to 12.0), o.play(3.0, 20.0))
        assertFalse(o.toAsk("v"), "known for the rest of the run")

        val failed = Offtopic()
        failed.toAsk("v")
        failed.answered("v", null)
        assertEquals(emptyList(), failed.play(0.0, 20.0))
        assertTrue(failed.toAsk("v"), "it may be asked again")
    }

    @Test
    fun everyPlaySkipsAgain() {
        val o = heard(Part(0.0, 12.0))
        assertEquals(1, o.play(0.0, 20.0).size)
        o.newPlay()
        assertEquals(0.0, o.skipped)
        assertEquals(1, o.play(0.0, 20.0).size)
        assertNull(o.skip("w", 5.0, 240.0), "another track has none")
    }

    @Test
    fun marksThatDoNotFitTheVideoAreLeftAlone() {
        // Marked on a longer cut.
        assertEquals(emptyList(), heard(Part(0.0, 12.0, of = 250.0)).play(0.0, 20.0))
        // One past the end of this cut is no music to count on.
        assertEquals(emptyList(), heard(Part(0.0, 220.0), Part(500.0, 600.0, of = 600.0)).play(0.0, 240.0))
        // Next to no music left: repeat-one would spin.
        assertEquals(emptyList(), heard(Part(0.0, 238.0)).play(0.0, 240.0))
        // Hardly anything left of it.
        assertEquals(emptyList(), heard(Part(0.0, 0.9)).play(0.0, 5.0))
    }

    @Test
    fun theLoopKnowsHowFarTheNextPartIs() {
        val o = heard(Part(0.0, 12.0), Part(100.0, 130.0))
        assertEquals(0.0, o.ahead("v", 0.0))
        o.skip("v", 0.0, 240.0)
        assertEquals(88.0, o.ahead("v", 12.0))
        assertEquals(0.0, o.ahead("v", 110.0))
        o.wentTo(110.0)
        assertNull(o.ahead("v", 110.0), "played by hand, so nothing to wake for")
        assertNull(o.ahead("w", 0.0))
    }

    @Test
    fun onlyAMusicVideoIsAskedAbout() {
        val asked = listOf("OMV", "UGC", "ATV", "PODCAST_EPISODE", "PRIVATELY_OWNED_TRACK").filter { MusicVideoType.isMusicVideo("MUSIC_VIDEO_TYPE_$it") }
        assertEquals(listOf("OMV", "UGC"), asked)
        assertFalse(MusicVideoType.isMusicVideo(null))
    }
}
