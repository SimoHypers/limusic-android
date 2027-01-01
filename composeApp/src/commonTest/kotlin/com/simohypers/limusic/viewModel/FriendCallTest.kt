package com.simohypers.limusic.viewModel

import com.simohypers.limusic.domain.data.model.listentogether.ListenTogetherRoom
import com.simohypers.limusic.domain.data.model.listentogether.RoomMember
import com.simohypers.limusic.friends.Friend
import kotlin.test.Test
import kotlin.test.assertEquals

class FriendCallTest {
    private val maya = Friend("m", "Maya")

    private fun member(
        id: String,
        name: String,
        connected: Boolean = true,
    ) = RoomMember(userId = id, username = name, isHost = id == "me", isConnected = connected)

    @Test
    fun whoCanBeCalledIntoARoom() {
        fun call(
            room: ListenTogetherRoom,
            invited: Boolean = false,
            controlling: Boolean = false,
        ) = callOf(maya, room, invited, controlling)

        val none = ListenTogetherRoom()
        assertEquals(Call.Can, call(none), "a room opens for it")
        assertEquals(Call.Called, call(none, invited = true), "while it opens")
        assertEquals(Call.No, call(none, controlling = true))
        assertEquals(Call.No, call(none.copy(pendingJoinCode = "ABCDEF")))

        val own = ListenTogetherRoom(roomCode = "ABCDEF", selfUserId = "me", isHost = true, members = listOf(member("me", "Maya")))
        assertEquals(Call.Can, call(own), "the host has the same name")
        assertEquals(Call.Called, call(own, invited = true))
        assertEquals(Call.Here, call(own.copy(members = own.members + member("x", "Maya")), invited = true))
        assertEquals(Call.Can, call(own.copy(members = own.members + member("x", "Maya", connected = false))))
        assertEquals(Call.No, call(own.copy(isHost = false)), "somebody else's room")
    }
}
