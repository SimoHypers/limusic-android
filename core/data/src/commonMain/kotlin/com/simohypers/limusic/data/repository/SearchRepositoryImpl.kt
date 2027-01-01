package com.simohypers.limusic.data.repository

import com.simohypers.limusic.data.db.datasource.LocalDataSource
import com.simohypers.limusic.data.mapping.toDomainSearchSuggestions
import com.simohypers.limusic.data.parser.parsePodcast
import com.simohypers.limusic.data.parser.search.parseSearchAlbum
import com.simohypers.limusic.data.parser.search.parseSearchArtist
import com.simohypers.limusic.data.parser.search.parseSearchPlaylist
import com.simohypers.limusic.data.parser.search.parseSearchSong
import com.simohypers.limusic.data.parser.search.parseSearchVideo
import com.simohypers.limusic.domain.data.entities.SearchHistory
import com.simohypers.limusic.domain.data.model.searchResult.SearchAllResult
import com.simohypers.limusic.domain.data.model.searchResult.SearchResultPage
import com.simohypers.limusic.domain.data.model.searchResult.SearchSuggestions
import com.simohypers.limusic.domain.repository.SearchRepository
import com.simohypers.limusic.domain.utils.Resource
import com.simohypers.limusic.kotlinytmusicscraper.YouTube
import com.simohypers.limusic.kotlinytmusicscraper.models.AlbumItem
import com.simohypers.limusic.kotlinytmusicscraper.models.ArtistItem
import com.simohypers.limusic.kotlinytmusicscraper.models.PlaylistItem
import com.simohypers.limusic.kotlinytmusicscraper.models.SongItem
import com.simohypers.limusic.kotlinytmusicscraper.models.YTItem
import com.simohypers.limusic.kotlinytmusicscraper.pages.SearchResult
import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import com.simohypers.limusic.data.listentogether.LinkSync
import com.simohypers.limusic.data.listentogether.MAX_SEARCHES
import com.simohypers.limusic.data.listentogether.SearchMark
import com.simohypers.limusic.data.listentogether.SearchState
import com.simohypers.limusic.data.listentogether.stamp
import com.simohypers.limusic.domain.manager.DataStoreManager
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

