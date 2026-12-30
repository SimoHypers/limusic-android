package com.simohypers.limusic.data.listentogether

import com.simohypers.limusic.domain.data.model.listentogether.RoomTrack
import kotlin.test.Test
import kotlin.test.assertEquals

/** Desktop's `a_guest_keeps_what_played_in_the_room`: what played stays above the host's new track, once each. */
class RoomHistoryTest {
    private fun ids(rows: String) = rows.split(' ').filter { it.isNotEmpty() }

    private fun after(
        rows: String,
        current: Int,
        track: String,
        upcoming: String,
    ) = roomHistory(ids(rows).map { RoomTrack(id = it, title = it, artist = "").toTrack() }, current, track, ids(upcoming))
        .joinToString(" ") { it.videoId }

    @Test
    fun aGuestKeepsWhatPlayedInTheRoom() {
        // On, and on past a row.
        assertEquals("a", after("a b c", 0, "b", "c"))
        assertEquals("a b", after("a b c d", 1, "d", ""))
        // The guest's player got to b first; the host's queue changed under the same track.
        assertEquals("a", after("a b c", 1, "b", "c"))
        assertEquals("a", after("a b c", 1, "b", "x y"))
    }

    @Test
    fun goingBackDoesNotListASongTwice() {
        assertEquals("", after("a b c", 1, "a", "b c"))
        assertEquals("a", after("a b c d", 2, "b", "c d"))
        // The queue starting over.
        assertEquals("", after("a b c", 2, "a", "b c"))
        // A song the queue holds twice, reached going forward.
        assertEquals("a b", after("a b a c", 1, "a", "c"))
    }
}
