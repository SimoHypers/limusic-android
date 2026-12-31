package com.simohypers.limusic.viewModel

import androidx.lifecycle.viewModelScope
import com.simohypers.limusic.common.Config
import com.simohypers.limusic.data.friends.toFriendTrack
import com.simohypers.limusic.data.friends.toTrack
import com.simohypers.limusic.domain.data.entities.AlbumEntity
import com.simohypers.limusic.domain.data.entities.SongEntity
import com.simohypers.limusic.domain.data.model.listentogether.ListenTogetherRoom
import com.simohypers.limusic.domain.mediaservice.handler.PlaylistType
import com.simohypers.limusic.domain.mediaservice.handler.QueueData
import com.simohypers.limusic.domain.repository.CommonRepository
import com.simohypers.limusic.domain.repository.DeviceLinkRepository
import com.simohypers.limusic.domain.repository.ListenTogetherRepository
import com.simohypers.limusic.friends.Blocked
import com.simohypers.limusic.friends.Device
import com.simohypers.limusic.friends.Face
import com.simohypers.limusic.friends.Friend
import com.simohypers.limusic.friends.FriendTrack
import com.simohypers.limusic.friends.FriendsError
import com.simohypers.limusic.friends.FriendsSession
import com.simohypers.limusic.friends.FriendsView
import com.simohypers.limusic.friends.Item
import com.simohypers.limusic.friends.Link
import com.simohypers.limusic.friends.LinkOwner
import com.simohypers.limusic.friends.Status
import com.simohypers.limusic.friends.cleanCode
import com.simohypers.limusic.friends.codeInLink
import com.simohypers.limusic.friends.googleImage
import com.simohypers.limusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.added_to_queue
import limusic.composeapp.generated.resources.friends_asked
import limusic.composeapp.generated.resources.friends_err_already
import limusic.composeapp.generated.resources.friends_err_bad_name
import limusic.composeapp.generated.resources.friends_err_bad_photo
import limusic.composeapp.generated.resources.friends_err_full
import limusic.composeapp.generated.resources.friends_err_gone
import limusic.composeapp.generated.resources.friends_err_in_room
import limusic.composeapp.generated.resources.friends_err_internal
import limusic.composeapp.generated.resources.friends_err_no_room
import limusic.composeapp.generated.resources.friends_err_offline
import limusic.composeapp.generated.resources.friends_err_own
import limusic.composeapp.generated.resources.friends_err_room_gone
import limusic.composeapp.generated.resources.friends_err_slow_down
import limusic.composeapp.generated.resources.friends_err_unheard
import limusic.composeapp.generated.resources.friends_err_waiting
import limusic.composeapp.generated.resources.friends_invited_them
import limusic.composeapp.generated.resources.friends_now
import limusic.composeapp.generated.resources.friends_reported
import limusic.composeapp.generated.resources.friends_signed_out_here
import limusic.composeapp.generated.resources.friends_signed_out_note
import limusic.composeapp.generated.resources.opening_link
import limusic.composeapp.generated.resources.play_next
import org.jetbrains.compose.resources.getString
import kotlin.time.Duration.Companion.minutes

/** A sheet of Friends. */
sealed interface FriendsPage {
    data object Everyone : FriendsPage

    data class Person(
        val id: String,
    ) : FriendsPage

    data object Mine : FriendsPage

    /** Making a profile. [then]: the code of the friend whose link led here. */
    data class Setup(
        val then: String? = null,
    ) : FriendsPage

    data object Edit : FriendsPage

    /** Signing in to one, with [then] as in [Setup]. */
    data class Restore(
        val then: String? = null,
    ) : FriendsPage

    data object Add : FriendsPage

    data class Confirm(
        val code: String,
        val owner: LinkOwner,
    ) : FriendsPage

    /** Whom to send [song] to. */
    data class Send(
        val song: FriendTrack,
    ) : FriendsPage
}

