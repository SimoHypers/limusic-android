package com.simohypers.limusic.ui.screen.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.common.SUPPORTED_LANGUAGE
import com.simohypers.limusic.domain.data.model.lyrics.AiAccess
import com.simohypers.limusic.domain.data.model.lyrics.TranslateService
import com.simohypers.limusic.domain.data.model.lyrics.TranslationError
import com.simohypers.limusic.domain.data.model.lyrics.TranslationException
import com.simohypers.limusic.domain.data.model.lyrics.TranslationSettings
import com.simohypers.limusic.domain.repository.LyricsTranslationRepository
import com.simohypers.limusic.expect.openUrl
import com.simohypers.limusic.ui.component.SettingGroup
import com.simohypers.limusic.ui.component.SettingItem
import com.simohypers.limusic.ui.icon.CheckCircle
import com.simohypers.limusic.ui.icon.Error
import com.simohypers.limusic.ui.icon.Gemini
import com.simohypers.limusic.ui.icon.GoogleTranslate
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.OpenAi
import com.simohypers.limusic.ui.icon.OpenInNew
import com.simohypers.limusic.ui.icon.OpenRouter
import com.simohypers.limusic.ui.icon.ServerStack
import com.simohypers.limusic.ui.icon.Visibility
import com.simohypers.limusic.ui.icon.VisibilityOff
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.SettingAlertState
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.cancel
import limusic.composeapp.generated.resources.save
import limusic.composeapp.generated.resources.translate_address
import limusic.composeapp.generated.resources.translate_address_invalid
import limusic.composeapp.generated.resources.translate_check
import limusic.composeapp.generated.resources.translate_checking
import limusic.composeapp.generated.resources.translate_failed_key
import limusic.composeapp.generated.resources.translate_failed_limited
import limusic.composeapp.generated.resources.translate_failed_offline
import limusic.composeapp.generated.resources.translate_failed_refused
import limusic.composeapp.generated.resources.translate_failed_setup
import limusic.composeapp.generated.resources.translate_free
import limusic.composeapp.generated.resources.translate_get_key
import limusic.composeapp.generated.resources.translate_into
import limusic.composeapp.generated.resources.translate_into_app
import limusic.composeapp.generated.resources.translate_key
import limusic.composeapp.generated.resources.translate_key_hide
import limusic.composeapp.generated.resources.translate_key_hint
import limusic.composeapp.generated.resources.translate_key_saved
import limusic.composeapp.generated.resources.translate_key_show
import limusic.composeapp.generated.resources.translate_lit
import limusic.composeapp.generated.resources.translate_lit_hint
import limusic.composeapp.generated.resources.translate_lyrics
import limusic.composeapp.generated.resources.translate_lyrics_hint
import limusic.composeapp.generated.resources.translate_model
import limusic.composeapp.generated.resources.translate_model_example
import limusic.composeapp.generated.resources.translate_other
import limusic.composeapp.generated.resources.translate_other_hint
import limusic.composeapp.generated.resources.translate_set_up
import limusic.composeapp.generated.resources.translate_set_up_other
import limusic.composeapp.generated.resources.translate_with
import limusic.composeapp.generated.resources.translate_with_hint
import limusic.composeapp.generated.resources.translate_works
import limusic.composeapp.generated.resources.translate_your_address
import limusic.composeapp.generated.resources.translate_your_key
import limusic.composeapp.generated.resources.translation
import org.jetbrains.compose.resources.StringResource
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
 * Settings > Lyrics: translated lyrics, after desktop's. Off until switched on, then who translates (a
 * tile each, and under them what the picked one needs), the language, and whether the translation
 * lights up with the singing. [ask] opens the language picker.
 */
@Composable
fun TranslationSettingsGroup(
    ask: (SettingAlertState) -> Unit,
    repository: LyricsTranslationRepository = koinInject(),
) {
    val settings by repository.settings.collectAsStateWithLifecycle(TranslationSettings())
    val scope = rememberCoroutineScope()

    SettingGroup(title = stringResource(Res.string.translation)) {
        SettingItem(
            title = stringResource(Res.string.translate_lyrics),
            subtitle = stringResource(Res.string.translate_lyrics_hint),
            smallSubtitle = true,
            switch = settings.on to { on -> scope.launch { repository.setOn(on) } },
        )
        if (!settings.on) return@SettingGroup
        SettingItem(
            title = stringResource(Res.string.translate_with),
            subtitle = stringResource(Res.string.translate_with_hint),
            smallSubtitle = true,
            otherView = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ServiceTiles(settings) { scope.launch { repository.setService(it) } }
                    if (settings.service != TranslateService.GOOGLE) key(settings.service) { AiForm(settings.service, repository) }
                }
            },
        )
        val title = stringResource(Res.string.translate_into)
        val save = stringResource(Res.string.save)
        val cancel = stringResource(Res.string.cancel)
        val appLanguage = stringResource(Res.string.translate_into_app)
        val current = settings.picked?.let(::translationLanguageName) ?: appLanguage
        SettingItem(
            title = title,
            value = current,
            navigates = true,
            onClick = {
                val tags = listOf(null) + LANGUAGES.map { it.first }
                val names = listOf(appLanguage) + LANGUAGES.map { it.second }
                ask(
                    SettingAlertState(
                        title = title,
                        selectOne = SettingAlertState.SelectData(names.map { (it == current) to it }),
                        confirm = save to { state -> scope.launch { repository.setTarget(tags[names.indexOf(state.selectOne?.getSelected())]) } },
                        dismiss = cancel,
                    ),
                )
            },
        )
        SettingItem(
            title = stringResource(Res.string.translate_lit),
            subtitle = stringResource(Res.string.translate_lit_hint),
            smallSubtitle = true,
            switch = settings.lit to { lit -> scope.launch { repository.setLit(lit) } },
        )
    }
}

