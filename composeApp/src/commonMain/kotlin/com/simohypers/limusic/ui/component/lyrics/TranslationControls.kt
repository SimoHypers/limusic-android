package com.simohypers.limusic.ui.component.lyrics

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.simohypers.limusic.domain.data.model.lyrics.TranslationError
import com.simohypers.limusic.ui.screen.home.message
import com.simohypers.limusic.ui.screen.home.translationLanguageName
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.LyricsTranslationState
import com.simohypers.limusic.viewModel.SharedViewModel
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.retry
import limusic.composeapp.generated.resources.settings
import limusic.composeapp.generated.resources.translate_offer
import limusic.composeapp.generated.resources.translate_offer_title
import limusic.composeapp.generated.resources.translate_show
import limusic.composeapp.generated.resources.translate_these
import limusic.composeapp.generated.resources.translate_turn_on
import limusic.composeapp.generated.resources.translating
import org.jetbrains.compose.resources.stringResource

/**
 * What the Translation button does, whichever way a player style draws it ([button]: what a tap does,
 * whether it is lit, still translating, and its label). While translating is switched off it opens a
 * card that says what would go to whom, with the button that turns it on. After that it only shows and
 * hides translations. Nothing at all on lyrics that need none.
 */
@Composable
internal fun TranslationToggle(
    state: LyricsTranslationState,
    sharedViewModel: SharedViewModel,
    onOpenSettings: () -> Unit,
    // The card is up: a page that hides its buttons has to wait for it.
    onOffer: (Boolean) -> Unit = {},
    button: @Composable (onClick: () -> Unit, lit: Boolean, working: Boolean, label: String) -> Unit,
) {
    if (state == LyricsTranslationState.None) return
    var offer by remember { mutableStateOf(false) }
    // Also gone when the song changes to one that needs no translation, card and all.
    DisposableEffect(offer) {
        onOffer(offer)
        onDispose { onOffer(false) }
    }
    val off = state as? LyricsTranslationState.Off
    val lit = off == null && state != LyricsTranslationState.Hidden
    val working = state == LyricsTranslationState.Working
    val label =
        when {
            off != null -> Res.string.translate_these
            working -> Res.string.translating
            else -> Res.string.translate_show
        }
    Box {
        button({ if (off != null) offer = true else sharedViewModel.showTranslation(!lit) }, lit, working, stringResource(label))
        if (off != null) {
            DropdownMenu(expanded = offer, onDismissRequest = { offer = false }, shape = rounded(16.dp)) {
                Column(Modifier.width(288.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(Res.string.translate_offer_title, translationLanguageName(off.settings.target)),
                        style = typo().labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(stringResource(Res.string.translate_offer, off.settings.sentTo), style = typo().bodySmall)
                    Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                offer = false
                                onOpenSettings()
                            },
                        ) { Text(stringResource(Res.string.settings)) }
                        Button(
                            onClick = {
                                offer = false
                                sharedViewModel.turnOnTranslation()
                            },
                        ) { Text(stringResource(Res.string.translate_turn_on)) }
                    }
                }
            }
        }
    }
}

/** Why the song has no translation, laid over the foot of the lyrics: it moves no line. */
@Composable
internal fun TranslationFailed(
    state: LyricsTranslationState,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val error = (state as? LyricsTranslationState.Failed)?.error ?: return
    // Asking again changes nothing before the key or the model does.
    val settings = error == TranslationError.KEY || error == TranslationError.SETUP
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f) }
    Surface(
        modifier = modifier.graphicsLayer { alpha = shown.value },
        shape = rounded(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(error.message),
                style = typo().bodySmall,
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 8.dp),
            )
            TextButton(onClick = if (settings) onOpenSettings else onRetry, contentPadding = PaddingValues(horizontal = 10.dp)) {
                Text(stringResource(if (settings) Res.string.settings else Res.string.retry))
            }
        }
    }
}
