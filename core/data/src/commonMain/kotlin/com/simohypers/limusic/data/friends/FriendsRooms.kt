package com.simohypers.limusic.data.friends

import com.simohypers.limusic.data.listentogether.ListenTogetherPlaybackBridge
import com.simohypers.limusic.data.listentogether.makeInvite
import com.simohypers.limusic.data.listentogether.parseInvite
import com.simohypers.limusic.data.listentogether.reach
import com.simohypers.limusic.data.listentogether.roomServer
import com.simohypers.limusic.data.listentogether.serverOf
import com.simohypers.limusic.data.listentogether.storedServer
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.repository.ListenTogetherRepository
import com.simohypers.limusic.friends.FriendsError
import com.simohypers.limusic.friends.Rooms
import com.simohypers.limusic.listentogether.ListenTogetherSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/** Listen Together for friends: rooms that open and are gone into without its page. */
internal class FriendsRooms(
    private val repository: ListenTogetherRepository,
    private val session: ListenTogetherSession,
    private val dataStore: DataStoreManager,
    /** Asked for only when a room is: it needs the player, which needs the friends session. */
    private val bridge: () -> ListenTogetherPlaybackBridge,
) : Rooms {
    private val opening = Mutex()

    override val inRoom get() = repository.room.value.inRoom

    override suspend fun open(name: String): String =
        withContext(Dispatchers.Main) {
            // Two friends called one right after the other come into the same room.
            opening.withLock {
                if (!inRoom) {
                    bridge().start()
                    if (!repository.reach(server = null, dataStore)) throw FriendsError("no_room")
                    repository.createRoom(name, forFriends = true)
                }
                val code = withTimeoutOrNull(ANSWER) { repository.room.mapNotNull { it.roomCode }.first() } ?: throw FriendsError("no_room")
                makeInvite(dataStore.roomServer(), code)
            }
        }

    override suspend fun join(
        invite: String,
        name: String,
    ) = withContext(Dispatchers.Main) {
        val (server, code) = parseInvite(invite)?.takeIf { it.second.isNotEmpty() } ?: throw FriendsError("room_gone")
        bridge().start()
        if (!repository.reach(storedServer(server), dataStore)) throw FriendsError("no_room")
        repository.clearError()
        repository.joinRoom(code, name)
        val after = withTimeoutOrNull(ANSWER) { repository.room.first { it.inRoom || it.error != null } }
        // No answer yet: the host is asked, and the Listen Together page shows that.
        if (after != null && !after.inRoom) throw FriendsError("room_gone")
    }

    override suspend fun knows(invite: String): Boolean = serverOf(invite)?.let { it.isEmpty() || it == dataStore.roomServer() } == true

    override fun expect(names: List<String>) = session.expect(names)

    private companion object {
        val ANSWER = 15.seconds
    }
}