/** Who translates, two to a row, each with its maker's own logo. */
@Composable
private fun ServiceTiles(
    settings: TranslationSettings,
    onPick: (TranslateService) -> Unit,
) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TranslateService.entries.chunked(2).forEach { pair ->
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { service ->
                    ServiceTile(
                        service = service,
                        about =
                            stringResource(
                                when {
                                    service == TranslateService.GOOGLE -> Res.string.translate_free
                                    service == TranslateService.OTHER -> Res.string.translate_your_address
                                    service in settings.withKey -> Res.string.translate_key_saved
                                    else -> Res.string.translate_your_key
                                },
                            ),
                        picked = service == settings.service,
                        onPick = { onPick(service) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ServiceTile(
    service: TranslateService,
    about: String,
    picked: Boolean,
    onPick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = rounded(14.dp)
    Row(
        modifier
            .clip(shape)
            .background(if (picked) scheme.primary.copy(alpha = 0.08f) else Color.Transparent)
            .border(1.dp, if (picked) scheme.primary else scheme.outlineVariant, shape)
            .selectable(selected = picked, role = Role.RadioButton, onClick = onPick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when (service) {
                // Two sheets and a letter on each: at the others' size they blur.
                TranslateService.GOOGLE -> Image(LimusicIcons.GoogleTranslate, contentDescription = null, modifier = Modifier.size(24.dp))
                TranslateService.GEMINI -> Image(LimusicIcons.Gemini, contentDescription = null, modifier = Modifier.size(20.dp))
                TranslateService.OPENAI -> Icon(LimusicIcons.OpenAi, contentDescription = null, modifier = Modifier.size(20.dp), tint = scheme.onSurface)
                TranslateService.OPENROUTER -> Icon(LimusicIcons.OpenRouter, contentDescription = null, modifier = Modifier.size(20.dp), tint = scheme.onSurface)
                TranslateService.OTHER -> Icon(LimusicIcons.ServerStack, contentDescription = null, modifier = Modifier.size(20.dp), tint = scheme.onSurface)
            }
        }
        Column {
            Text(
                if (service == TranslateService.OTHER) stringResource(Res.string.translate_other) else service.displayName,
                style = typo().labelMedium,
                color = scheme.onSurface,
            )
            Text(about, style = typo().bodySmall)
        }
    }
}

/** Where a service hands out its keys. */
private val TranslateService.keyPage: String?
    get() =
        when (this) {
            TranslateService.OPENAI -> "https://platform.openai.com/api-keys"
            TranslateService.GEMINI -> "https://aistudio.google.com/apikey"
            TranslateService.OPENROUTER -> "https://openrouter.ai/settings/keys"
            TranslateService.GOOGLE, TranslateService.OTHER -> null
        }

/** What the service said last to what is in the fields now. */
private sealed interface Status {
    data object Unknown : Status

    data object Checking : Status

    data object Works : Status

    data class Failed(
        val error: TranslationError,
    ) : Status
}

/** How many of a service's models show at once: typing narrows them. */
private const val MODELS = 6

/**
 * The picked AI service's address, key and model, kept as they are typed. Its models are read from the
 * service, never listed in the app: they change every few months. Check asks it for one line, so a
 * wrong key shows here and not under the next song.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiForm(
    service: TranslateService,
    repository: LyricsTranslationRepository,
) {
    val scope = rememberCoroutineScope()
    var stored by remember { mutableStateOf<AiAccess?>(null) }
    LaunchedEffect(Unit) { stored = repository.ai(service) }
    val ai = stored ?: return
    var status by remember { mutableStateOf<Status>(Status.Unknown) }
    var models by remember { mutableStateOf(emptyList<String>()) }
    // What the models were asked with (address, key).
    var asked by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun typed(new: AiAccess) {
        // The models were another address's or key's, one still on its way too.
        if (new.url != ai.url || new.key != ai.key) {
            models = emptyList()
            asked = null
        }
        status = Status.Unknown
        stored = new
    }
    LaunchedEffect(ai) { repository.setAi(service, ai) }

    fun askModels() {
        val with = ai.url to ai.key
        if (ai.url.isBlank() || (service.keyPage != null && ai.key.isBlank()) || asked == with) return
        asked = with
        scope.launch {
            try {
                val got = repository.models(ai)
                if (asked == with) models = got
            } catch (e: TranslationException) {
                if (asked != with) return@launch
                asked = null
                // Not every service lists its models: only a refused key and a service that isn't there
                // say something about the fields.
                if (e.error == TranslationError.KEY || e.error == TranslationError.OFFLINE) status = Status.Failed(e.error)
            }
        }
    }

    fun check(with: AiAccess) {
        status = Status.Checking
        scope.launch {
            val said =
                try {
                    repository.check(with)
                    Status.Works
                } catch (e: TranslationException) {
                    Status.Failed(e.error)
                }
            // Another key or model since: this says nothing about it.
            if (stored === with) status = said
        }
    }
    LaunchedEffect(Unit) { askModels() }

    val scheme = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val leaving = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) askModels() }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(rounded(14.dp))
            .background(scheme.surfaceContainerHighest.copy(alpha = 0.5f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (service == TranslateService.OTHER) stringResource(Res.string.translate_set_up_other) else stringResource(Res.string.translate_set_up, service.displayName),
                style = typo().labelMedium,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            service.keyPage?.let { page ->
                TextButton(onClick = { openUrl(page) }) {
                    Text(stringResource(Res.string.translate_get_key))
                    Spacer(Modifier.width(6.dp))
                    Icon(LimusicIcons.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
        if (service == TranslateService.OTHER) {
            val invalid = ai.url.isNotBlank() && !ai.url.trim().startsWith("https://") && !"https://".startsWith(ai.url.trim())
            OutlinedTextField(
                value = ai.url,
                onValueChange = { typed(ai.at(it)) },
                label = { Text(stringResource(Res.string.translate_address)) },
                placeholder = { Text("https://example.com/v1") },
                singleLine = true,
                isError = invalid,
                supportingText = if (invalid) ({ Text(stringResource(Res.string.translate_address_invalid)) }) else null,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = leaving,
            )
        }
        var keyShown by remember { mutableStateOf(false) }
        OutlinedTextField(
            value = ai.key,
            onValueChange = { typed(AiAccess(ai.url, ai.model, it)) },
            label = { Text(stringResource(Res.string.translate_key)) },
            singleLine = true,
            visualTransformation = if (keyShown) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
            trailingIcon = {
                IconButton(onClick = { keyShown = !keyShown }) {
                    Icon(
                        if (keyShown) LimusicIcons.VisibilityOff else LimusicIcons.Visibility,
                        contentDescription = stringResource(if (keyShown) Res.string.translate_key_hide else Res.string.translate_key_show),
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
            modifier = leaving,
        )
        OutlinedTextField(
            value = ai.model,
            onValueChange = { typed(AiAccess(ai.url, it, ai.key)) },
            label = { Text(stringResource(Res.string.translate_model)) },
            placeholder = { Text(stringResource(Res.string.translate_model_example)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier.fillMaxWidth(),
        )
        val typedModel = ai.model.trim()
        val offered = if (models.any { it.equals(typedModel, ignoreCase = true) }) emptyList() else models.filter { it.contains(typedModel, ignoreCase = true) }.take(MODELS)
        if (offered.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                offered.forEach { model ->
                    SuggestionChip(
                        onClick = {
                            focus.clearFocus()
                            val picked = AiAccess(ai.url, model, ai.key)
                            typed(picked)
                            check(picked)
                        },
                        label = { Text(model, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // What the service said, in the hint's place.
            when (val said = status) {
                Status.Works -> {
                    Icon(LimusicIcons.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp), tint = scheme.primary)
                    val name = TranslationSettings(service = service, url = ai.url).sentTo
                    Text(stringResource(Res.string.translate_works, name), style = typo().bodySmall, color = scheme.onSurface, modifier = Modifier.weight(1f))
                }
                is Status.Failed -> {
                    Icon(LimusicIcons.Error, contentDescription = null, modifier = Modifier.size(18.dp), tint = scheme.error)
                    Text(stringResource(said.error.message), style = typo().bodySmall, color = scheme.error, modifier = Modifier.weight(1f))
                }
                else ->
                    Text(
                        stringResource(if (service == TranslateService.OTHER) Res.string.translate_other_hint else Res.string.translate_key_hint),
                        style = typo().bodySmall,
                        modifier = Modifier.weight(1f),
                    )
            }
            OutlinedButton(
                onClick = {
                    focus.clearFocus()
                    check(ai)
                },
                enabled = status != Status.Checking,
            ) { Text(stringResource(if (status == Status.Checking) Res.string.translate_checking else Res.string.translate_check)) }
        }
    }
}

/** Why it failed, in words. */
internal val TranslationError.message: StringResource
    get() =
        when (this) {
            TranslationError.OFFLINE -> Res.string.translate_failed_offline
            TranslationError.LIMITED -> Res.string.translate_failed_limited
            TranslationError.KEY -> Res.string.translate_failed_key
            TranslationError.SETUP -> Res.string.translate_failed_setup
            TranslationError.REFUSED -> Res.string.translate_failed_refused
        }
