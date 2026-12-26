package com.simohypers.limusic.domain.data.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Videos whose last stream lookup got no answer at all: no network, or a network that died on the
 * way. The opposite of [PlaybackRefusals], where YouTube did answer, with a no. The stream resolvers
 * read it to tell the player "try again when you can" instead of "this song cannot play".
 */
@OptIn(ExperimentalTime::class)
object UnreachableStreams {
    private val ids = MutableStateFlow<Set<String>>(emptySet())

    /**
     * The ones YouTube itself answered for while every audio server behind their streams stayed
     * silent, and when. Emptied by the first audio server that answers for any song, so a second
     * entry means it is not about one song's server.
     */
    private val silent = MutableStateFlow<Map<String, Instant>>(emptyMap())

    fun mark(videoId: String) {
        ids.update { it + videoId }
        silent.update { it - videoId }
    }

    fun markSilent(videoId: String) {
        ids.update { it + videoId }
        val now = Clock.System.now()
        silent.update { all -> all.filterValues { now - it < SILENCE_KEPT } + (videoId to now) }
    }

    fun clear(videoId: String) {
        ids.update { it - videoId }
        silent.update { it - videoId }
    }

    fun audioServerAnswered() {
        silent.value = emptyMap()
    }

    operator fun contains(videoId: String) = videoId in ids.value

    fun isSilent(videoId: String) = videoId in silent.value

    /**
     * No other song met the same silence since an audio server last answered: as likely the one server
     * that holds this song as all of them, so the queue can move on. A second song is an outage.
     */
    fun isOnlySilent(videoId: String) = silent.value.keys.none { it != videoId }

    private val SILENCE_KEPT = 30.minutes
}

/** YouTube handed out streams for [videoId] and none of the audio servers behind them answered. */
class StreamSilentException(
    val videoId: String,
) : java.io.IOException("No audio server answered for $videoId")
