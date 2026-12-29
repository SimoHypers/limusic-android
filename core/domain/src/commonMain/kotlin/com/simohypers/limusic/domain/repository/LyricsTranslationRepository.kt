package com.simohypers.limusic.domain.repository

import com.simohypers.limusic.domain.data.model.lyrics.TranslateService
import com.simohypers.limusic.domain.data.model.lyrics.TranslationSettings
import kotlinx.coroutines.flow.Flow

/**
 * Machine translation of the lyrics on screen. An overlay: it reads the lines and answers one string
 * per line, and never touches the lyrics, their timings or their cache.
 */
interface LyricsTranslationRepository {
    val settings: Flow<TranslationSettings>

    suspend fun setOn(on: Boolean)

    suspend fun setTarget(tag: String)

    suspend fun setService(service: TranslateService)

    /** The picked service's address, only [TranslateService.OTHER] has one. Another server drops the key. */
    suspend fun setUrl(url: String)

    suspend fun setModel(model: String)

    /** Empty forgets it. */
    suspend fun setKey(key: String)

    /** Whether [lines] have anything to translate into [target]. */
    fun worthTranslating(
        lines: List<String>,
        target: String,
    ): Boolean

    /**
     * [lines] (no timestamps) translated, null where a line has nothing to show. Kept per song;
     * [beforeAsking] runs only when it has to be asked for. [again] is the listener asking, which goes
     * out even while Google is left alone.
     *
     * @throws com.simohypers.limusic.domain.data.model.lyrics.TranslationException
     */
    suspend fun translate(
        videoId: String,
        lines: List<String>,
        again: Boolean,
        beforeAsking: suspend () -> Unit,
    ): List<String?>
}
