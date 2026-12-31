package com.simohypers.limusic.listentogether

import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Collections
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlin.time.TimeSource

private const val TAG = "ListenTogetherSession"

/** Where the socket is, independent of whether a room has been joined. */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState

    data object Connecting : ConnectionState

    data class Connected(val serverVersion: String) : ConnectionState

    /** Retries are exhausted or the server refused us; the user has to act. */
    data class Failed(val reason: String) : ConnectionState
}

/** One person in the room, as the UI needs them. */
data class RoomMember(
    val userId: String,
    val username: String,
    val isHost: Boolean,
    val isConnected: Boolean,
    val face: RoomFace = RoomFace(),
)

data class PendingJoin(
    val userId: String,
    val username: String,
    val face: RoomFace = RoomFace(),
)

data class PendingSuggestion(
    val suggestionId: String,
    val fromUsername: String,
    val track: TrackInfo,
)

data class ListenTogetherState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    /** Null until a room is created or joined. */
    val roomCode: String? = null,
    val selfUserId: String = "",
    val isHost: Boolean = false,
    val members: List<RoomMember> = emptyList(),
    val joinRequests: List<PendingJoin> = emptyList(),
    val suggestions: List<PendingSuggestion> = emptyList(),
    val currentTrack: TrackInfo? = null,
    val isPlaying: Boolean = false,
    val position: Long = 0L,
    /**
     * The room's queue, in the host's order.
     *
     * Without this a guest only ever knows the *current* track, so the moment it ends they carry
     * on with whatever their own player had queued — which is everyone listening to something
     * different one track later.
     */
    val queue: List<TrackInfo> = emptyList(),
    /** Server time the last transport command was captured at; 0 when unknown. */
    val lastActionServerTime: Long = 0L,
    /**
     * The code we asked to join and have not heard back about.
     *
     * Joining is not immediate — the host has to approve it — and without this the UI has nothing
     * to show between sending `join_room` and `join_approved` arriving, so a wrong code and a host
     * who simply has not looked at their phone are indistinguishable: both look like nothing
     * happened.
     */
    val pendingJoinCode: String? = null,
    /** Set once and cleared by the UI, so a transient failure cannot wedge the screen. */
    val error: String? = null,
    /** The host lets guests control playback: a guest's controls and queue edits go to the host. */
    val guestControl: Boolean = false,
    /** Hosting a room opened for a friend: whether guests may control it is a choice of its own there. */
    val forFriends: Boolean = false,
    /** The host's shuffle and repeat ("off" | "all" | "one"; empty until the host says), for a guest's buttons. */
    val shuffle: Boolean = false,
    val repeat: String = "",
) {
    val inRoom: Boolean get() = roomCode != null
    val isConnected: Boolean get() = connection is ConnectionState.Connected
}

/**
 * The room state machine.
 *
 * Consumes [ListenTogetherClient.events] and never touches a frame, which is what keeps it
 * testable without a socket and identical on Android and Desktop — the two platforms run entirely
 * separate player handlers, so anything that reached into playback from here would have to be
 * written twice.
 */
