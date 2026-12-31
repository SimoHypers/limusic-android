package com.simohypers.limusic.ui.component

import com.simohypers.limusic.domain.data.model.metadata.Line
import kotlin.test.Test
import kotlin.test.assertEquals

class SungLinesTest {
    private fun line(
        start: Long,
        words: String,
        background: String? = null,
    ) = Line(startTimeMs = "$start", endTimeMs = "0", words = words, background = background)

    @Test
    fun twoSingersLinesStayLitEachUntilItsLastWord() {
        val lines =
            listOf(
                line(1_000, "<00:01.000>one<00:01.500> <00:04.000>two<00:06.000>"),
                line(5_000, "<00:05.000>three<00:05.500>"),
                line(7_000, "<00:07.000>four<00:07.500>", background = "<00:08.000>five<00:09.500>"),
                line(9_000, "<00:09.000>six<00:09.300>"),
            )
        val until = sungUntil(lines, "RICH_SYNCED")
        assertEquals(listOf(6_000L, 5_500L, 9_500L, 9_300L), until)
        assertEquals(emptyList(), sungAt(until, -1, 500))
        assertEquals(listOf(0, 1), sungAt(until, 1, 5_600), "the first singer still sings")
        assertEquals(listOf(1), sungAt(until, 1, 6_000), "the last to start is lit until the next one")
        assertEquals(listOf(2, 3), sungAt(until, 3, 9_400), "background vocals run over the next line")
        assertEquals(listOf(3), sungAt(until, 3, 60_000))
    }

    @Test
    fun aLineTimedAsAWholeEndsAtTheNext() {
        val lines = listOf(line(1_000, "one"), line(2_000, "two"))
        assertEquals(listOf(1), sungAt(sungUntil(lines, "LINE_SYNCED"), 1, 2_100))
    }
}
