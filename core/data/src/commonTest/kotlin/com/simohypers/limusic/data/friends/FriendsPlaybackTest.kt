package com.simohypers.limusic.data.friends

import com.simohypers.limusic.common.MERGING_DATA_TYPE
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.data.model.searchResult.songs.Artist
import com.simohypers.limusic.domain.data.model.searchResult.songs.Thumbnail
import com.simohypers.limusic.domain.data.player.GenericMediaItem
import com.simohypers.limusic.domain.data.player.GenericMediaMetadata
import com.simohypers.limusic.domain.mediaservice.handler.NowPlayingTrackState
import com.simohypers.limusic.friends.FriendTrack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FriendsPlaybackTest {
    private val id = "AAAAAAAAAAA"
    private val cover = "https://lh3.googleusercontent.com/a=w544-h544"

    private fun track(
        id: String = this.id,
        cover: String = this.cover,
        type: String? = "MUSIC_VIDEO_TYPE_ATV",
    ) = Track(null, listOf(Artist("x", "Ann"), Artist(null, "Bob")), null, null, true, false, null, listOf(Thumbnail(544, cover, 544)), "T", id, type, null, null, null)

    @Test
    fun onlySongsOthersCanPlay() {
        assertEquals(FriendTrack(id, "T", "Ann, Bob", cover), track().toFriendTrack())
        assertNull(track(cover = "content://media/a.jpg").toFriendTrack()?.thumbnail)
        assertNull(track(id = "LOCAL:12345").toFriendTrack())
        assertNull(track(type = "MUSIC_VIDEO_TYPE_PRIVATELY_OWNED_TRACK").toFriendTrack())
    }

    /** What a friend sent plays as it came, and could be sent on. */
    @Test
    fun aFriendsSongIsATrack() {
        val song = FriendTrack(id, "T", "Ann, Bob", cover)
        assertEquals(id, song.toTrack().videoId)
        assertEquals(song, song.toTrack().toFriendTrack())
        // Without a cover it wears the one every video has.
        assertEquals("https://i.ytimg.com/vi/$id/hqdefault.jpg", song.copy(thumbnail = null).toTrack().toFriendTrack()?.thumbnail)
    }

    @Test
    fun thePlayersOwnWordsUntilTheTrackIsThere() {
        val meta = GenericMediaMetadata.EMPTY.copy(title = "T", artist = "Ann", artworkUri = cover)
        val playing = NowPlayingTrackState(GenericMediaItem(MERGING_DATA_TYPE.VIDEO + id, null, meta), null, null)
        assertEquals(FriendTrack(id, "T", "Ann", cover), playing.toFriendTrack())
        assertNull(playing.copy(mediaItem = GenericMediaItem("LOCAL:1", null, meta)).toFriendTrack())
        assertNull(NowPlayingTrackState.initial().toFriendTrack())
    }
}