class ListenTogetherSession(
    private val client: ListenTogetherClient,
    dispatcher: CoroutineContext = Dispatchers.Default,
) : CoroutineScope {
    override val coroutineContext: CoroutineContext = SupervisorJob() + dispatcher

    private val _state = MutableStateFlow(ListenTogetherState())
    val state: StateFlow<ListenTogetherState> = _state.asStateFlow()

    /**
     * Host: answer every join request with an approval, no row to tap. A preference, so it sits
     * outside [state] and outlives every room. Done here rather than on the server so it works with
     * any server version, and a guest who becomes host goes by their own choice.
     */
    @Volatile
    private var autoAdmit = false

    private val invited = InvitedNames()

    /** Room and user, for those let in for their name. Asked again after a dropped socket, they are let in again. */
    private val byName: MutableSet<Pair<String?, String>> = Collections.synchronizedSet(mutableSetOf())

    private val _admitted = MutableSharedFlow<String>(extraBufferCapacity = 16)

    /** The name of each person let in without a tap ([setAutoAdmit], [expect]), once they are actually in. */
    val admitted: SharedFlow<String> = _admitted.asSharedFlow()

    /**
     * Host: let guests play, pause, skip, seek and edit the queue. A preference like [autoAdmit]:
     * each host announces it on taking the role, since the server drops it on a host change.
     */
    @Volatile
    private var allowGuests = false

    /** The same in a room opened for a friend: the host picked who comes in. */
    @Volatile
    private var allowFriends = true

    private val letsGuests get() = if (_state.value.forFriends) allowFriends else allowGuests

    @Volatile
    private var face = RoomFace()

    private val guestGate = GuestControlGate()
    private val clock = TimeSource.Monotonic.markNow()

    private val _guestControls = MutableSharedFlow<RemoteAction>(extraBufferCapacity = 16)

    /** Host: a guest's control that [GuestControlGate] let through, for the bridge to run as its own tap. */
    val guestControls: SharedFlow<RemoteAction> = _guestControls.asSharedFlow()

    private var pump: Job? = null

    /** Opens the socket. Joining a room is a separate, later step. */
    fun connect() {
        if (pump == null) {
            pump = launch { client.events.collect(::onEvent) }
        }
        _state.update { it.copy(connection = ConnectionState.Connecting, error = null) }
        client.connect()
    }

    fun disconnect() {
        client.disconnect()
        _state.value = ListenTogetherState()
    }

    fun createRoom(
        username: String,
        forFriends: Boolean = false,
    ): Job {
        _state.update { it.copy(forFriends = forFriends) }
        return launch {
            pendingUsername = username.trim()
            client.send(MessageTypes.CREATE_ROOM, CreateRoomPayload(username = pendingUsername))
        }
    }

    fun joinRoom(
        roomCode: String,
        username: String,
    ) = launch {
        pendingUsername = username.trim()
        val code = roomCode.trim().uppercase()
        _state.update { it.copy(pendingJoinCode = code, error = null, forFriends = false) }
        val sent = client.send(MessageTypes.JOIN_ROOM, JoinRoomPayload(roomCode = code, username = pendingUsername, face = face))
        if (!sent) {
            _state.update { it.copy(pendingJoinCode = null, error = "Not connected") }
        }
    }

    /** Gives up on a join that has not been answered. Local only — the server needs no message. */
    fun cancelJoin() = _state.update { it.copy(pendingJoinCode = null) }

    /** Leaves and closes the connection, as desktop does; the next Start or Join reconnects. */
    fun leaveRoom() =
        launch {
            client.send(MessageTypes.LEAVE_ROOM, LeaveRoomPayload())
            disconnect()
        }

    /** Leaves with the process about to end: returns once the server has heard it. One Android keeps after all is out of the room. */
    suspend fun leaveForGood() =
        try {
            client.leaveForGood()
        } finally {
            disconnect()
        }

    /** What stands for this user in this and every later room. The one they are in sees it at once. */
    fun setFace(face: RoomFace) {
        this.face = face
        wearFace()
    }

    /** Brings our own row to [face], and the server when it has another: from before a drop, or none yet. */
    private fun wearFace() {
        val worn = face
        val s = _state.value
        val own = s.members.find { it.userId == s.selfUserId } ?: return
        if (own.face == worn) return
        changeMember(s.selfUserId) { it.copy(face = worn) }
        launch { client.send(MessageTypes.SET_FACE, FacePayload(worn)) }
    }

    private fun changeMember(
        userId: String,
        change: (RoomMember) -> RoomMember,
    ) = _state.update { s -> s.copy(members = s.members.map { if (it.userId == userId) change(it) else it }) }

    fun approveJoin(userId: String) =
        launch {
            client.send(MessageTypes.APPROVE_JOIN, ApproveJoinPayload(userId = userId))
            _state.update { s -> s.copy(joinRequests = s.joinRequests.filterNot { it.userId == userId }) }
        }

    /**
     * Turning it on also lets in whoever is already waiting. Their rows go when `user_joined`
     * comes back, so an approval lost to a dropped socket is sent again when the server re-sends
     * the request.
     */
    fun setAutoAdmit(on: Boolean) {
        if (autoAdmit == on) return
        autoAdmit = on
        val waiting = toAdmit(_state.value, on)
        if (waiting.isNotEmpty()) {
            launch { waiting.forEach { client.send(MessageTypes.APPROVE_JOIN, ApproveJoinPayload(userId = it)) } }
        }
    }

    /** Host: whoever comes in by one of [names] was invited to this room, and is not asked about. */
    fun expect(names: List<String>) {
        val room = _state.value.roomCode ?: return
        invited.add(room, names, clock.elapsedNow().inWholeMilliseconds)
    }

    /** Host: let guests control playback, or stop. Sent at once when hosting, on taking the role otherwise. */
    fun setAllowGuests(
        on: Boolean,
        forFriends: Boolean = false,
    ) {
        if (forFriends) allowFriends = on else allowGuests = on
        announceGuestControl()
    }

    /**
     * As host, brings the room's flag to our choice: on taking the role (the server starts every
     * host at off) and on a reconnect (a change made while the socket was down was lost). An old
     * server ignores the message.
     */
    private fun announceGuestControl() {
        val s = _state.value
        val on = letsGuests
        if (!s.inRoom || !s.isHost || s.guestControl == on) return
        _state.update { it.copy(guestControl = on) }
        launch { client.send(MessageTypes.SET_GUEST_CONTROL, GuestControlPayload(on)) }
    }

    /**
     * Guest, in a room whose host lets guests control it: sends [action] to the host, whose app runs
     * it and broadcasts the result. False otherwise (also with no live socket), and the caller goes
     * on as before.
     */
    fun guestControl(action: RemoteAction): Boolean {
        val s = _state.value
        if (!s.inRoom || s.isHost || !s.guestControl || !s.isConnected) return false
        // The room is about to be there; until the host says so, this phone goes by its own word.
        if (action is RemoteAction.Seek) client.said(action.positionMs, client.place()?.playing == true)
        launch { client.send(MessageTypes.REMOTE, RemotePayload(action)) }
        return true
    }

    fun rejectJoin(userId: String) =
        launch {
            client.send(MessageTypes.REJECT_JOIN, RejectJoinPayload(userId = userId))
            _state.update { s -> s.copy(joinRequests = s.joinRequests.filterNot { it.userId == userId }) }
        }

    fun approveSuggestion(suggestionId: String) =
        launch {
            client.send(MessageTypes.APPROVE_SUGGESTION, ApproveSuggestionPayload(suggestionId = suggestionId))
            dropSuggestion(suggestionId)
        }

    fun rejectSuggestion(suggestionId: String) =
        launch {
            client.send(MessageTypes.REJECT_SUGGESTION, RejectSuggestionPayload(suggestionId = suggestionId))
            dropSuggestion(suggestionId)
        }

    fun kickUser(userId: String) =
        launch {
            byName -= _state.value.roomCode to userId
            client.send(MessageTypes.KICK_USER, KickUserPayload(userId = userId))
        }

    fun transferHost(userId: String) =
        launch { client.send(MessageTypes.TRANSFER_HOST, TransferHostPayload(newHostId = userId)) }

    /** One coroutine for the lot, so the host gets them in order. */
    fun suggestTracks(tracks: List<TrackInfo>) =
        launch { tracks.forEach { client.send(MessageTypes.SUGGEST_TRACK, SuggestTrackPayload(trackInfo = it)) } }

    /**
     * Publishes one transport command to the room. Host only — the server ignores it from a guest.
     *
     * [position] is where this player is now. It goes out as where it will be when the server gets
     * it, with the server's time for that, so nobody has to guess how long the frame took.
     */
    fun sendPlaybackAction(
        action: String,
        trackId: String,
        position: Long,
        trackInfo: TrackInfo?,
        queue: List<TrackInfo> = emptyList(),
        queueTitle: String = "",
        /** change_track only: whether the new track plays. */
        playing: Boolean? = null,
        /** change_track: the host's shuffle and repeat, for the guests' buttons. */
        shuffle: Boolean? = null,
        repeat: String? = null,
        // Undispatched: two of these in a row leave in that order, and at the time they say.
    ) = launch(start = CoroutineStart.UNDISPATCHED) {
        val runs =
            when (action) {
                PlaybackActions.PLAY -> true
                PlaybackActions.PAUSE -> false
                // A file only this phone has: the room waits for the next song.
                PlaybackActions.CHANGE_TRACK -> playing == true && trackInfo != null
                else -> client.place()?.playing == true
            }
        client.said(position, runs)
        val (arrival, oneWay) = client.arrival()
        client.send(
            MessageTypes.PLAYBACK_ACTION,
            PlaybackActionPayload(
                playing = playing,
                action = action,
                trackId = trackId,
                position = position + if (runs) oneWay else 0L,
                trackInfo = trackInfo,
                // Carried on the SAME message as the track deliberately. Sent separately they are
                // two independent sends with no ordering guarantee, and a queue arriving after the
                // track means the guest has already committed to a one-track queue — it then plays
                // its own next song and the room splits one track later.
                queue = queue,
                queueTitle = queueTitle,
                capturedAtServerTime = arrival,
                shuffle = shuffle,
                repeat = repeat,
            ),
        )
    }

    /** Publishes what comes next, with the host's shuffle and repeat. Host only; guests take the host's order verbatim. */
    fun sendQueue(
        tracks: List<TrackInfo>,
        queueTitle: String,
        shuffle: Boolean,
        repeat: String,
    ) = launch {
        client.send(
            MessageTypes.PLAYBACK_ACTION,
            PlaybackActionPayload(
                action = PlaybackActions.SYNC_QUEUE,
                queue = tracks,
                queueTitle = queueTitle,
                shuffle = shuffle,
                repeat = repeat,
            ),
        )
    }

    /** Where the room is right now, null before it said anything. For a host, by what it said last. */
    fun place(): RoomPlace? = client.place()

    /**
     * Asks the server for the room's current state.
     *
     * This is how a guest rejoins the room's timeline after driving its own transport: the server
     * answers `sync_state` with the live position, so pressing play lands where everyone else
     * actually is rather than where this device happened to stop.
     */
    fun requestSync() =
        launch {
            client.send(MessageTypes.REQUEST_SYNC, null)
        }

    fun clearError() = _state.update { it.copy(error = null) }

    fun release() {
        client.release()
        pump = null
    }

    private fun dropSuggestion(id: String) =
        _state.update { s -> s.copy(suggestions = s.suggestions.filterNot { it.suggestionId == id }) }

    private fun onEvent(event: ListenTogetherEvent) {
        when (event) {
            is ListenTogetherEvent.Connected ->
                _state.update { it.copy(connection = ConnectionState.Connected(event.serverVersion)) }


            is ListenTogetherEvent.Disconnected ->
                _state.update {
                    if (event.willRetry) {
                        it.copy(connection = ConnectionState.Connecting)
                    } else {
                        // Losing the socket loses the room with it; leaving the room UI up would
                        // offer controls that silently do nothing.
                        ListenTogetherState(connection = ConnectionState.Failed(event.reason ?: "Disconnected"))
                    }
                }

            is ListenTogetherEvent.Message -> onMessage(event.type, event.payload)
        }
    }

    private fun onMessage(
        type: String,
        payload: Any?,
    ) {
        when (type) {
            MessageTypes.ROOM_CREATED -> {
                val p = payload as? RoomCreatedPayload ?: return
                client.newRoom()
                _state.update {
                    it.copy(
                        roomCode = p.roomCode,
                        selfUserId = p.userId,
                        isHost = true,
                        // The server sends no member list for a brand-new room: the host is alone
                        // in it, and USER_JOINED carries everyone who arrives afterwards.
                        members = listOf(RoomMember(p.userId, pendingUsername, isHost = true, isConnected = true)),
                    )
                }
                wearFace()
                announceGuestControl()
            }

            MessageTypes.JOIN_APPROVED -> {
                val p = payload as? JoinApprovedPayload ?: return
                // Ask for the current state explicitly: JoinApproved carries whatever the server
                // last heard, which is nothing at all if the host has not issued a command yet.
                launch { client.send(MessageTypes.REQUEST_SYNC, null) }
                client.newRoom()
                p.state?.let { client.heard(it.position, it.lastUpdate, it.isPlaying) }
                _state.update {
                    it.copy(
                        roomCode = p.roomCode,
                        selfUserId = p.userId,
                        isHost = false,
                        pendingJoinCode = null,
                        members = p.state?.users.orEmpty().map { u -> u.toMember() },
                        queue = p.state?.queue.orEmpty(),
                        currentTrack = p.state?.currentTrack,
                        isPlaying = p.state?.isPlaying ?: false,
                        position = p.state?.position ?: 0L,
                        lastActionServerTime = p.state?.lastUpdate ?: 0L,
                        guestControl = p.state?.guestControl ?: false,
                        shuffle = p.state?.shuffle ?: false,
                        repeat = p.state?.repeat.orEmpty(),
                    )
                }
                wearFace()
            }

            // The server's word is the truth after a drop: people came and went, and the host may be
            // another one by now. What we changed meanwhile may need sending again.
            MessageTypes.RECONNECTED -> {
                val p = payload as? ReconnectedPayload ?: return
                val st = p.state ?: return
                _state.update {
                    it.copy(
                        isHost = p.isHost,
                        members = st.users.map { u -> u.toMember() },
                        guestControl = st.guestControl,
                        shuffle = st.shuffle,
                        repeat = st.repeat.ifEmpty { it.repeat },
                    )
                }
                // A guest missed whatever the host did.
                if (!p.isHost) requestSync()
                wearFace()
                announceGuestControl()
            }

            MessageTypes.USER_FACE -> {
                val p = payload as? FacePayload ?: return
                changeMember(p.userId) { it.copy(face = p.face) }
            }

            MessageTypes.GUEST_CONTROL -> {
                val p = payload as? GuestControlPayload ?: return
                _state.update { it.copy(guestControl = p.on) }
            }

            MessageTypes.REMOTE -> {
                val action = (payload as? RemotePayload)?.action ?: return
                val now = clock.elapsedNow().inWholeMilliseconds
                if (guestGate.admit(_state.value.isHost, letsGuests, action, now)) _guestControls.tryEmit(action)
            }

            MessageTypes.JOIN_REJECTED ->
                _state.update {
                    it.copy(
                        pendingJoinCode = null,
                        error = (payload as? JoinRejectedPayload)?.reason?.ifBlank { null } ?: "The host declined",
                    )
                }

            MessageTypes.JOIN_REQUEST -> {
                val p = payload as? JoinRequestPayload ?: return
                val s = _state.value
                val user = s.roomCode to p.userId
                val known = user in byName || (s.isHost && invited.take(s.roomCode, p.username, clock.elapsedNow().inWholeMilliseconds))
                if (known) byName += user
                if (joinAnswer(s, p.userId, autoAdmit || known) == JoinAnswer.APPROVE) {
                    // The toast comes with `user_joined`, once they are actually in.
                    launch { client.send(MessageTypes.APPROVE_JOIN, ApproveJoinPayload(userId = p.userId)) }
                    return
                }
                _state.update { s ->
                    if (joinAnswer(s, p.userId, autoAdmit) == JoinAnswer.KNOWN) {
                        s
                    } else {
                        s.copy(joinRequests = s.joinRequests + PendingJoin(p.userId, p.username, p.face))
                    }
                }
            }

            MessageTypes.USER_JOINED -> {
                val p = payload as? UserJoinedPayload ?: return
                var new = false
                _state.update { s ->
                    val rest = s.joinRequests.filterNot { it.userId == p.userId }
                    new = s.members.none { it.userId == p.userId }
                    if (new) {
                        s.copy(joinRequests = rest, members = s.members + RoomMember(p.userId, p.username, isHost = false, isConnected = true, p.face))
                    } else {
                        s.copy(joinRequests = rest)
                    }
                }
                // Nobody tapped anything, so the host would not know otherwise.
                if (new && (autoAdmit || (_state.value.roomCode to p.userId) in byName) && _state.value.isHost) _admitted.tryEmit(p.username)
            }

            MessageTypes.USER_LEFT -> {
                val p = payload as? UserLeftPayload ?: return
                // Somebody who gave up asking to come in is said the same way.
                _state.update { s ->
                    s.copy(
                        members = s.members.filterNot { it.userId == p.userId },
                        joinRequests = s.joinRequests.filterNot { it.userId == p.userId },
                    )
                }
            }

            MessageTypes.USER_DISCONNECTED -> {
                val p = payload as? UserDisconnectedPayload ?: return
                changeMember(p.userId) { it.copy(isConnected = false) }
            }

            MessageTypes.USER_RECONNECTED -> {
                val p = payload as? UserReconnectedPayload ?: return
                changeMember(p.userId) { it.copy(isConnected = true) }
            }

            MessageTypes.HOST_CHANGED -> {
                val p = payload as? HostChangedPayload ?: return
                _state.update { s ->
                    s.copy(
                        isHost = p.newHostId == s.selfUserId,
                        members = s.members.map { it.copy(isHost = it.userId == p.newHostId) },
                        // The server drops it with the role; the new host sets it again if they want.
                        guestControl = false,
                    )
                }
                announceGuestControl()
            }

            MessageTypes.KICKED ->
                _state.value =
                    ListenTogetherState(
                        connection = _state.value.connection,
                        error = (payload as? KickedPayload)?.reason ?: "Removed from the room",
                    )

            MessageTypes.SYNC_STATE -> {
                val p = payload as? SyncStatePayload ?: return
                client.heard(p.position, p.lastUpdate, p.isPlaying)
                _state.update {
                    it.copy(
                        currentTrack = p.currentTrack,
                        isPlaying = p.isPlaying,
                        position = p.position,
                        // Only replace the queue when the server actually sent one — sync_state
                        // with an empty queue means "nothing to say", not "the queue is empty".
                        queue = p.queue.ifEmpty { it.queue },
                        // The server worked the position out at lastUpdate, not at the last command.
                        lastActionServerTime = p.lastUpdate,
                        guestControl = p.guestControl,
                        shuffle = p.shuffle,
                        repeat = p.repeat.ifEmpty { it.repeat },
                    )
                }
            }

            MessageTypes.SYNC_PLAYBACK, MessageTypes.PLAYBACK_ACTION -> {
                val p = payload as? PlaybackActionPayload ?: return
                val playing =
                    when (p.action) {
                        // A Limusic host's track change says itself whether to play.
                        PlaybackActions.CHANGE_TRACK -> p.playing ?: _state.value.isPlaying
                        PlaybackActions.PAUSE -> false
                        PlaybackActions.PLAY -> true
                        else -> _state.value.isPlaying
                    }
                // The other two say nothing about where the song is.
                val placed = p.action != PlaybackActions.SYNC_QUEUE && p.action != PlaybackActions.SET_VOLUME
                if (placed) {
                    client.heard(p.position, p.serverTime, playing)
                    // Nothing says how long this one took to get here. The answer to this does.
                    if (playing && p.serverTime == 0L) requestSync()
                }
                _state.update {
                    it.copy(
                        currentTrack = p.trackInfo ?: it.currentTrack,
                        isPlaying = playing,
                        position = if (placed) p.position else it.position,
                        queue = p.queue.ifEmpty { it.queue },
                        lastActionServerTime = if (placed) p.capturedAtServerTime else it.lastActionServerTime,
                        shuffle = p.shuffle ?: it.shuffle,
                        repeat = p.repeat ?: it.repeat,
                    )
                }
            }

            MessageTypes.SUGGESTION_RECEIVED -> {
                val p = payload as? SuggestionReceivedPayload ?: return
                val track = p.trackInfo ?: return
                _state.update { s ->
                    if (s.suggestions.any { it.suggestionId == p.suggestionId }) {
                        s
                    } else {
                        s.copy(suggestions = s.suggestions + PendingSuggestion(p.suggestionId, p.fromUsername, track))
                    }
                }
            }

            MessageTypes.ERROR -> {
                val p = payload as? ErrorPayload ?: return
                // `rate_limited` is about one message, not the session, and showing it would put an
                // alarming banner up for something the user cannot act on.
                if (p.code != "rate_limited") {
                    Logger.w(TAG, "Server error ${p.code}: ${p.message}")
                    val error = p.message.ifBlank { p.code }
                    if (endsSession(_state.value.inRoom, p.code)) {
                        client.disconnect()
                        _state.value = ListenTogetherState(error = error)
                    } else {
                        _state.update { it.copy(error = error) }
                    }
                }
            }
        }
    }

    /**
     * The name the user typed, kept so ROOM_CREATED can name the host.
     *
     * The server echoes the room code and user id back but not the username it was given, and the
     * host has to appear in their own member list like everyone else.
     */
    private var pendingUsername: String = ""
}

