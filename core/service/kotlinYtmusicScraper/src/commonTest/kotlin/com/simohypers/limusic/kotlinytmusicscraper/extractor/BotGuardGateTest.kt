package com.simohypers.limusic.kotlinytmusicscraper.extractor

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.measureTime

class BotGuardGateTest {
    private var closed = 0
    private val gate = BotGuardGate(budgetMs = 1_000, stuckAfterMs = 300, graceMs = 100) { closed++ }

    // A network that takes BotGuard's connection and never answers: one song pays for finding out.
    @Test
    fun aHungRunCostsOneWaitAndIsRetriedBehindTheNextSong() =
        runBlocking {
            var runs = 0
            val hang: suspend () -> Unit = {
                runs++
                awaitCancellation()
            }
            // Two songs ask at once: whoever queued behind the hung run is let go, not made to wait again.
            val both =
                measureTime {
                    val first = async { gate.run(hang) { "token" } }
                    delay(50)
                    assertNull(gate.run(hang) { "token" })
                    assertNull(first.await())
                }
            assertTrue(both.inWholeMilliseconds < 1_600, "waited $both")
            assertEquals(1, runs)
            assertEquals(1, closed)

            val next = measureTime { assertNull(gate.run(hang) { "token" }) }
            assertTrue(next.inWholeMilliseconds < 600, "a song waited $next")
            assertEquals(2, runs, "a retry runs behind it")
            assertNull(gate.run(hang) { "token" })
            assertEquals(2, runs, "one at a time")
        }

    @Test
    fun theRetryThatGetsThroughBringsTheTokenBack() =
        runBlocking {
            assertNull(gate.run({ awaitCancellation() }) { "token" })
            // Back within the grace: this very song has its token.
            assertEquals("token", gate.run({}) { "token" })
            // And nothing is stuck any more: a slower run is waited for.
            assertEquals("token", gate.run({ delay(200) }) { "token" })
        }

    // Offline fails at once, so the next song tries again itself.
    @Test
    fun aRunThatFailsFastIsNotStuck() =
        runBlocking {
            assertNull(gate.run({ error("no network") }) { "token" })
            val asked = CompletableDeferred<Unit>()
            assertEquals("token", gate.run({ delay(200).also { asked.complete(Unit) } }) { "token" })
            assertTrue(asked.isCompleted)
        }
}
