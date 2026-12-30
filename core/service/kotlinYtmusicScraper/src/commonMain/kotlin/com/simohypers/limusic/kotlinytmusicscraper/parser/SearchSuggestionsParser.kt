package com.simohypers.limusic.kotlinytmusicscraper.parser

import com.simohypers.limusic.kotlinytmusicscraper.models.MusicResponsiveListItemRenderer
import com.simohypers.limusic.kotlinytmusicscraper.models.SearchSuggestions
import com.simohypers.limusic.kotlinytmusicscraper.pages.SearchSuggestionPage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Desktop's `parse_search_suggestions`: completions and rows are taken from wherever they sit, in
 * YouTube's order. Some people get entries of another kind among them, which used to fail the whole
 * answer; those are passed over, and so is a row that can't be read.
 */
fun parseSearchSuggestions(
    root: JsonElement,
    json: Json,
): SearchSuggestions =
    SearchSuggestions(
        queries =
            root.findAll("searchSuggestionRenderer").mapNotNull { entry ->
                (entry as? JsonObject)
                    ?.get("suggestion")
                    ?.findAll("text")
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    ?.joinToString("")
                    ?.takeIf { it.isNotEmpty() }
            },
        recommendedItems =
            root.findAll("musicResponsiveListItemRenderer").mapNotNull {
                runCatching {
                    SearchSuggestionPage.fromMusicResponsiveListItemRenderer(
                        json.decodeFromJsonElement(MusicResponsiveListItemRenderer.serializer(), it),
                    )
                }.getOrNull()
            },
    )
