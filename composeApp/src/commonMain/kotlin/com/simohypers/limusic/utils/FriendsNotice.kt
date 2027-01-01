package com.simohypers.limusic.utils

import com.simohypers.limusic.friends.Friend
import com.simohypers.limusic.friends.Item
import com.simohypers.limusic.friends.ItemKind
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.friends
import limusic.composeapp.generated.resources.friends_invites
import limusic.composeapp.generated.resources.friends_invites_hint
import limusic.composeapp.generated.resources.friends_join
import limusic.composeapp.generated.resources.friends_knocks
import limusic.composeapp.generated.resources.friends_knocks_hint
import limusic.composeapp.generated.resources.friends_let_in
import limusic.composeapp.generated.resources.friends_no_answer
import limusic.composeapp.generated.resources.friends_now
import limusic.composeapp.generated.resources.friends_sent_song
import limusic.composeapp.generated.resources.play
import org.jetbrains.compose.resources.getString

/** The words for something a friend left. [action]: the one thing to do about it right there. */
class FriendsNotice(
    val title: String,
    val text: String? = null,
    val action: String? = null,
)

suspend fun friendsNotice(
    item: Item,
    from: Friend,
): FriendsNotice? =
    when (item.kind) {
        ItemKind.Song -> item.track?.let { FriendsNotice(getString(Res.string.friends_sent_song, from.name, it.title), it.artist, getString(Res.string.play)) }
        ItemKind.Room -> FriendsNotice(getString(Res.string.friends_invites, from.name), getString(Res.string.friends_invites_hint), getString(Res.string.friends_join))
        ItemKind.Knock -> FriendsNotice(getString(Res.string.friends_knocks, from.name), getString(Res.string.friends_knocks_hint), getString(Res.string.friends_let_in))
        ItemKind.Friend -> FriendsNotice(getString(Res.string.friends_now, from.name))
        ItemKind.Unknown -> null
    }

suspend fun friendsNoAnswer(friend: Friend) = getString(Res.string.friends_no_answer, friend.name)

suspend fun friendsChannelName() = getString(Res.string.friends)
