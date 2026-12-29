package com.simohypers.limusic.ui.component.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.friends.Face
import com.simohypers.limusic.friends.Friend
import com.simohypers.limusic.friends.FriendTrack
import com.simohypers.limusic.friends.FriendsView
import com.simohypers.limusic.friends.Item
import com.simohypers.limusic.friends.ItemKind
import com.simohypers.limusic.friends.Me
import com.simohypers.limusic.friends.Phase
import com.simohypers.limusic.friends.Played
import com.simohypers.limusic.friends.Status
import com.simohypers.limusic.ui.component.LimusicLoader
import com.simohypers.limusic.ui.component.playerIsPlaying
import com.simohypers.limusic.ui.component.rememberSurfaceDarkColors
import com.simohypers.limusic.ui.icon.Check
import com.simohypers.limusic.ui.icon.CloudOff
import com.simohypers.limusic.ui.icon.Headphones
import com.simohypers.limusic.ui.icon.Info
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.PersonAdd
import com.simohypers.limusic.ui.icon.Send
import com.simohypers.limusic.ui.theme.AppThemeContent
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.FriendsPage
import com.simohypers.limusic.viewModel.FriendsViewModel
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.friends_add
import limusic.composeapp.generated.resources.friends_asking
import limusic.composeapp.generated.resources.friends_asks_along
import limusic.composeapp.generated.resources.friends_asks_with
import limusic.composeapp.generated.resources.friends_empty_text
import limusic.composeapp.generated.resources.friends_for_you
import limusic.composeapp.generated.resources.friends_full_note
import limusic.composeapp.generated.resources.friends_have_profile
import limusic.composeapp.generated.resources.friends_intro_private
import limusic.composeapp.generated.resources.friends_intro_text
import limusic.composeapp.generated.resources.friends_intro_title
import limusic.composeapp.generated.resources.friends_invisible
import limusic.composeapp.generated.resources.friends_invite_title
import limusic.composeapp.generated.resources.friends_listen_along
import limusic.composeapp.generated.resources.friends_listening_now
import limusic.composeapp.generated.resources.friends_offline
import limusic.composeapp.generated.resources.friends_offline_note
import limusic.composeapp.generated.resources.friends_online
import limusic.composeapp.generated.resources.friends_send_playing
import limusic.composeapp.generated.resources.friends_sent
import limusic.composeapp.generated.resources.friends_sent_you
import limusic.composeapp.generated.resources.friends_signed_out_note
import limusic.composeapp.generated.resources.friends_start
import limusic.composeapp.generated.resources.friends_update_note
import limusic.composeapp.generated.resources.play
import limusic.composeapp.generated.resources.retry
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Everyone: what waits for the user, who is listening and to what, who else is here, and who is not.
 * Before there is a profile it says what this is; before there is a friend, how to get one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EveryoneSheet(
    viewModel: FriendsViewModel,
    onDismiss: () -> Unit,
) {
    val view by viewModel.view.collectAsStateWithLifecycle()
    val pages by viewModel.pages.collectAsStateWithLifecycle()
    val onTop = pages.lastOrNull() == FriendsPage.Everyone
    // Looked at is seen, on the way in and while it stands open with nothing over it.
    LaunchedEffect(view.items, onTop) { if (onTop) viewModel.markSeen() }
    AppThemeContent {
        val colors = rememberSurfaceDarkColors()
        val scope = rememberCoroutineScope()
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        // Playing something ends the visit: the player is under the sheet.
        val play: (FriendTrack) -> Unit = {
            viewModel.play(it)
            scope.launch {
                sheetState.hide()
                onDismiss()
            }
        }
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = colors.container,
            contentColor = colors.content,
            shape = rounded(topStart = 20.dp, topEnd = 20.dp),
            dragHandle = { Box(Modifier.padding(vertical = 8.dp).size(60.dp, 4.dp).clip(CircleShape).background(colors.handle)) },
            scrimColor = Color.Black.copy(alpha = .5f),
            contentWindowInsets = { WindowInsets(0) },
        ) {
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp
            // Full height for a list, under the status bar and the 20 dp of the handle.
            BoxWithConstraints {
                when {
                    !view.signedIn -> Intro(view.signedOut, viewModel, Modifier.padding(bottom = bottom))
                    view.friends.isEmpty() -> Column(Modifier.padding(bottom = bottom)) { NobodyYet(view, viewModel) }
                    else ->
                        Column(Modifier.height(maxHeight - statusBar - 20.dp)) {
                            Header(view.me, viewModel)
                            Everyone(view, viewModel, play, PaddingValues(start = 12.dp, end = 8.dp, bottom = bottom))
                        }
                }
            }
        }
    }
}

