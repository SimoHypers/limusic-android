package com.simohypers.limusic.domain.mediaservice

/** The switch in Settings, Playback: a DataStore string key holding "true" or "false" (default off). */
const val SKIP_OFFTOPIC_KEY = "skip_offtopic"

/**
 * The parts of a music video that are not music (the talk before the song, a scene in the middle,
 * the credits), skipped where SponsorBlock's listeners marked them. After desktop's `offtopic.rs`: a
 * change to what is decided here goes in both. The handler asks, and moves the player.
 */
class Offtopic {
    /** Seconds into the video, whatever the speed it plays at. */
    data class Part(
        val start: Double,
        val end: Double,
        /** The video's length when this was marked, 0 when not known. */
        val of: Double = 0.0,
    ) {
        operator fun contains(pos: Double) = pos >= start && pos < end
    }

    /** By video, those without any too. Null while its request is out. */
    private val known = mutableMapOf<String, List<Part>?>()

    /**
     * Where the listener went by hand and what was skipped, this play. A part one of these is in is
     * not skipped (again): were the intro, a second Previous would never reach the track before.
     */
    private val settled = mutableListOf<Double>()

    /** Seconds of this play that were jumped over, so not heard. */
    var skipped = 0.0
        private set

    /** A play starts from its beginning, of the same track or of another. */
    fun newPlay() {
        settled.clear()
        skipped = 0.0
    }

    /** Whether to ask about [id], which it then counts as: once in a run is enough. */
    fun toAsk(id: String): Boolean {
        if (id in known) return false
        known[id] = null
        return true
    }

    /** The answer about [id], null for a request that failed: it may be asked again. */
    fun answered(
        id: String,
        parts: List<Part>?,
    ) {
        if (parts == null) known.remove(id) else known[id] = parts
    }

    /** The listener went to [pos] by hand: a part they land in is played. */
    fun wentTo(pos: Double) {
        settled += pos
    }

    private fun open(id: String) = known[id].orEmpty().filter { part -> settled.none { it in part } }

    /** Seconds from [pos] in [id] to the next part to skip, 0 inside one. Null when none is ahead. */
    fun ahead(
        id: String,
        pos: Double,
    ): Double? = open(id).firstOrNull { pos < it.end }?.let { maxOf(it.start - pos, 0.0) }

    /**
     * Where to go from [pos] in [id], [secs] long. Null outside a part to skip, and for marks that
     * do not fit the video. That part is settled with this, whatever the answer is.
     */
    fun skip(
        id: String,
        pos: Double,
        secs: Double,
    ): Double? {
        val part = open(id).firstOrNull { pos in it } ?: return null
        settled += pos
        val music = secs - known[id].orEmpty().sumOf { maxOf(minOf(it.end, secs) - it.start, 0.0) }
        val sameCut = part.of <= 0 || kotlin.math.abs(part.of - secs) <= SAME_CUT
        val to = minOf(part.end, secs - TAIL)
        if (!sameCut || music < LEAST_MUSIC || to - pos < LEAST) return null
        skipped += to - pos
        return to
    }

    companion object {
        /** The least worth a jump, in seconds. Two parts with less between them are one. */
        const val LEAST = 1.0

        /** How far the video's length may be from the one a part was marked on. Further, it was cut since. */
        const val SAME_CUT = 2.0

        /**
         * A part that runs to the end is left this long before it, so that the track ends by itself
         * and everything that hangs on its end (the next track, repeat-one, the sleep timer) goes its
         * own way.
         */
        private const val TAIL = 0.5

        /** Less music than this in a video means the marks are not to be trusted. */
        private const val LEAST_MUSIC = 30.0
    }
}
