package com.simohypers.limusic.kotlinytmusicscraper.pages

import com.simohypers.limusic.kotlinytmusicscraper.models.response.SearchResponse
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SearchContinuationTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

    private fun page(body: String) = json.decodeFromString<SearchResponse>(body).toSearchContinuation()

    @Test
    fun aShelfGivesItsRowsAndTheNextToken() {
        val page =
            page(
                """{"continuationContents":{"musicShelfContinuation":{"contents":[{"musicResponsiveListItemRenderer":{
                "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"https://example.com/a.jpg","width":120,"height":120}]}}},
                "flexColumns":[
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Paper Lanterns","navigationEndpoint":{"watchEndpoint":{"videoId":"aaaaaaaaaaa"}}}]}}},
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Someone"},{"text":" • "},{"text":"4:33"}]}}}],
                "playlistItemData":{"videoId":"aaaaaaaaaaa"}}}],
                "continuations":[{"nextContinuationData":{"continuation":"PAGE3"}}]}}}""",
            )
        assertEquals(listOf("aaaaaaaaaaa"), page.items.map { it.id })
        assertEquals("PAGE3", page.continuation)
    }

    @Test
    fun anAnswerWithoutAShelfIsTheEnd() {
        for (body in listOf("{}", """{"continuationContents":{}}""", """{"continuationContents":{"musicShelfContinuation":{}}}""")) {
            val page = page(body)
            assertEquals(emptyList(), page.items)
            assertNull(page.continuation)
        }
    }
}
