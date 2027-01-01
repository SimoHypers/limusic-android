package com.simohypers.limusic.friends

/** This much of a song has to be heard before friends see it: skipping past ten sends one, not ten. */
internal const val COUNTS = 3_000L

/** And this long after it stopped they still do: the gap before the next song is not the end of it. */
private const val LINGERS = 10_000L

/** Nobody touched the app and nothing played for this long: idle. */
private const val IDLE = 10 * 60_000L

/**
 * What friends are told this phone plays. Pure: the socket asks [step] what to say and when to ask
 * again. Every `now` is a monotonic clock in ms.
 */
internal class Presence {
    /** The song on, unless it is one friends never hear about. */
    private var track: FriendTrack? = null
    private var playing = false

    /** Somebody is there to see it: sharing is on and there is a friend. */
    private var open = false

    /** No new song goes out: the server does not know yet who is not to see it. What it has runs out. */
    private var held = false
    private var heard = 0L
    private var since: Long? = null

    /** The song the server has from us, and since when it is no longer what plays. */
    var said: String? = null
        private set
    private var over: Long? = null

    /** Hidden just now, which the server is still to hear: true drops the last song too. */
    private var hid: Boolean? = null

    /** Hidden with the last song kept. */
    private var kept = false

    /** When the app was last used, playing included. */
    private var used: Long? = null

    /** What the server was told about that. */
    var idle = false
        private set

    private fun clock(now: Long) {
        since?.let { heard += now - it }
        since = now.takeIf { playing }
        if (playing) used = now
    }

    fun song(
        next: FriendTrack?,
        now: Long,
    ) {
        clock(now)
        if (next == null || next.id != track?.id) heard = 0
        track = next
    }

    fun playing(
        on: Boolean,
        now: Long,
    ) {
        clock(now)
        playing = on
        clock(now)
    }

    fun used(now: Long) {
        used = now
    }

    /** [keep]: who turns invisible looks like somebody who left, and those keep their last song. */
    fun open(
        on: Boolean,
        keep: Boolean = false,
    ) {
        if (!on && (open || kept && !keep)) {
            said = null
            over = null
            // One that drops the last song is not taken back by a later one that would keep it.
            hid = !keep || hid == true
            kept = keep
        }
        open = on
    }

    fun hold(on: Boolean) {
        held = on
    }

    /** A new socket: the server may have let go of what it had. */
    fun connected() {
        said = null
        over = null
    }

    /** What to say now, if anything, and otherwise how many ms until there may be something. */
    data class Step(
        val say: ClientMessage?,
        val wait: Long?,
    )

    fun step(now: Long): Step {
        clock(now)
        hid?.let {
            hid = null
            return Step(ClientMessage.Stopped(forget = it), 0)
        }
        val unused = now - (used ?: now.also { used = it })
        if ((unused >= IDLE) != idle) {
            idle = !idle
            return Step(ClientMessage.Idle(idle), 0)
        }
        val song = songStep(now)
        return if (idle) song else song.copy(wait = minOf(song.wait ?: Long.MAX_VALUE, IDLE - unused))
    }

    private fun songStep(now: Long): Step {
        val on = track?.takeIf { since != null && open && !held }
        if (on != null && heard >= COUNTS) {
            over = null
            if (said == on.id) return Step(null, null)
            said = on.id
            return Step(ClientMessage.Song(on), null)
        }
        val counts = on?.let { COUNTS - heard }
        if (said == null) return Step(null, counts)
        val left = LINGERS - (now - (over ?: now.also { over = it }))
        if (left <= 0) {
            said = null
            over = null
            return Step(ClientMessage.Stopped(forget = false), counts)
        }
        return Step(null, minOf(left, counts ?: left))
    }
}

/**
 * How many ms to wait before the next try. After a socket that worked, up to 20 seconds, so a restart
 * of the server does not bring everyone back in the same second; then twice as long each time, five
 * minutes at most, by half more or less. [roll] is 0 to 1.
 */
internal fun pauseBefore(
    fails: Int,
    roll: Double,
): Long {
    if (fails == 0) return (20_000 * roll).toLong()
    val secs = minOf(1 shl fails.coerceAtMost(9), 300)
    return (secs * 1000 * (0.5 + roll)).toLong()
}
