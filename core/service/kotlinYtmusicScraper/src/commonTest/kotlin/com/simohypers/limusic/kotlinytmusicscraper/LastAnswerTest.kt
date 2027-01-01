package com.simohypers.limusic.kotlinytmusicscraper

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.callContext
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration

/** A song's watch page is asked for once, however many read it, and its like is never an old one. */
class LastAnswerTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val asked = mutableListOf<String>()

    @Test
    fun theSecondReaderAsksNothing() =
        runBlocking {
            val pages = LastAnswer<String, Int>(scope) { asked += it; asked.size }
            assertEquals(1, pages.get("a", fresh = true))
            assertEquals(1, pages.get("a"))
            assertEquals(2, pages.get("b"))
            assertEquals(listOf("a", "b"), asked)
        }

    @Test
    fun theLikeIsReadAnewAndTheOthersGetThatOne() =
        runBlocking {
            val pages = LastAnswer<String, Int>(scope) { asked += it; asked.size }
            pages.get("a")
            assertEquals(2, pages.get("a", fresh = true))
            assertEquals(2, pages.get("a"))
        }

    @Test
    fun whoComesWhileItIsAskedWaitsForIt() =
        runBlocking {
            val answer = CompletableDeferred<Int>()
            val pages = LastAnswer<String, Int>(scope) { asked += it; answer.await() }
            val both = List(2) { async { pages.get("a") } }
            yield()
            answer.complete(7)
            assertEquals(listOf(7, 7), both.map { it.await() })
            assertEquals(listOf("a"), asked)
        }

    /** The first to ask may leave (its screen closed): the others still get their answer. */
    @Test
    fun whoLeavesDoesNotTakeItAlong() =
        runBlocking {
            val answer = CompletableDeferred<Int>()
            val pages = LastAnswer<String, Int>(scope) { answer.await() }
            val first = async { pages.get("a") }
            yield()
            val second = async { pages.get("a") }
            yield()
            first.cancel()
            answer.complete(7)
            assertEquals(7, second.await())
        }

    @Test
    fun aFailureIsAskedAgain() =
        runBlocking {
            val pages = LastAnswer<String, Int>(scope) { asked += it; if (asked.size == 1) error("no network") else asked.size }
            assertTrue(runCatching { pages.get("a") }.isFailure)
            assertEquals(2, pages.get("a"))
        }

    @Test
    fun anOldAnswerIsAskedAgain() =
        runBlocking {
            val pages = LastAnswer<String, Int>(scope, keep = Duration.ZERO) { asked += it; asked.size }
            pages.get("a")
            assertEquals(2, pages.get("a"))
        }

    /** Each reader takes its own shape out of the one answer. */
    @Test
    fun anAnswerIsReadTwice() =
        runBlocking {
            val engine =
                object : HttpClientEngineBase("page") {
                    override val config = HttpClientEngineConfig()

                    @InternalAPI
                    override suspend fun execute(data: HttpRequestData) =
                        HttpResponseData(HttpStatusCode.OK, GMTDate(), headersOf(), HttpProtocolVersion.HTTP_1_1, ByteReadChannel("page"), callContext())
                }
            val pages = LastAnswer<String, HttpResponse>(scope) { HttpClient(engine).post("https://music.youtube.com/") }
            assertEquals("page", pages.get("a").body<String>())
            assertEquals("page", pages.get("a").body<ByteArray>().decodeToString())
        }
}
