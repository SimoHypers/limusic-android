package com.simohypers.limusic.data.friends

import com.simohypers.limusic.common.MERGING_DATA_TYPE
import com.simohypers.limusic.data.listentogether.toTrack
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.data.model.listentogether.RoomTrack
import com.simohypers.limusic.domain.mediaservice.handler.MediaPlayerHandler
import com.simohypers.limusic.domain.mediaservice.handler.NowPlayingTrackState
import com.simohypers.limusic.friends.FriendTrack
import com.simohypers.limusic.friends.FriendsSession
import com.simohypers.limusic.friends.googleImage
import com.simohypers.limusic.friends.isYouTubeId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Friends hear what this phone's own [player] plays. Never the one the screens see: while that
 * controls the computer, the computer says itself what it plays.
 */
internal fun FriendsSession.follow(
    player: MediaPlayerHandler,
    scope: CoroutineScope,
) {
    scope.launch { player.nowPlayingState.map { it.toFriendTrack() }.distinctUntilChanged().collect { song(it) } }
    scope.launch { player.controlState.map { it.isPlaying }.distinctUntilChanged().collect { playing(it) } }
}

fun NowPlayingTrackState.toFriendTrack(): FriendTrack? {
    track?.let { return it.toFriendTrack() }
    val id = mediaItem.mediaId.removePrefix(MERGING_DATA_TYPE.VIDEO)
    if (!isYouTubeId(id)) return null
    return FriendTrack(id, mediaItem.metadata.title.orEmpty(), mediaItem.metadata.artist.orEmpty(), mediaItem.metadata.artworkUri?.takeIf(::googleImage))
}

/**
 * The song as friends may see it. No song on the phone and no upload: nobody else could play it, and
 * its name is the user's own business.
 */
fun Track.toFriendTrack(): FriendTrack? {
    if (!isYouTubeId(videoId) || videoType == "MUSIC_VIDEO_TYPE_PRIVATELY_OWNED_TRACK") return null
    return FriendTrack(videoId, title, artists.orEmpty().joinToString(", ") { it.name }, thumbnails?.lastOrNull()?.url?.takeIf(::googleImage))
}

/** A friend's song as this app plays it: what came with it, and nothing looked up. */
fun FriendTrack.toTrack(): Track = RoomTrack(id = id, title = title, artist = artist, thumbnail = thumbnail.orEmpty()).toTrack()
