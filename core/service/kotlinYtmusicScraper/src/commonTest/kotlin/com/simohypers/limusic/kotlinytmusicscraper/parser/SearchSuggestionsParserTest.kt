package com.simohypers.limusic.kotlinytmusicscraper.parser

import com.simohypers.limusic.kotlinytmusicscraper.models.SongItem
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SearchSuggestionsParserTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

    // Cut down from a real signed-out answer: one section of completions, one of rows.
    private val queries =
        """{"searchSuggestionsSectionRenderer":{"contents":[
        {"searchSuggestionRenderer":{"suggestion":{"runs":[{"text":"la ","bold":true},{"text":"vie en"},{"text":" rose","bold":true}]},
          "navigationEndpoint":{"searchEndpoint":{"query":"la vie en rose"}},"icon":{"iconType":"SEARCH"}}},
        {"searchSuggestionRenderer":{"suggestion":{"runs":[{"text":"la vie"}]},
          "navigationEndpoint":{"searchEndpoint":{"query":"la vie"}},"icon":{"iconType":"SEARCH"}}}
        ]}}"""
    private val rows =
        """{"searchSuggestionsSectionRenderer":{"contents":[
        {"musicResponsiveListItemRenderer":{
          "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"u","width":60,"height":60}]}}},
          "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{"musicPlayButtonRenderer":{"playNavigationEndpoint":
            {"watchEndpoint":{"videoId":"y7fN6YNFnJ4","watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"MUSIC_VIDEO_TYPE_ATV"}}}}}}}},
          "flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"La Vie En Rose","navigationEndpoint":{"watchEndpoint":{"videoId":"y7fN6YNFnJ4"}}}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song"},{"text":" • "},
              {"text":"Emily Watts","navigationEndpoint":{"browseEndpoint":{"browseId":"UCv4D8Un0JJ7lE-7GGg8Mo7w"}}},{"text":" • "},{"text":"31m plays"}]}}}
          ]}}
        ]}}"""

    // The logs of #156, #157 and #158 only say that the first entry was no section, not what it was.
    private val unknown = """{"someOtherRenderer":{"title":{"runs":[{"text":"not a suggestion"}]}}}"""

    private fun parse(vararg entries: String) =
        parseSearchSuggestions(json.parseToJsonElement("""{"contents":[${entries.joinToString(",")}]}"""), json)

    @Test
    fun anUnknownEntryAnywhereCostsNothing() {
        for (answer in listOf(parse(queries, rows), parse(unknown, queries, rows), parse(queries, unknown, rows))) {
            assertEquals(listOf("la vie en rose", "la vie"), answer.queries)
            val song = assertIs<SongItem>(answer.recommendedItems.single())
            assertEquals("y7fN6YNFnJ4", song.id)
            assertEquals("La Vie En Rose", song.title)
            assertEquals(listOf("Emily Watts"), song.artists.map { it.name })
        }
    }

    @Test
    fun aRowThatDoesNotDecodeCostsOnlyItself() {
        val broken = """{"searchSuggestionsSectionRenderer":{"contents":[{"musicResponsiveListItemRenderer":{"flexColumns":"?"}}]}}"""
        assertEquals(1, parse(queries, broken, rows).recommendedItems.size)
    }

    @Test
    fun anAnswerWithNothingToSuggestIsEmpty() {
        for (answer in listOf(parse(), parse(unknown), parseSearchSuggestions(json.parseToJsonElement("{}"), json))) {
            assertTrue(answer.queries.isEmpty() && answer.recommendedItems.isEmpty())
        }
    }
}