/** What only the page in Settings shows. */
class FriendsAccount(
    val devices: List<Device> = emptyList(),
    val blocked: List<Blocked> = emptyList(),
    /** Null on a device that came in with another one's code. */
    val recovery: String? = null,
    /** The code another device can come in with, while it works. */
    val adding: String? = null,
) {
    // No data class: that would print the codes.
    fun copy(
        devices: List<Device> = this.devices,
        blocked: List<Blocked> = this.blocked,
        recovery: String? = this.recovery,
        adding: String? = this.adding,
    ) = FriendsAccount(devices, blocked, recovery, adding)
}

/**
 * Everything the Friends sheets do. One for the whole app: a face on Home, a link from outside and a
 * menu open the same sheets, and what was asked of the server goes on when its sheet is closed.
 */
class FriendsViewModel(
    private val session: FriendsSession,
    private val commonRepository: CommonRepository,
    private val deviceLink: DeviceLinkRepository,
    listenTogether: ListenTogetherRepository,
) : BaseViewModel() {
    val view: StateFlow<FriendsView> = session.view
    private val room = listenTogether.room

    private val _pages = MutableStateFlow(emptyList<FriendsPage>())

    /** The open sheets, each over the one before it. */
    val pages: StateFlow<List<FriendsPage>> = _pages.asStateFlow()

    private val _busy = MutableStateFlow(false)

    /** A sheet's one button waits for the server. */
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    // This profile's: another one starts without.
    private val _link = MutableStateFlow<Link?>(null)
    val link: StateFlow<Link?> = _link.asStateFlow()

    /** What plays, as friends can be sent it. */
    val playing: StateFlow<FriendTrack?> =
        mediaPlayerHandler.nowPlayingState.map { it.toFriendTrack() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** [playing] at this moment, also while nobody looks at it. */
    fun playingNow() = mediaPlayerHandler.nowPlayingState.value.toFriendTrack()

    fun open(page: FriendsPage) = _pages.update { it - page + page }

    fun close(page: FriendsPage) = _pages.update { it - page }

    fun closeAll() {
        _pages.value = emptyList()
    }

    // What went wrong is a toast in words.
    private fun act(block: suspend () -> Unit) =
        viewModelScope.launch {
            try {
                block()
            } catch (e: FriendsError) {
                makeToast(getString(words(e.code)))
            }
        }

    /** [act], one at a time: a second tap on a button that waits does nothing. */
    private fun once(block: suspend () -> Unit): Job? {
        if (!_busy.compareAndSet(expect = false, update = true)) return null
        return act(block).also { it.invokeOnCompletion { _busy.value = false } }
    }

    // --- The own profile --------------------------------------------------------------------------

    /** Makes a profile and goes on to what it is for: [then]'s owner, or the own link. */
    fun create(
        page: FriendsPage.Setup,
        name: String,
        face: Face,
        photo: ByteArray?,
    ) = once {
        session.create(name, face, sharing = true)
        _link.value = null
        // A profile without its picture is a profile all the same.
        if (photo != null) act { session.setPhoto(photo) }
        close(page)
        page.then?.let { accept(it) } ?: open(FriendsPage.Add)
    }

    /** With a recovery code, or the shorter one another device shows. */
    fun restore(
        page: FriendsPage.Restore,
        typed: String,
    ) = once {
        val code = cleanCode(typed)
        if (code.length >= RECOVERY_CODE_LENGTH) session.recover(code) else session.claim(code)
        _link.value = null
        close(page)
        page.then?.let { accept(it) }
    }

    /** Back into the profile the server signed this phone out of. */
    fun signInAgain() =
        once {
            session.signInAgain()
            _link.value = null
        }

    fun save(
        name: String,
        face: Face,
        photo: ByteArray?,
    ) = once {
        val was = view.value.me
        if (name != was.name) session.setName(name)
        if (photo != null) session.setPhoto(photo) else if (face != was.face) session.setFace(face)
        close(FriendsPage.Edit)
    }

    /** The file they picked is none. */
    fun noPicture() {
        act { throw FriendsError("bad_photo") }
    }

    fun setStatus(status: Status) = act { session.setStatus(status) }

    fun setNote(
        note: String,
        failed: () -> Unit,
    ) = act {
        try {
            session.setNote(note)
        } catch (e: FriendsError) {
            failed()
            throw e
        }
    }

    fun setSharing(on: Boolean) = act { session.setSharing(on) }

    /**
     * Covers of music they played to wear, [first] in front of them. No playlist's: that can be a
     * picture of their own, from their account.
     */
    suspend fun covers(first: String?): List<String> {
        val playing = playingNow()?.thumbnail
        val recent =
            commonRepository.getAllRecentData().firstOrNull().orEmpty().mapNotNull {
                when (it) {
                    is SongEntity -> it.thumbnails
                    is AlbumEntity -> it.thumbnails
                    else -> null
                }
            }
        return (listOf(first, playing) + recent).filterNotNull().filter(::googleImage).distinct().take(COVERS)
    }

    // --- Its page in Settings ---------------------------------------------------------------------

    private val _account = MutableStateFlow(FriendsAccount())
    val account: StateFlow<FriendsAccount> = _account.asStateFlow()

    /** Reads the page's lists. Without the server they stay as they are: the page is of use without them. */
    fun loadAccount() {
        _account.update { it.copy(recovery = session.recovery(), adding = null) }
        viewModelScope.launch {
            try {
                val devices = session.devices()
                val blocked = session.blocked()
                _account.update { it.copy(devices = devices, blocked = blocked) }
            } catch (_: FriendsError) {
            }
        }
    }

    fun newRecovery() =
        once {
            val code = session.newRecovery()
            _account.update { it.copy(recovery = code) }
        }

    /** They looked at the recovery code, or want no more reminding of it. */
    fun codeRead() {
        viewModelScope.launch { session.codeRead() }
    }

    fun addDevice() =
        once {
            val code = session.deviceCode()
            _account.update { it.copy(adding = code) }
        }

    /** [newCode] also makes a new recovery code: the one on a lost device would still work. */
    fun endDevice(
        id: String,
        newCode: Boolean,
    ) = act {
        session.endDevice(id, newCode)
        loadAccount()
    }

    fun unblock(id: String) =
        act {
            session.unblock(id)
            loadAccount()
        }

    fun signOut() = leave { if (!session.signOut()) makeToast(getString(Res.string.friends_signed_out_here)) }

    fun deleteProfile() = leave { session.delete() }

    private fun leave(how: suspend () -> Unit) =
        once {
            how()
            // The next profile here starts with nothing of this one.
            _account.value = FriendsAccount()
            _link.value = null
            closeAll()
        }

    // --- Friends ----------------------------------------------------------------------------------

    fun loadLink(fresh: Boolean = false) = act { _link.value = session.link(fresh) }

    /** Asks who a code is from, then asks the user: nobody becomes a friend by a link alone. */
    fun enter(typed: String) {
        val code = codeInLink(typed) ?: cleanCode(typed)
        if (code.isNotEmpty()) once { open(FriendsPage.Confirm(code, session.look(code))) }
    }

    /** [enter] for a link from outside the app, where no button shows that it is at work. */
    fun openLink(code: String) = act { busy(Res.string.opening_link) { open(FriendsPage.Confirm(code, session.look(code))) } }

    fun accept(page: FriendsPage.Confirm) =
        once {
            accept(page.code)
            close(page)
            close(FriendsPage.Add)
        }

    private suspend fun accept(code: String) {
        val friend = session.add(code)
        makeToast(getString(Res.string.friends_now, friend.name))
    }

    fun setShows(
        id: String,
        on: Boolean,
    ) = act { session.setShows(id, on) }

    fun report(id: String) =
        act {
            session.report(id)
            makeToast(getString(Res.string.friends_reported))
        }

    // Either ends the own link on the server: the next look makes a new one.
    fun block(id: String) =
        act {
            session.block(id)
            _link.value = null
        }

    fun remove(id: String) =
        act {
            session.remove(id)
            _link.value = null
        }

    fun markSeen() = session.markSeen()

    fun retry() = session.retry()

    // --- Songs ------------------------------------------------------------------------------------

    /** Plays it as a tap on any song does: autoplay goes on from it. */
    fun play(song: FriendTrack) {
        val track = song.toTrack()
        setQueueData(
            QueueData.Data(
                listTracks = arrayListOf(track),
                firstPlayedTrack = track,
                playlistId = "RDAMVM${song.id}",
                playlistName = "\"${song.title}\" Radio",
                playlistType = PlaylistType.RADIO,
                continuation = null,
            ),
        )
        loadMediaItem(track, type = Config.SONG_CLICK)
    }

    fun queue(
        song: FriendTrack,
        next: Boolean,
    ) = viewModelScope.launch {
        val track = listOf(song.toTrack())
        if (next) mediaPlayerHandler.playNext(track) else mediaPlayerHandler.addToQueue(track)
        makeToast(getString(if (next) Res.string.play_next else Res.string.added_to_queue))
    }

    fun dismiss(item: Item) = session.dismiss(item.id)

    private val _sent = MutableStateFlow(emptyMap<Pair<String, String>, String?>())

    /** Friend and song to what takes it back, null while it is on its way. */
    val sent: StateFlow<Map<Pair<String, String>, String?>> = _sent.asStateFlow()

    /** Asks whom to send it to. */
    fun send(song: FriendTrack) {
        // One sent earlier can be sent again, unless it is still on its way.
        _sent.update { it.filter { (key, id) -> key.second != song.id || id == null } }
        open(FriendsPage.Send(song))
    }

    /** Sends it, or takes it back when this friend has it already. */
    fun toggleSent(
        friend: Friend,
        song: FriendTrack,
    ) {
        val key = friend.id to song.id
        if (key !in _sent.value) {
            _sent.update { it + (key to null) }
            act {
                try {
                    val id = session.sendSong(listOf(friend.id), song).firstOrNull()
                    _sent.update { if (key in it) it + (key to id) else it }
                } catch (e: FriendsError) {
                    _sent.update { it - key }
                    throw e
                }
            }
            return
        }
        val id = _sent.value[key] ?: return
        _sent.update { it - key }
        act {
            try {
                session.unsend(listOf(id))
            } catch (e: FriendsError) {
                // Unless it was sent once more meanwhile.
                _sent.update { if (key in it) it else it + (key to id) }
                throw e
            }
        }
    }

    // --- Listening together -----------------------------------------------------------------------

    /** Nobody is let in while this phone is the remote of a computer: the room would open on a phone that is silent. */
    val lets: StateFlow<Boolean> = deviceLink.link.map { !it.controlling }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun canLetIn() = !deviceLink.link.value.controlling

    private val _rooms = MutableSharedFlow<String?>(extraBufferCapacity = 1)

    /** The Listen Together page is wanted: for the room this phone went into, or to ask about an invite. */
    val rooms: SharedFlow<String?> = _rooms.asSharedFlow()

    /** Asks to listen along; a second tap stops asking. */
    fun knock(friend: Friend) {
        if (friend.id in view.value.asked) return session.stopAsking(friend.id)
        act {
            session.knock(friend.id)
            makeToast(getString(Res.string.friends_asked, friend.name))
        }
    }

    fun letIn(knock: Item) = once { calling(knock.from) { session.letIn(knock) } }

    fun join(room: Item) =
        once {
            // One on a server the user does not use is put to them on that page, as every invite is.
            val ask = room.invite.takeUnless { session.join(room) }
            closeAll()
            _rooms.emit(ask)
        }

    /** In a room there is nobody to ask to listen along, only friends to call in. */
    val inRoom: StateFlow<Boolean> = room.map { it.inRoom }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), room.value.inRoom)

    /** Who was called into the room this phone hosts, each with a mark of that one call. */
    private val invited = MutableStateFlow(emptyMap<String, Any>())

    /** Whether each friend can be called into a room from here. */
    val calls: StateFlow<Map<String, Call>> =
        combine(session.view, room, invited, deviceLink.link) { view, room, invited, link ->
            view.friends.associate { it.id to callOf(it, room, it.id in invited, link.controlling) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    init {
        viewModelScope.launch {
            // Whoever was called into a room can be called into the next, and back once they left again.
            var last: String? = null
            room.map { it.roomCode to it.others() }.distinctUntilChanged().collect { (code, others) ->
                val here = view.value.friends.filter { it.name in others }.map { it.id }.toSet()
                val left = last != null && code != last
                last = code
                invited.update { if (left) emptyMap() else it - here }
            }
        }
    }

    /** Calls a friend into the room this phone hosts, which opens for it when there is none. */
    fun invite(friend: Friend) {
        if (friend.id in invited.value) return
        act {
            calling(friend.id) { session.invite(listOf(friend.id)) }
            makeToast(getString(Res.string.friends_invited_them, friend.name))
        }
    }

    /** Runs [call], which calls [id] in. They count as invited from the tap on, for as long as it stands. */
    private suspend fun calling(
        id: String,
        call: suspend () -> Unit,
    ) {
        val mark = Any()
        // Not a later call to the same friend, which stands for its own time.
        val drop = { invited.update { if (it[id] === mark) it - id else it } }
        invited.update { it + (id to mark) }
        try {
            call()
        } catch (e: FriendsError) {
            drop()
            throw e
        }
        viewModelScope.launch {
            delay(INVITE_LASTS)
            drop()
        }
    }

    private companion object {
        /** Letters of a recovery code; one for another device is shorter. */
        const val RECOVERY_CODE_LENGTH = 24
        const val COVERS = 7

        /** The server drops one after this. */
        val INVITE_LASTS = 10.minutes
    }
}

/** Whether a friend can be called into a room from this phone. */
enum class Call {
    /** Not into a room somebody else holds, or from a phone that is only a remote. */
    No,
    Can,
    Called,

    /** They are in it. */
    Here,
}

/** Who else is in the room, by name, which is all a room has. A friend can have the user's own. */
private fun ListenTogetherRoom.others() = members.filter { it.userId != selfUserId && it.isConnected }.map { it.username }

internal fun callOf(
    friend: Friend,
    room: ListenTogetherRoom,
    invited: Boolean,
    controlling: Boolean,
) = when {
    friend.name in room.others() -> Call.Here
    controlling || room.inRoom && !room.isHost -> Call.No
    invited -> Call.Called
    // Waiting at somebody's door: a room of our own would end that.
    room.pendingJoinCode != null -> Call.No
    else -> Call.Can
}

/** What an error of the friends server means. */
private fun words(code: String) =
    when (code) {
        "offline" -> Res.string.friends_err_offline
        "bad_name" -> Res.string.friends_err_bad_name
        "bad_photo" -> Res.string.friends_err_bad_photo
        "slow_down" -> Res.string.friends_err_slow_down
        "waiting" -> Res.string.friends_err_waiting
        "gone" -> Res.string.friends_err_gone
        "own" -> Res.string.friends_err_own
        "already" -> Res.string.friends_err_already
        "full" -> Res.string.friends_err_full
        "in_room" -> Res.string.friends_err_in_room
        "no_room" -> Res.string.friends_err_no_room
        "room_gone" -> Res.string.friends_err_room_gone
        "signed_out" -> Res.string.friends_signed_out_note
        "unheard" -> Res.string.friends_err_unheard
        else -> Res.string.friends_err_internal
    }
