package com.simohypers.limusic.data.listentogether

import com.simohypers.limusic.common.AppVisible
import com.simohypers.limusic.common.isLocalSong
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.data.model.searchResult.songs.Album
import com.simohypers.limusic.domain.data.model.searchResult.songs.Artist
import com.simohypers.limusic.domain.data.model.searchResult.songs.Thumbnail
import com.simohypers.limusic.domain.data.model.listentogether.RoomTrack
import com.simohypers.limusic.domain.data.player.GenericMediaItem
import com.simohypers.limusic.domain.data.player.PlayerConstants
import com.simohypers.limusic.domain.mediaservice.handler.MediaPlayerHandler
import com.simohypers.limusic.domain.mediaservice.handler.QueueData
import com.simohypers.limusic.domain.mediaservice.handler.ToastType
import com.simohypers.limusic.domain.repository.ListenTogetherRepository
import com.simohypers.limusic.logger.Logger
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.simohypers.limusic.listentogether.ListenTogetherSession
import com.simohypers.limusic.listentogether.PlaybackActions
import com.simohypers.limusic.listentogether.RemoteAction
import com.simohypers.limusic.listentogether.TrackInfo

private const val PLAY_SETTLE_TIMEOUT_MS = 2_000L

/** Poll step for the settle wait; playWhenReady has no flow to collect. */
private const val PLAY_SETTLE_POLL_MS = 50L
private const val TAG = "ListenTogetherBridge"

/** What desktop's `shareable` lets through: an 11-character YouTube video id. */
private val YOUTUBE_ID = Regex("[A-Za-z0-9_-]{11}")

/**
 * Host: the queue index of a row a guest names. A guest's queue is the one it was sent: the
 * playing track at 0, then the rows after it that may cross the wire, so a row that can't is not
 * counted. With [id] the row must hold that track; a queue that moved meanwhile is searched for it,
 * and 0 is also how a guest names a track that has played.
 */
internal fun guestRow(
    ids: List<String>,
    current: Int,
    index: Int,
    id: String?,
): Int? {
    val at =
        if (index == 0) {
            current.takeIf { it in ids.indices }
        } else {
            (current + 1 until ids.size).filter { YOUTUBE_ID.matches(ids[it]) }.getOrNull(index - 1)
        }
    if (id == null) return at
    val played = if (index == 0) ids.take(current).lastIndexOf(id).takeIf { it >= 0 } else null
    return at?.takeIf { ids[it] == id } ?: played ?: (current + 1 until ids.size).firstOrNull { ids[it] == id }
}

/**
 * Guest: what goes above the host's new [track] and its [upcoming] in the queue (desktop #971), out of
 * the room's [rows] with the one at [current] playing: all that played, the one it replaces included.
 * Not when it is the same one loaded again, and when the host went back, not what is coming up once
 * more: then the rows since [track] are the ones that follow it.
 */
internal fun roomHistory(
    rows: List<Track>,
    current: Int,
    track: String,
    upcoming: List<String>,
): List<Track> {
    val played = rows.take(current + 1)
    val back =
        played.indices.lastOrNull { at ->
            val since = played.drop(at + 1).map { it.videoId }
            played[at].videoId == track && since == upcoming.take(since.size)
        }
    return if (back == null) played else played.take(back)
}

/** What the guest reacts to. A data class so `distinctUntilChanged` compares every field. */
private data class RoomSnapshot(
    val track: RoomTrack?,
    val isPlaying: Boolean,
    val position: Long,
    /** A guest's resync can answer exactly what the room already said; this still tells them apart. */
    val positionAt: Long,
    val queueIds: List<String>,
)

/**
 * Joins a Listen Together room to the local player.
 *
 * Lives in `commonMain` and talks only to [MediaPlayerHandler], which is the one interface both
 * platforms implement — Android's `MediaServiceHandlerImpl` and Desktop's
 * `JvmMediaPlayerHandlerImpl` share nothing else, so anything written against a concrete player
 * would have to be written twice and would drift.
 *
 * Direction of travel is decided entirely by who hosts:
 * - **Host** watches the local player and publishes what it does.
 * - **Guest** watches the room and applies what the host did, and publishes nothing.
 *
 * The [applyingRemote] guard is what stops those two from feeding each other: applying a remote
 * pause makes the local player report "paused", which would otherwise be published straight back
 * to the server as a fresh command.
 */
