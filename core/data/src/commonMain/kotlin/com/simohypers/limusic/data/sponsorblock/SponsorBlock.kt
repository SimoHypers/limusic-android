package com.simohypers.limusic.data.sponsorblock

import com.simohypers.limusic.domain.mediaservice.SkipKind
import com.simohypers.limusic.domain.mediaservice.Skips
import com.simohypers.limusic.domain.mediaservice.Skips.Part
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

/**
 * The marks [Skips] goes by, from SponsorBlock (sponsor.ajay.app). Only read: no votes, no
 * submissions. It is asked by hash prefix, so it learns five
 * characters many videos share and never which one plays. The data is CC BY-NC-SA 4.0, credited in
 * the setting's text.
 */
internal object SponsorBlock {
    private const val API = "https://sponsor.ajay.app/api/skipSegments"

    /**
     * The categories that are asked for, and the kind each is here. All of them every time: what is
     * asked tells nothing of the settings, and a switch needs no second request.
     */
    private val categories =
        mapOf(
            "music_offtopic" to SkipKind.OFFTOPIC,
            "sponsor" to SkipKind.SPONSOR,
            "selfpromo" to SkipKind.PROMO,
            "interaction" to SkipKind.PROMO,
            "intro" to SkipKind.INTRO,
            "outro" to SkipKind.INTRO,
        )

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
                        categories.keys.forEach { parameter("category", it) }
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
                Logger.d("SponsorBlock", "no answer about the parts to skip: ${e::class.simpleName}")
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

    /** The marks on [id] in an answer, which holds every video under the same prefix. In order. */
    fun parse(
        body: String,
        id: String,
    ): List<Part> =
        json
            .decodeFromString<List<Video>>(body)
            .filter { it.id == id }
            .flatMap { it.segments }
            .filter { it.actionType == "skip" && it.segment.size == 2 }
            .mapNotNull { s -> categories[s.category]?.let { Part(maxOf(s.segment[0], 0.0), s.segment[1], s.videoDuration, it) } }
            .filter { it.end > it.start }
            .sortedBy { it.start }
}
