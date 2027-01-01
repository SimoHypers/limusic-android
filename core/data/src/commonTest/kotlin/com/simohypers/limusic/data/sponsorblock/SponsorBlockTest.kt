package com.simohypers.limusic.data.sponsorblock

import com.simohypers.limusic.domain.mediaservice.SkipKind
import com.simohypers.limusic.domain.mediaservice.Skips.Part
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class SponsorBlockTest {
    private val video = "sOnqjkJTMaA"

    /** A real answer (30 December 2026), shortened. SponsorBlock data, CC BY-NC-SA 4.0, https://sponsor.ajay.app. */
    private val answer =
        """[
        {"videoID":"QmYNc7phpbM","segments":[{"category":"music_offtopic","actionType":"skip","segment":[3286.65,3342],
         "UUID":"b2ba132a","videoDuration":7367.441,"locked":0,"votes":0,"description":""}]},
        {"videoID":"sOnqjkJTMaA","segments":[
         {"category":"music_offtopic","actionType":"skip","segment":[481.784,508.178],"UUID":"4db7a941","videoDuration":821.901,"locked":1,"votes":9,"description":""},
         {"category":"music_offtopic","actionType":"skip","segment":[0,253.179],"UUID":"32f20fa2","videoDuration":821.901,"locked":1,"votes":11,"description":""}]}
        ]"""

    private fun segment(
        from: Double,
        to: Double,
        category: String = "music_offtopic",
        action: String = "skip",
        of: Double = 0.0,
    ) = """{"segment":[$from,$to],"category":"$category","actionType":"$action","videoDuration":$of}"""

    private fun parse(vararg segments: String) = SponsorBlock.parse("""[{"videoID":"v","segments":[${segments.joinToString(",")}]}]""", "v")

    @Test
    fun onlyAShortPrefixOfTheHashIsSent() = assertEquals("6db9a", SponsorBlock.prefix(video))

    @Test
    fun anAnswerIsReadForOurVideoAlone() {
        assertEquals(listOf(Part(0.0, 253.179, 821.901), Part(481.784, 508.178, 821.901)), SponsorBlock.parse(answer, video))
        assertEquals(emptyList(), SponsorBlock.parse(answer, "another"))
        assertEquals(emptyList(), SponsorBlock.parse("[]", video))
        assertFails { SponsorBlock.parse("<html>", video) }
    }

    @Test
    fun whatIsNotToSkipIsDroppedAndTheRestIsInOrder() {
        val parts =
            parse(
                segment(50.0, 60.0),
                segment(8.5, 12.0, category = "sponsor"),
                segment(0.0, 8.0, category = "intro"),
                segment(70.0, 75.0, category = "interaction"),
                segment(20.0, 30.0, category = "filler"),
                segment(31.0, 40.0, category = "sponsor", action = "mute"),
                segment(0.0, 0.0, action = "full"),
                segment(45.0, 44.0),
            )
        val kinds = listOf(SkipKind.INTRO, SkipKind.SPONSOR, SkipKind.OFFTOPIC, SkipKind.PROMO)
        assertEquals(kinds, parts.map { it.kind })
        assertEquals(listOf(0.0, 8.5, 50.0, 70.0), parts.map { it.start })
    }
}
