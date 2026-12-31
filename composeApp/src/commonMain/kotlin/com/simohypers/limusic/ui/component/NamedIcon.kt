package com.simohypers.limusic.ui.component

import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The icon of a button that has no words of its own: it tells a screen reader (and the device
 * tests) what the button does. An icon beside its own words is a plain [Icon] without a description.
 */
@Composable
fun NamedIcon(
    imageVector: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) = Icon(imageVector, nameOf(imageVector.name)?.let { stringResource(it) }, modifier, tint)

/** By the icon's own name, so that asking does not build every icon in the list. */
internal fun nameOf(icon: String): StringResource? =
    when (icon) {
        "PlayArrow", "PlayCircle" -> Res.string.play
        "Pause", "PauseCircle" -> Res.string.pause
        "SkipPrevious", "FastRewind" -> Res.string.previous_song
        "SkipNext", "FastForward" -> Res.string.next_song
        "Replay5" -> Res.string.seek_back_5
        "Forward5" -> Res.string.seek_forward_5
        "Shuffle", "DynamicShuffle" -> Res.string.shuffle
        "Repeat" -> Res.string.repeat
        "RepeatOne" -> Res.string.repeat_one_song
        "FavoriteBorder" -> Res.string.like
        "Favorite" -> Res.string.comments_remove_like
        "MoreVert" -> Res.string.more
        "QueueMusic" -> Res.string.queue
        "PlaylistAdd" -> Res.string.add_to_a_playlist
        "Lyrics" -> Res.string.lyrics
        "Info" -> Res.string.song_info
        "Headphones" -> Res.string.audio_output
        "Movie", "MovieOff" -> Res.string.video
        "Fullscreen" -> Res.string.full_screen
        "FullscreenExit" -> Res.string.full_screen_exit
        "Subtitles", "SubtitlesOff" -> Res.string.subtitles
        "ArrowBackIosNew" -> Res.string.go_back
        "Close", "KeyboardArrowDown" -> Res.string.close
        "Search" -> Res.string.search
        "Settings" -> Res.string.settings
        "History" -> Res.string.history
        "Notifications" -> Res.string.notification
        "Insights" -> Res.string.stats_title
        "Add" -> Res.string.add
        "Remove" -> Res.string.remove
        "Edit" -> Res.string.comments_edit
        "Delete" -> Res.string.delete
        "Share" -> Res.string.share
        "Download" -> Res.string.download
        "ContentCopy" -> Res.string.ltd_copy
        "RestartAlt" -> Res.string.reset
        "QrCodeScanner" -> Res.string.ltd_scan
        else -> null
    }
