package com.simohypers.limusic.ui.screen.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.common.SUPPORTED_LANGUAGE
import com.simohypers.limusic.domain.data.model.lyrics.TranslateService
import com.simohypers.limusic.domain.data.model.lyrics.TranslationSettings
import com.simohypers.limusic.domain.repository.LyricsTranslationRepository
import com.simohypers.limusic.ui.component.SettingGroup
import com.simohypers.limusic.ui.component.SettingItem
import com.simohypers.limusic.viewModel.SettingAlertState
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.cancel
import limusic.composeapp.generated.resources.save
import limusic.composeapp.generated.resources.translate_address
import limusic.composeapp.generated.resources.translate_address_hint
import limusic.composeapp.generated.resources.translate_address_invalid
import limusic.composeapp.generated.resources.translate_into
import limusic.composeapp.generated.resources.translate_key
import limusic.composeapp.generated.resources.translate_key_hint
import limusic.composeapp.generated.resources.translate_lyrics
import limusic.composeapp.generated.resources.translate_lyrics_hint
import limusic.composeapp.generated.resources.translate_model
import limusic.composeapp.generated.resources.translate_model_hint
import limusic.composeapp.generated.resources.translate_not_set
import limusic.composeapp.generated.resources.translate_saved
import limusic.composeapp.generated.resources.translate_with
import limusic.composeapp.generated.resources.translation
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Languages lyrics can be read in: the app's own, then the rest, each in its own name. */
private val LANGUAGES: List<Pair<String, String>> =
    SUPPORTED_LANGUAGE.codes.zip(SUPPORTED_LANGUAGE.items.map { it.toString() }) +
        listOf(
            "id" to "Bahasa Indonesia",
            "da" to "Dansk",
            "de" to "Deutsch",
            "tl" to "Filipino",
            "hr" to "Hrvatski",
            "nl" to "Nederlands",
            "nb" to "Norsk bokmål",
            "pl" to "Polski",
            "ro" to "Română",
            "sk" to "Slovenčina",
            "fi" to "Suomi",
            "sv" to "Svenska",
            "tr" to "Türkçe",
            "el" to "Ελληνικά",
            "ru" to "Русский",
            "sr" to "Српски",
            "uk" to "Українська",
            "he" to "עברית",
            "ar" to "العربية",
            "ur" to "اردو",
            "fa" to "فارسی",
            "hi" to "हिन्दी",
            "bn" to "বাংলা",
            "th" to "ไทย",
            "ja" to "日本語",
            "zh-CN" to "简体中文",
            "zh-TW" to "繁體中文",
        )

internal fun translationLanguageName(tag: String): String = LANGUAGES.firstOrNull { it.first == tag }?.second ?: tag

/**
 * Settings > Lyrics: translated lyrics, after desktop's. Off until switched on, the language, and who
 * translates: Google, or an AI service with the listener's own key. [ask] opens a picker or an input.
 */
@Composable
fun TranslationSettingsGroup(
    ask: (SettingAlertState) -> Unit,
    repository: LyricsTranslationRepository = koinInject(),
) {
    val settings by repository.settings.collectAsStateWithLifecycle(TranslationSettings())
    val scope = rememberCoroutineScope()
    val save = stringResource(Res.string.save)
    val cancel = stringResource(Res.string.cancel)
    val notSet = stringResource(Res.string.translate_not_set)

    @Composable
    fun Pick(
        title: String,
        choices: List<String>,
        current: String,
        onPick: suspend (index: Int) -> Unit,
    ) = SettingItem(
        title = title,
        value = current,
        navigates = true,
        onClick = {
            ask(
                SettingAlertState(
                    title = title,
                    selectOne = SettingAlertState.SelectData(choices.map { (it == current) to it }),
                    confirm = save to { state -> scope.launch { onPick(choices.indexOf(state.selectOne?.getSelected())) } },
                    dismiss = cancel,
                ),
            )
        },
    )

    @Composable
    fun Field(
        title: String,
        hint: String,
        value: String,
        shown: String,
        secret: Boolean = false,
        verify: ((String) -> Pair<Boolean, String?>)? = null,
        onSave: suspend (String) -> Unit,
    ) = SettingItem(
        title = title,
        value = shown,
        navigates = true,
        onClick = {
            ask(
                SettingAlertState(
                    title = title,
                    message = hint,
                    textField = SettingAlertState.TextFieldData(label = title, value = value, verifyCodeBlock = verify, secret = secret),
                    confirm = save to { state -> scope.launch { onSave(state.textField?.value.orEmpty()) } },
                    dismiss = cancel,
                ),
            )
        },
    )

    SettingGroup(title = stringResource(Res.string.translation)) {
        SettingItem(
            title = stringResource(Res.string.translate_lyrics),
            subtitle = stringResource(Res.string.translate_lyrics_hint, settings.service.displayName),
            smallSubtitle = true,
            switch = (settings.on == true) to { on -> scope.launch { repository.setOn(on) } },
        )
        if (settings.on != true) return@SettingGroup
        Pick(stringResource(Res.string.translate_into), LANGUAGES.map { it.second }, translationLanguageName(settings.target)) {
            repository.setTarget(LANGUAGES[it].first)
        }
        Pick(stringResource(Res.string.translate_with), TranslateService.entries.map { it.displayName }, settings.service.displayName) {
            repository.setService(TranslateService.entries[it])
        }
        if (settings.service == TranslateService.GOOGLE) return@SettingGroup
        if (settings.service == TranslateService.OTHER) {
            val invalid = stringResource(Res.string.translate_address_invalid)
            Field(
                title = stringResource(Res.string.translate_address),
                hint = stringResource(Res.string.translate_address_hint),
                value = settings.url.ifEmpty { "https://" },
                shown = settings.url.ifEmpty { notSet },
                verify = { it.trim().startsWith("https://") to invalid },
                onSave = repository::setUrl,
            )
        }
        Field(
            title = stringResource(Res.string.translate_model),
            hint = stringResource(Res.string.translate_model_hint),
            value = settings.model,
            shown = settings.model.ifEmpty { notSet },
            onSave = repository::setModel,
        )
        // Written, never shown: a saved key only says so.
        Field(
            title = stringResource(Res.string.translate_key),
            hint = stringResource(Res.string.translate_key_hint),
            value = "",
            shown = if (settings.keySaved) stringResource(Res.string.translate_saved) else notSet,
            secret = true,
            onSave = repository::setKey,
        )
    }
}
