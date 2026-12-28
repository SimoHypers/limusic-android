package com.simohypers.limusic.media3

import com.simohypers.limusic.media3.extension.streamFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StreamFileTest {
    @Test
    fun aFileIsKnownByItsQualityNotItsUrl() {
        val high = "https://rr1.googlevideo.com/videoplayback?expire=1&itag=774&clen=900&lmt=17&sig=a"
        val again = "https://rr7.googlevideo.com/videoplayback?expire=2&clen=900&itag=774&sig=b&lmt=17&cpn=x&range=0-900"
        val normal = "https://rr1.googlevideo.com/videoplayback?expire=1&itag=251&clen=400&lmt=17&sig=a"
        assertEquals(streamFile(high), streamFile(again))
        assertNotEquals(streamFile(high), streamFile(normal))
    }
}
