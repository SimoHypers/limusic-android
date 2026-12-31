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

    /** Sets the offset from a server time read just now. */
    fun assumeServerTime(serverNowMs: Long) = synchronized(lock) { serverOffsetMs = serverNowMs - elapsedRealtime() }

    /**
     * The server stamped a message [stampMs] as it sent it. The clock stands while that reads as a
     * message a moment old; one further ahead, or behind, was set wrong and the stamp takes its place.
     */
    fun heard(stampMs: Long) =
        synchronized(lock) {
            val heard = stampMs - elapsedRealtime()
            if (serverOffsetMs?.let { it - heard in 0..MAX_TRANSIT_MS } != true) serverOffsetMs = heard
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