/**
 * Host: which guest controls to run. Only what a guest's player and queue send; adding goes through
 * suggestions, and replacing the queue, clearing it and Autoplay stay the host's. At most one track
 * change per [GUEST_SKIP_GAP_MS], since each is a stream resolve on the host's IP: a guest holding
 * Next must not turn into a burst of them.
 */
internal class GuestControlGate {
    private var lastSkipAt: Long? = null

    fun admit(
        isHost: Boolean,
        allowGuests: Boolean,
        action: RemoteAction,
        nowMs: Long,
    ): Boolean {
        if (!isHost || !allowGuests) return false
        return when (action) {
            RemoteAction.Play, RemoteAction.Pause, is RemoteAction.Seek, is RemoteAction.Remove, is RemoteAction.Move,
            is RemoteAction.SetShuffle, is RemoteAction.SetRepeat,
            -> true
            RemoteAction.Next, RemoteAction.Previous, is RemoteAction.PlayIndex -> {
                if (lastSkipAt?.let { nowMs - it < GUEST_SKIP_GAP_MS } == true) return false
                lastSkipAt = nowMs
                true
            }
            else -> false
        }
    }

    companion object {
        const val GUEST_SKIP_GAP_MS = 500L
    }
}

/**
 * Friends the host invited by name, who come in without being asked about. Each name lets one person
 * into the room it was given for, for as long as an invite is good.
 *
 * shortcut: a name is no proof. Whoever has the room's code and takes the name first gets in; a
 * ticket in the join message when the sync server's protocol is next extended.
 */
