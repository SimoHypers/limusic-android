package com.simohypers.limusic.domain.mediaservice

import kotlin.math.abs

/** The first switch of Settings, Playback, SponsorBlock: a DataStore string key holding "true" or "false" (default off). */
const val SPONSORBLOCK_KEY = "sponsorblock"

/** Whether to tell of a skip, and whether the seek bars show the parts (both default on). */
const val SPONSORBLOCK_SAY_KEY = "sponsorblock_say"
const val SPONSORBLOCK_BAR_KEY = "sponsorblock_bar"

/** What a part is, and the switch it has in Settings. */
enum class SkipKind(
    val key: String,
    val default: Boolean,
) {
    OFFTOPIC("skip_offtopic", true),
    SPONSOR("skip_sponsor", true),
    PROMO("skip_promo", true),
    INTRO("skip_intro", false),
    ;

    /** Whether it is looked for in an episode, or else in a music video, whose intro can be the song's own. */
    fun fits(episode: Boolean): Boolean =
        when (this) {
            OFFTOPIC -> !episode
            INTRO -> episode
            SPONSOR, PROMO -> true
        }
}

/**
 * The parts of a music video or a podcast's episode to skip, where SponsorBlock's listeners marked
 * them. After desktop's `sponsorblock.rs`: a change to what is decided here goes in both. The
 * handler asks, and moves the player.
 */
class Skips {
    /** Seconds into the video, whatever the speed it plays at. */
    data class Part(
        val start: Double,
        val end: Double,
        /** The video's length when this was marked, 0 when not known. */
        val of: Double = 0.0,
        val kind: SkipKind = SkipKind.OFFTOPIC,
    ) {
        operator fun contains(pos: Double) = pos >= start && pos < end

        /** Where a skip of it from [pos] goes in a video of [secs]. Null when it was marked on another cut, or is not worth a jump. */
        fun skipTo(
            pos: Double,
            secs: Double,
        ): Double? {
            val sameCut = of <= 0 || abs(of - secs) <= SAME_CUT
            val to = minOf(end, secs - TAIL)
            return to.takeIf { sameCut && to - pos >= LEAST }
        }
    }

    /** A skip that was made in [id], from one moment to another. */
    data class Skipped(
        val id: String,
        val kind: SkipKind,
        val from: Double,
        val to: Double,
    ) {
        /** Long enough to say a word about. */
        val told get() = to - from >= TOLD
    }

    /** A video or an episode that was asked about. [parts] is null while its request is out. */
    private class Marks(
        val episode: Boolean,
        val parts: List<Part>?,
    )

    /** Every mark by video, those without any too. */
    private val known = mutableMapOf<String, Marks>()

    /** What is skipped, where it fits. */
    var kinds: Set<SkipKind> = emptySet()
        set(value) {
            field = value
            picked = null
        }

    /** The parts last asked for, with whose they are. */
    private var picked: Pair<String, List<Part>>? = null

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
    fun toAsk(
        id: String,
        episode: Boolean,
    ): Boolean {
        if (id in known) return false
        known[id] = Marks(episode, null)
        return true
    }

    /** The answer about [id], null for a request that failed: it may be asked again. */
    fun answered(
        id: String,
        parts: List<Part>?,
    ) {
        val asked = known.remove(id) ?: return
        if (parts != null) known[id] = Marks(asked.episode, parts)
        picked = null
    }

    /**
     * The listener went from [from] to [pos] in [id] by hand: a part they land in is played. Except
     * when an episode's skip forward lands in one: that was to get past it.
     */
    fun wentTo(
        id: String?,
        from: Double,
        pos: Double,
    ) {
        val stepped = known[id]?.episode == true && pos > from && pos <= from + STEP
        if (!stepped) settled += pos
    }

    /** The parts of [id] of the kinds that are skipped. */
    private fun parts(id: String): List<Part> {
        picked?.let { (of, parts) -> if (of == id) return parts }
        val marks = known[id] ?: return emptyList()
        return join(marks.parts.orEmpty().filter { it.kind in kinds && it.kind.fits(marks.episode) }).also { picked = id to it }
    }

    private fun open(id: String) = parts(id).filter { part -> settled.none { it in part } }

    /** Whether the marks leave enough of a track of [secs] to be believed. */
    private fun trusted(
        id: String,
        secs: Double,
    ) = secs - parts(id).sumOf { maxOf(minOf(it.end, secs) - it.start, 0.0) } >= LEAST_MUSIC

    /** What a seek bar shows of [id], [secs] long: the parts that will be skipped, in order. */
    fun shown(
        id: String,
        secs: Double,
    ): List<Part> = if (trusted(id, secs)) parts(id).filter { it.skipTo(it.start, secs) != null } else emptyList()

    /** Seconds from [pos] in [id] to the next part to skip, 0 inside one. Null when none is ahead. */
    fun ahead(
        id: String,
        pos: Double,
    ): Double? = open(id).firstOrNull { pos < it.end }?.let { maxOf(it.start - pos, 0.0) }

    /**
     * The skip to make at [pos] in [id], [secs] long. Null outside a part to skip, and for marks that
     * do not fit the video. That part is settled with this, whatever the answer is.
     */
    fun skip(
        id: String,
        pos: Double,
        secs: Double,
    ): Skipped? {
        val part = open(id).firstOrNull { pos in it } ?: return null
        settled += pos
        val to = part.skipTo(pos, secs)?.takeIf { trusted(id, secs) } ?: return null
        skipped += to - pos
        return Skipped(id, part.kind, pos, to)
    }

    companion object {
        /** The least worth a jump, in seconds. Two parts with less between them are one. */
        private const val LEAST = 1.0

        /** How far the video's length may be from the one a part was marked on. Further, it was cut since. */
        private const val SAME_CUT = 2.0

        /**
         * A part that runs to the end is left this long before it, so that the track ends by itself
         * and everything that hangs on its end (the next track, repeat-one, the sleep timer) goes its
         * own way.
         */
        private const val TAIL = 0.5

        /** Less than this left of a video means the marks are not to be trusted. */
        private const val LEAST_MUSIC = 30.0

        /** The shortest skip that is told of. */
        private const val TOLD = 5.0

        /** How far ahead a jump in an episode still counts as its skip forward. */
        private const val STEP = 60.0

        /**
         * Marks in order with those that touch or overlap as one, if they were made on the same cut.
         * It goes by the kind of its longest.
         */
        private fun join(marks: List<Part>): List<Part> {
            val parts = mutableListOf<Part>()
            var longest = 0.0
            for (p in marks) {
                val last = parts.lastOrNull()
                val length = p.end - p.start
                if (last != null && p.start < last.end + LEAST && abs(p.of - last.of) <= SAME_CUT) {
                    parts[parts.lastIndex] = last.copy(end = maxOf(last.end, p.end), kind = if (length > longest) p.kind else last.kind)
                    longest = maxOf(longest, length)
                } else {
                    parts += p
                    longest = length
                }
            }
            return parts
        }
    }
}
