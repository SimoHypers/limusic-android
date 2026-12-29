package com.simohypers.limusic.domain.repository

import com.simohypers.limusic.domain.data.model.lyrics.AiAccess
import com.simohypers.limusic.domain.data.model.lyrics.TranslateService
import com.simohypers.limusic.domain.data.model.lyrics.TranslationSettings
import kotlinx.coroutines.flow.Flow

/**
 * Machine translation of the lyrics on screen. An overlay: it reads the lines and answers one string
 * per line, and never touches the lyrics, their timings or their cache.
 */
interface LyricsTranslationRepository {
    val settings: Flow<TranslationSettings>

    /** Switched on, translations also show again if they were hidden. */
    suspend fun setOn(on: Boolean)

    suspend fun setShown(shown: Boolean)

    suspend fun setLit(lit: Boolean)

    /** Null goes by the app's language. */
    suspend fun setTarget(tag: String?)

    suspend fun setService(service: TranslateService)

    /** Each service keeps its own, so trying another loses nothing. */
    suspend fun ai(service: TranslateService): AiAccess

    suspend fun setAi(
        service: TranslateService,
        ai: AiAccess,
    )

    /**
     * The models [ai]'s service offers its key, the newest first.
     *
     * @throws com.simohypers.limusic.domain.data.model.lyrics.TranslationException
     */
    suspend fun models(ai: AiAccess): List<String>

    /**
     * Has [ai]'s service translate one line, so a wrong key shows in Settings and not under a song.
     *
     * @throws com.simohypers.limusic.domain.data.model.lyrics.TranslationException
     */
    suspend fun check(ai: AiAccess)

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
