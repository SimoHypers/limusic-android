package com.simohypers.limusic.ui.component.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.friends.Friend
import com.simohypers.limusic.friends.FriendTrack
import com.simohypers.limusic.friends.Item
import com.simohypers.limusic.friends.ItemKind
import com.simohypers.limusic.friends.Status
import com.simohypers.limusic.friends.cleanNote
import com.simohypers.limusic.ui.component.ActionButton
import com.simohypers.limusic.ui.component.MenuSheet
import com.simohypers.limusic.ui.component.rememberSurfaceDarkColors
import com.simohypers.limusic.ui.component.rideKeyboard
import com.simohypers.limusic.ui.icon.Block
import com.simohypers.limusic.ui.icon.Check
import com.simohypers.limusic.ui.icon.Close
import com.simohypers.limusic.ui.icon.Edit
import com.simohypers.limusic.ui.icon.Groups
import com.simohypers.limusic.ui.icon.Headphones
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.MusicNote
import com.simohypers.limusic.ui.icon.OutlinedFlag
import com.simohypers.limusic.ui.icon.PersonRemove
import com.simohypers.limusic.ui.icon.Send
import com.simohypers.limusic.ui.icon.Settings
import com.simohypers.limusic.ui.icon.Visibility
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.Call
import com.simohypers.limusic.viewModel.FriendsPage
import com.simohypers.limusic.viewModel.FriendsViewModel
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.friends_asking
import limusic.composeapp.generated.resources.friends_block
import limusic.composeapp.generated.resources.friends_block_desc
import limusic.composeapp.generated.resources.friends_block_title
import limusic.composeapp.generated.resources.friends_edit_title
import limusic.composeapp.generated.resources.friends_invisible
import limusic.composeapp.generated.resources.friends_invite_along
import limusic.composeapp.generated.resources.friends_invited
import limusic.composeapp.generated.resources.friends_invites
import limusic.composeapp.generated.resources.friends_invites_hint
import limusic.composeapp.generated.resources.friends_join
import limusic.composeapp.generated.resources.friends_knocks
import limusic.composeapp.generated.resources.friends_knocks_hint
import limusic.composeapp.generated.resources.friends_last_played
import limusic.composeapp.generated.resources.friends_let_in
import limusic.composeapp.generated.resources.friends_listen_along
import limusic.composeapp.generated.resources.friends_more_waiting
import limusic.composeapp.generated.resources.friends_not_now
import limusic.composeapp.generated.resources.friends_note_placeholder
import limusic.composeapp.generated.resources.friends_remove
import limusic.composeapp.generated.resources.friends_remove_desc
import limusic.composeapp.generated.resources.friends_remove_title
import limusic.composeapp.generated.resources.friends_report
import limusic.composeapp.generated.resources.friends_report_desc
import limusic.composeapp.generated.resources.friends_report_title
import limusic.composeapp.generated.resources.friends_sees
import limusic.composeapp.generated.resources.friends_send_playing
import limusic.composeapp.generated.resources.friends_sent
import limusic.composeapp.generated.resources.friends_sent_you
import limusic.composeapp.generated.resources.friends_settings
import limusic.composeapp.generated.resources.friends_shares
import limusic.composeapp.generated.resources.play
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A friend: who they are, what they left, their song and what can be done with it, and the rest as rows. */
@Composable
internal fun PersonSheet(
    id: String,
    viewModel: FriendsViewModel,
    onDismiss: () -> Unit,
) {
    val view by viewModel.view.collectAsStateWithLifecycle()
    val friend = view.friend(id)
    if (friend == null) {
        // No friend any more, by a tap here or on another phone.
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val playing by viewModel.playing.collectAsStateWithLifecycle()
    val sent by viewModel.sent.collectAsStateWithLifecycle()
    val calls by viewModel.calls.collectAsStateWithLifecycle()
    val inRoom by viewModel.inRoom.collectAsStateWithLifecycle()
    // The player is under both sheets.
    val play: (FriendTrack) -> Unit = {
        viewModel.close(FriendsPage.Everyone)
        viewModel.play(it)
    }
    var removing by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    MenuSheet(onDismiss) { run ->
        val colors = rememberSurfaceDarkColors()
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            val now = friend.now?.track
            Top(friend.name, now, onPlay = { run { now?.let(play) } }, face = { FriendFace(friend, it, note = false) }) {
                Text(lineOf(friend), style = typo().bodySmall, color = colors.subtitle, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            val left = view.waiting.filter { it.from == id }
            left.firstOrNull()?.let { Newest(it, friend, viewModel, play, run) }
            if (left.size > 1) {
                TextButton({ run { viewModel.open(FriendsPage.Everyone) } }, Modifier.padding(horizontal = 8.dp)) {
                    Text(pluralStringResource(Res.plurals.friends_more_waiting, left.size - 1, left.size - 1))
                }
            }
            Song(friend, asked = id in view.asked, first = left.isEmpty(), inRoom, viewModel, play, run)
            val call = calls[id]
            if (call == Call.Can || call == Call.Called) {
                val done = call == Call.Called
                val accent = MaterialTheme.colorScheme.primary.takeIf { done }
                ActionButton(
                    if (done) LimusicIcons.Check else LimusicIcons.Groups,
                    if (done) Res.string.friends_invited else Res.string.friends_invite_along,
                    textColor = accent,
                    iconColor = accent ?: Color.Unspecified,
                ) { viewModel.invite(friend) }
            }
            playing?.let { song ->
                val done = (id to song.id) in sent
                val accent = MaterialTheme.colorScheme.primary.takeIf { done }
                ActionButton(
                    if (done) LimusicIcons.Check else LimusicIcons.Send,
                    if (done) Res.string.friends_sent else Res.string.friends_send_playing,
                    textColor = accent,
                    iconColor = accent ?: Color.Unspecified,
                    subtitle = oneLine(song),
                    trailing = { Cover(song, 40.dp) },
                ) { viewModel.toggleSent(friend, song) }
            }
            ActionButton(
                LimusicIcons.Visibility,
                Res.string.friends_sees,
                trailing = { Switch(checked = friend.shows, onCheckedChange = null) },
            ) { viewModel.setShows(id, !friend.shows) }
            ActionButton(LimusicIcons.OutlinedFlag, Res.string.friends_report) { reporting = true }
            val danger = MaterialTheme.colorScheme.error
            ActionButton(LimusicIcons.Block, Res.string.friends_block, textColor = danger, iconColor = danger) { blocking = true }
            ActionButton(LimusicIcons.PersonRemove, Res.string.friends_remove, textColor = danger, iconColor = danger) { removing = true }
        }
    }
    if (reporting) {
        AskSheet(
            stringResource(Res.string.friends_report_title, friend.name),
            stringResource(Res.string.friends_report_desc),
            stringResource(Res.string.friends_report),
            onDismiss = { reporting = false },
            onConfirm = { viewModel.report(id) },
            danger = false,
        )
    }
    if (blocking) {
        AskSheet(
            stringResource(Res.string.friends_block_title, friend.name),
            stringResource(Res.string.friends_block_desc),
            stringResource(Res.string.friends_block),
            onDismiss = { blocking = false },
        ) { viewModel.block(id) }
    }
    if (removing) {
        AskSheet(
            stringResource(Res.string.friends_remove_title, friend.name),
            stringResource(Res.string.friends_remove_desc),
            stringResource(Res.string.friends_remove),
            onDismiss = { removing = false },
        ) { viewModel.remove(id) }
    }
}

/** What they played last while nothing is on, and what can be done with their song. [first]: nothing above asks for more. */
@Composable
private fun Song(
    friend: Friend,
    asked: Boolean,
    first: Boolean,
    inRoom: Boolean,
    viewModel: FriendsViewModel,
    play: (FriendTrack) -> Unit,
    run: (() -> Unit) -> Unit,
) {
    val now = friend.now
    val song = now ?: friend.last
    if (now == null && song != null) SongRow(song.track, withAgo(stringResource(Res.string.friends_last_played), song.at)) { run { play(song.track) } }
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (first && song != null) LineUp { next -> run { viewModel.queue(song.track, next) } }
        if (!asked && (now == null || inRoom)) return@Column
        Button(
            { viewModel.knock(friend) },
            colors = if (asked || !first) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
        ) {
            Icon(if (asked) LimusicIcons.Close else LimusicIcons.Headphones, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (asked) Res.string.friends_asking else Res.string.friends_listen_along), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A song that is not on right now, and what it has to do with them. A tap plays it. */
@Composable
private fun SongRow(
    track: FriendTrack,
    line: String,
    end: @Composable () -> Unit = {},
    onPlay: () -> Unit,
) = Entry(
    track.title,
    onClick = onPlay,
    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
    second = track.artist.ifBlank { null },
    line = line,
    clickLabel = stringResource(Res.string.play),
    end = end,
) { Cover(track, COVER, playSign = true) }

/** The newest thing they left: a song, or a question that wants a yes. */
@Composable
private fun Newest(
    item: Item,
    friend: Friend,
    viewModel: FriendsViewModel,
    play: (FriendTrack) -> Unit,
    run: (() -> Unit) -> Unit,
) {
    if (item.kind == ItemKind.Song) {
        val track = item.track ?: return
        SongRow(
            track,
            withAgo(stringResource(Res.string.friends_sent_you), item.at),
            end = { DismissButton { viewModel.dismiss(item) } },
        ) {
            run {
                viewModel.dismiss(item)
                play(track)
            }
        }
        Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
            LineUp { next ->
                run {
                    viewModel.dismiss(item)
                    viewModel.queue(track, next)
                }
            }
        }
        return
    }
    val colors = rememberSurfaceDarkColors()
    val room = item.kind == ItemKind.Room
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
        Text(
            stringResource(if (room) Res.string.friends_invites else Res.string.friends_knocks, friend.name),
            style = typo().labelMedium,
            color = colors.content,
        )
        Text(
            stringResource(if (room) Res.string.friends_invites_hint else Res.string.friends_knocks_hint),
            style = typo().bodySmall,
            color = colors.subtitle,
            modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YesButton(item, viewModel, Modifier.weight(1f))
            FilledTonalButton({ viewModel.dismiss(item) }, Modifier.weight(1f)) {
                Text(stringResource(Res.string.friends_not_now), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Join, or Let in where that is possible ([FriendsViewModel.lets]). */
@Composable
internal fun YesButton(
    item: Item,
    viewModel: FriendsViewModel,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
) {
    val room = item.kind == ItemKind.Room
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val lets by viewModel.lets.collectAsStateWithLifecycle()
    if (!room && !lets) return
    Button({ if (room) viewModel.join(item) else viewModel.letIn(item) }, modifier, enabled = !busy, contentPadding = contentPadding) {
        Text(stringResource(if (room) Res.string.friends_join else Res.string.friends_let_in), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The user's own: how they appear, their line, what friends see, and the way to the rest. */
@Composable
internal fun OwnSheet(
    viewModel: FriendsViewModel,
    onSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val view by viewModel.view.collectAsStateWithLifecycle()
    val me = view.me
    if (!view.signedIn) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    MenuSheet(onDismiss, Modifier.rideKeyboard(keepTop = true)) { run ->
        val colors = rememberSurfaceDarkColors()
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Top(me.name, shownSong(me, viewModel), face = { OwnFace(me, it) }) { NoteField(me.note, viewModel::setNote) }
            listOf(Status.On, Status.Idle, Status.Dnd, Status.Off).forEach { status ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = me.status == status, role = Role.RadioButton) { viewModel.setStatus(status) }
                        .heightIn(min = 44.dp)
                        .padding(start = 20.dp, end = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // In the column of the rows' icons below.
                    Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) { StatusMark(status, 14.dp) }
                    Text(
                        stringResource(if (status == Status.Off) Res.string.friends_invisible else statusWord(status)),
                        style = typo().labelSmall,
                        color = colors.content,
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                    )
                    if (me.status == status) {
                        Icon(LimusicIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), thickness = 0.5.dp, color = colors.disabled.copy(alpha = .3f))
            ActionButton(
                LimusicIcons.MusicNote,
                Res.string.friends_shares,
                trailing = { Switch(checked = me.sharing, onCheckedChange = null) },
            ) { viewModel.setSharing(!me.sharing) }
            ActionButton(LimusicIcons.Edit, Res.string.friends_edit_title) { run { viewModel.open(FriendsPage.Edit) } }
            ActionButton(LimusicIcons.Settings, Res.string.friends_settings) {
                run {
                    viewModel.closeAll()
                    onSettings()
                }
            }
        }
    }
}

/** The line next to the status, typed in place. It is kept as it stands when the sheet or the keyboard goes. */
@Composable
private fun NoteField(
    note: String,
    onSave: (String, failed: () -> Unit) -> Unit,
) {
    val colors = rememberSurfaceDarkColors()
    val focus = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf(note) }
    // What was last asked for, so that the same line is not sent twice.
    var kept by remember { mutableStateOf(note) }
    val save by rememberUpdatedState {
        cleanNote(text)?.takeIf { it != kept }?.let {
            val before = kept
            kept = it
            // Not kept after all: Done tries again.
            onSave(it) { kept = before }
        }
    }
    DisposableEffect(Unit) { onDispose { save() } }
    Column {
        BasicTextField(
            value = text,
            // One that is too long stops here; what else cannot be in a line is not kept.
            onValueChange = { if (cleanNote(it) != null || it.length < text.length) text = it },
            singleLine = true,
            textStyle = typo().bodyMedium.copy(color = colors.content),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions =
                KeyboardActions(
                    onDone = {
                        save()
                        focus.clearFocus()
                    },
                ),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { field ->
                Box(Modifier.heightIn(min = 32.dp), contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) Text(stringResource(Res.string.friends_note_placeholder), style = typo().bodyMedium, color = colors.subtitle)
                    field()
                }
            },
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.content.copy(alpha = .16f)))
    }
}
