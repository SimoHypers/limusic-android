package com.simohypers.limusic.data.listentogether

import kotlin.math.abs

/**
 * How a guest's player keeps to the room: far off it jumps, close by it plays a touch faster or
 * slower, which nobody hears. A jump aims past the room by what the last one took to be heard.
 * All times in ms, and no clock of its own, so a test can run it.
 *
 * Desktop has the same (`Follow` in `listentogether/follow.rs`): a change goes in both.
 */
internal class RoomFollow {
    /** Something this player does that takes a while before it is heard. */
    enum class Move {
        /** Open the song, or ask for another part of it. */
        LOAD,

        /** To audio that is here. */
        SEEK,
    }

    /** The last read, to tell a player that runs from one that waits for data. */
    private var last: Pair<Long, Long>? = null

    /** Reads since it started, and how many of the last ones in a row ran with the clock. */
    private var reads = 0
    private var exact = 0

    /** Asked for and not heard yet. */
    private var pending: Move? = null
    private val costs = longArrayOf(300, 100)
    private val known = booleanArrayOf(false, false)
    private var wait = WAIT
    private var next: Long? = null

    /** Since when it is close enough to need no jump. */
    private var calm: Long? = null

    /** The speed to play at now. */
    var rate = 1.0
        private set

    /** In step and nothing going on: a look now and then is enough. */
    val settled get() = rate == 1.0 && pending == null && last != null && wait == WAIT

    /** Where to aim so that the player is at [target] by the time it is heard. */
    fun aim(
        how: Move,
        target: Long,
    ): Long {
        pending = how
        rest()
        return target + costs[how.ordinal]
    }

    /** Paused, stopped, or not following: nothing read before counts any more. */
    fun rest() {
        last = null
        reads = 0
        exact = 0
        rate = 1.0
    }

    /** The host moved: the next jump need not wait for the last ones to settle. */
    fun moved() {
        next = null
        wait = WAIT
    }

    /**
     * One look, several a second: the player is at [here] with the audio up to [ready], the room at
     * [target]. Returns where to jump, when it should; that is taken as done.
     */
    fun tick(
        now: Long,
        here: Long,
        ready: Long,
        target: Long,
    ): Long? {
        val slip = last?.let { (at, was) -> abs(here - was - (now - at) * rate) }
        last = now to here
        if (slip == null) return null
        reads++
        exact = if (slip < EXACT) exact + 1 else 0
        if (slip >= STEADY) return null
        val off = target - here
        // Just started, a player says roughly where it is and gets it right within a second.
        if (exact < SURE && reads < SURE_ANYWAY && abs(off) < FAR) return null
        // What is left over is what the last jump took longer, or shorter, than it was given. No two
        // take the same, so once there is one to go by the next ones only pull it their way.
        pending?.ordinal?.let {
            costs[it] = (costs[it] + if (known[it]) off / 2 else off).coerceIn(0L, 3_000L)
            known[it] = true
        }
        pending = null
        if (abs(off) >= JUMP) {
            calm = null
            val there = target + costs[Move.SEEK.ordinal] < ready
            if (next.let { it == null || now >= it } && (there || off > SOON)) {
                next = now + wait
                wait = (wait * 2).coerceAtMost(WAIT_MAX)
                return aim(if (there) Move.SEEK else Move.LOAD, target)
            }
        } else if (now - (calm ?: now.also { calm = it }) >= CALM) {
            wait = WAIT
        }
        // Once started, on until it is there: stopping at the edge would start it again and again.
        val near = if (rate == 1.0) NUDGE else 4L
        rate =
            when {
                abs(off) < near || (rate - 1.0) * off < 0 -> 1.0
                off > 0 -> 1.0 + RATE
                else -> 1.0 - RATE
            }
        return null
    }

    companion object {
        /** The least time off that a jump mends. A nudge takes this back in 6 s, and further apart in one room sounds like an echo. */
        const val JUMP = 60L

        /** The least time off that is mended at all: two rooms apart nobody hears less. */
        const val NUDGE = 15L

        /** How much faster or slower a nudge plays. A sixth of a semitone, the pitch moves with it. */
        private const val RATE = 0.01

        /**
         * Up to this far off, a jump waits for the audio it goes to: that is on its way already, and
         * asking for it again takes longer than the wait.
         */
        const val SOON = 5_000L

        /** How far two reads of a player may be from the time between them for it to count as running. */
        private const val STEADY = 30.0

        /** And for the reads to be exact, this many in a row; or this many at all, from a player that never is. */
        private const val EXACT = 8.0
        private const val SURE = 3
        private const val SURE_ANYWAY = 12

        /** This far off needs no exact read. */
        private const val FAR = 500L

        /**
         * Between a jump and the next one, doubled each time until the player stays in step for
         * [CALM]: a connection that cannot keep up, or a phone that is vague about what is being
         * heard, would otherwise skip all the time.
         */
        private const val WAIT = 1_500L
        private const val WAIT_MAX = 60_000L
        private const val CALM = 5_000L
    }
}
