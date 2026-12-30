package com.simohypers.limusic.ui.component.lyrics

import com.simohypers.limusic.extension.WordTiming
import com.simohypers.limusic.extension.parseRichSyncWords
import com.simohypers.limusic.ui.screen.player.content.stripRichSyncTimestamps
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LyricMotionTest {
    @Test
    fun aStampWithNothingAfterItEndsTheWordBeforeIt() {
        val line = parseRichSyncWords("<00:01.000>Hello<00:01.400> <00:02.000>world", "1000", "3000")!!
        assertEquals(listOf("Hello", "world"), line.words.map { it.text })
        assertEquals(1_400L, line.endOf(0), "its own end, not the next word's start")
        assertEquals(3_000L, line.endOf(1), "the last word runs to the line's end")
        val old = parseRichSyncWords("<00:01.000>Hello <00:02.000>world", "1000", "0")!!
        assertEquals(2_000L, old.endOf(0), "a cached lyric without ends runs to the next word")
        assertEquals(2_000L + LAST_WORD_FALLBACK_MS, old.endOf(1))
    }

    private fun spreadTimes(text: String): List<Pair<Long, Long>>? {
        // Four letters held, a pause, four quick ones.
        val sung = parseRichSyncWords("<00:00.000>lama<00:04.000> <00:06.000>azul<00:06.400>", "0", "7000")!!
        return spread(text, sung)?.words?.map { it.startTimeMs to it.endTimeMs!! }
    }

    @Test
    fun aTranslationWaitsAndRunsWithTheSinger() {
        assertEquals(listOf(0L to 4000L, 6000L to 6400L), spreadTimes("blue lamp"), "the pause stays a pause")
        assertEquals(listOf(0L to 889L, 889L to 6044L, 6044L to 6400L), spreadTimes("a blue bird"))
        assertEquals(listOf(0L to 6400L), spreadTimes("lamp"), "one word lasts the line")
        assertNull(spreadTimes("  "))
    }

    @Test
    fun aChineseTranslationLightsLetterByLetterAndALatinOneWordByWord() {
        assertEquals(listOf("绿" to false, "灯，" to true, "在" to true, "OK" to false, "吗" to true), lightPieces("绿灯，在 OK吗"))
        assertEquals(listOf("it's" to false, "late," to false, "now" to false), lightPieces("it's  late, now"))
    }

    private fun runs(words: String) = parseRichSyncWords(words, "1000", "3000")!!.runs()

    private fun List<List<WordTiming>>.texts() = map { run -> run.joinToString("|") { it.text } }

    @Test
    fun aSplitWordIsOneRunOfTimedPieces() {
        val line = runs("<00:01.000>Psilo<00:01.400>cybin <00:02.000>now")
        assertEquals(listOf("Psilo|cybin", "now"), line.texts())
        assertEquals(listOf(1_000L to 1_400L, 1_400L to 2_000L), line[0].map { it.startTimeMs to it.endTimeMs })
        assertEquals(listOf(false, false), line.map { it.first().glued }, "a space before each word")
        assertEquals(listOf("Shu-", "uh-", "uh"), runs("<00:01.000>Shu-<00:01.200>uh-<00:01.400>uh").texts(), "a row can end at a hyphen")
        assertEquals(listOf("보|고", "싶다"), runs("<00:01.000>보<00:01.200>고 <00:01.400>싶다").texts(), "Korean breaks at its spaces")
        assertEquals(listOf("حبيبي"), runs("<00:01.000>حب<00:01.200>يبي").texts(), "a joined script keeps its shaping")
        assertEquals(listOf("Hello", "world"), runs("<00:01.000>Hello<00:01.400> <00:02.000>world").texts(), "an end stamp is no glue")
    }

    @Test
    fun aLineWithoutSpacesBreaksBetweenItsLetters() {
        val timed = runs("<00:01.000>夢<00:01.200>の<00:01.400>中")
        assertEquals(listOf("夢", "の", "中"), timed.texts())
        assertEquals(listOf(true, true), timed.drop(1).map { it.first().glued }, "no space between them")
        // Timed as one piece: the letters share its time out, and no row starts with a comma.
        val whole = runs("<00:01.000>夢の、中<00:02.000>")
        assertEquals(listOf("夢", "の、", "中"), whole.texts())
        assertEquals(listOf(1_000L, 1_250L, 1_750L), whole.map { it.single().startTimeMs })
        assertEquals(2_000L, whole.last().single().endTimeMs)
        assertEquals(listOf("oh", "my", "love"), runs("<00:01.000>oh my love").texts(), "a phrase timed as one")
    }

    @Test
    fun rowsWrapLikeText() {
        // Ten wide, a gap of two: "aaaa bbbb" fills a row, and the space the row ends at is dropped.
        assertEquals(listOf(0, 6, 0) to listOf(0, 0, 1), wrapRows(listOf(4, 4, 4), listOf(false, true, true), 2, 10))
        assertEquals(listOf(0, 4, 8, 0) to listOf(0, 0, 0, 1), wrapRows(listOf(4, 4, 2, 1), listOf(false, false, false, false), 2, 10))
        assertEquals(listOf(0, 0) to listOf(0, 1), wrapRows(listOf(20, 4), listOf(false, true), 2, 10), "too wide gets a row to itself")
    }

    @Test
    fun plainTextKeepsASplitWordWhole() {
        assertEquals("Psilocybin now", "<00:01.000>Psilo<00:01.400>cybin<00:01.900> <00:02.000>now".stripRichSyncTimestamps())
        assertEquals("Và em nói", "<00:16.62> Và <00:16.64> em <00:16.68> nói".stripRichSyncTimestamps())
    }

    @Test
    fun onlyALongWordInALatinScriptIsHeld() {
        val held = assertNotNull(heldLetters("love", 1_000, 2_200))
        assertEquals(listOf("l", "o", "v", "e"), held.map { it.text })
        assertEquals(listOf(1_000L, 1_300L, 1_600L, 1_900L), held.map { it.startMs })
        assertEquals(2_200L, held.last().endMs)
        assertNull(heldLetters("love", 1_000, 1_900), "under a second")
        assertNull(heldLetters("a", 1_000, 3_000), "one letter")
        assertNull(heldLetters("supercalifragilistic", 1_000, 5_000), "more than twelve")
        assertNull(heldLetters("حب", 1_000, 3_000), "a joined script lights whole")
        assertNotNull(heldLetters("любовь", 1_000, 3_000))
        assertEquals(listOf("e\u0301", "t", "e\u0301"), heldLetters("été", 0, 1_500)!!.map { it.text }, "a mark stays with its letter")
    }

    @Test
    fun linesAheadOfTheMotionArriveFirst() {
        assertTrue(scrollMs(-1, ahead = true) < scrollMs(0, ahead = false))
        assertTrue(scrollMs(0, ahead = false) < scrollMs(1, ahead = false))
        assertTrue(scrollMs(1, ahead = false) < scrollMs(4, ahead = false))
        assertEquals(scrollMs(6, ahead = true), scrollMs(9, ahead = true), "ahead lines stop spreading after six")
        assertEquals(0f, progress(1_000, 2_000, 900))
        assertEquals(0.5f, progress(1_000, 2_000, 1_500))
        assertEquals(1f, progress(1_000, 1_000, 1_000))
    }

    @Test
    fun aQuickerRowStaysAheadOfASlowerOne() {
        // The page scrolls on the quickest row's spring and every other row draws itself back by
        // the difference, which only works if no row ever gets ahead of the quickest.
        for (t in 0..1_200 step 20) {
            assertTrue(springStep(t.toFloat(), 770f) >= springStep(t.toFloat(), 1_000f), "at $t ms")
        }
        assertEquals(0f, springStep(0f, 800f))
        assertEquals(1f, springStep(800f, 800f))
        assertTrue(springStep(400f, 800f) in 0.8f..0.9f, "most of the way by half time")
    }
}
