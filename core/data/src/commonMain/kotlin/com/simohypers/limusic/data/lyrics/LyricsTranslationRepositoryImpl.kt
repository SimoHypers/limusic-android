package com.simohypers.limusic.data.lyrics

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.simohypers.limusic.data.db.datasource.LocalDataSource
import com.simohypers.limusic.domain.data.entities.TranslatedLyricsEntity
import com.simohypers.limusic.domain.data.model.lyrics.TranslateService
import com.simohypers.limusic.domain.data.model.lyrics.TranslationSettings
import com.simohypers.limusic.domain.data.model.metadata.Line
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.repository.LyricsTranslationRepository
import com.simohypers.limusic.lyrics.translate.LyricsTranslator
import com.simohypers.limusic.lyrics.translate.Translator
import createDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * The settings have a file of their own, at [settingsPath], which backups don't copy: they hold the
 * listener's API key, and a backup that could change the address would have the key sent elsewhere.
 * Each service keeps its own model and key, so trying another loses nothing.
 *
 * Translations are kept in `translated_lyrics`, one per song, whose `language` column holds the key of
 * the lines, language and translator it was made for.
 */
internal class LyricsTranslationRepositoryImpl(
    settingsPath: String,
    private val dataStore: DataStoreManager,
    private val local: LocalDataSource,
) : LyricsTranslationRepository {
    private val store = createDataStore { settingsPath }

    override val settings: Flow<TranslationSettings> =
        combine(store.data, dataStore.language) { prefs, appLanguage ->
            val with = prefs.translator()
            TranslationSettings(
                on = prefs[ON]?.toBoolean(),
                target = prefs[TARGET] ?: appLanguage,
                service = with.service,
                url = with.url,
                model = with.model,
                keySaved = with.key.isNotEmpty(),
            )
        }

    override suspend fun setOn(on: Boolean) = edit { it[ON] = on.toString() }

    override suspend fun setTarget(tag: String) = edit { it[TARGET] = tag }

    override suspend fun setService(service: TranslateService) = edit { it[SERVICE] = service.id }

    override suspend fun setUrl(url: String) =
        edit {
            // A key never goes to a server it was not typed for.
            if (serverOf(it[URL].orEmpty()) != serverOf(url.trim())) it.remove(keyOf(TranslateService.OTHER))
            it[URL] = url.trim()
        }

    override suspend fun setModel(model: String) = edit { it[modelOf(it.service())] = model.trim() }

    override suspend fun setKey(key: String) = edit { it[keyOf(it.service())] = key.trim() }

    override fun worthTranslating(
        lines: List<String>,
        target: String,
    ) = LyricsTranslator.worthTranslating(lines, target)

    override suspend fun translate(
        videoId: String,
        lines: List<String>,
        again: Boolean,
        beforeAsking: suspend () -> Unit,
    ): List<String?> {
        val prefs = store.data.first()
        val target = prefs[TARGET] ?: dataStore.language.first()
        val with = prefs.translator()
        val key = LyricsTranslator.key(lines, target, with)
        local
            .getTranslatedLyrics(videoId, key)
            ?.lines
            ?.takeIf { it.size == lines.size }
            ?.let { kept -> return kept.map { line -> line.words.ifEmpty { null } } }
        beforeAsking()
        val translated = LyricsTranslator.translate(lines, target, with, again)
        local.insertTranslatedLyrics(
            TranslatedLyricsEntity(
                videoId = videoId,
                language = key,
                error = false,
                // Timings are the lyrics' own; only the text is kept here.
                lines = translated.map { Line(endTimeMs = "0", startTimeMs = "0", words = it.orEmpty()) },
                syncType = null,
            ),
        )
        return translated
    }

    /** Off the caller's thread, for the reason `DataStoreManagerImpl.putString` gives. */
    private suspend fun edit(change: (MutablePreferences) -> Unit) {
        withContext(Dispatchers.IO) { store.edit { change(it) } }
    }

    private companion object {
        val ON = stringPreferencesKey("on")
        val TARGET = stringPreferencesKey("target")
        val SERVICE = stringPreferencesKey("service")
        val URL = stringPreferencesKey("url")

        fun modelOf(service: TranslateService) = stringPreferencesKey("model_${service.id}")

        fun keyOf(service: TranslateService) = stringPreferencesKey("key_${service.id}")

        fun serverOf(url: String) = url.split('/').take(3).joinToString("/")

        fun Preferences.service() = TranslateService.fromId(this[SERVICE])

        fun Preferences.translator(): Translator {
            val service = service()
            return Translator(
                service = service,
                url = if (service == TranslateService.OTHER) this[URL].orEmpty() else service.url,
                model = this[modelOf(service)].orEmpty(),
                key = this[keyOf(service)].orEmpty(),
            )
        }
    }
}
