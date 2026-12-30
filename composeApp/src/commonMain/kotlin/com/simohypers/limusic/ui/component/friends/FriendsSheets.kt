package com.simohypers.limusic.ui.component.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.simohypers.limusic.extension.formatTimeAgo
import com.simohypers.limusic.friends.Friend
import com.simohypers.limusic.friends.FriendTrack
import com.simohypers.limusic.friends.Me
import com.simohypers.limusic.friends.Status
import com.simohypers.limusic.ui.component.LimusicLoader
import com.simohypers.limusic.ui.component.SettingSheet
import com.simohypers.limusic.ui.component.playerIsPlaying
import com.simohypers.limusic.ui.component.rememberHolderPainter
import com.simohypers.limusic.ui.component.rememberSurfaceDarkColors
import com.simohypers.limusic.ui.icon.Close
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.PlayArrow
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.FriendsPage
import com.simohypers.limusic.viewModel.FriendsViewModel
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.add_to_queue
import limusic.composeapp.generated.resources.cancel
import limusic.composeapp.generated.resources.play_next
import limusic.composeapp.generated.resources.remove
import org.jetbrains.compose.resources.stringResource

/** The open sheets of Friends, over whatever screen is there. */
@Composable
fun FriendsSheets(
    viewModel: FriendsViewModel,
    onSettings: () -> Unit,
) {
    val pages by viewModel.pages.collectAsStateWithLifecycle()
    pages.forEach { page ->
        key(page) {
            val close = { viewModel.close(page) }
            when (page) {
                FriendsPage.Everyone -> EveryoneSheet(viewModel, onSettings, close)
                is FriendsPage.Person -> PersonSheet(page.id, viewModel, close)
                FriendsPage.Mine -> OwnSheet(viewModel, onSettings, close)
                is FriendsPage.Setup -> SetupSheet(page, viewModel, close)
                FriendsPage.Edit -> EditSheet(viewModel, close)
                is FriendsPage.Restore -> RestoreSheet(page, viewModel, close)
                FriendsPage.Add -> AddFriendSheet(viewModel, close)
                is FriendsPage.Confirm -> ConfirmFriendSheet(page, viewModel, close)
                is FriendsPage.Send -> SendSheet(page.song, viewModel, close)
            }
        }
    }
}

// --- What several of them are made of -----------------------------------------------------------------

/** The line under a friend's name: their own, else how they are. */
@Composable
internal fun lineOf(friend: Friend): String = friend.note.ifEmpty { stringResource(statusWord(friend.status)) }

internal fun oneLine(track: FriendTrack) = listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString(" • ")

/** The user's own song as friends see it: none that is paused, kept to oneself, or played by somebody invisible. */
@Composable
internal fun shownSong(
    me: Me,
    viewModel: FriendsViewModel,
): FriendTrack? {
    val playing by viewModel.playing.collectAsStateWithLifecycle()
    val on = playerIsPlaying()
    return playing.takeIf { on && me.sharing && me.status != Status.Off }
}

/** How long ago, or null in the first minute, when it would read as if it still played. */
@Composable
internal fun ago(at: Long): String? {
    if (Clock.System.now().epochSeconds - at < 60) return null
    return Instant.fromEpochSeconds(at).toLocalDateTime(TimeZone.currentSystemDefault()).formatTimeAgo()
}

/** "[what] · 2 hours ago". */
@Composable
internal fun withAgo(
    what: String,
    at: Long,
): String = ago(at)?.let { "$what · $it" } ?: what

@Composable
internal fun Cover(
    track: FriendTrack,
    size: Dp,
    modifier: Modifier = Modifier,
    playSign: Boolean = false,
) {
    Box(modifier.size(size).clip(rounded(size * .15f)), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = track.thumbnail,
            placeholder = rememberHolderPainter(),
            error = rememberHolderPainter(),
            fallback = rememberHolderPainter(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).scale(zoomOf(track.thumbnail)),
        )
        if (playSign) {
            Box(Modifier.size(size * .36f).clip(CircleShape).background(Color.Black.copy(alpha = .5f)), contentAlignment = Alignment.Center) {
                Icon(LimusicIcons.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * .25f))
            }
        }
    }
}

