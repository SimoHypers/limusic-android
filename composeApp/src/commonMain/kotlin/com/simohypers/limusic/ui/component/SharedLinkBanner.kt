package com.simohypers.limusic.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.utils.connectArtists
import com.simohypers.limusic.domain.utils.toListName
import com.simohypers.limusic.viewModel.SharedLinkNotice
import kotlinx.coroutines.delay
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.added_to_queue
import limusic.composeapp.generated.resources.could_not_load_song_info
import limusic.composeapp.generated.resources.play_now
import limusic.composeapp.generated.resources.playing_next
import org.jetbrains.compose.resources.stringResource

/** What was done with an opened song link, with a Play now action. Hides 4 s after it's shown. */
@Composable
fun SharedLinkBanner(
    notice: SharedLinkNotice?,
    onPlayNow: (SharedLinkNotice) -> Unit,
    onDismiss: (SharedLinkNotice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        delay(4_000)
        dismiss(notice)
    }
    val last = rememberLastNonNull(notice)
    val track = last?.track
    FloatingBanner(
        visible = notice != null,
        title =
            stringResource(
                when {
                    track == null -> Res.string.could_not_load_song_info
                    last?.action == DataStoreManager.SHARED_LINK_ACTION_ADD_TO_QUEUE -> Res.string.added_to_queue
                    else -> Res.string.playing_next
                },
            ),
        modifier = modifier,
        subtitle =
            track?.let {
                listOfNotNull(it.title, it.artists.toListName().connectArtists().ifBlank { null }).joinToString(" · ")
            },
        subtitleMaxLines = 1,
        leading = track?.let { { SongCover(it.thumbnails?.lastOrNull()?.url, 40.dp, 8.dp) } },
        action = if (last != null && track != null) stringResource(Res.string.play_now) to { onPlayNow(last) } else null,
        onClick = { last?.let(onDismiss) },
    )
}