internal class SearchRepositoryImpl(
    private val localDataSource: LocalDataSource,
    private val youTube: YouTube,
    private val dataStore: DataStoreManager,
) : SearchRepository {
    override fun getSearchHistory(): Flow<List<SearchHistory>> =
        flow {
            emit(localDataSource.getSearchHistory())
        }.flowOn(Dispatchers.IO)

    override fun insertSearchHistory(searchHistory: SearchHistory): Flow<Long> =
        flow {
            emit(localDataSource.insertSearchHistory(searchHistory.copy(at = known().stamp(searchHistory.at))))
        }.flowOn(Dispatchers.IO)

    override suspend fun deleteSearchHistory() =
        withContext(Dispatchers.IO) {
            val at = known().stamp(nowMs())
            localDataSource.deleteSearchHistory()
            // Kept so a linked device that shares searches clears its list too.
            noteGone { it.copy(clearedAt = at) }
        }

    override suspend fun deleteSearchQuery(query: String) =
        withContext(Dispatchers.IO) {
            val at = known().stamp(nowMs())
            localDataSource.deleteSearchQuery(query)
            noteGone { it.copy(removed = (listOf(SearchMark(query, at)) + it.removed).take(MAX_SEARCHES)) }
        }

    private suspend fun gone(): SearchState = LinkSync.parseTombs(dataStore.getString(LinkSync.KEY_SEARCHES).first())

    /** Every search and removal known, for the time of the next one. */
    private suspend fun known(): SearchState =
        gone().copy(items = localDataSource.getSearchHistory().map { SearchMark(it.query, it.at) })

    private suspend fun noteGone(change: (SearchState) -> SearchState) =
        dataStore.putString(LinkSync.KEY_SEARCHES, LinkSync.encodeTombs(change(gone())))

    @OptIn(ExperimentalTime::class)
    private fun nowMs() = Clock.System.now().toEpochMilliseconds()

    // One page per search, like desktop: SimpMusic fetched two more pages behind every one, and
    // every request leaves from the owner's IP. The next page waits until the list is scrolled to it.
    private fun <T> searchPage(
        query: String,
        filter: YouTube.SearchFilter,
        continuation: String?,
        parse: (SearchResult) -> List<T>,
    ): Flow<Resource<SearchResultPage<T>>> =
        flow {
            runCatching {
                val page = if (continuation == null) youTube.search(query, filter) else youTube.searchContinuation(continuation)
                page.getOrThrow().let { SearchResultPage(parse(it), it.continuation) }
            }.onSuccess { emit(Resource.Success(it)) }
                .onFailure { e ->
                    Logger.d("Search", "Error: ${e.message}")
                    emit(Resource.Error(e.message.toString()))
                }
        }.flowOn(Dispatchers.IO)

    override fun getSearchDataSong(
        query: String,
        continuation: String?,
    ) = searchPage(query, YouTube.SearchFilter.FILTER_SONG, continuation, ::parseSearchSong)

    override fun getSearchDataVideo(
        query: String,
        continuation: String?,
    ) = searchPage(query, YouTube.SearchFilter.FILTER_VIDEO, continuation, ::parseSearchVideo)

    override fun getSearchDataPodcast(
        query: String,
        continuation: String?,
    ) = searchPage(query, YouTube.SearchFilter.FILTER_PODCAST, continuation) { parsePodcast(it.listPodcast) }

    override fun getSearchDataArtist(
        query: String,
        continuation: String?,
    ) = searchPage(query, YouTube.SearchFilter.FILTER_ARTIST, continuation, ::parseSearchArtist)

    override fun getSearchDataAlbum(
        query: String,
        continuation: String?,
    ) = searchPage(query, YouTube.SearchFilter.FILTER_ALBUM, continuation, ::parseSearchAlbum)

    override fun getSearchDataPlaylist(
        query: String,
        continuation: String?,
    ) = searchPage(query, YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST, continuation, ::parseSearchPlaylist)

    override fun getSearchDataAll(query: String): Flow<Resource<SearchAllResult>> =
        flow {
            runCatching {
                val page = youTube.searchAll(query).getOrThrow()
                fun of(items: List<YTItem>) = SearchResult(items, emptyList())
                val top =
                    when (val item = page.top) {
                        // A video top result plays like a song; toTrack keeps its video type.
                        is SongItem -> parseSearchSong(of(listOf(item))).firstOrNull()
                        is AlbumItem -> parseSearchAlbum(of(listOf(item))).firstOrNull()
                        is ArtistItem -> parseSearchArtist(of(listOf(item))).firstOrNull()
                        else -> null
                    }
                SearchAllResult(
                    top = top,
                    topSubtitle = page.topSubtitle.orEmpty(),
                    topSongs = parseSearchSong(of(page.topSongs)),
                    albums = parseSearchAlbum(of(page.items.filterIsInstance<AlbumItem>())),
                    artists = parseSearchArtist(of(page.items.filterIsInstance<ArtistItem>())),
                    playlists = parseSearchPlaylist(of(page.items.filterIsInstance<PlaylistItem>())),
                )
            }.onSuccess { emit(Resource.Success(it)) }
                .onFailure { e ->
                    Logger.d("Search", "Error: ${e.message}")
                    emit(Resource.Error(e.message.toString()))
                }
        }.flowOn(Dispatchers.IO)

    override fun getSuggestQuery(query: String): Flow<Resource<SearchSuggestions>> =
        flow {
            runCatching {
                youTube
                    .getYTMusicSearchSuggestions(query)
                    .onSuccess {
                        emit(Resource.Success(it.toDomainSearchSuggestions()))
                    }.onFailure { e ->
                        Logger.d("Suggest", "Error: ${e.message}")
                        emit(Resource.Error<SearchSuggestions>(e.message.toString()))
                    }
            }
        }.flowOn(Dispatchers.IO)
}