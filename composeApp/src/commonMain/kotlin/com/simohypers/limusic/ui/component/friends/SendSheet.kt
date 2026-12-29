package com.simohypers.limusic.ui.component.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.friends.Friend
import com.simohypers.limusic.friends.FriendTrack
import com.simohypers.limusic.ui.component.SettingSheet
import com.simohypers.limusic.ui.component.rememberSurfaceDarkColors
import com.simohypers.limusic.ui.icon.Check
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.FriendsViewModel
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.friends_send_title
import limusic.composeapp.generated.resources.friends_sent
import org.jetbrains.compose.resources.stringResource

/** Everyone a song can go to: a tap sends it, a second one takes it back. */
@Composable
internal fun SendSheet(
    song: FriendTrack,
    viewModel: FriendsViewModel,
    onDismiss: () -> Unit,
) {
    val view by viewModel.view.collectAsStateWithLifecycle()
    val sent by viewModel.sent.collectAsStateWithLifecycle()
    SettingSheet(stringResource(Res.string.friends_send_title), onDismiss) { colors ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Cover(song, COVER)
            Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(song.title, style = typo().labelMedium, color = colors.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(song.artist, style = typo().bodyMedium, color = colors.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        LazyVerticalGrid(GridCells.Adaptive(76.dp), Modifier.heightIn(max = 360.dp)) {
            // By name, as they come: a face must not move away from under the finger.
            items(view.friends, key = { it.id }) { friend ->
                Pick(friend, picked = (friend.id to song.id) in sent, word = stringResource(Res.string.friends_sent)) { viewModel.toggleSent(friend, song) }
            }
        }
    }
}

/** A friend to tap. A picked one has a tick on the face, and [word] in place of the name. */
@Composable
internal fun Pick(
    friend: Friend,
    picked: Boolean,
    word: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = rememberSurfaceDarkColors()
    Column(
        modifier
            .clip(rounded(14.dp))
            .toggleable(picked, enabled = enabled, role = Role.Checkbox) { onClick() }
            .semantics {
                contentDescription = friend.name
                if (picked) stateDescription = word
            }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            FaceCircle(friend.face, friend.name, 56.dp)
            if (picked) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = .85f)), contentAlignment = Alignment.Center) {
                    Icon(LimusicIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                }
            }
        }
        Text(
            if (picked) word else friend.name,
            style = typo().bodySmall,
            color = if (picked) MaterialTheme.colorScheme.primary else colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 5.dp),
        )
    }
}
