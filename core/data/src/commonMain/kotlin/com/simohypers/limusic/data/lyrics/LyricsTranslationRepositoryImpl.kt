package com.simohypers.limusic.data.lyrics

import com.simohypers.limusic.data.db.datasource.LocalDataSource
import com.simohypers.limusic.domain.data.entities.TranslatedLyricsEntity
import com.simohypers.limusic.domain.data.model.lyrics.TranslationOutcome
import com.simohypers.limusic.domain.data.model.lyrics.TranslationSetting
import com.simohypers.limusic.domain.data.model.lyrics.TranslationSettings
import com.simohypers.limusic.domain.data.model.metadata.Line
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.repository.LyricsTranslationRepository
import com.simohypers.limusic.lyrics.translate.HttpTranslationBackend
import com.simohypers.limusic.lyrics.translate.LyricsTranslationEngine
import com.simohypers.limusic.lyrics.translate.TranslationCache
import com.simohypers.limusic.lyrics.translate.TranslationConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Settings live in the settings store like every other setting (and so travel with its backup,
 * as the YouTube login does). The cache is the `translated_lyrics` table: one row per song, its
 * `language` column holding the cache key (song, content, target and providers), so a row is only
 * ever read back for exactly the lyrics, language and providers it was made for.
 */
internal class LyricsTranslationRepositoryImpl(
    private val dataStore: DataStoreManager,
    private val local: LocalDataSource,
) : LyricsTranslationRepository {
    override val enabled: Flow<Boolean> = dataStore.getString(KEY_ENABLED).map { it == "true" }

    override suspend fun setEnabled(on: Boolean) = dataStore.putString(KEY_ENABLED, on.toString())

    override val settings: Flow<TranslationSettings> =
        combine(TranslationSetting.entries.map { dataStore.getString(storeKey(it)) }) { values ->
            fun value(setting: TranslationSetting) = values[setting.ordinal].orEmpty()
            TranslationSettings(
                order = value(TranslationSetting.ORDER),
                target = value(TranslationSetting.TARGET).ifBlank { DEFAULT_TARGET },
                openAiUrl = value(TranslationSetting.OPENAI_URL),
                openAiModel = value(TranslationSetting.OPENAI_MODEL),
                googleKeySet = value(TranslationSetting.GOOGLE_KEY).isNotBlank(),
                deeplKeySet = value(TranslationSetting.DEEPL_KEY).isNotBlank(),
                openAiKeySet = value(TranslationSetting.OPENAI_KEY).isNotBlank(),
            )
        }

    override suspend fun set(
        setting: TranslationSetting,
        value: String,
    ) = dataStore.putString(storeKey(setting), value.trim())

    override suspend fun translate(
        videoId: String,
        lines: List<String>,
        onProgress: (List<String?>) -> Unit,
    ): TranslationOutcome {
        val config = readConfig()
        val result =
            LyricsTranslationEngine.translate(
                videoId = videoId,
                lines = lines,
                config = config,
                backend = HttpTranslationBackend(config),
                cache = cacheFor(videoId),
                onProgress = onProgress,
            )
        return TranslationOutcome(result.lines, result.error)
    }

    private suspend fun readConfig(): TranslationConfig {
        suspend fun read(setting: TranslationSetting) = dataStore.getString(storeKey(setting)).first().orEmpty()
        return TranslationConfig(
            order = read(TranslationSetting.ORDER),
            target = read(TranslationSetting.TARGET).ifBlank { DEFAULT_TARGET },
            googleKey = read(TranslationSetting.GOOGLE_KEY),
            deeplKey = read(TranslationSetting.DEEPL_KEY),
            openAiUrl = read(TranslationSetting.OPENAI_URL),
            openAiModel = read(TranslationSetting.OPENAI_MODEL),
            openAiKey = read(TranslationSetting.OPENAI_KEY),
        )
    }

    private fun cacheFor(videoId: String) =
        object : TranslationCache {
            override suspend fun get(key: String): List<String?>? =
                local
                    .getTranslatedLyrics(videoId, key)
                    ?.takeIf { !it.error }
                    ?.lines
                    ?.map { it.words.ifEmpty { null } }

            override suspend fun put(
                key: String,
                lines: List<String?>,
            ) {
                local.insertTranslatedLyrics(
                    TranslatedLyricsEntity(
                        videoId = videoId,
                        language = key,
                        error = false,
                        // Timings are the lyrics' own; only the text is kept here.
                        lines = lines.map { Line(endTimeMs = "0", startTimeMs = "0", words = it.orEmpty()) },
                        syncType = null,
                    ),
                )
            }
        }

    private companion object {
        const val DEFAULT_TARGET = "en"
        const val KEY_ENABLED = "lyrics_translate_enabled"

        fun storeKey(setting: TranslationSetting) =
            when (setting) {
                TranslationSetting.ORDER -> "translate_order"
                TranslationSetting.TARGET -> "translate_target"
                TranslationSetting.OPENAI_URL -> "translate_openai_url"
                TranslationSetting.OPENAI_MODEL -> "translate_openai_model"
                TranslationSetting.GOOGLE_KEY -> "translate_google_key"
                TranslationSetting.DEEPL_KEY -> "translate_deepl_key"
                TranslationSetting.OPENAI_KEY -> "translate_openai_key"
            }
    }
}
