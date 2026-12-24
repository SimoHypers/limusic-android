package com.simohypers.limusic.domain.utils

import com.simohypers.limusic.domain.data.model.browse.album.Track

/** Rows on the shelf at once, like desktop. YouTube's own shelf comes in sevens, a radio page in fifties. */
private const val SHOWN = 10

/** The songs suggested under a playlist you own. */
data class SuggestionShelf(
    /** On screen. */
    val items: List<Track> = emptyList(),
    /** Fetched and not shown yet. */
    private val pool: List<Track> = emptyList(),
    /** Everything fetched so far: radio pages overlap, and no song should come round twice. */
    private val seen: Set<String> = emptySet(),
) {
    /** Nothing left to show without asking YouTube again. */
    val dry: Boolean get() = pool.isEmpty()

    /** Takes in a fetched [batch], without songs offered before or already [inPlaylist]. */
    fun stock(
        batch: List<Track>,
        inPlaylist: Set<String>,
    ): SuggestionShelf {
        val fresh = batch.filter { it.videoId !in seen && it.videoId !in inPlaylist }.distinctBy { it.videoId }
        return copy(pool = pool + fresh, seen = seen + batch.map { it.videoId })
    }

    /** The next rows, in place of the ones on screen. */
    fun deal(): SuggestionShelf = copy(items = pool.take(SHOWN), pool = pool.drop(SHOWN))

    /** [videoId] went into the playlist: the next song fetched gets its place, or it closes. */
    fun take(videoId: String): SuggestionShelf {
        if (items.none { it.videoId == videoId }) return this
        return copy(items = items.mapNotNull { if (it.videoId == videoId) pool.firstOrNull() else it }, pool = pool.drop(1))
    }
}
