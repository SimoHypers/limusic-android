package com.simohypers.limusic.data.listentogether

import com.simohypers.limusic.domain.data.model.listentogether.LinkRemote
import com.simohypers.limusic.domain.data.model.listentogether.ListenTogetherRoom
import com.simohypers.limusic.domain.data.model.listentogether.RoomConnection
import com.simohypers.limusic.domain.data.model.listentogether.RoomFace
import com.simohypers.limusic.domain.data.model.listentogether.RoomJoinRequest
import com.simohypers.limusic.domain.data.model.listentogether.RoomMember
import com.simohypers.limusic.domain.data.model.listentogether.RoomSuggestion
import com.simohypers.limusic.domain.data.model.listentogether.RoomTrack
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.repository.ListenTogetherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import com.simohypers.limusic.listentogether.ConnectionState
import com.simohypers.limusic.listentogether.ListenTogetherSession
import com.simohypers.limusic.listentogether.ListenTogetherState
import com.simohypers.limusic.listentogether.PendingJoin
import com.simohypers.limusic.listentogether.PendingSuggestion
import com.simohypers.limusic.listentogether.RoomFace as ProtocolFace
import com.simohypers.limusic.listentogether.RoomMember as ProtocolMember
import com.simohypers.limusic.listentogether.TrackInfo

/**
 * The only place in the app that knows the Listen Together protocol exists.
 *
 * Everything above talks to [ListenTogetherRepository] in domain types; the protocol types stay
 * behind this boundary because they are not ours to change — they mirror Metrolist's `.proto`, and
 * a renamed field there is a client that cannot join a room.
 */
class ListenTogetherRepositoryImpl(
    private val session: ListenTogetherSession,
    private val dataStore: DataStoreManager,
    scope: CoroutineScope,
) : ListenTogetherRepository {
    private val _room = MutableStateFlow(ListenTogetherRoom())
    override val room: StateFlow<ListenTogetherRoom> = _room.asStateFlow()

    private val _face = MutableStateFlow(RoomFace())
    override val face: StateFlow<RoomFace> = _face.asStateFlow()
    private val lent = MutableStateFlow(RoomFace())

    init {
        scope.launch { session.state.collect { show(it) } }
        scope.launch {
            combine(dataStore.getString(ListenTogetherPrefs.FACE), lent) { saved, lent -> readFace(saved) ?: lent }.collect {
                _face.value = it
                session.setFace(it.toProtocol())
            }
        }
        // The saved switch is the one source: the screen writes it, the session follows.
        scope.launch {
            dataStore
                .getString(ListenTogetherPrefs.AUTO_ADMIT)
                .map { it == DataStoreManager.TRUE }
                .distinctUntilChanged()
                .collect { session.setAutoAdmit(it) }
        }
        scope.launch {
            dataStore
                .getString(ListenTogetherPrefs.GUEST_CONTROL)
                .map { it == DataStoreManager.TRUE }
                .distinctUntilChanged()
                .collect { session.setAllowGuests(it) }
        }
        scope.launch {
            dataStore
                .getString(ListenTogetherPrefs.FRIENDS_CONTROL)
                .map { it != DataStoreManager.FALSE }
                .distinctUntilChanged()
                .collect { session.setAllowGuests(it, forFriends = true) }
        }
    }

    // Both show at once: whoever asks next must not read the connection as it was before.
    override fun connect() {
        session.connect()
        show(session.state.value)
    }

    override fun disconnect() {
        session.disconnect()
        show(session.state.value)
    }

    private fun show(s: ListenTogetherState) =
        _room.update { was ->
            val seen = if (s.roomCode != null && s.roomCode == was.roomCode) was.faces else emptyMap()
            s.toDomain(faces = seen + s.members.associate { it.username to it.face.toDomain() })
        }

    override suspend fun setFace(face: RoomFace) = dataStore.putString(ListenTogetherPrefs.FACE, Json.encodeToString(face))

    override fun lendFace(face: RoomFace) {
        lent.value = face
    }

    override fun createRoom(
        username: String,
        forFriends: Boolean,
    ) {
        session.createRoom(username, forFriends)
    }

    override fun joinRoom(
        roomCode: String,
        username: String,
    ) {
        session.joinRoom(roomCode, username)
    }

    override fun cancelJoin() = session.cancelJoin()

    override fun leaveRoom() {
        session.leaveRoom()
    }

    override suspend fun leaveForGood() = session.leaveForGood()

    override fun approveJoin(userId: String) {
        session.approveJoin(userId)
    }

    override fun rejectJoin(userId: String) {
        session.rejectJoin(userId)
    }

    override fun approveSuggestion(suggestionId: String) {
        session.approveSuggestion(suggestionId)
    }

    override fun rejectSuggestion(suggestionId: String) {
        session.rejectSuggestion(suggestionId)
    }

    override fun kickUser(userId: String) {
        session.kickUser(userId)
    }

    override fun transferHost(userId: String) {
        session.transferHost(userId)
    }

    override fun suggestTracks(tracks: List<RoomTrack>) {
        session.suggestTracks(tracks.map { it.toProtocol() })
    }

    override fun guestControl(action: LinkRemote) = session.guestControl(action.toProtocol())

    override fun requestSync() {
        session.requestSync()
    }

    override fun clearError() = session.clearError()
}