/** The user's own row, as friends see it: a tap opens their own sheet. At its end the way to a new friend. */
@Composable
private fun Header(
    me: Me,
    viewModel: FriendsViewModel,
) {
    val playing by viewModel.playing.collectAsStateWithLifecycle()
    val on = playerIsPlaying()
    // Friends see no song that is paused, kept to oneself, or played by somebody invisible.
    val song = playing.takeIf { on && me.sharing && me.status != Status.Off }
    val status = stringResource(if (me.status == Status.Off) Res.string.friends_invisible else statusWord(me.status))
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Entry(
            me.name,
            song = song,
            line = me.note.ifEmpty { status },
            status = status,
            onClick = { viewModel.open(FriendsPage.Mine) },
            // As tall without a song: a pause must not move the list under a finger.
            modifier = Modifier.weight(1f).heightIn(min = COVER + 16.dp),
        ) { if (song == null) OwnFace(me, FACE) else FaceOnCover(song) { OwnFace(me, it) } }
        FilledTonalIconButton({ viewModel.open(FriendsPage.Add) }) {
            Icon(LimusicIcons.PersonAdd, contentDescription = stringResource(Res.string.friends_add), modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun Everyone(
    view: FriendsView,
    viewModel: FriendsViewModel,
    play: (FriendTrack) -> Unit,
    padding: PaddingValues,
) {
    val left = view.waiting.mapNotNull { item -> view.friend(item.from)?.let { item to it } }
    // As on Home: who is listening first. Of who is not here, the latest to stop.
    val (on, idle) = view.faces().filter { it.status != Status.Off }.partition { it.now != null }
    val off = view.friends.filter { it.status == Status.Off }.sortedByDescending { it.last?.at ?: 0 }
    LazyColumn(contentPadding = padding) {
        item(key = "note") { Note(view.phase, viewModel::retry) }
        if (left.isNotEmpty()) {
            title(Res.string.friends_for_you)
            items(left, key = { (item, _) -> "item ${item.id}" }) { (item, from) -> Left(item, from, viewModel, play, Modifier.animateItem()) }
        }
        listOf(Res.string.friends_listening_now to on, Res.string.friends_online to idle, Res.string.friends_offline to off).forEach { (title, friends) ->
            if (friends.isEmpty()) return@forEach
            title(title)
            items(friends, key = { it.id }) { Person(it, asked = it.id in view.asked, viewModel, play, Modifier.animateItem()) }
        }
    }
}

private fun LazyListScope.title(text: StringResource) =
    item(key = text.key) {
        Text(
            stringResource(text),
            style = typo().headlineMedium,
            color = rememberSurfaceDarkColors().content,
            modifier = Modifier.animateItem().padding(start = 8.dp, top = 18.dp, bottom = 4.dp),
        )
    }

/** Why the list may be behind. */
@Composable
private fun Note(
    phase: Phase,
    onRetry: () -> Unit,
) {
    val (icon, text, again) =
        when (phase) {
            Phase.Offline -> Triple(LimusicIcons.CloudOff, Res.string.friends_offline_note, true)
            Phase.Full -> Triple(LimusicIcons.Info, Res.string.friends_full_note, true)
            Phase.Update -> Triple(LimusicIcons.Info, Res.string.friends_update_note, false)
            else -> return
        }
    val colors = rememberSurfaceDarkColors()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clip(rounded(14.dp))
            .background(colors.content.copy(alpha = .06f))
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon as ImageVector, contentDescription = null, tint = colors.subtitle, modifier = Modifier.size(18.dp))
        Text(stringResource(text), style = typo().bodySmall, color = colors.content, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
        if (again) TextButton(onRetry) { Text(stringResource(Res.string.retry)) }
    }
}

// --- Rows -------------------------------------------------------------------------------------------

/**
 * Somebody in one row: the [lead] shows them, then their name, the [song] that is on, one [line] of words, and what
 * can be done at the [end].
 */
@Composable
private fun Entry(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    song: FriendTrack? = null,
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
            if (song != null) {
                Text(
                    listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" • "),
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

/** What a row does with one tap. In the accent once it is done, when [state] says what a second tap undoes. */
@Composable
private fun Act(
    icon: ImageVector,
    description: String,
    state: String?,
    onClick: () -> Unit,
) = IconButton(onClick, Modifier.size(44.dp, 48.dp).semantics { if (state != null) stateDescription = state }) {
    Icon(
        icon,
        contentDescription = description,
        tint = if (state != null) MaterialTheme.colorScheme.primary else rememberSurfaceDarkColors().subtitle,
        modifier = Modifier.size(22.dp),
    )
}

/**
 * A friend: over the cover of their song while they listen, which a tap plays, else their face and what they
 * played last. The row opens their sheet; asking to listen along and sending them the user's own song take one tap.
 */
@Composable
private fun Person(
    friend: Friend,
    asked: Boolean,
    viewModel: FriendsViewModel,
    play: (FriendTrack) -> Unit,
    modifier: Modifier,
) {
    val mine by viewModel.playing.collectAsStateWithLifecycle()
    val sent by viewModel.sent.collectAsStateWithLifecycle()
    val off = friend.status == Status.Off
    val now = friend.now?.track
    val last = friend.last?.takeIf { now == null }
    val status = stringResource(statusWord(friend.status))
    val asking = stringResource(Res.string.friends_asking)
    Entry(
        friend.name,
        onClick = { viewModel.open(FriendsPage.Person(friend.id)) },
        modifier = modifier,
        song = now,
        line =
            when {
                asked -> asking
                !off && friend.note.isNotEmpty() -> friend.note
                last != null -> withAgo(last.track.title, last.at)
                else -> status.takeIf { now == null }
            },
        lineColour = if (asked) MaterialTheme.colorScheme.primary else Color.Unspecified,
        status = status,
        faint = off,
        end = {
            if (last != null) LastCover(last.track, Modifier.alpha(if (off) .6f else 1f)) { play(last.track) }
            if (now != null || asked) {
                Act(LimusicIcons.Headphones, stringResource(Res.string.friends_listen_along), asking.takeIf { asked }) { viewModel.knock(friend) }
            }
            mine?.let { song ->
                val done = (friend.id to song.id) in sent
                Act(
                    if (done) LimusicIcons.Check else LimusicIcons.Send,
                    stringResource(Res.string.friends_send_playing),
                    if (done) stringResource(Res.string.friends_sent) else null,
                ) { viewModel.toggleSent(friend, song) }
            }
        },
    ) { if (now == null) FriendFace(friend, FACE) else FaceOnCover(now, onPlay = { play(now) }) { FriendFace(friend, it, note = false) } }
}

private val FACE = 48.dp

@Composable
private fun LastCover(
    track: FriendTrack,
    modifier: Modifier,
    onPlay: () -> Unit,
) {
    Box(
        Modifier.size(48.dp).clip(rounded(10.dp)).clickable(onClickLabel = stringResource(Res.string.play), onClick = onPlay),
        contentAlignment = Alignment.Center,
    ) { Cover(track, 40.dp, modifier) }
}

/** Something a friend left: a song, which a tap plays, or a question with its yes. */
@Composable
private fun Left(
    item: Item,
    from: Friend,
    viewModel: FriendsViewModel,
    play: (FriendTrack) -> Unit,
    modifier: Modifier,
) {
    if (item.kind == ItemKind.Song) {
        val track = item.track ?: return
        val open = {
            viewModel.dismiss(item)
            play(track)
        }
        Entry(
            from.name,
            onClick = open,
            modifier = modifier,
            song = track,
            line = withAgo(stringResource(Res.string.friends_sent_you), item.at),
            clickLabel = stringResource(Res.string.play),
            end = { DismissButton { viewModel.dismiss(item) } },
        ) { FaceOnCover(track, onPlay = open) { FriendFace(from, it, note = false) } }
        return
    }
    Entry(
        from.name,
        onClick = { viewModel.open(FriendsPage.Person(from.id)) },
        modifier = modifier,
        line = stringResource(if (item.kind == ItemKind.Room) Res.string.friends_asks_along else Res.string.friends_asks_with),
        end = {
            YesButton(item, viewModel, Modifier.height(36.dp), PaddingValues(horizontal = 14.dp))
            DismissButton { viewModel.dismiss(item) }
        },
    ) { FriendFace(from, FACE) }
}

// --- Before there is anybody --------------------------------------------------------------------------

@Composable
private fun Words(
    title: String,
    text: String,
) {
    val colors = rememberSurfaceDarkColors()
    Text(title, style = typo().titleMedium, color = colors.content, textAlign = TextAlign.Center)
    Text(text, style = typo().bodyMedium, color = colors.subtitle, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))
}

@Composable
private fun NobodyYet(
    view: FriendsView,
    viewModel: FriendsViewModel,
) {
    Header(view.me, viewModel)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (view.phase == Phase.Connecting) {
            LimusicLoader(Modifier.padding(vertical = 40.dp).size(36.dp))
            return@Column
        }
        Note(view.phase, viewModel::retry)
        Spacer(Modifier.height(20.dp))
        Words(stringResource(Res.string.friends_invite_title), stringResource(Res.string.friends_empty_text))
        WideButton(stringResource(Res.string.friends_add)) { viewModel.open(FriendsPage.Add) }
    }
}

/** Before there is a profile: three faces as they will stand there, what this is, and the two ways in. */
@Composable
private fun Intro(
    signedOut: Boolean,
    viewModel: FriendsViewModel,
    modifier: Modifier,
) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Not people of anybody's: nothing to translate, and nothing to load.
        val song = Played(FriendTrack("", "", ""), at = 0)
        Row(Modifier.padding(top = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FriendFace(Friend("", "M", Face(tint = 1), status = Status.On, now = song), 48.dp)
            FriendFace(Friend("", "L", Face(tint = 4), status = Status.On, now = song), 48.dp)
            FriendFace(Friend("", "N", Face(tint = 6), status = Status.Idle), 48.dp)
        }
        Words(
            stringResource(Res.string.friends_intro_title),
            stringResource(if (signedOut) Res.string.friends_signed_out_note else Res.string.friends_intro_text),
        )
        WideButton(stringResource(Res.string.friends_start)) { viewModel.open(FriendsPage.Setup()) }
        // As wide as the first: most people come from the desktop app and have one.
        FilledTonalButton(
            { viewModel.open(FriendsPage.Restore()) },
            Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 44.dp),
            contentPadding = ButtonDefaults.ContentPadding,
        ) { Text(stringResource(Res.string.friends_have_profile), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Text(
            stringResource(Res.string.friends_intro_private),
            style = typo().bodySmall,
            color = rememberSurfaceDarkColors().subtitle,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
