package com.simohypers.limusic.kotlinytmusicscraper

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.callContext
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** A refused playlist edit is sent once more after the sign-in was renewed, and never a third time. */
class RefusedEditTest {
    /** Answers with [answers] in turn, the last one for good. */
    private class Answers(
        private val answers: List<Int>,
    ) : HttpClientEngineBase("answers") {
        override val config = HttpClientEngineConfig()
        var requests = 0

        @InternalAPI
        override suspend fun execute(data: HttpRequestData): HttpResponseData {
            val status = answers[minOf(requests++, answers.lastIndex)]
            return HttpResponseData(
                HttpStatusCode.fromValue(status),
                GMTDate(),
                headersOf(),
                HttpProtocolVersion.HTTP_1_1,
                ByteReadChannel("STATUS_SUCCEEDED"),
                callContext(),
            )
        }
    }

    private class Outcome(
        val result: Result<String>,
        val requests: Int,
        val renewals: Int,
    ) {
        val refusedWith get() = assertIs<ClientRequestException>(result.exceptionOrNull()).response.status.value
    }

    private fun edit(
        vararg answers: Int,
        renewed: Boolean,
    ): Outcome =
        runBlocking {
            val engine = Answers(answers.toList())
            // As the app's own client: a refusal throws.
            val client = HttpClient(engine) { expectSuccess = true }
            var renewals = 0
            val renew = suspend {
                renewals++
                renewed
            }
            val result =
                runCatching {
                    sendRenewing(renew) { client.post("https://music.youtube.com/youtubei/v1/browse/edit_playlist") }.bodyAsText()
                }
            Outcome(result, engine.requests, renewals)
        }

    @Test
    fun aStaleSignInIsRenewedAndTheEditGoesIn() {
        for (refusal in listOf(401, 403)) {
            val edit = edit(refusal, 200, renewed = true)
            assertEquals("STATUS_SUCCEEDED", edit.result.getOrThrow())
            assertEquals(2, edit.requests)
            assertEquals(1, edit.renewals)
        }
    }

    @Test
    fun someoneElsesPlaylistIsRefusedAfterTwoRequests() {
        val edit = edit(403, renewed = true)
        assertEquals(403, edit.refusedWith)
        assertEquals(2, edit.requests)
        assertEquals(1, edit.renewals)
    }

    @Test
    fun withoutARenewalTheEditIsNotSentAgain() {
        val edit = edit(403, 200, renewed = false)
        assertEquals(403, edit.refusedWith)
        assertEquals(1, edit.requests)
    }

    @Test
    fun anyOtherAnswerLeavesTheSignInAlone() {
        for (status in listOf(400, 404, 429)) {
            val edit = edit(status, 200, renewed = true)
            assertEquals(status, edit.refusedWith)
            assertEquals(1, edit.requests)
            assertEquals(0, edit.renewals)
        }
        assertEquals(1, edit(200, renewed = true).requests)
    }
}
