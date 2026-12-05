package com.simohypers.limusic.domain.repository

import com.simohypers.limusic.domain.data.entities.NewFormatEntity
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.data.player.TrackLoudness
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.utils.Resource
import kotlinx.coroutines.flow.Flow

interface StreamRepository {
    suspend fun insertNewFormat(newFormat: NewFormatEntity)

    fun getNewFormat(videoId: String): Flow<NewFormatEntity?>

    suspend fun getFormatFlow(videoId: String): Flow<NewFormatEntity?>

    /** Everything stored about [videoId]'s loudness. Null when nothing is. */
    suspend fun getLoudnessFacts(videoId: String): TrackLoudness.Entry?

    fun getStream(
        dataStoreManager: DataStoreManager,
        videoId: String,
        isDownloading: Boolean,
        isVideo: Boolean,
        muxed: Boolean = false, // m3u8 or mp4 (both contain audio and video)
    ): Flow<String?>

    /**
     * Fetches [videoId]'s player response in the background to learn its loudness, as [getStream]
     * does for plain audio playback, storing the same format row. Prefetching must never block
     * playback: unlike [getStream] it records nothing about refusals, unreachable streams, live
     * broadcasts or HLS fallbacks, and a failure is only logged. False when the request failed; for a
     * live broadcast or HLS fallback only the loudness is kept, with no format row.
     */
    suspend fun prefetchLoudness(
        dataStoreManager: DataStoreManager,
        videoId: String,
    ): Boolean

    /**
     * The watch-history ping for a play; emits the HTTP status, 0 on failure. With [params] it is
     * a watch-time report to the play's watch-time URL ([com.simohypers.limusic.domain.mediaservice.WatchTime]).
     */
    fun initPlayback(
        playback: String,
        cpn: String,
        playlistId: String?,
        params: Map<String, String>? = null,
    ): Flow<Int>

    /**
     * The tracking block for a play of [videoId], used once (desktop #764): the stream's own, taken
     * off its format row, else a fresh one when an earlier play spent it or it expired. Null when
     * YouTube gave none.
     */
    suspend fun takePlaybackPing(videoId: String): PlaybackPing?


    fun getFullMetadata(videoId: String): Flow<Resource<Track>>

    fun is403Url(url: String): Flow<Boolean>

    suspend fun invalidateFormat(videoId: String)

    /**
     * Which client produced this video's stream, for the info sheet: this run's resolve, else what
     * [streamUrl] (the saved URL it plays from) names. Null when neither says.
     */
    fun getExtractSource(
        videoId: String,
        streamUrl: String?,
    ): String?
}
/** Where a play registers in watch history ([url]) and reports its watch time, and its cpn. */
data class PlaybackPing(
    val url: String,
    val watchtimeUrl: String?,
    val cpn: String,
)
