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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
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
import com.simohypers.limusic.ui.component.rememberSurfaceDarkColors
import com.simohypers.limusic.ui.icon.CloudOff
import com.simohypers.limusic.ui.icon.Info
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.PersonAdd
import com.simohypers.limusic.ui.icon.PlayArrow
import com.simohypers.limusic.ui.theme.AppThemeContent
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.FriendsPage
import com.simohypers.limusic.viewModel.FriendsViewModel
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.friends_add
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
import limusic.composeapp.generated.resources.friends_listening_now
import limusic.composeapp.generated.resources.friends_offline
import limusic.composeapp.generated.resources.friends_offline_note
import limusic.composeapp.generated.resources.friends_online
import limusic.composeapp.generated.resources.friends_sent_this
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
                            Everyone(view, viewModel, play, PaddingValues(start = 12.dp, end = 12.dp, bottom = bottom))
                        }
                }
            }
        }
    }
}

/** The user's own face, status and line, which open their own sheet, and the way to a new friend. */
@Composable
private fun Header(
    me: Me,
    viewModel: FriendsViewModel,
) {
    val colors = rememberSurfaceDarkColors()
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(rounded(14.dp))
                .clickable { viewModel.open(FriendsPage.Mine) }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OwnFace(me, 44.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(me.name, style = typo().labelMedium, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    me.note.ifEmpty { stringResource(if (me.status == Status.Off) Res.string.friends_invisible else statusWord(me.status)) },
                    style = typo().bodySmall,
                    color = colors.subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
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
            title(Res.string.friends_for_you, null)
            items(left, key = { (item, _) -> "item ${item.id}" }) { (item, from) -> Left(item, from, viewModel, play, Modifier.animateItem()) }
        }
        if (on.isNotEmpty()) {
            title(Res.string.friends_listening_now, on.size)
            items(on, key = { it.id }) { f -> f.now?.let { Listening(f, it, viewModel, play, Modifier.animateItem()) } }
        }
        if (idle.isNotEmpty()) {
            title(Res.string.friends_online, idle.size)
            items(idle, key = { it.id }) { Person(it, viewModel, play, Modifier.animateItem()) }
        }
        if (off.isNotEmpty()) {
            title(Res.string.friends_offline, off.size)
            items(off, key = { it.id }) { Person(it, viewModel, play, Modifier.animateItem()) }
        }
    }
}

private fun LazyListScope.title(
    text: StringResource,
    count: Int?,
) = item(key = text.key) {
    val colors = rememberSurfaceDarkColors()
    Row(Modifier.animateItem().padding(start = 8.dp, top = 14.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val style = typo().bodyMedium.copy(fontWeight = FontWeight.Medium)
        Text(stringResource(text), style = style, color = colors.subtitle)
        if (count != null) Text("$count", style = style, color = colors.subtitle.copy(alpha = .6f))
    }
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

/** What a row starts with, two lines of words, and what it ends with. */
@Composable
private fun TwoLines(
    first: String,
    second: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    clickLabel: String? = null,
    faint: Boolean = false,
    end: (@Composable () -> Unit)? = null,
    start: @Composable () -> Unit,
) {
    val colors = rememberSurfaceDarkColors()
    Row(
        modifier
            .fillMaxWidth()
            .clip(rounded(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClickLabel = clickLabel, onClick = onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        start()
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(first, style = typo().labelSmall, color = if (faint) colors.subtitle else colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(second, style = typo().bodySmall, color = colors.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        end?.invoke()
    }
}

/** Somebody listening: them over their song. A tap on the one opens their sheet, on the other plays it. */
@Composable
private fun Listening(
    friend: Friend,
    song: Played,
    viewModel: FriendsViewModel,
    play: (FriendTrack) -> Unit,
    modifier: Modifier,
) {
    val colors = rememberSurfaceDarkColors()
    Column(modifier.padding(bottom = 8.dp).clip(rounded(14.dp)).background(colors.content.copy(alpha = .05f))) {
        TwoLines(
            friend.name,
            lineOf(friend),
            onClick = { viewModel.open(FriendsPage.Person(friend.id)) },
            modifier = Modifier.background(colors.content.copy(alpha = .05f)),
        ) { FriendFace(friend, 38.dp) }
        TwoLines(
            song.track.title,
            song.track.artist,
            onClick = { play(song.track) },
            clickLabel = stringResource(Res.string.play),
            end = { Icon(LimusicIcons.PlayArrow, contentDescription = null, tint = colors.subtitle, modifier = Modifier.padding(end = 6.dp).size(20.dp)) },
        ) { Cover(song.track, 38.dp) }
    }
}

/** Somebody who plays nothing now: how they are, or what they played last when they are gone, which its cover plays. */
@Composable
private fun Person(
    friend: Friend,
    viewModel: FriendsViewModel,
    play: (FriendTrack) -> Unit,
    modifier: Modifier,
) {
    val off = friend.status == Status.Off
    val last = friend.last
    TwoLines(
        friend.name,
        if (off && last != null) withAgo(last.track.title, last.at) else lineOf(friend),
        onClick = { viewModel.open(FriendsPage.Person(friend.id)) },
        modifier = modifier,
        faint = off,
        end = last?.let { { LastCover(it.track, Modifier.alpha(if (off) .6f else 1f)) { play(it.track) } } },
    ) { FriendFace(friend, 38.dp) }
}

@Composable
private fun LastCover(
    track: FriendTrack,
    modifier: Modifier,
    onPlay: () -> Unit,
) {
    Box(
        Modifier.size(44.dp).clip(rounded(10.dp)).clickable(onClickLabel = stringResource(Res.string.play), onClick = onPlay),
        contentAlignment = Alignment.Center,
    ) { Cover(track, 34.dp, modifier) }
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
        TwoLines(
            track.title,
            withAgo(stringResource(Res.string.friends_sent_this, from.name), item.at),
            onClick = {
                viewModel.dismiss(item)
                play(track)
            },
            modifier = modifier,
            clickLabel = stringResource(Res.string.play),
            end = { DismissButton { viewModel.dismiss(item) } },
        ) { Cover(track, 38.dp, playSign = true) }
        return
    }
    val room = item.kind == ItemKind.Room
    TwoLines(
        from.name,
        stringResource(if (room) Res.string.friends_asks_along else Res.string.friends_asks_with),
        onClick = { viewModel.open(FriendsPage.Person(from.id)) },
        modifier = modifier,
        end = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                YesButton(item, viewModel, Modifier.height(34.dp), PaddingValues(horizontal = 14.dp))
                DismissButton { viewModel.dismiss(item) }
            }
        },
    ) { FriendFace(from, 38.dp) }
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
