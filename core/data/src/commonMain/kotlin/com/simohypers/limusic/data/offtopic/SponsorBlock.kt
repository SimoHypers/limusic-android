package com.simohypers.limusic.data.offtopic

import com.simohypers.limusic.domain.mediaservice.Offtopic
import com.simohypers.limusic.domain.mediaservice.Offtopic.Part
import com.simohypers.limusic.kotlinytmusicscraper.extension.sha256
import com.simohypers.limusic.ktorext.getEngine
import com.simohypers.limusic.logger.Logger
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

/**
 * The marks [Offtopic] goes by, from SponsorBlock (sponsor.ajay.app). Only its `music_offtopic`
 * category, and only read: no votes, no submissions. It is asked by hash prefix, so it learns five
 * characters many videos share and never which one plays. The data is CC BY-NC-SA 4.0, credited in
 * the setting's text.
 */
internal object SponsorBlock {
    private const val API = "https://sponsor.ajay.app/api/skipSegments"
    private const val CATEGORY = "music_offtopic"

    /** Past this the video plays as it is: a jump this late is worse than the talk. */
    private const val TIMEOUT_MS = 3_000L

    private val json = Json { ignoreUnknownKeys = true }

    private val http by lazy {
        HttpClient(getEngine()) {
            expectSuccess = false
            install(HttpTimeout) { requestTimeoutMillis = TIMEOUT_MS }
        }
    }

    /** One request. Null when there was no answer, an empty list when nothing is marked. */
    suspend fun parts(id: String): List<Part>? =
        withContext(Dispatchers.IO) {
            try {
                val answer =
                    http.get("$API/${prefix(id)}") {
                        parameter("category", CATEGORY)
                        parameter("actionType", "skip")
                        header(HttpHeaders.UserAgent, "Limusic Android")
                    }
                when {
                    // Its way to say that no video under this prefix has any.
                    answer.status == HttpStatusCode.NotFound -> emptyList()
                    answer.status.isSuccess() -> parse(answer.bodyAsText(), id)
                    else -> null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.d("SponsorBlock", "no answer about the parts that are not music: ${e::class.simpleName}")
                null
            }
        }

    /** What is sent of a video's id: the first five characters of its SHA-256, as the service advises. */
    fun prefix(id: String): String = id.sha256().take(5)

    @Serializable
    private class Video(
        @SerialName("videoID") val id: String,
        val segments: List<Segment>,
    )

    @Serializable
    private class Segment(
        val segment: List<Double>,
        val category: String,
        val actionType: String,
        val videoDuration: Double = 0.0,
    )

    /**
     * The parts of [id] in an answer, which holds every video under the same prefix. In order, and
     * those that touch or overlap as one, if they were marked on the same cut.
     */
    fun parse(
        body: String,
        id: String,
    ): List<Part> =
        json
            .decodeFromString<List<Video>>(body)
            .filter { it.id == id }
            .flatMap { it.segments }
            .filter { it.category == CATEGORY && it.actionType == "skip" && it.segment.size == 2 }
            .map { Part(maxOf(it.segment[0], 0.0), it.segment[1], it.videoDuration) }
            .filter { it.end > it.start }
            .sortedBy { it.start }
            .fold(mutableListOf()) { parts, p ->
                val last = parts.lastOrNull()
                if (last != null && p.start < last.end + Offtopic.LEAST && abs(p.of - last.of) <= Offtopic.SAME_CUT) {
                    parts[parts.lastIndex] = last.copy(end = maxOf(last.end, p.end))
                } else {
                    parts += p
                }
                parts
            }
}
