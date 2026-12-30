package com.simohypers.limusic.viewModel

import com.simohypers.limusic.domain.data.model.searchResult.SearchResultPage
import com.simohypers.limusic.domain.data.model.searchResult.artists.ArtistsResult
import com.simohypers.limusic.domain.data.model.searchResult.songs.SongsResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SearchPagingTest {
    private fun song(id: String) =
        SongsResult(null, null, null, null, null, null, null, "Song", null, id, videoId = id, videoType = null, year = "")

    private fun artist(id: String) = ArtistsResult(id, id, "Artist", "", "Artist", "", emptyList())

    private fun songs(
        more: String?,
        vararg ids: String,
    ) = SearchResultPage(ids.map(::song), more)

    private fun SearchScreenState.songIds() = searchSongsResult.map { it.videoId }

    @Test
    fun pagesFollowEachOtherWithoutRepeats() {
        val one = SearchScreenState().withPage(SearchType.SONGS, songs("p2", "a", "b", "b"))
        assertEquals(listOf("a", "b"), one.songIds())
        assertEquals("p2", one.paging[SearchType.SONGS]?.more)

        val two = one.withPage(SearchType.SONGS, songs("p3", "b", "c"))
        assertEquals(listOf("a", "b", "c"), two.songIds())
        assertEquals("p3", two.paging[SearchType.SONGS]?.more)
    }

    @Test
    fun aPageWithNothingNewIsTheLast() {
        val one = SearchScreenState().withPage(SearchType.SONGS, songs("p2", "a"))
        for (last in listOf(songs("p3"), songs("p3", "a"), songs(null, "b"))) {
            assertNull(one.withPage(SearchType.SONGS, last).paging.getValue(SearchType.SONGS).more)
        }
    }

    @Test
    fun theFirstPageReplacesWhatAllFound() {
        val all = SearchScreenState(searchArtistsResult = listOf(artist("x"), artist("y")))
        val own = all.withPage(SearchType.ARTISTS, SearchResultPage(listOf(artist("y"), artist("z")), null))
        assertEquals(listOf("y", "z"), own.searchArtistsResult.map { it.browseId })
    }

    @Test
    fun aPageLandsInItsOwnListWhateverChipIsOpen() {
        val start =
            SearchScreenState(searchType = SearchType.SONGS)
                .withPage(SearchType.SONGS, songs("p2", "a"))
                .withPage(SearchType.ARTISTS, SearchResultPage(listOf(artist("x")), "artists2"))
        // The chip changes while the songs' page is on its way.
        val landed = start.copy(searchType = SearchType.ARTISTS).withPage(SearchType.SONGS, songs("p3", "b"))
        assertEquals(SearchType.ARTISTS, landed.searchType)
        assertEquals(listOf("a", "b"), landed.songIds())
        assertEquals(listOf("x"), landed.searchArtistsResult.map { it.browseId })
        assertEquals("artists2", landed.paging[SearchType.ARTISTS]?.more)
    }
}
