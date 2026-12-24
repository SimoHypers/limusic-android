package com.simohypers.limusic.domain.utils

import com.simohypers.limusic.domain.data.model.browse.album.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SuggestionShelfTest {
    private fun track(id: Int) =
        Track(
            album = null,
            artists = null,
            duration = null,
            durationSeconds = null,
            isAvailable = true,
            isExplicit = false,
            likeStatus = null,
            thumbnails = null,
            title = "Song $id",
            videoId = "$id",
            videoType = null,
            category = null,
            feedbackTokens = null,
            resultType = null,
        )

    private fun tracks(ids: IntRange) = ids.map(::track)

    private val SuggestionShelf.ids get() = items.map { it.videoId.toInt() }

    @Test
    fun showsTenAtATimeAndNothingTwice() {
        val shelf = SuggestionShelf().stock(tracks(1..15) + tracks(3..4), inPlaylist = setOf("2")).deal()
        assertEquals(listOf(1) + (3..11), shelf.ids)
        // An overlapping page adds only what is new.
        val next = shelf.stock(tracks(10..17), inPlaylist = emptySet()).deal()
        assertEquals((12..17).toList(), next.ids)
        assertTrue(next.dry)
        assertTrue(next.stock(tracks(1..17), emptySet()).dry)
    }

    @Test
    fun anAddedSongsPlaceGoesToTheNextOne() {
        val shelf = SuggestionShelf().stock(tracks(1..11), emptySet()).deal()
        val once = shelf.take("4")
        assertEquals(listOf(1, 2, 3, 11, 5, 6, 7, 8, 9, 10), once.ids)
        // Nothing left behind it: the row closes.
        assertEquals(listOf(1, 2, 3, 11, 6, 7, 8, 9, 10), once.take("5").ids)
        assertEquals(once, once.take("4"))
    }
}
