package com.simohypers.limusic.ui.component.friends

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.friends.Status
import com.simohypers.limusic.ui.component.DotIconButton
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.PeopleAlt
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.FriendsPage
import com.simohypers.limusic.viewModel.FriendsViewModel
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.friends
import limusic.composeapp.generated.resources.friends_invisible
import limusic.composeapp.generated.resources.ltd_you
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Friends in Home's top bar, with a dot while something waits. There without a profile too. */
@Composable
fun FriendsIconButton(viewModel: FriendsViewModel = koinInject()) {
    val view by viewModel.view.collectAsStateWithLifecycle()
    DotIconButton(
        LimusicIcons.PeopleAlt,
        dot = MaterialTheme.colorScheme.primary.takeIf { view.unseen > 0 || view.waiting.isNotEmpty() },
        description = stringResource(Res.string.friends),
    ) { viewModel.open(FriendsPage.Everyone) }
}

/** Faces on Home: the user's own, then friends who are here or left something. Nothing while there is none. */
@Composable
fun FriendsRow(
    modifier: Modifier = Modifier,
    viewModel: FriendsViewModel = koinInject(),
) {
    val view by viewModel.view.collectAsStateWithLifecycle()
    val faces = view.faces()
    AnimatedVisibility(
        visible = view.on && faces.isNotEmpty(),
        modifier = modifier,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        // The first face, not its touch target, stands in line with the page.
        LazyRow(Modifier.fillMaxWidth().offset(x = (STAND - WIDE) / 2)) {
            item(key = "") {
                val state = stringResource(if (view.me.status == Status.Off) Res.string.friends_invisible else statusWord(view.me.status))
                Standing(stringResource(Res.string.ltd_you), state, Modifier, { viewModel.open(FriendsPage.Mine) }) {
                    val song = shownSong(view.me, viewModel)
                    if (song == null) OwnFace(view.me, STAND) else FaceOnCover(song, STAND) { OwnFace(view.me, it) }
                }
            }
            items(faces, key = { it.id }) { friend ->
                val now = friend.now?.track
                val state = now?.title ?: stringResource(statusWord(friend.status))
                val bell = view.wants(friend.id)
                Standing(friend.name.substringBefore(' '), state, Modifier.animateItem(), { viewModel.open(FriendsPage.Person(friend.id)) }) {
                    if (now == null) FriendFace(friend, STAND, bell = bell) else FaceOnCover(now, STAND, bell = bell) { FriendFace(friend, it, note = false) }
                }
            }
        }
    }
}

private val STAND = 60.dp
private val WIDE = 78.dp

@Composable
private fun Standing(
    name: String,
    state: String,
    modifier: Modifier,
    onClick: () -> Unit,
    face: @Composable () -> Unit,
) {
    Column(
        modifier
            .width(WIDE)
            .clip(rounded(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { stateDescription = state }
            .padding(top = 6.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        face()
        Text(
            name,
            style = typo().bodySmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 5.dp),
        )
    }
}
