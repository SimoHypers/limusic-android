package com.simohypers.limusic.domain.data.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackLoudnessTest {
    @Test
    fun aLaterAnswerWithoutValuesKeepsTheEarlierOnes() {
        TrackLoudness.record("merge", loudnessDb = 4.5f, lengthSeconds = 200)
        TrackLoudness.record("merge", loudnessDb = null, lengthSeconds = null)
        assertEquals(TrackLoudness.Entry(loudnessDb = 4.5f, lengthSeconds = 200), TrackLoudness.get("merge"))
    }

    @Test
    fun anAnswerWithNoLoudnessStillCountsAsKnown() {
        assertFalse(TrackLoudness.isKnown("empty"))
        TrackLoudness.record("empty", loudnessDb = null, lengthSeconds = null)
        assertTrue(TrackLoudness.isKnown("empty"))
        assertNull(TrackLoudness.get("empty")!!.loudnessDb)
    }
}