package com.simohypers.limusic.extension

import com.simohypers.limusic.domain.data.model.metadata.Line
import com.simohypers.limusic.extension.LyricSide.FAR
import com.simohypers.limusic.extension.LyricSide.MIDDLE
import com.simohypers.limusic.extension.LyricSide.NEAR
import kotlin.test.Test
import kotlin.test.assertEquals

class LyricSidesTest {
    private fun line(
        agent: String?,
        words: String = "la la",
    ) = Line(endTimeMs = "0", startTimeMs = "0", words = words, agent = agent)

    private fun sides(vararg agents: String?) = lyricSides(agents.map { line(it) })

    @Test
    fun theSecondSingerSitsFar() {
        // By number, not by who sings first: v2 opening the song is still the far side.
        assertEquals(listOf(FAR, NEAR, NEAR, FAR), sides("v2", "v1", null, "v2"))
        // A third singer comes back to the near side.
        assertEquals(listOf(NEAR, FAR, NEAR), sides("v1", "v2", "v3"))
    }

    @Test
    fun whatEveryoneSingsIsInTheMiddle() {
        assertEquals(listOf(NEAR, FAR, MIDDLE), sides("v2", "v5", "v1000"))
        // One singer and a chorus is enough, the singer named or not.
        assertEquals(listOf(NEAR, MIDDLE), sides("v1", "v1000"))
        assertEquals(listOf(NEAR, MIDDLE), sides(null, "v1000"))
    }

    @Test
    fun oneSideAloneMovesNothing() {
        assertEquals(emptyList(), sides("v1", "v1", null))
        assertEquals(emptyList(), sides(null, null))
        assertEquals(emptyList(), sides("v1", "x2", "v12345"))
        // Everyone all the way through, with a break in it.
        assertEquals(emptyList(), lyricSides(listOf(line("v1000"), line(null, "♪"), line(null, ""), line("v1000"))))
    }
}
