package com.simohypers.limusic.domain.repository

import com.simohypers.limusic.domain.data.model.lyrics.TranslationOutcome
import com.simohypers.limusic.domain.data.model.lyrics.TranslationSetting
import com.simohypers.limusic.domain.data.model.lyrics.TranslationSettings
import kotlinx.coroutines.flow.Flow

/**
 * Machine translation of the lyrics on screen. An overlay: it reads the lines and answers one
 * string per line index, and never touches the lyrics, their timings or their cache.
 */
interface LyricsTranslationRepository {
    /** The translate chip in the lyrics. Off until the person turns it on, so nothing is sent unasked. */
    val enabled: Flow<Boolean>

    suspend fun setEnabled(on: Boolean)

    val settings: Flow<TranslationSettings>

    suspend fun set(
        setting: TranslationSetting,
        value: String,
    )

    /**
     * Translates [lines], the text of a song's lyric lines (no timestamps), into the target
     * language. [onProgress] is called with what is known so far after every batch.
     *
     * Cancelling the calling coroutine stops it before the next request. Only a complete answer is
     * cached; a failure is reported in the outcome, not thrown.
     */
    suspend fun translate(
        videoId: String,
        lines: List<String>,
        onProgress: (List<String?>) -> Unit = {},
    ): TranslationOutcome
}
