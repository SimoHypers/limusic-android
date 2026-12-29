package com.simohypers.limusic.ui.screen.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.data.model.lyrics.TranslateProvider
import com.simohypers.limusic.domain.data.model.lyrics.TranslationSetting
import com.simohypers.limusic.domain.data.model.lyrics.TranslationSettings
import com.simohypers.limusic.domain.repository.LyricsTranslationRepository
import com.simohypers.limusic.ui.component.SettingGroup
import com.simohypers.limusic.ui.theme.typo
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.translation_deepl_key
import limusic.composeapp.generated.resources.translation_google_key
import limusic.composeapp.generated.resources.translation_key_saved
import limusic.composeapp.generated.resources.translation_openai_key
import limusic.composeapp.generated.resources.translation_openai_model
import limusic.composeapp.generated.resources.translation_openai_url
import limusic.composeapp.generated.resources.translation_privacy
import limusic.composeapp.generated.resources.translation_remove
import limusic.composeapp.generated.resources.translation_save
import limusic.composeapp.generated.resources.translation_target
import limusic.composeapp.generated.resources.translation_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Each language in its own name, so it needs no translating. */
private val TARGET_LANGUAGES =
    listOf(
        "en" to "English",
        "es" to "Español",
        "fr" to "Français",
        "de" to "Deutsch",
        "it" to "Italiano",
        "pt" to "Português",
        "ru" to "Русский",
        "ja" to "日本語",
        "ko" to "한국어",
        "zh-CN" to "简体中文",
        "zh-TW" to "繁體中文",
        "ar" to "العربية",
        "hi" to "हिन्दी",
        "id" to "Bahasa Indonesia",
        "tr" to "Türkçe",
    )

private fun TranslateProvider.displayName() =
    when (this) {
        TranslateProvider.GOOGLE -> "Google Translate"
        TranslateProvider.DEEPL -> "DeepL"
        TranslateProvider.OPENAI -> "OpenAI-compatible"
    }

/**
 * Lyric translation: the target language, the order the providers are asked in, and their keys.
 * The keys are write-only from here: the settings only say whether one is saved.
 */
@Composable
fun TranslationSettingsGroup(repository: LyricsTranslationRepository = koinInject()) {
    val settings by repository.settings.collectAsStateWithLifecycle(TranslationSettings())
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val order = TranslateProvider.parseOrder(settings.order)

    fun save(
        setting: TranslationSetting,
        value: String,
    ) {
        scope.launch { repository.set(setting, value) }
    }

    fun saveOrder(next: List<Pair<TranslateProvider, Boolean>>) = save(TranslationSetting.ORDER, TranslateProvider.serializeOrder(next))

    fun swap(
        a: Int,
        b: Int,
    ) {
        val next = order.toMutableList()
        val moved = next[a]
        next[a] = next[b]
        next[b] = moved
        saveOrder(next)
    }

    SettingGroup(
        title = stringResource(Res.string.translation_title),
        footer = { Text(stringResource(Res.string.translation_privacy), style = typo().bodySmall) },
    ) {
        var picking by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().clickable { picking = true }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(Res.string.translation_target), style = typo().labelMedium)
            Text(TARGET_LANGUAGES.firstOrNull { it.first == settings.target }?.second ?: settings.target, style = typo().labelMedium, color = scheme.primary)
            DropdownMenu(expanded = picking, onDismissRequest = { picking = false }) {
                TARGET_LANGUAGES.forEach { (code, name) ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            picking = false
                            save(TranslationSetting.TARGET, code)
                        },
                    )
                }
            }
        }
        order.forEachIndexed { index, (provider, on) ->
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    provider.displayName(),
                    style = typo().labelMedium,
                    color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { swap(index, index - 1) },
                    enabled = index > 0,
                ) { Text("↑") }
                TextButton(
                    onClick = { swap(index, index + 1) },
                    enabled = index < order.lastIndex,
                ) { Text("↓") }
                Switch(
                    checked = on,
                    onCheckedChange = { checked -> saveOrder(order.mapIndexed { i, row -> if (i == index) provider to checked else row }) },
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SettingField(stringResource(Res.string.translation_google_key), "", secret = true, saved = settings.googleKeySet) { save(TranslationSetting.GOOGLE_KEY, it) }
            SettingField(stringResource(Res.string.translation_deepl_key), "", secret = true, saved = settings.deeplKeySet) { save(TranslationSetting.DEEPL_KEY, it) }
            SettingField(stringResource(Res.string.translation_openai_url), settings.openAiUrl, secret = false, saved = false) { save(TranslationSetting.OPENAI_URL, it) }
            SettingField(stringResource(Res.string.translation_openai_model), settings.openAiModel, secret = false, saved = false) { save(TranslationSetting.OPENAI_MODEL, it) }
            SettingField(stringResource(Res.string.translation_openai_key), "", secret = true, saved = settings.openAiKeySet) { save(TranslationSetting.OPENAI_KEY, it) }
        }
    }
}

/** A text field with its own Save. A key starts empty and says only that one is [saved]. */
@Composable
private fun SettingField(
    label: String,
    current: String,
    secret: Boolean,
    saved: Boolean,
    onSave: (String) -> Unit,
) {
    var text by remember(current) { mutableStateOf(current) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(label) },
        placeholder = if (saved) {
            { Text(stringResource(Res.string.translation_key_saved)) }
        } else {
            null
        },
        singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        if (saved) {
            TextButton(onClick = { onSave("") }) { Text(stringResource(Res.string.translation_remove)) }
        }
        TextButton(
            onClick = {
                onSave(text)
                if (secret) text = ""
            },
            enabled = if (secret) text.isNotBlank() else text != current,
        ) { Text(stringResource(Res.string.translation_save)) }
    }
}
