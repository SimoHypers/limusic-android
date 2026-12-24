package com.simohypers.limusic.ui.component

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.ui.icon.Add
import com.simohypers.limusic.ui.icon.Check
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.PlaylistSuggestions
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.add_to_this_playlist
import limusic.composeapp.generated.resources.reload
import limusic.composeapp.generated.resources.retry
import limusic.composeapp.generated.resources.suggestions
import limusic.composeapp.generated.resources.suggestions_failed
import limusic.composeapp.generated.resources.suggestions_hint
import org.jetbrains.compose.resources.stringResource

/**
 * Songs that would fit a playlist you own, at the foot of its list. [onLoad] runs when the shelf
 * first comes on screen. A row's + adds it; holding the row opens its menu, since there is nothing
 * to select here.
 */
fun LazyListScope.playlistSuggestions(
    suggestions: PlaylistSuggestions,
    playingId: String?,
    onLoad: () -> Unit,
    onNext: () -> Unit,
    onPlay: (Track) -> Unit,
    onAdd: (Track) -> Unit,
    onMore: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
) {
    val songs = suggestions.shelf.items
    item(key = "suggestions_header") {
        LaunchedEffect(Unit) { onLoad() }
        Column(Modifier.animateItem().padding(top = 20.dp, bottom = 4.dp)) {
            LibrarySectionHeader(
                icon = null,
                title = stringResource(Res.string.suggestions),
                trailing = {
                    if (songs.isNotEmpty() && !suggestions.failed) {
                        TextButton(onClick = onNext, enabled = !suggestions.loading) { Text(stringResource(Res.string.reload)) }
                    }
                },
            )
            Text(
                stringResource(Res.string.suggestions_hint),
                style = typo().bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
    items(songs, key = { "suggestion_${it.videoId}" }) { track ->
        val adding = track.videoId in suggestions.adding
        Column(Modifier.animateItem()) {
            SongFullWidthItems(
                track = track,
                isPlaying = playingId == track.videoId,
                onClickListener = { onPlay(track) },
                onLongClick = { onMore(track) },
                onAddToQueue = { onAddToQueue(track) },
                onPlayNext = { onPlayNext(track) },
                rightView = {
                    IconButton(onClick = { onAdd(track) }, enabled = !adding) {
                        Crossfade(adding) { done ->
                            Icon(
                                if (done) LimusicIcons.Check else LimusicIcons.Add,
                                stringResource(Res.string.add_to_this_playlist, track.title),
                                tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                },
                modifier = Modifier,
                padding = PaddingValues(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            )
        }
    }
    if (suggestions.failed) {
        item(key = "suggestions_failed") {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.suggestions_failed),
                    style = typo().bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onNext) { Text(stringResource(Res.string.retry)) }
            }
        }
    } else if (songs.isEmpty()) {
        item(key = "suggestions_loading") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CenterLoadingBox(Modifier.size(80.dp)) }
        }
    }
}
