/*
 * Ported from Metrolist (GPL-3.0, the same licence as this project).
 * Metrolist Project (C) 2026 — Licensed under GPL-3.0 | See git history for contributors
 */
package com.simohypers.limusic.listentogether

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.math.max

/**
 * Maps the server's wall clock onto this device's monotonic clock.
 *
 * Limusic's server stamps times with its wall clock and its pong carries none, so each connection
 * starts from the device's own wall clock, and the times the server sends correct one that is set
 * wrong ([heard]). [elapsedRealtime] must be MONOTONIC so a later NTP step cannot make [positionAt] jump.
 */
internal class ServerClock(
    private val elapsedRealtime: () -> Long,
) {
    private val lock = SynchronizedObject()
    private var serverOffsetMs: Long? = null

    /** The server's own time has been read, so the offset is no longer this device's guess. */
    private var stamped = false

    /** Sets the offset from a server time read just now. */
    fun assumeServerTime(serverNowMs: Long) =
        synchronized(lock) {
            serverOffsetMs = serverNowMs - elapsedRealtime()
            stamped = false
        }

    /**
     * The server stamped a message [stampMs] as it sent it, and it is that much later by now. So a
     * clock behind the stamp is always wrong. One far ahead of it is this device's own, set wrong, on
     * the first stamp; after that the message was slow, and the clock stands.
     */
    fun heard(stampMs: Long) =
        synchronized(lock) {
            val heard = stampMs - elapsedRealtime()
            val ahead = serverOffsetMs?.let { it - heard }
            if (ahead == null || ahead < 0 || !stamped && ahead > MAX_TRANSIT_MS) serverOffsetMs = heard
            stamped = true
        }

    /** Server wall time now, or null until the clock has been set. */
    fun now(): Long? = synchronized(lock) { serverOffsetMs?.let { elapsedRealtime() + it } }

    /** [position] advanced by the time since [effectiveAtServerTime], while playing and once the clock is set. */
    fun positionAt(
        position: Long,
        effectiveAtServerTime: Long?,
        isPlaying: Boolean,
    ): Long {
        if (!isPlaying || effectiveAtServerTime == null || effectiveAtServerTime <= 0L) return position
        val serverNow = now() ?: return position
        return position + max(0L, serverNow - effectiveAtServerTime)
    }

    private companion object {
        /** Longer than a message takes on a slow connection; shorter than anyone hears in a room. */
        const val MAX_TRANSIT_MS = 1_000L
    }
}
