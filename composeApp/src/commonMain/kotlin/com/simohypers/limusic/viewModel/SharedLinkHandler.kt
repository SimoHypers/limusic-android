package com.simohypers.limusic.viewModel

import com.eygraber.uri.Uri
import com.simohypers.limusic.common.AppVisible
import com.simohypers.limusic.common.Config.SONG_CLICK
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.handler.MediaPlayerHandler
import com.simohypers.limusic.domain.mediaservice.handler.PlaylistType
import com.simohypers.limusic.domain.mediaservice.handler.QueueData
import com.simohypers.limusic.domain.repository.SongRepository
import com.simohypers.limusic.domain.repository.StreamRepository
import com.simohypers.limusic.domain.utils.Resource
import com.simohypers.limusic.domain.utils.toTrack
import com.simohypers.limusic.logger.Logger
import com.simohypers.limusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.shared
import org.jetbrains.compose.resources.getString

/**
 * Handles opened song links process-wide, since SharedViewModel is recreated with MainActivity and
 * links from other apps are handled without it. Every outcome is reported through [notice], or
 * through [backgroundReporter] while Limusic is off screen. Only call it from the main thread.
 */
class SharedLinkHandler(
    private val dataStoreManager: DataStoreManager,
    private val songRepository: SongRepository,
    private val streamRepository: StreamRepository,
    private val mediaPlayerHandler: MediaPlayerHandler,
    private val backgroundReporter: SharedLinkReporter?,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _pending = MutableStateFlow<PendingSharedLink?>(null)
    private var lookup: Deferred<Track?>? = null
    private val _notice = MutableStateFlow<SharedLinkNotice?>(null)
    private var lastId = 0L

    // Recent lookups, so Play now doesn't fetch the song again.
    private val found = ArrayDeque<Track>()

    /** A link awaiting the user's choice; shown as a dialog while set. */
    val pending: StateFlow<PendingSharedLink?> = _pending.asStateFlow()

    /** What was last done with a link while Limusic was on screen; shown as a banner while set. */
    val notice: StateFlow<SharedLinkNotice?> = _notice.asStateFlow()

    /** Clears [notice] only if it's still the current one. */
    fun dismiss(notice: SharedLinkNotice) {
        _notice.compareAndSet(notice, null)
    }

    /** The saved choice while something is playing, otherwise Play now. */
    suspend fun action(): String =
        if (mediaPlayerHandler.nowPlayingState.value.isNotEmpty()) {
            dataStoreManager.sharedLinkAction.first()
        } else {
            DataStoreManager.SHARED_LINK_ACTION_PLAY_NOW
        }

    /** Looks up [videoId], applies [action] and reports the outcome. */
    suspend fun handle(
        videoId: String,
        action: String,
    ) {
        complete(videoId, action, find(videoId))
    }

    /** Shows the dialog for [videoId] while its song loads. Returns the pending link's id. */
    fun ask(videoId: String): Long {
        lookup?.cancel()
        val id = ++lastId
        val job = scope.async { find(videoId) }
        lookup = job
        _pending.value = PendingSharedLink(id, videoId)
        scope.launch {
            val track = job.await()
            val song = if (track != null) SongLookup.Found(track) else SongLookup.Failed
            _pending.update { if (it?.id == id) it.copy(song = song) else it }
        }
        return id
    }

    fun setRemember(remember: Boolean) {
        _pending.update { it?.copy(remember = remember) }
    }

    /** Applies the dialog's choice, waiting for the lookup if needed. */
    fun answer(action: String) {
        val link = _pending.value ?: return
        val job = lookup ?: return
        lookup = null
        _pending.value = null
        scope.launch {
            if (link.remember) dataStoreManager.setSharedLinkAction(action)
            complete(link.videoId, action, job.await())
        }
    }

    /** Closes the dialog without doing anything, unless a newer link has replaced link [id]. */
    fun cancel(id: Long) {
        if (_pending.value?.id != id) return
        lookup?.cancel()
        lookup = null
        _pending.value = null
    }

    /** Plays [videoId] now, reporting if its song can't be found. */
    suspend fun playNow(videoId: String) {
        complete(videoId, DataStoreManager.SHARED_LINK_ACTION_PLAY_NOW, find(videoId))
    }

    /** The banner's Play now. */
    fun playNow(notice: SharedLinkNotice) {
        dismiss(notice)
        val track = notice.track ?: return
        scope.launch {
            play(track)
            userPlayed()
        }
    }

    private suspend fun complete(
        videoId: String,
        action: String,
        track: Track?,
    ) {
        if (track == null) return report(SharedLinkNotice(++lastId, videoId, null, action))
        perform(action, track)
        if (action == DataStoreManager.SHARED_LINK_ACTION_PLAY_NOW) userPlayed() else report(SharedLinkNotice(++lastId, videoId, track, action))
    }

    private suspend fun report(notice: SharedLinkNotice) {
        if (backgroundReporter != null && !AppVisible.state.value) backgroundReporter.report(notice) else _notice.value = notice
    }

    // Only plays started in Limusic open the player.
    private fun userPlayed() {
        if (AppVisible.state.value) BaseViewModel.reportUserPlay()
    }

    /** Plays [track] in a "Shared" radio queue so autoplay continues from it. */
    private suspend fun play(track: Track) {
        mediaPlayerHandler.setQueueData(
            QueueData.Data(
                listTracks = arrayListOf(track),
                firstPlayedTrack = track,
                playlistId = "RDAMVM${track.videoId}",
                playlistName = getString(Res.string.shared),
                playlistType = PlaylistType.RADIO,
                continuation = null,
            ),
        )
        mediaPlayerHandler.loadMediaItem(track, SONG_CLICK)
    }

    private suspend fun perform(
        action: String,
        track: Track,
    ) {
        when (action) {
            DataStoreManager.SHARED_LINK_ACTION_PLAY_NEXT -> mediaPlayerHandler.playNext(listOf(track), null)
            DataStoreManager.SHARED_LINK_ACTION_ADD_TO_QUEUE -> mediaPlayerHandler.addToQueue(listOf(track), null)
            else -> play(track)
        }
    }

    /** Looks the song up in the library, then YouTube. */
    private suspend fun find(videoId: String): Track? {
        found.firstOrNull { it.videoId == videoId }?.let { return it }
        val track =
            songRepository.getSongById(videoId).firstOrNull()?.toTrack()
                ?: streamRepository.getFullMetadata(videoId).firstOrNull().let { response ->
                    if (response is Resource.Success && response.data != null) {
                        response.data
                    } else {
                        Logger.w(TAG, "Load shared media item error: ${response?.message}")
                        null
                    }
                }
        if (track != null) {
            found.addFirst(track)
            if (found.size > 8) found.removeLast()
        }
        return track
    }

    private companion object {
        const val TAG = "SharedLinkHandler"
    }
}

/** The video a YouTube song link (youtube.com/watch?v=…, youtu.be/…) points at; null for any other link. */
fun songLinkVideoId(link: Uri): String? {
    val path = link.pathSegments.firstOrNull()
    return when {
        path in setOf("playlist", "channel", "c") -> null
        path == "watch" -> link.getQueryParameter("v")
        link.host == "youtu.be" -> path
        else -> null
    }
}

/** A link awaiting the dialog. [id] tells apart repeat opens of the same song. */
data class PendingSharedLink(
    val id: Long,
    val videoId: String,
    val song: SongLookup = SongLookup.Loading,
    val remember: Boolean = false,
)

sealed interface SongLookup {
    data object Loading : SongLookup

    data class Found(
        val track: Track,
    ) : SongLookup

    data object Failed : SongLookup
}

/**
 * What was done with a link; a null [track] means the lookup failed. [id] tells apart repeat opens
 * of the same song.
 */
data class SharedLinkNotice(
    val id: Long,
    val videoId: String,
    val track: Track?,
    val action: String,
)

/** Reports what was done with a link while Limusic is off screen. */
fun interface SharedLinkReporter {
    suspend fun report(notice: SharedLinkNotice)
}