class ListenTogetherPlaybackBridge(
    /**
     * Read through the repository (domain types), written through the session (protocol types).
     *
     * The split is deliberate: reacting to a room is app logic and belongs on our own model, while
     * publishing a command is protocol detail that must not leak upward — putting
     * `sendPlaybackAction` on the domain interface would drag Metrolist's schema into domain.
     */
    private val repository: ListenTogetherRepository,
    private val session: ListenTogetherSession,
    private val handler: MediaPlayerHandler,
    private val scope: CoroutineScope,
) {
    private var started = false
    private var applyingRemote = false
    private var lastPublishedTrackId: String? = null
    private var lastAppliedTrackId: String? = null
    private var lastAppliedQueueIds: List<String> = emptyList()

    /**
     * Guest: the queue here is the room's, so the rows above the playing one are what was heard in it.
     * Not yet on joining, where they are this phone's own.
     */
    private var roomRows = false

    /** Guest: how this player keeps to the room. Main thread only, like the player. */
    private val follow = RoomFollow()

    /**
     * The guest paused this phone itself, and that holds until it plays again: room commands still
     * move it along the song and on to the next, they just don't start it. Read off the player
     * (see [notePlayerChoice]), the one thing its own button, the notification, a headset and the
     * sleep timer all go through.
     */
    private var guestPaused = false

    /** Whether this bridge last told the player to play; null before it has told it anything. */
    private var appliedPlaying: Boolean? = null

    /** The room's play flag, position and its time, as last applied; null until the first. */
    private var lastTransport: Triple<Boolean, Long, Long>? = null

    /** Idempotent: callers cannot know whether something else already started it. */
    fun start() {
        if (started) return
        started = true
        Logger.d(TAG, "Playback bridge started")
        scope.launch { suppressCrossfadeWhileInRoom() }
        scope.launch { watchRoomForGuests() }
        scope.launch { resyncGuestOnResume() }
        scope.launch { publishCurrentStateOnJoin() }
        scope.launch { publishQueueAsHost() }
        scope.launch { publishTrackChangesAsHost() }
        scope.launch { publishPlayPauseAsHost() }
        scope.launch { keepInStep() }
        scope.launch { addGuestSongsAsHost() }
        scope.launch { runGuestControlsAsHost() }
        scope.launch { followRoomRepeat() }
        scope.launch { session.admitted.collect { handler.showToast(ToastType.UserJoined(it)) } }
    }

    /**
     * Crossfade overlaps two tracks for seconds, which drifts a room apart at every transition.
     *
     * The user's own setting is left alone — this is a separate override on the player, the same
     * shape as the sleep-timer fade, so a process death mid-room cannot lose their preference.
     */
    private suspend fun suppressCrossfadeWhileInRoom() {
        repository.room
            // The role too: a host change in the room turns this phone into a guest, or back.
            .map { it.inRoom to it.isHost }
            .distinctUntilChanged()
            .collect { (inRoom, isHost) ->
                guestPaused = false
                appliedPlaying = null
                lastTransport = null
                withContext(Dispatchers.Main) {
                    handler.player.crossfadeSuppressed = inRoom
                    handler.player.roomRate = if (inRoom) 1f else null
                    // A guest follows the host's queue: no autoplay of its own, nothing saved.
                    handler.followingRoom = inRoom && !isHost
                }
                // The session asked where the room is on the way in. Once more when the first few pings
                // have timed the way there: the clock is only as good as they are.
                if (inRoom && !isHost) {
                    scope.launch {
                        delay(SYNC_AGAIN_MS)
                        repository.requestSync()
                    }
                }
                // Leaving shows as the room's own disconnect line; "restored" on every launch was noise.
                if (inRoom) Logger.i(TAG, "Crossfade suppressed for the room") else Logger.d(TAG, "Crossfade restored")
            }
    }

    /**
     * A guest may pause, and stays paused ([guestPaused]).
     *
     * An earlier version forced the guest straight back to the room's state, which made pause
     * impossible — press it and playback resumed instantly. The room is something you listen along
     * with, not something that holds your transport hostage: pausing is local and silent, and
     * pressing play again asks the server where the room actually is now, so resuming lands in the
     * right place instead of wherever this device stopped. This is what Metrolist's manager does
     * (`requestSync` — "call this when a guest presses play/pause"). The answer is what clears
     * [guestPaused]. A player that only waited for data was not paused: [step] brings that one back.
     */
    private suspend fun resyncGuestOnResume() {
        var paused = true
        handler.controlState
            .map { it.isPlaying }
            .distinctUntilChanged()
            .collect { locallyPlaying ->
                val room = repository.room.value
                if (!room.inRoom || room.isHost || applyingRemote) return@collect
                if (!locallyPlaying) {
                    paused = !handler.player.playWhenReady
                    if (paused) Logger.i(TAG, "Guest paused locally — leaving the room running")
                    return@collect
                }
                if (!paused) return@collect
                Logger.i(TAG, "Guest resumed — asking the server where the room is")
                repository.requestSync()
            }
    }

    // ─────────────────────────── guest: follow the host ───────────────────────────

    private suspend fun watchRoomForGuests() {
        repository.room
            // The queue is part of the key: without it a room state that changed ONLY its queue
            // compares equal here and is dropped, so the guest never builds the host's queue at all.
            .map {
                RoomSnapshot(
                    track = it.currentTrack,
                    isPlaying = it.isPlaying,
                    position = it.position,
                    positionAt = it.positionAt,
                    queueIds = it.queue.map { t -> t.id },
                ) to (it.inRoom && !it.isHost)
            }
            .distinctUntilChanged()
            .collect { (snapshot, shouldFollow) ->
                if (!shouldFollow) {
                    // The queue is this phone's own again, and the next room is loaded from scratch.
                    roomRows = false
                    lastAppliedTrackId = null
                    return@collect
                }
                val (track, playing, position, positionAt, queueIds) = snapshot
                Logger.i(TAG, "Room says: track=${track?.id} playing=$playing pos=$position queue=${queueIds.size}")
                applyingRemote = true
                try {
                    notePlayerChoice()
                    // Rebuild when the track changes OR when the queue behind it does — the queue
                    // can legitimately arrive while the same track keeps playing.
                    val queueChanged = queueIds != lastAppliedQueueIds
                    val trackChanged =
                        track != null && track.id.isNotBlank() && (track.id != lastAppliedTrackId || queueChanged)
                    // With guest control a pause is everyone's: once the room has paused too, this
                    // guest's own hold is spent, so the room's next play (its own included) plays here.
                    if (!trackChanged && !playing && repository.room.value.guestControl) guestPaused = false
                    val sameTrack = track?.id == lastAppliedTrackId
                    if (trackChanged && track != null) {
                        lastAppliedTrackId = track.id
                        lastAppliedQueueIds = queueIds
                        openTrack(track, sameTrack, playing)
                    }
                    // A queue-only change (the host shuffled, added, reordered) says nothing about
                    // the playhead.
                    val transport = Triple(playing, position, positionAt)
                    if (transport != lastTransport && (!trackChanged || sameTrack)) align(playing)
                    lastTransport = transport
                } catch (e: Exception) {
                    Logger.e(TAG, "Failed to apply remote state: ${e.message}")
                } finally {
                    applyingRemote = false
                }
            }
    }

    /**
     * Updates [guestPaused] from the player, before a room command is applied. Paused although this
     * bridge last said play: someone else paused it. Playing while paused: the guest pressed play.
     *
     * Safe to read here because the player's play and pause, and this collector, all run in turn
     * on the main thread: what the bridge last asked for has landed by the next room command. A
     * player that failed (idle) ignores pause, so a stream error doesn't count as the guest's pause.
     */
    private fun notePlayerChoice() {
        val wants = handler.player.playWhenReady
        if (appliedPlaying == true && !wants && handler.player.playbackState != PlayerConstants.STATE_IDLE) {
            if (!guestPaused) Logger.i(TAG, "Guest paused locally: room commands won't start it until it plays")
            guestPaused = true
        } else if (guestPaused && wants) {
            guestPaused = false
        }
    }

    /**
     * Loads a track of the room where the room is, or with [sameTrack] only the queue round it. This
     * player can be on it already, having gone on by itself at the end of the last one: then it
     * plays on and is brought in line.
     */
    private suspend fun openTrack(
        track: RoomTrack,
        sameTrack: Boolean,
        playing: Boolean,
    ) = withContext(Dispatchers.Main) {
        val player = handler.player
        val there = player.currentMediaItem?.mediaId == track.id && player.playbackState != PlayerConstants.STATE_IDLE
        val room = session.place()?.position ?: 0L
        // Decided BEFORE loading, not corrected afterwards: loading and letting a pause follow is a
        // race, and the guest wins it by starting to play in a room the host has paused.
        val play = playing && !guestPaused
        val startAt =
            when {
                sameTrack || there -> heard()
                play -> follow.aim(RoomFollow.Move.LOAD, room)
                else -> room
            }
        appliedPlaying = play
        playTrack(track, keepPosition = startAt, playWhenReady = play)
        if (there && !sameTrack) align(playing)
    }

    /** The position being heard; the last one known where the player cannot say (casting). */
    private fun heard(): Long = handler.player.run { livePosition ?: currentPosition }

    /** Guest: go where the room is, now, and play or pause as it does. */
    private suspend fun align(playing: Boolean) =
        withContext(Dispatchers.Main) {
            val player = handler.player
            val play = playing && !guestPaused
            appliedPlaying = play
            follow.moved()
            val room = session.place()?.position
            val off = if (room == null) 0L else abs(room - heard())
            // Still loading, and aimed at the room as it does: [step] sees to the rest once it runs.
            val loading = player.playWhenReady && !player.isPlaying && off < RoomFollow.SOON
            val least =
                when {
                    player.livePosition == null -> COARSE_MS
                    play -> RoomFollow.JUMP
                    // Nobody hears a jump while it is paused.
                    else -> LEAD_MS
                }
            if (!play) follow.rest()
            if (room != null && off >= least && !(play && loading)) {
                val move = if (room < player.bufferedPosition) RoomFollow.Move.SEEK else RoomFollow.Move.LOAD
                player.seekTo(if (play) follow.aim(move, room) else room)
            }
            player.roomRate = 1f
            // playWhenReady, not isPlaying: a track that is still buffering reports isPlaying=false
            // while already committed to playing, so comparing against it re-issues play() every tick
            // and, worse, lets a stale pause land on a track that was about to start.
            if (play != player.playWhenReady) {
                if (play) player.play() else player.pause()
            }
        }

    /** While in a room: a guest's player stays with it, and a host's room stays with the host's player. */
    private suspend fun keepInStep() {
        repository.room.map { it.inRoom }.distinctUntilChanged().collectLatest { inRoom ->
            if (!inRoom) return@collectLatest
            withContext(Dispatchers.Main) {
                follow.rest()
                var last: Long? = null
                while (true) {
                    // In step or paused, and with no screen on, a look a second is enough.
                    val quiet = last != null || follow.settled || session.place()?.playing != true
                    val calm = quiet && !AppVisible.state.value
                    delay(if (calm) CALM_LOOK_MS else LOOK_MS)
                    if (repository.room.value.isHost) {
                        last = lead(last)
                    } else {
                        last = null
                        step()
                    }
                }
            }
        }
    }

    /** Guest: one look at how far off the room this player is ([RoomFollow]). */
    private fun step() {
        val player = handler.player
        val room = session.place()
        val here = player.livePosition
        val follows =
            room != null && here != null && room.playing && player.isPlaying &&
                player.currentMediaItem?.mediaId == repository.room.value.currentTrack?.id &&
                // The host is about to say what comes next, or that it goes round again.
                room.position + LAST_MS < player.duration
        if (!follows) {
            follow.rest()
            player.roomRate = 1f
            return
        }
        val to = follow.tick(elapsedRealtime(), here, player.bufferedPosition, room.position)
        player.roomRate = follow.rate.toFloat()
        to?.let(player::seekTo)
    }

    /**
     * Host: a song takes a moment to be heard, a connection can stall and the user can drag the bar,
     * so the room is told where this player really is once that settles. [last]: how far off it was a
     * look ago.
     */
    private fun lead(last: Long?): Long? {
        val player = handler.player
        val room = session.place()
        // Between two songs the room is still on the one before.
        if (room == null || applyingRemote || playingLocalSong() || player.currentMediaItem?.mediaId != lastPublishedTrackId) return null
        val exact = player.livePosition != null
        val here = heard()
        val off = here - room.position
        val moved =
            if (room.playing) {
                if (!player.isPlaying) return null
                // Playing on, it goes the way of the clock; anything else is a jump.
                val change = abs(off - (last ?: return off))
                change > JUMPED_MS || (abs(off) > (if (exact) LEAD_MS else COARSE_MS) && change < (if (exact) 10L else COARSE_MS))
            } else {
                !player.playWhenReady && abs(off) > (if (exact) LEAD_MS else COARSE_MS)
            }
        if (!moved) return off
        Logger.i(TAG, "Room told: $here, off by $off")
        session.sendPlaybackAction(action = PlaybackActions.SEEK, trackId = "", position = here, trackInfo = null)
        return null
    }

    /**
     * Loads the host's track locally.
     *
     * The room only carries a videoId, so the guest resolves its own metadata and stream — which is
     * exactly why two clients on different platforms, or a SimpMusic and a Metrolist client, can
     * share a room at all: both read the same catalogue rather than shipping audio to each other.
     */
    /**
     * Loads the host's track and queue.
     *
     * Built straight from the room's own [TrackInfo], the way Metrolist's manager does
     * (`TrackInfo.toMediaMetadata().toMediaItem()`) — deliberately NOT by resolving metadata from
     * the catalogue first. Two reasons, both learned the hard way:
     *
     * 1. `Track.toGenericMediaItem()` GUESSES song-vs-video from the artwork aspect ratio and
     *    treats the `maxresdefault.jpg` fallback as video. A guest resolving its own metadata lands
     *    on that branch almost every time, ends up on the merged audio+video path, and gets video
     *    with no sound where the host has plain audio.
     * 2. A network round trip per track can hang; `first { it.data != null }` on a flow that never
     *    carries data blocks the whole collector, and with it every later room command.
     *
     * The stream itself is still resolved locally by the player — the room only ever carries ids.
     */
    private suspend fun playTrack(
        info: RoomTrack,
        keepPosition: Long = 0L,
        playWhenReady: Boolean,
    ) {
        val roomQueue = repository.room.value.queue
        // Metrolist's canonicalPlaybackQueue: the current track leads, upcoming follows, no dupes.
        val ordered =
            (listOf(info) + roomQueue.filter { it.id != info.id })
                // A path from a peer is never opened here.
                .filter { it.id.isNotBlank() && !it.id.isLocalSong() }
                .distinctBy { it.id }
        Logger.i(TAG, "Guest loading ${info.id} (${info.title}) + ${ordered.size - 1} upcoming")

        // Dispatchers.Main is mandatory, not tidiness: Media3 throws if the player is touched off
        // the main thread, and the bridge runs on the service scope (Default).
        withContext(Dispatchers.Main) {
            // The playing track carries on when only the queue changed.
            handler.followingRoom = true
            val played =
                if (roomRows) {
                    roomHistory(handler.queueData.value?.data?.listTracks.orEmpty(), handler.currentOrderIndex(), info.id, ordered.drop(1).map { it.id })
                } else {
                    emptyList()
                }
            roomRows = true
            handler.playRoomQueue(played + ordered.map { it.toRoomTrack() }, playWhenReady, keepPosition, current = played.size)
        }
    }

    /**
     * A room track as a queue row. The handler plays every row of a guest's queue as audio
     * ([MediaPlayerHandler.followingRoom]): inside a room every client must be on the same rendition,
     * and leaving it to the artwork guess is what produced video-with-no-sound on the guest.
     */
    private fun RoomTrack.toRoomTrack(): Track =
        Track(
            album = album.ifBlank { null }?.let { Album(id = "", name = it) },
            artists = artist.ifBlank { null }?.let { listOf(Artist(id = null, name = it)) },
            duration = null,
            durationSeconds = (durationMs / 1000).toInt().takeIf { it > 0 },
            isAvailable = true,
            isExplicit = false,
            likeStatus = null,
            thumbnails = thumbnail.ifBlank { null }?.let { listOf(Thumbnail(height = 544, url = it, width = 544)) },
            title = title,
            videoId = id,
            videoType = null,
            category = null,
            feedbackTokens = null,
            resultType = null,
            queuedBy = queuedBy.ifBlank { null },
        )

    // ─────────────────────────── host: publish what we do ───────────────────────────

    /**
     * Publishes what is ALREADY playing the moment we become host.
     *
     * Everything else here reacts to a *change* — a track transition, a play/pause. Someone who
     * was already listening and then opens a room produces neither, so without this the room has
     * no state at all and every guest sits in silence waiting for a command that only arrives if
     * the host happens to touch the transport. After a drop again: what changed meanwhile was lost.
     */
    private suspend fun publishCurrentStateOnJoin() {
        repository.room
            .map { it.inRoom && it.isHost && it.isConnected }
            .distinctUntilChanged()
            .collect { isHosting -> if (isHosting) withContext(Dispatchers.Main) { publishSnapshot() } }
    }

    /** Republishes the queue whenever the host's own queue changes, or its shuffle or repeat (the guests' buttons). */
    private suspend fun publishQueueAsHost() {
        combine(
            handler.queueData.map { it?.data?.listTracks?.map { t -> t.videoId }.orEmpty() },
            handler.controlState.map { it.isShuffle to it.repeatState },
        ) { ids, modes -> ids to modes }
            .distinctUntilChanged()
            .collect { (ids, _) ->
                val state = repository.room.value
                if (!state.inRoom || !state.isHost || applyingRemote || ids.isEmpty()) return@collect
                publishQueue()
            }
    }

    private fun publishQueue() {
        val data = handler.queueData.value?.data ?: return
        if (data.listTracks.isEmpty()) return
        val tracks = upcoming(data)
        val control = handler.controlState.value
        session.sendQueue(tracks, data.playlistName.orEmpty(), control.isShuffle, control.repeatState.wire())
        Logger.i(TAG, "Published queue of ${tracks.size} track(s)")
    }

    /**
     * What guests are sent, as desktop sends it: the rows after the playing one that can cross the
     * wire. A guest names rows by their place in it ([guestRow]).
     */
    private fun upcoming(data: QueueData.Data?): List<TrackInfo> =
        data?.listTracks.orEmpty()
            .drop(handler.currentOrderIndex() + 1)
            .filter { YOUTUBE_ID.matches(it.videoId) }
            .take(MAX_UPCOMING)
            .map { it.toTrackInfo() }

    /** The room isn't on this track, so its play, pause and seeks are not the room's. */
    private fun playingLocalSong() = handler.nowPlaying.value?.mediaId?.isLocalSong() == true

    private fun publishSnapshot() {
        val item = handler.nowPlaying.value ?: return
        if (item.mediaId.isBlank()) return
        lastPublishedTrackId = item.mediaId
        val data = handler.queueData.value?.data
        val control = handler.controlState.value
        val shared = item.takeIf { !it.mediaId.isLocalSong() }
        session.sendPlaybackAction(
            action = PlaybackActions.CHANGE_TRACK,
            playing = handler.player.playWhenReady,
            trackId = shared?.mediaId.orEmpty(),
            position = heard(),
            trackInfo = shared?.toTrackInfo(),
            queue = upcoming(data),
            queueTitle = data?.playlistName.orEmpty(),
            shuffle = control.isShuffle,
            repeat = control.repeatState.wire(),
        )
        Logger.i(TAG, "Published current state to the room: ${item.mediaId}")
    }

    private suspend fun publishTrackChangesAsHost() {
        handler.nowPlaying
            .filterNotNull()
            .distinctUntilChanged { old, new -> old.mediaId == new.mediaId }
            .collect { item ->
                val state = repository.room.value
                if (!state.inRoom || !state.isHost || applyingRemote) return@collect
                if (item.mediaId == lastPublishedTrackId) return@collect
                lastPublishedTrackId = item.mediaId
                Logger.i(TAG, "Host publishing track change: ${item.mediaId}")
                val data = handler.queueData.value?.data
                val control = handler.controlState.value
                // A file on this phone: the room hears that the song changed, not to what, and waits
                // for the next one, as with a desktop host.
                val shared = item.takeIf { !it.mediaId.isLocalSong() }
                val playing = handler.player.playWhenReady
                session.sendPlaybackAction(
                    action = PlaybackActions.CHANGE_TRACK,
                    playing = shared != null && playing,
                    trackId = shared?.mediaId.orEmpty(),
                    // One song running into the next is a little way in by now. More than that is
                    // still the last one's place, while this one loads.
                    position = heard().takeIf { it < STARTED_MS } ?: 0L,
                    trackInfo = shared?.toTrackInfo(),
                    queue = upcoming(data),
                    queueTitle = data?.playlistName.orEmpty(),
                    shuffle = control.isShuffle,
                    repeat = control.repeatState.wire(),
                )
                if (shared == null) {
                    handler.showToast(ToastType.LocalSongStaysHere)
                    return@collect
                }
                if (playing) return@collect
                // Whether the host is actually going to play this, decided by WAITING rather than
                // by sampling. Reading playWhenReady inline was wrong twice over: it is false while
                // a next-track buffers, and false again for a moment while the player is rebuilt
                // for a track the host picked from a list — so the PLAY that guests depend on was
                // dropped on exactly the transitions it exists for. A host who is genuinely paused
                // simply never satisfies this and the room stays paused.
                val started =
                    withTimeoutOrNull(PLAY_SETTLE_TIMEOUT_MS) {
                        // playWhenReady, not isPlaying: the intent flips the moment the load path
                        // commits, while audible playback waits for the stream URL to resolve —
                        // which can take longer than any reasonable timeout. Waiting for audio here
                        // is why picking a track still left guests paused. Polled, because
                        // playWhenReady is a plain property with no flow behind it.
                        while (!handler.player.playWhenReady && !handler.player.isPlaying) {
                            delay(PLAY_SETTLE_POLL_MS)
                        }
                    } != null
                if (started) {
                    session.sendPlaybackAction(
                        action = PlaybackActions.PLAY,
                        trackId = "",
                        position = heard(),
                        trackInfo = null,
                    )
                }
            }
    }

    private suspend fun publishPlayPauseAsHost() {
        handler.controlState
            .map { it.isPlaying }
            .distinctUntilChanged()
            .collect { isPlaying ->
                val state = repository.room.value
                if (!state.inRoom || !state.isHost || applyingRemote || playingLocalSong()) return@collect
                // A host that merely buffers reports isPlaying=false, indistinguishable from a
                // user pause — and publishing it stops the WHOLE room on one device's hiccup.
                // playWhenReady carries the intent, so a dip where the two disagree is not news.
                val intent = handler.player.playWhenReady
                if (isPlaying != intent) return@collect
                Logger.i(TAG, "Host publishing ${if (intent) "PLAY" else "PAUSE"}")
                session.sendPlaybackAction(
                    action = if (intent) PlaybackActions.PLAY else PlaybackActions.PAUSE,
                    // Deliberately EMPTY. The server rejects a play/pause whose trackId does not
                    // match the track it is holding ("stale_track") and drops it silently; sending
                    // nothing makes it fill in its own current track, which is always right.
                    trackId = "",
                    position = heard(),
                    trackInfo = null,
                )
            }
    }

    /**
     * A guest's Play next, Add to queue or tapped song, as desktop takes them: straight into the
     * queue behind earlier adds, no approval step. Approving tells the guest it went in. A track
     * that isn't a YouTube video (a file on someone's phone) can't play here and is turned down.
     */
    private suspend fun addGuestSongsAsHost() {
        val handled = mutableSetOf<String>()
        repository.room.collect { room ->
            if (!room.inRoom || !room.isHost) return@collect handled.clear()
            for (s in room.suggestions) {
                if (!handled.add(s.suggestionId)) continue
                if (!YOUTUBE_ID.matches(s.track.id)) {
                    repository.rejectSuggestion(s.suggestionId)
                    continue
                }
                repository.approveSuggestion(s.suggestionId)
                handler.playNext(listOf(s.track.toRoomTrack().copy(queuedBy = s.fromUsername)), null)
                handler.showToast(ToastType.GuestAdded(s.fromUsername, s.track.title))
                Logger.i(TAG, "Added ${s.track.id} from ${s.fromUsername}")
            }
        }
    }

    /**
     * Host: a guest's control, let through by the session's allow-list, run the way this phone's own
     * tap runs it. The usual publishing follows, so the host stays the room's only clock.
     */
    private suspend fun runGuestControlsAsHost() {
        session.guestControls.collect { action ->
            withContext(Dispatchers.Main) {
                val ids = handler.queueData.value?.data?.listTracks.orEmpty().map { it.videoId }
                val current = handler.currentOrderIndex()
                Logger.i(TAG, "Running a guest's $action")
                when (action) {
                    is RemoteAction.PlayIndex -> guestRow(ids, current, action.index, action.id)?.let { handler.playMediaItemInMediaSource(it) }
                    // The playing row stays, as for the host's own swipe.
                    is RemoteAction.Remove ->
                        guestRow(ids, current, action.index, action.id)?.takeIf { it != current }?.let { handler.removeMediaItem(it) }
                    is RemoteAction.Move -> {
                        val from = guestRow(ids, current, action.from, null)
                        val to = guestRow(ids, current, action.to, null)
                        if (from != null && to != null && from > current) handler.moveInQueue(from, to.coerceAtLeast(current + 1))
                    }
                    else -> handler.runControl(action)
                }
            }
        }
    }

    /**
     * Guest: plays on with the host's repeat. On repeat one the host loops the song and tells the
     * room nothing, so a guest went on to the next song alone. The guest's own repeat comes back
     * when it leaves; a guest who becomes host keeps the room's, which it plays on with.
     */
    private suspend fun followRoomRepeat() {
        var own: Int? = null
        repository.room
            .map { Triple(it.inRoom, it.isHost, it.repeat) }
            .distinctUntilChanged()
            .collect { (inRoom, isHost, repeat) ->
                withContext(Dispatchers.Main) {
                    when {
                        !inRoom -> {
                            own?.let { handler.player.repeatMode = it }
                            own = null
                        }
                        isHost -> own = null
                        repeat.isNotEmpty() -> {
                            if (own == null) own = handler.player.repeatMode
                            handler.player.repeatMode =
                                when (repeat) {
                                    "one" -> PlayerConstants.REPEAT_MODE_ONE
                                    "all" -> PlayerConstants.REPEAT_MODE_ALL
                                    else -> PlayerConstants.REPEAT_MODE_OFF
                                }
                        }
                    }
                }
            }
    }

    private fun RoomTrack.toProtocol(): TrackInfo =
        TrackInfo(
            id = id,
            title = title,
            artist = artist,
            album = album,
            duration = durationMs,
            thumbnail = thumbnail,
        )

    private fun Track.toTrackInfo(): TrackInfo =
        TrackInfo(
            id = videoId,
            title = title,
            artist = artists?.joinToString(", ") { it.name }.orEmpty(),
            album = album?.name.orEmpty(),
            duration = (durationSeconds?.toLong() ?: 0L) * 1000L,
            thumbnail = thumbnails?.lastOrNull()?.url.orEmpty(),
            suggestedBy = queuedBy.orEmpty(),
        )

    /** The room carries a videoId plus display metadata; the guest resolves its own stream. */
    private fun GenericMediaItem.toTrackInfo(): TrackInfo =
        TrackInfo(
            id = mediaId,
            title = metadata.title.orEmpty(),
            artist = metadata.artist.orEmpty(),
            album = metadata.albumTitle.orEmpty(),
            duration = handler.player.duration.coerceAtLeast(0L),
            thumbnail = metadata.artworkUri.orEmpty(),
            suggestedBy = handler.queueData.value?.data?.listTracks?.getOrNull(handler.currentOrderIndex())?.takeIf { it.videoId == mediaId }?.queuedBy.orEmpty(),
        )

    private companion object {
        /** How often a player in a room is looked at, and once it is in step with no screen on. */
        const val LOOK_MS = 250L
        const val CALM_LOOK_MS = 1_000L

        /** This close to its end a song is left alone. */
        const val LAST_MS = 500L

        const val STARTED_MS = 1_000L

        /** The least a host's player is off by before the room is told. */
        const val LEAD_MS = 30L

        /** More than this between two looks is a jump, and told at once. */
        const val JUMPED_MS = 1_500L

        /** For a player that only knows roughly where it is (casting): below this a seek costs more than it mends. */
        const val COARSE_MS = 750L

        const val SYNC_AGAIN_MS = 1_500L
        const val READY_BUFFER_PERCENT = 5

        /** Upcoming rows a room message carries, as desktop sends: the server caps a message's size. */
        const val MAX_UPCOMING = 50
    }
}
