package com.simohypers.limusic.kotlinytmusicscraper.parser

import com.simohypers.limusic.kotlinytmusicscraper.models.response.BrowseResponse
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// Desktop's tests for the same shelf (crates/innertube models/browse.rs).
@OptIn(ExperimentalSerializationApi::class)
class PlaylistSuggestionsTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

    private fun page(body: String) = json.decodeFromString<BrowseResponse>("""{"responseContext":{},$body}""")

    private fun playlist(shelfContinuations: String) =
        page(
            """"contents":{"twoColumnBrowseResultsRenderer":{"secondaryContents":{"sectionListRenderer":{
              "contents":[{"musicPlaylistShelfRenderer":{"collapsedItemCount":100,"contents":[]$shelfContinuations}}],
              "continuations":[{"nextContinuationData":{"continuation":"SUGGEST"}}]}}}}""",
        )

    // Each row's add button carries a copy of the row, which must not count as a second song.
    private fun row(
        id: String,
        title: String,
    ) = """{"musicResponsiveListItemRenderer":{
          "playlistItemData":{"videoId":"$id"},
          "flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title","navigationEndpoint":{"watchEndpoint":{"videoId":"$id"}}}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Daniel Hope","navigationEndpoint":{"browseEndpoint":{
              "browseId":"UCx","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ARTIST"}}}}}]}}}],
          "fixedColumns":[
            {"musicResponsiveListItemFixedColumnRenderer":{"text":{"runs":[{"text":"3:10"}]}}},
            {"musicResponsiveListItemFixedColumnRenderer":{"button":{"buttonRenderer":{"command":{"playlistEditEndpoint":{"clientActions":[
              {"musicAddSuggestionToPlaylistCommand":{"addToPlaylistCommand":{"insertShelfItemCommand":{"item":{
                "musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"}}}}}}}]}}}}}}]}}"""

    @Test
    fun aShortPlaylistsOnlyTokenIsItsSuggestions() {
        val short = playlist("")
        assertNull(short.getPlaylistContinuation(), "the suggestions token pages no tracks")
        assertEquals("SUGGEST", short.getSuggestionsToken())
    }

    @Test
    fun aLongPlaylistKeepsItsOwnToken() {
        val long = playlist(""","continuations":[{"nextContinuationData":{"continuation":"MORE_TRACKS"}}]""")
        assertEquals("MORE_TRACKS", long.getPlaylistContinuation())
        assertEquals("SUGGEST", long.getSuggestionsToken())
    }

    @Test
    fun readsTheFirstShelfAndARefreshedOne() {
        val (first, again) =
            page(
                """"continuationContents":{"sectionListContinuation":{
                  "contents":[{"musicShelfRenderer":{
                    "contents":[${row("aaaaaaaaaaa", "Spring 3")},${row("bbbbbbbbbbb", "No Pole")}],
                    "continuations":[{"reloadContinuationData":{"continuation":"AGAIN"}}]}}],
                  "continuations":[{"nextContinuationData":{"continuation":"RELATED"}}]}}""",
            ).getPlaylistSuggestions()
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), first.map { it.id })
        assertEquals("Daniel Hope", first.first().artists.single().name)
        assertEquals("AGAIN", again, "not the related playlists' token")

        val (later, next) =
            page(
                """"continuationContents":{"musicShelfContinuation":{
                  "contents":[${row("ccccccccccc", "Often")}],
                  "continuations":[{"reloadContinuationData":{"continuation":"AGAIN2"}}]}}""",
            ).getPlaylistSuggestions()
        assertEquals(listOf("ccccccccccc"), later.map { it.id })
        assertEquals("AGAIN2", next)
    }

    @Test
    fun aPlaylistWithNothingSuggestedIsEmpty() {
        val (rows, token) = page(""""contents":{}""").getPlaylistSuggestions()
        assertEquals(emptyList(), rows)
        assertNull(token)
    }
}
