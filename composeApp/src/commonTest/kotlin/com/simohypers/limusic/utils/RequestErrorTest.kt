package com.simohypers.limusic.utils

import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.error_occurred
import limusic.composeapp.generated.resources.home_offline_subtitle
import limusic.composeapp.generated.resources.youtube_error_down
import limusic.composeapp.generated.resources.youtube_error_gone
import limusic.composeapp.generated.resources.youtube_error_refused
import kotlin.test.Test
import kotlin.test.assertEquals

class RequestErrorTest {
    private val url = "POST https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"

    @Test
    fun whatYouTubeAnsweredIsSaidWithItsNumber() {
        assertEquals(Res.string.youtube_error_down to "500", requestError("Server error($url: 500 Internal Server Error. Text: \"{}\""))
        assertEquals(Res.string.youtube_error_gone to "404", requestError("Client request($url) invalid: 404 Not Found. Text: \"{}\""))
        assertEquals(Res.string.youtube_error_refused to "429", requestError("Client request($url) invalid: 429 Too Many Requests. Text: \"timeout\""))
        assertEquals(Res.string.youtube_error_down to "503", requestError("Error updating playlist: Server error($url: 503 Service Unavailable. Text: \"\""))
    }

    @Test
    fun aDeadConnectionAndAnythingElse() {
        assertEquals(Res.string.home_offline_subtitle to null, requestError("Unable to resolve host \"music.youtube.com\": No address associated with hostname"))
        assertEquals(Res.string.home_offline_subtitle to null, requestError("Connect timeout has expired [url=https://music.youtube.com/, connect_timeout=unknown ms]"))
        assertEquals(Res.string.error_occurred to null, requestError("Can't parse data"))
        assertEquals(Res.string.error_occurred to null, requestError(null))
    }
}
