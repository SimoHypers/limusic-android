package com.simohypers.limusic.kotlinytmusicscraper.models

import com.simohypers.limusic.kotlinytmusicscraper.models.response.PlayerResponse.PlayerConfig.AudioConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** `loudnessDb` counts from another reference on each client, so a song's loudness is read from the absolute value. */
class LoudnessTest {
    @Test
    fun loudnessIsTheSameWhicheverClientAnswered() {
        fun of(
            raw: Double?,
            lufs: Double?,
        ) = AudioConfig(loudnessDb = raw, perceptualLoudnessDb = lufs).musicLoudnessDb
        // A client that counts from -14 LUFS, then WEB_REMIX.
        assertEquals(0.77, of(7.77, -6.23)!!, 1e-9)
        assertEquals(-6.58, of(-6.58, -13.58)!!, 1e-9)
        assertEquals(-6.58, of(-6.58, null)!!, 1e-9)
        assertNull(of(null, null))
    }
}
