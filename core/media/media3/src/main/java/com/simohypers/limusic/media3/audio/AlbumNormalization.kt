package com.simohypers.limusic.media3.audio

import com.simohypers.limusic.domain.data.player.LoudnessNormalization
import com.simohypers.limusic.domain.data.player.TrackLoudness
import com.simohypers.limusic.domain.data.player.albumEntry
import com.simohypers.limusic.logger.Logger
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * The loudness entry shared by every track of the album playing in order, so the album's own level
 * changes survive normalization.
 *
 * Locked once: at the first album track if every track's loudness is known by then, else at the
 * second, which leaves the album's loudness prefetch the whole first track to finish. Until then the
 * first track plays at its own level; if the album is still not fully known at the second, it stays
 * anchored on that level. Locking keeps an album whose loudness is still being fetched from jumping
 * in level partway through.
 *
 * The lock belongs to the identity of the id set it was taken for, so leaving the album (an empty
 * set, as while shuffled) and coming back to the same set keeps it, while a new album play, a new
 * set, locks afresh.
 */
internal class AlbumNormalization(
    private val lookup: (String) -> TrackLoudness.Entry? = TrackLoudness::get,
) {
    /** [entry] for the album [ids]; only [firstTrack]'s own until locked, while [firstTrack] is set. */
    private class State(
        val ids: Set<String>,
        val entry: TrackLoudness.Entry,
        val firstTrack: String? = null,
    )

    @Volatile
    private var ids: Set<String> = emptySet()

    private val state = AtomicReference<State?>(null)

    /** Main thread. A set other than the locked one locks again from its next album track. */
    fun setAlbum(ids: Set<String>) {
        this.ids = ids
    }

    /**
     * Playback threads. Null if [mediaId] is not in the album, or when nothing is held yet and its
     * own loudness is unknown: then the next track tries again.
     */
    fun entryFor(mediaId: String): TrackLoudness.Entry? {
        val ids = ids
        if (mediaId !in ids) return null
        while (true) {
            val raw = state.get()
            val current = raw?.takeIf { it.ids === ids }
            if (current != null && (current.firstTrack == null || current.firstTrack == mediaId)) return current.entry

            val all = ids.map(lookup)
            val known = all.count { it != null }
            val album = if (known == ids.size) albumEntry(all.filterNotNull()) else null
            val next =
                when {
                    album != null -> State(ids, album)
                    current != null -> State(ids, current.entry)
                    else -> State(ids, lookup(mediaId)?.takeIf { it.loudnessDb != null } ?: return null, firstTrack = mediaId)
                }
            if (!state.compareAndSet(raw, next)) continue
            Logger.i(
                "Playback",
                when {
                    album != null -> "album of ${ids.size} tracks locked at %.1f LUFS".format(Locale.ROOT, album.loudnessDb!! + LoudnessNormalization.YOUTUBE_REFERENCE_LUFS)
                    current != null -> "album of ${ids.size} tracks anchored on ${current.firstTrack} ($known known)"
                    else -> "album of ${ids.size} tracks: $mediaId at its own level until the second track ($known known)"
                },
            )
            return next.entry
        }
    }
}