/**
 * Somebody or a song in one row: the [lead] shows them, then the name, a [second] thing that matters as much, one
 * [line] of words, and what can be done at the [end].
 */
@Composable
internal fun Entry(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    second: String? = null,
    line: String? = null,
    lineColour: Color = Color.Unspecified,
    status: String? = null,
    clickLabel: String? = null,
    faint: Boolean = false,
    end: @Composable () -> Unit = {},
    lead: @Composable () -> Unit,
) {
    val colors = rememberSurfaceDarkColors()
    Row(
        modifier
            .fillMaxWidth()
            .clip(rounded(14.dp))
            .clickable(onClickLabel = clickLabel, onClick = onClick)
            .semantics { if (status != null) stateDescription = status }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lead()
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = typo().labelMedium, color = if (faint) colors.subtitle else colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (second != null) {
                Text(
                    second,
                    style = typo().bodyMedium,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (line != null) {
                Text(line, style = typo().bodySmall, color = lineColour.takeOrElse { colors.subtitle }, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        end()
    }
}

@Composable
internal fun DismissButton(onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(40.dp)) {
        Icon(
            LimusicIcons.Close,
            contentDescription = stringResource(Res.string.remove),
            tint = rememberSurfaceDarkColors().subtitle,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** Whom a sheet is about, large: over the cover of the [song] that is on, else their face alone. [words] go under it. */
@Composable
internal fun Top(
    name: String,
    song: FriendTrack?,
    onPlay: (() -> Unit)? = null,
    face: @Composable (Dp) -> Unit,
    words: @Composable () -> Unit,
) {
    val colors = rememberSurfaceDarkColors()
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        if (song != null) FaceOnCover(song, 112.dp, onPlay = onPlay, face = face) else face(COVER)
        Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = typo().headlineLarge, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (song != null) {
                Text(song.title, style = typo().labelSmall, color = colors.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (song.artist.isNotBlank()) {
                    Text(song.artist, style = typo().bodyMedium, color = colors.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            words()
        }
    }
}

/** Play next and Add to queue, the two halves of one button. */
@Composable
internal fun LineUp(onQueue: (next: Boolean) -> Unit) {
    val colors = rememberSurfaceDarkColors()
    val line = colors.content.copy(alpha = .16f)
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(CircleShape).border(1.dp, line, CircleShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(true to Res.string.play_next, false to Res.string.add_to_queue).forEach { (next, label) ->
            if (!next) Box(Modifier.width(1.dp).fillMaxHeight().background(line))
            Text(
                stringResource(label),
                style = typo().labelSmall,
                color = colors.content,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .weight(1f)
                        .clickable(role = Role.Button) { onQueue(next) }
                        .padding(horizontal = 10.dp, vertical = 11.dp),
            )
        }
    }
}

/** A sheet's own button, as wide as the sheet, which shows that it waits. */
@Composable
internal fun WideButton(
    text: String,
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    Button(onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
        if (busy) LimusicLoader(Modifier.size(20.dp), color = LocalContentColor.current) else Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The question before something that is not undone by the same tap. [danger]: it takes something away. */
@Composable
internal fun AskSheet(
    title: String,
    text: String,
    confirm: String,
    onDismiss: () -> Unit,
    danger: Boolean = true,
    more: (@Composable () -> Unit)? = null,
    onConfirm: () -> Unit,
) {
    SettingSheet(title, onDismiss) { colors ->
        Text(text, style = typo().bodyMedium, color = colors.subtitle)
        more?.invoke()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
            Button(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                colors =
                    if (danger) {
                        ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                    } else {
                        ButtonDefaults.buttonColors()
                    },
            ) { Text(confirm) }
        }
    }
}
