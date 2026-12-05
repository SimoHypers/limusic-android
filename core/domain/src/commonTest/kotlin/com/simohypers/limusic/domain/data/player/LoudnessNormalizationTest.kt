package com.simohypers.limusic.domain.data.player

import com.simohypers.limusic.domain.data.player.LoudnessNormalization.Level
import kotlin.test.Test
import kotlin.test.assertEquals

class LoudnessNormalizationTest {
    private val quiet = LoudnessNormalization(enabled = true, level = Level.QUIET)
    private val normal = LoudnessNormalization(enabled = true, level = Level.NORMAL)
    private val loud = LoudnessNormalization(enabled = true, level = Level.LOUD)

    private fun entry(loudnessDb: Float?) = TrackLoudness.Entry(loudnessDb = loudnessDb)

    private fun assertDb(
        expected: Float,
        actual: Float,
    ) = assertEquals(expected, actual, 0.03f)

    @Test
    fun offOrUnknownLoudnessGivesNoGain() {
        assertDb(0f, LoudnessNormalization.OFF.gainDb(entry(6f)))
        assertDb(0f, normal.gainDb(null))
        assertDb(0f, normal.gainDb(entry(null)))
        assertDb(0f, normal.gainDb(entry(Float.NaN)))
        assertDb(0f, normal.gainDb(entry(31f)))
        assertDb(0f, normal.gainDb(entry(-31f)))
    }

    // loudnessDb is relative to -7 LUFS: 0 is a -7 LUFS master, -7 is one at the -14 LUFS target.

    @Test
    fun loudTracksAreTurnedDownToEachLevelsTarget() {
        assertDb(-7f, normal.gainDb(entry(0f)))
        assertDb(-12f, quiet.gainDb(entry(0f)))
        assertDb(-4f, loud.gainDb(entry(0f)))
        assertDb(0f, normal.gainDb(entry(-7f)))
    }

    @Test
    fun quietAndNormalNeverBoost() {
        assertDb(0f, normal.gainDb(entry(-11f)))
        assertDb(0f, quiet.gainDb(entry(-20f)))
    }

    @Test
    fun loudBoostsUpToTheSanityCap() {
        assertDb(12f, loud.gainDb(entry(-25f)))
        assertDb(5f, loud.gainDb(entry(-9f)))
    }
}