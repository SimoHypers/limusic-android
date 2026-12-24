package com.simohypers.limusic.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.mediaservice.handler.MediaPlayerHandler
import com.simohypers.limusic.ui.component.selection.TrackSelection
import com.simohypers.limusic.ui.component.selection.TrackSelectionBar
import com.simohypers.limusic.ui.component.selection.rememberTrackSelection
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.play_next
import multiplatform.network.cmptoast.ToastGravity
import multiplatform.network.cmptoast.showToast
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** The queue's select mode. Picking and dragging want the same touches, so turning one on ends the other. */
@Composable
internal fun rememberQueueSelection(
    reordering: Boolean,
    onReorderingChange: (Boolean) -> Unit,
): TrackSelection {
    val selection = rememberTrackSelection()
    LaunchedEffect(reordering) { if (reordering) selection.exit() }
    LaunchedEffect(selection.active) { if (selection.active) onReorderingChange(false) }
    return selection
}

/**
 * The selection bar over the queue, like desktop's: Play next moves the picked rows still to play,
 * Remove takes picks out and leaves the playing song. A room's guest can only save them. [rows] is
 * the whole queue by row key, [shown] the part this view lists.
 */
@Composable
internal fun QueueSelectionBar(
    selection: TrackSelection,
    rows: List<Pair<String, Track>>,
    shown: List<Pair<String, Track>> = rows,
    bottomPadding: Dp = 0.dp,
    musicServiceHandler: MediaPlayerHandler = koinInject(),
) {
    val current by musicServiceHandler.currentSongIndex.collectAsStateWithLifecycle()
    // Another queue altogether: there is nothing left to go on picking from.
    var last by remember { mutableStateOf(rows) }
    LaunchedEffect(rows) {
        val now = rows.mapTo(HashSet()) { it.first }
        if (last.none { it.first in now }) selection.exit()
        last = rows
    }
    val picked = rows.indices.filter { selection.has(rows[it].first) }
    val canEdit = !musicServiceHandler.followingRoom

    // The queue can move between the last frame and the tap: a row that did is left alone.
    fun stillThere(): List<Int> {
        val now = musicServiceHandler.queueData.value?.data?.listTracks.orEmpty()
        return picked.filter { now.getOrNull(it)?.videoId == rows[it].second.videoId }
    }
    val playNext = stringResource(Res.string.play_next)
    TrackSelectionBar(
        selection = selection,
        rows = shown,
        bottomPadding = bottomPadding,
        inQueue = true,
        onPlayNext =
            if (canEdit && picked.any { it > current }) {
                {
                    musicServiceHandler.moveItemsToPlayNext(stillThere())
                    showToast(playNext, ToastGravity.Bottom)
                }
            } else {
                null
            },
        onRemove =
            if (canEdit && picked.any { it != current }) {
                { _, done ->
                    musicServiceHandler.removeMediaItems(stillThere())
                    done()
                }
            } else {
                null
            },
    )
}
