package com.simohypers.limusic.listentogether

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/** Where a room is right now, and whether it plays. */
data class RoomPlace(
    val position: Long,
    val playing: Boolean,
)

/**
 * The server's time, read off what it stamps, and where the room is by it. This phone's own wall
 * clock is never asked: people's clocks are wrong by seconds. [elapsedRealtime] must be MONOTONIC so
 * a later NTP step cannot move a room.
 *
 * Desktop has the same (`RoomClock` in `listentogether/follow.rs`): a change goes in both.
 */
internal class ServerClock(
    private val elapsedRealtime: () -> Long,
) {
    /** The round trip of a ping, and the server's time less ours by it when its answer said one. */
    private class Trip(
        val ms: Long,
        val ahead: Long?,
    )

    /** A place in the song, and when it was there: by the server's clock, or by ours. */
    private class Spot(
        val position: Long,
        val at: Long,
        val byServer: Boolean,
        val playing: Boolean,
    )

    private val lock = SynchronizedObject()
    private val asked = ArrayDeque<Long>()

    /** The last few pings. The quickest is the one to believe, since nothing held it up. */
    private val trips = ArrayDeque<Trip>()

    /**
     * The server's time less ours as a message of its own got here, by the quickest of those. For a
     * server that does not stamp its pings.
     */
    private var aheadMs: Long? = null

    /** A new connection: the next stamp counts whatever the last one said. */
    private var renew = false
    private var spot: Spot? = null

    /** A ping goes out. */
    fun asked() = synchronized(lock) { asked.addLast(elapsedRealtime()) }

    /** It came back. [stampMs]: the server's time as it answered, 0 from one that doesn't say. */
    fun answered(stampMs: Long) =
        synchronized(lock) {
            val at = asked.removeFirstOrNull() ?: return@synchronized
            val now = elapsedRealtime()
            val trip = now - at
            trips.addLast(Trip(trip, if (stampMs > 0L) stampMs + trip / 2 - now else null))
            if (trips.size > KEPT) trips.removeFirst()
        }

    /** The connection is a new one: the way there may be another. */
    fun reconnected() =
        synchronized(lock) {
            asked.clear()
            trips.clear()
            renew = true
        }

    /** The server read its own clock as it sent a message that is here now. */
    fun sentAt(stampMs: Long) =
        synchronized(lock) {
            if (stampMs <= 0L) return@synchronized
            val ahead = stampMs - elapsedRealtime()
            aheadMs = aheadMs?.takeIf { !renew }?.coerceAtLeast(ahead) ?: ahead
            renew = false
        }

    /** What a message takes one way. */
    fun oneWay(): Long = synchronized(lock) { way() }

    /** Server wall time now, or null until it said one. */
    fun now(): Long? = synchronized(lock) { server() }

    /** The server's time as a message sent now gets there, 0 while it isn't known. */
    fun arrival(): Long = synchronized(lock) { server()?.let { it + way() } ?: 0L }

    /**
     * The room is at [position]. [stampMs]: when it was, 0 for a message that does not say, which is
     * then taken as sent just now.
     */
    fun heard(
        position: Long,
        stampMs: Long,
        playing: Boolean,
    ) = synchronized(lock) {
        spot =
            if (stampMs > 0L && server() != null) {
                Spot(position, stampMs, byServer = true, playing)
            } else {
                Spot(position, elapsedRealtime() - way(), byServer = false, playing)
            }
    }

    /** The room goes by this from now on. */
    fun said(
        position: Long,
        playing: Boolean,
    ) = synchronized(lock) { spot = Spot(position, elapsedRealtime(), byServer = false, playing) }

    /** A room nothing is known of yet. */
    fun newRoom() = synchronized(lock) { spot = null }

    /** Where the room is now. Null before it said anything. */
    fun place(): RoomPlace? =
        synchronized(lock) {
            spot?.let { s ->
                val now = if (s.byServer) server() ?: s.at else elapsedRealtime()
                RoomPlace(s.position + if (s.playing) (now - s.at).coerceAtLeast(0L) else 0L, s.playing)
            }
        }

    /** [position] advanced by the time since [effectiveAtServerTime], while playing and once the clock is set. */
    fun positionAt(
        position: Long,
        effectiveAtServerTime: Long?,
        isPlaying: Boolean,
    ): Long {
        if (!isPlaying || effectiveAtServerTime == null || effectiveAtServerTime <= 0L) return position
        val serverNow = now() ?: return position
        return position + (serverNow - effectiveAtServerTime).coerceAtLeast(0L)
    }

    private fun quickest(): Trip? = trips.minByOrNull { it.ms }

    private fun way(): Long = (quickest()?.ms ?: 0L).coerceAtMost(LONGEST_TRIP_MS) / 2

    private fun server(): Long? {
        val ahead = quickest()?.ahead ?: aheadMs?.let { it + way() } ?: return null
        return elapsedRealtime() + ahead
    }

    private companion object {
        const val KEPT = 6

        /** More than this is not the way there: a server that was busy, a phone that slept. */
        const val LONGEST_TRIP_MS = 1_000L
    }
}
