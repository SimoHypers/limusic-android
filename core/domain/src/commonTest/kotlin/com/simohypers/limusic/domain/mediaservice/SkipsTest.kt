package com.simohypers.limusic.domain.mediaservice

import com.simohypers.limusic.domain.mediaservice.Skips.Part
import com.simohypers.limusic.domain.utils.MusicVideoType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Desktop's `sponsorblock.rs` tests, minus its position ticks: the phone asks its player. */
class SkipsTest {
    /** Every switch on. */
    private fun all() = Skips().apply { kinds = SkipKind.entries.toSet() }

    /** `v` starts playing, with [parts] known. */
    private fun heard(
        vararg parts: Part,
        episode: Boolean = false,
    ) = all().apply {
        assertTrue(toAsk("v", episode))
        answered("v", parts.toList())
    }

    /** Plays from [from] to [to] in a track of [secs], four looks a second. Every jump made, as (from, to). */
    private fun Skips.play(
        from: Double,
        to: Double,
        secs: Double = 240.0,
    ): List<Pair<Double, Double>> {
        val jumps = mutableListOf<Pair<Double, Double>>()
        var pos = from
        while (pos < to) {
            val at = skip("v", pos, secs)?.to
            if (at != null) {
                jumps += pos to at
                // What the player says of the jump, as of any other.
                wentTo("v", pos, at)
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
        o.wentTo("v", 140.0, 95.0)
        assertEquals(emptyList(), o.play(95.0, 140.0))
    }

    @Test
    fun goingIntoAPartByHandPlaysIt() {
        val o = heard(Part(0.0, 12.0), Part(100.0, 130.0))
        o.wentTo("v", 20.0, 110.0)
        assertEquals(emptyList(), o.play(110.0, 140.0))
        // Previous rewinds to 0, and the intro it lands in plays too: a second press goes back.
        o.wentTo("v", 20.0, 0.0)
        assertEquals(emptyList(), o.play(0.0, 20.0))
        // Also when the answer comes after.
        val late = all()
        late.toAsk("v", false)
        late.wentTo("v", 0.0, 105.0)
        late.answered("v", listOf(Part(100.0, 130.0)))
        assertEquals(emptyList(), late.play(105.0, 140.0))
    }

    @Test
    fun aLateAnswerSkipsWhatIsLeftAndAFailedOneNothing() {
        val o = all()
        assertTrue(o.toAsk("v", false))
        assertFalse(o.toAsk("v", false), "one request is out")
        assertEquals(emptyList(), o.play(0.0, 3.0))
        o.answered("v", listOf(Part(0.0, 12.0)))
        assertEquals(listOf(3.0 to 12.0), o.play(3.0, 20.0))
        assertFalse(o.toAsk("v", false), "known for the rest of the run")

        val failed = all()
        failed.toAsk("v", false)
        failed.answered("v", null)
        assertEquals(emptyList(), failed.play(0.0, 20.0))
        assertTrue(failed.toAsk("v", false), "it may be asked again")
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
        o.wentTo("v", 20.0, 110.0)
        assertNull(o.ahead("v", 110.0), "played by hand, so nothing to wake for")
        assertNull(o.ahead("w", 0.0))
    }

    @Test
    fun aSwitchCountsAtOnceForItsKindAlone() {
        val s = Skips().apply { kinds = setOf(SkipKind.SPONSOR) }
        s.toAsk("v", true)
        s.answered("v", listOf(Part(0.0, 10.0, kind = SkipKind.SPONSOR), Part(5.0, 20.0, kind = SkipKind.PROMO), Part(100.0, 110.0, kind = SkipKind.INTRO)))

        fun spans() = s.shown("v", 240.0).map { it.start to it.end }
        assertEquals(listOf(0.0 to 10.0), spans())
        assertEquals(listOf(0.0 to 10.0), s.play(0.0, 8.0))
        // All on, in the same play: what was skipped stays so, and the two that touch are one, by the longest.
        s.kinds = SkipKind.entries.toSet()
        assertEquals(listOf(0.0 to 20.0, 100.0 to 110.0), spans())
        assertEquals(SkipKind.PROMO, s.shown("v", 240.0).first().kind)
        assertEquals(listOf(100.0 to 110.0), s.play(95.0, 120.0))
    }

    @Test
    fun aSkipForwardInAnEpisodeGoesOnPastAPart() {
        fun from(
            at: Double,
            to: Double,
            episode: Boolean = true,
        ) = heard(Part(100.0, 130.0, kind = SkipKind.SPONSOR), episode = episode).run {
            wentTo("v", at, to)
            play(to, 140.0)
        }
        assertEquals(listOf(110.0 to 130.0), from(80.0, 110.0))
        assertEquals(emptyList(), from(140.0, 125.0), "back into it, to hear it")
        assertEquals(emptyList(), from(10.0, 110.0), "from afar it was picked")
        assertEquals(emptyList(), from(80.0, 110.0, episode = false), "in a music video always")
    }

    @Test
    fun aSeekBarShowsOnlyWhatWillBeSkipped() {
        val s = heard(Part(0.0, 0.5), Part(50.0, 60.0, of = 300.0), Part(100.0, 130.0), Part(200.0, 260.0))
        assertEquals(listOf(Part(100.0, 130.0), Part(200.0, 260.0)), s.shown("v", 240.0))
        assertEquals(emptyList(), s.shown("w", 240.0))
        assertEquals(emptyList(), heard(Part(0.0, 220.0)).shown("v", 240.0))
    }

    @Test
    fun onePartLendsItsEndToNoneFromAnotherCut() {
        val s = heard(Part(0.0, 10.0, of = 240.0), Part(8.0, 50.0, of = 300.0))
        assertEquals(listOf(0.0 to 10.0), s.play(0.0, 60.0))
    }

    @Test
    fun onlyASkipWorthAWordIsToldOf() {
        assertTrue(Skips.Skipped("v", SkipKind.SPONSOR, 10.0, 15.0).told)
        assertFalse(Skips.Skipped("v", SkipKind.SPONSOR, 10.0, 14.9).told)
    }

    @Test
    fun eachKindIsLookedForWhereItFits() {
        assertEquals(listOf(SkipKind.OFFTOPIC, SkipKind.SPONSOR, SkipKind.PROMO), SkipKind.entries.filter { it.fits(episode = false) })
        assertEquals(listOf(SkipKind.SPONSOR, SkipKind.PROMO, SkipKind.INTRO), SkipKind.entries.filter { it.fits(episode = true) })
        val types = listOf("OMV", "UGC", "ATV", "PODCAST_EPISODE", "PRIVATELY_OWNED_TRACK").map { "MUSIC_VIDEO_TYPE_$it" }
        assertEquals(types.take(2), types.filter(MusicVideoType::isMusicVideo))
        assertEquals(listOf(types[3]), types.filter(MusicVideoType::isPodcast))
        assertFalse(MusicVideoType.isMusicVideo(null) || MusicVideoType.isPodcast(null))
    }
}