internal class InvitedNames {
    private class Entry(
        val room: String,
        val name: String,
        val at: Long,
    )

    private val entries = mutableListOf<Entry>()

    @Synchronized
    fun add(
        room: String,
        names: List<String>,
        now: Long,
    ) {
        names.forEach { entries += Entry(room, it, now) }
    }

    @Synchronized
    fun take(
        room: String?,
        name: String,
        now: Long,
    ): Boolean {
        entries.removeAll { it.room != room || now - it.at > INVITED_FOR_MS }
        val entry = entries.find { it.name == name } ?: return false
        return entries.remove(entry)
    }

    companion object {
        /** What the friends server keeps an invite for. */
        const val INVITED_FOR_MS = 10 * 60_000L
    }
}

/**
 * Whether a server error ends it all, as on desktop: before a room is entered it means starting or
 * joining failed (most often a bad code), and in one only a session the server no longer knows does.
 * The rest are refusals.
 */
internal fun endsSession(
    inRoom: Boolean,
    code: String,
): Boolean = !inRoom || code == "session_expired"

internal enum class JoinAnswer { APPROVE, ASK, KNOWN }

/**
 * What to do with a join request: approve it on the spot, list it for the host, or nothing (a
 * re-sent request already listed). A guest's own setting is not theirs to apply until they host.
 */
internal fun joinAnswer(
    state: ListenTogetherState,
    userId: String,
    autoAdmit: Boolean,
): JoinAnswer =
    when {
        autoAdmit && state.isHost -> JoinAnswer.APPROVE
        state.joinRequests.any { it.userId == userId } -> JoinAnswer.KNOWN
        else -> JoinAnswer.ASK
    }

/** Who to let in when auto-admit is set to [on]: everyone waiting, if on and hosting. */
internal fun toAdmit(
    state: ListenTogetherState,
    on: Boolean,
): List<String> = if (on && state.isHost) state.joinRequests.map { it.userId } else emptyList()

private fun UserInfo.toMember() =
    RoomMember(
        userId = userId,
        username = username,
        isHost = isHost,
        isConnected = isConnected,
        face = face,
    )
