package com.simohypers.limusic.utils

import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.error_occurred
import limusic.composeapp.generated.resources.home_offline_subtitle
import limusic.composeapp.generated.resources.youtube_error_down
import limusic.composeapp.generated.resources.youtube_error_gone
import limusic.composeapp.generated.resources.youtube_error_refused
import org.jetbrains.compose.resources.StringResource

// Ktor's "Server error(POST <url>: 500 ..." and "Client request(POST <url>) invalid: 404 ...".
private val answered = Regex("""(?:Server error|Client request)\(.*?: (\d{3}) """)

private val unreachable = Regex("resolve host|failed to connect|time-?out|timed out|connection|unexpected end of stream|stream was reset|network", RegexOption.IGNORE_CASE)

/**
 * A failed YouTube request as a sentence and the status it takes, if any. [raw] is the exception's
 * own message: English, with the whole address in it.
 */
internal fun requestError(raw: String?): Pair<StringResource, String?> {
    val status = raw?.let { answered.find(it) }?.groupValues?.get(1)
    return when {
        status == "404" || status == "410" -> Res.string.youtube_error_gone to status
        status != null && status >= "500" -> Res.string.youtube_error_down to status
        status != null -> Res.string.youtube_error_refused to status
        raw != null && unreachable.containsMatchIn(raw) -> Res.string.home_offline_subtitle to null
        else -> Res.string.error_occurred to null
    }
}
