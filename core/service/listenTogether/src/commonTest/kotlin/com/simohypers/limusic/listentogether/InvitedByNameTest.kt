package com.simohypers.limusic.listentogether

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals

/** Against a copy of the sync server on this computer, when `LIMUSIC_SYNC_SERVER` says where one runs. */
class InvitedByNameTest {
    private suspend fun ListenTogetherSession.until(what: (ListenTogetherState) -> Boolean) = withTimeout(10_000) { state.first(what) }

    @Test
    fun aFriendComesInAndTheNextOfThatNameWaits() =
        runBlocking {
            val server = System.getenv("LIMUSIC_SYNC_SERVER") ?: return@runBlocking
            check(server.startsWith("ws://127.0.0.1:")) { "never the live one" }

            suspend fun phone() =
                ListenTogetherSession(ListenTogetherClient("test", { server }, { System.nanoTime() / 1_000_000 })).also {
                    it.connect()
                    it.until { s -> s.connection is ConnectionState.Connected }
                }
            val leo = phone()
            leo.createRoom("Leo", forFriends = true)
            val room = leo.until { it.roomCode != null }.roomCode!!
            leo.expect(listOf("Maya"))

            val maya = phone()
            maya.setFace(RoomFace(pic = "fox"))
            maya.joinRoom(room, "Maya")
            assertEquals(room, maya.until { it.roomCode != null || it.error != null }.roomCode)
            // Opened for her, so she may control it until he says no. His rooms for anybody are not asked.
            maya.until { it.guestControl }
            leo.setAllowGuests(false)
            delay(200)
            assertEquals(true, maya.state.value.guestControl)
            leo.setAllowGuests(false, forFriends = true)
            maya.until { !it.guestControl }

            // Her face came with her, and his new one goes to her while they are in the room.
            assertEquals(RoomFace(pic = "fox"), leo.until { it.members.size == 2 }.members.last().face)
            leo.setFace(RoomFace(tint = 3))
            maya.until { s -> s.members.any { it.username == "Leo" && it.face == RoomFace(tint = 3) } }

            val other = phone()
            other.joinRoom(room, "Maya")
            // The server tells two of one name apart, and the second one asks like anybody.
            assertEquals(listOf("Maya 2"), leo.until { it.joinRequests.isNotEmpty() }.joinRequests.map { it.username })
            assertEquals(null, other.state.value.roomCode)
            // One who gives up is no longer at the door.
            other.disconnect()
            leo.until { it.joinRequests.isEmpty() }

            // Closing the app is a goodbye, not a dropped connection.
            maya.leaveForGood()
            leo.until { it.members.size == 1 }
            listOf(maya, leo).forEach { it.disconnect() }
        }
}
