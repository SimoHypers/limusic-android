package com.simohypers.limusic.data.listentogether

import com.simohypers.limusic.domain.data.model.listentogether.ListenTogetherRoom
import com.simohypers.limusic.domain.data.model.listentogether.RoomFace
import com.simohypers.limusic.domain.data.model.listentogether.RoomMember
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RoomPeopleTest {
    private fun member(
        id: String,
        name: String,
        on: Boolean = true,
        host: Boolean = false,
    ) = RoomMember(id, name, isHost = host, isConnected = on)

    /** Desktop's `roster`. */
    @Test
    fun theListIsWhoIsReallyThere() {
        val room =
            ListenTogetherRoom(
                members =
                    listOf(
                        member("4", "Maya"),
                        member("1", "Ann", on = false),
                        // Came back as new before the server gave the old place up.
                        member("2", "Maya", on = false),
                        member("5", "Leo"),
                        member("3", "Sam", host = true),
                    ),
            )
        assertEquals(listOf("Sam", "Maya", "Leo", "Ann"), room.roster.map { it.username })
        assertEquals("4", room.roster[1].userId)
    }

    @Test
    fun aSavedFaceIsReadBack() {
        val fox = RoomFace(tint = 3, pic = "fox")
        assertEquals("""{"tint":3,"pic":"fox"}""", Json.encodeToString(fox))
        assertEquals(fox, readFace("""{"tint":3,"pic":"fox"}"""))
        // None picked: the one friends know goes.
        listOf(null, "", "{}", "nonsense").forEach { assertNull(readFace(it), it) }
    }
}
