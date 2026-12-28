package com.simohypers.limusic.kotlinytmusicscraper.extractor

import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource

/**
 * One BotGuard run at a time, and none that hangs holds up more than one song (desktop's #613). Some
 * networks take BotGuard's connection and never answer: the song that finds out waits, and marks it
 * [stuck]. From then on a song leaves a retry running behind it, gives that [graceMs], and plays
 * without a token when it is not enough. The first run that gets through ends it. A run that fails
 * before [stuckAfterMs] (offline, a refused connection) costs little, so the next song tries again.
 *
 * Desktop waits for nothing while stuck. A phone's BotGuard is up in under a second, and the clients
 * that need no token meet more bot checks, so a network that just came back is worth the short wait.
 */
internal class BotGuardGate(
    private val budgetMs: Long,
    private val stuckAfterMs: Long,
    private val graceMs: Long,
    private val close: suspend () -> Unit,
) {
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var stuck = false
    private var retry: Job? = null

    /** [use] behind [ready], which starts BotGuard when it has to. Null when either fails or BotGuard is stuck. */
    suspend fun <T> run(
        ready: suspend () -> Unit,
        use: suspend () -> T,
    ): T? {
        if (stuck) {
            withTimeoutOrNull(graceMs) { retryBehind(ready).join() }
            if (stuck) return null
        }
        return lock.withLock {
            // Queued behind the run that hung: don't sit through another.
            if (stuck) {
                null
            } else {
                attempt {
                    ready()
                    use()
                }
            }
        }
    }

    @Synchronized
    private fun retryBehind(ready: suspend () -> Unit): Job =
        retry?.takeIf { it.isActive }
            ?: scope.launch { lock.withLock { if (stuck) attempt(ready) } }.also { retry = it }

    private suspend fun <T> attempt(block: suspend () -> T): T? {
        val started = TimeSource.Monotonic.markNow()
        return try {
            withTimeout(budgetMs) { block() }.also { stuck = false }
        } catch (e: Exception) {
            // A timeout is ours to handle; any other cancellation belongs to the caller.
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            if (started.elapsedNow().inWholeMilliseconds >= stuckAfterMs) stuck = true
            Logger.w("PoToken", "no PoToken${if (stuck) ", BotGuard hangs" else ""}: ${e.message}")
            close()
            null
        }
    }
}
