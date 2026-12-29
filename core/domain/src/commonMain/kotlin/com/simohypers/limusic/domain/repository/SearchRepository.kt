package com.simohypers.limusic.domain.repository

import com.simohypers.limusic.domain.data.entities.SearchHistory
import com.simohypers.limusic.domain.data.model.searchResult.SearchAllResult
import com.simohypers.limusic.domain.data.model.searchResult.SearchResultPage
import com.simohypers.limusic.domain.data.model.searchResult.SearchSuggestions
import com.simohypers.limusic.domain.data.model.searchResult.albums.AlbumsResult
import com.simohypers.limusic.domain.data.model.searchResult.artists.ArtistsResult
import com.simohypers.limusic.domain.data.model.searchResult.playlists.PlaylistsResult
import com.simohypers.limusic.domain.data.model.searchResult.songs.SongsResult
import com.simohypers.limusic.domain.data.model.searchResult.videos.VideosResult
import com.simohypers.limusic.domain.utils.Resource
import kotlinx.coroutines.flow.Flow

interface SearchRepository {
    fun getSearchHistory(): Flow<List<SearchHistory>>

    fun insertSearchHistory(searchHistory: SearchHistory): Flow<Long>

    suspend fun deleteSearchHistory()

    suspend fun deleteSearchQuery(query: String)

    fun getSearchDataAll(query: String): Flow<Resource<SearchAllResult>>

    /** A filtered search, a page at a time: the first, or the one [SearchResultPage.continuation] named. */
    fun getSearchDataSong(
        query: String,
        continuation: String? = null,
    ): Flow<Resource<SearchResultPage<SongsResult>>>

    fun getSearchDataVideo(
        query: String,
        continuation: String? = null,
    ): Flow<Resource<SearchResultPage<VideosResult>>>

    fun getSearchDataPodcast(
        query: String,
        continuation: String? = null,
    ): Flow<Resource<SearchResultPage<PlaylistsResult>>>

    fun getSearchDataArtist(
        query: String,
        continuation: String? = null,
    ): Flow<Resource<SearchResultPage<ArtistsResult>>>

    fun getSearchDataAlbum(
        query: String,
        continuation: String? = null,
    ): Flow<Resource<SearchResultPage<AlbumsResult>>>

    fun getSearchDataPlaylist(
        query: String,
        continuation: String? = null,
    ): Flow<Resource<SearchResultPage<PlaylistsResult>>>

    fun getSuggestQuery(query: String): Flow<Resource<SearchSuggestions>>
}