/** The face in the setting, or null when none was picked. */
internal fun readFace(saved: String?): RoomFace? =
    saved?.let { runCatching { Json.decodeFromString<RoomFace>(it) }.getOrNull() }?.takeIf { it != RoomFace() }

private fun ListenTogetherState.toDomain(faces: Map<String, RoomFace>) =
    ListenTogetherRoom(
        connection = connection.toDomain(),
        roomCode = roomCode,
        selfUserId = selfUserId,
        isHost = isHost,
        members = members.map { it.toDomain() },
        faces = faces,
        joinRequests = joinRequests.map { it.toDomain() },
        suggestions = suggestions.map { it.toDomain() },
        currentTrack = currentTrack?.toDomain(),
        queue = queue.map { it.toDomain() },
        isPlaying = isPlaying,
        position = position,
        positionAt = lastActionServerTime,
        pendingJoinCode = pendingJoinCode,
        error = error,
        guestControl = guestControl,
        forFriends = forFriends,
        shuffle = shuffle,
        repeat = repeat,
    )

private fun ConnectionState.toDomain(): RoomConnection =
    when (this) {
        ConnectionState.Disconnected -> RoomConnection.Disconnected
        ConnectionState.Connecting -> RoomConnection.Connecting
        is ConnectionState.Connected -> RoomConnection.Connected(serverVersion)
        is ConnectionState.Failed -> RoomConnection.Failed(reason)
    }

private fun ProtocolMember.toDomain() =
    RoomMember(
        userId = userId,
        username = username,
        isHost = isHost,
        isConnected = isConnected,
        face = face.toDomain(),
    )

private fun ProtocolFace.toDomain() = RoomFace(tint = tint, cover = cover, pic = pic)

private fun RoomFace.toProtocol() = ProtocolFace(tint = tint, cover = cover, pic = pic)

private fun PendingJoin.toDomain() = RoomJoinRequest(userId = userId, username = username, face = face.toDomain())

private fun PendingSuggestion.toDomain() =
    RoomSuggestion(
        suggestionId = suggestionId,
        fromUsername = fromUsername,
        track = track.toDomain(),
    )

private fun TrackInfo.toDomain() =
    RoomTrack(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = duration,
        thumbnail = thumbnail,
        queuedBy = suggestedBy,
    )

private fun RoomTrack.toProtocol() =
    TrackInfo(
        id = id,
        title = title,
        artist = artist,
        album = album,
        duration = durationMs,
        thumbnail = thumbnail,
    )
