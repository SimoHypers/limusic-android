package com.simohypers.limusic.domain.data.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * What this run of the app knows about each track's loudness, read by the audio pipeline when a
 * track starts. Filled from the stored formats the first time a track is opened, and from every
 * resolved player response.
 *
 * In memory, like [LiveStreamRegistry]: the database holds the facts, this only saves the audio
 * thread from reading them.
 */
object TrackLoudness {
    data class Entry(
        /** YouTube's `loudnessDb`: integrated loudness relative to [LoudnessNormalization.YOUTUBE_REFERENCE_LUFS]. */
        val loudnessDb: Float? = null,
        val lengthSeconds: Int? = null,
    )

    private val entries = MutableStateFlow<Map<String, Entry>>(emptyMap())

    /** True once anything was recorded for [videoId], even an answer with no loudness in it. */
    fun isKnown(videoId: String): Boolean = videoId in entries.value

    fun get(videoId: String): Entry? = entries.value[videoId]

    /** A null [loudnessDb] or [lengthSeconds] keeps a value recorded earlier. */
    fun record(
        videoId: String,
        loudnessDb: Float?,
        lengthSeconds: Int?,
    ) = entries.update {
        val old = it[videoId] ?: Entry()
        it + (
            videoId to
                Entry(
                    loudnessDb = loudnessDb ?: old.loudnessDb,
                    lengthSeconds = lengthSeconds ?: old.lengthSeconds,
                )
        )
    }

    /** Records what the database holds for [videoId]. */
    fun recordStored(
        videoId: String,
        stored: Entry,
    ) = record(videoId, stored.loudnessDb, stored.lengthSeconds)
}