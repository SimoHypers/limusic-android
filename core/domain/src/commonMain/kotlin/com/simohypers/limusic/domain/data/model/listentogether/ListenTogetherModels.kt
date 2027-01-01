package com.simohypers.limusic.domain.data.model.listentogether

import kotlinx.serialization.Serializable

/**
 * Listen Together, as the rest of the app sees it.
 *
 * These mirror the protocol types in `core/service/listenTogether` on purpose. The service module
 * is the wire format — its shapes are dictated by Metrolist's `.proto` and may not be changed —
 * while these belong to this app and can. Repeating them is what keeps the UI from importing the
 * service directly and pinning our screens to someone else's schema.
 */

/** Where the socket is, independent of whether a room has been joined. */
sealed interface RoomConnection {
    data object Disconnected : RoomConnection

    data object Connecting : RoomConnection

    data class Connected(val serverVersion: String) : RoomConnection

    /** Retries are exhausted or the server refused us; the user has to act. */
    data class Failed(val reason: String) : RoomConnection
}

/**
 * What stands for a person in a room: a cover they picked, or one of the pictures every app ships, or
 * their first letter, the last two on a colour. Serializable for the one this user picked.
 */
@Serializable
data class RoomFace(
    /** Null: by the name, the same on every screen. */
    val tint: Int? = null,
    val cover: String? = null,
    val pic: String? = null,
)

data class RoomMember(
    val userId: String,
    val username: String,
    val isHost: Boolean,
    val isConnected: Boolean,
    val face: RoomFace = RoomFace(),
)

data class RoomJoinRequest(
    val userId: String,
    val username: String,
    val face: RoomFace = RoomFace(),
)

data class RoomTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val thumbnail: String = "",
    /** Who added it to the room's queue, by name. Nobody added the list the host started with. */
    val queuedBy: String = "",
)

data class RoomSuggestion(
    val suggestionId: String,
    val fromUsername: String,
    val track: RoomTrack,
)

data class ListenTogetherRoom(
    val connection: RoomConnection = RoomConnection.Disconnected,
    val roomCode: String? = null,
    val selfUserId: String = "",
    val isHost: Boolean = false,
    val members: List<RoomMember> = emptyList(),
    /** The faces seen in this room by name, those who left included: their songs are still queued. */
    val faces: Map<String, RoomFace> = emptyMap(),
    val joinRequests: List<RoomJoinRequest> = emptyList(),
    val suggestions: List<RoomSuggestion> = emptyList(),
    val currentTrack: RoomTrack? = null,
    val queue: List<RoomTrack> = emptyList(),
    val isPlaying: Boolean = false,
    val position: Long = 0L,
    /** Server time [position] was stated at; 0 when unknown. Changes with every sync, even an unchanged one. */
    val positionAt: Long = 0L,
    /** The code we asked to join and have not heard back about. */
    val pendingJoinCode: String? = null,
    val error: String? = null,
    /** The host lets guests control playback: a guest's controls and queue edits go to the host. */
    val guestControl: Boolean = false,
    /** Hosting a room opened for a friend: whether guests may control it is a choice of its own there. */
    val forFriends: Boolean = false,
    /** The host's shuffle and repeat ("off" | "all" | "one"; empty until the host says). */
    val shuffle: Boolean = false,
    val repeat: String = "",
) {
    val inRoom: Boolean get() = roomCode != null

    /** This user in the room, by the name the server knows them by: it tells two of one name apart. */
    val me: RoomMember? get() = members.find { it.userId == selfUserId }

    /**
     * Who the list shows, in order: the host, then everyone as they came, then those whose connection
     * dropped, until they are back or the server gives their place up. Someone who came back as new
     * before that is in it once.
     */
    val roster: List<RoomMember>
        get() =
            members
                .filter { m -> m.isConnected || members.none { it.isConnected && it.username == m.username } }
                // An id starts with when it was given out.
                .sortedWith(compareBy({ !it.isConnected }, { !it.isHost }, { it.userId }))

    val isConnected: Boolean get() = connection is RoomConnection.Connected
}
