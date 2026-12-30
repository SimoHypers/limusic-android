package com.simohypers.limusic.domain.data.model.searchResult

/** One page of a filtered search, about 20 hits, and the token of the next: null at the end. */
data class SearchResultPage<out T>(
    val items: List<T>,
    val continuation: String?,
)
