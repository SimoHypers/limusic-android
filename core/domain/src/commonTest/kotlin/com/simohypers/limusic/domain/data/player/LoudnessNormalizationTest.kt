package com.simohypers.limusic.domain.data.player

import com.simohypers.limusic.domain.data.player.LoudnessNormalization.Level
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LoudnessNormalizationTest {
    private val quiet = LoudnessNormalization(enabled = true, level = Level.QUIET)
    private val normal = LoudnessNormalization(enabled = true, level = Level.NORMAL)
    private val loud = LoudnessNormalization(enabled = true, level = Level.LOUD)

    private fun entry(
        loudnessDb: Float?,
        lengthSeconds: Int? = null,
    ) = TrackLoudness.Entry(loudnessDb = loudnessDb, lengthSeconds = lengthSeconds)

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

    @Test
    fun aMuchLouderTrackDominatesTheEnergyAverage() {
        val album = albumEntry(listOf(entry(-10f), entry(0f)))!!
        // 10·log10((0.1 + 1) / 2)
        assertDb(-2.6f, album.loudnessDb!!)
    }

    @Test
    fun longerTracksWeighMore() {
        val album = albumEntry(listOf(entry(-10f, lengthSeconds = 300), entry(0f, lengthSeconds = 100)))!!
        // 10·log10((300·0.1 + 100·1) / 400)
        assertDb(-4.88f, album.loudnessDb!!)
        assertEquals(400, album.lengthSeconds)
    }

    @Test
    fun aTrackOfUnknownLengthWeighsTheMeanLength() {
        val album = albumEntry(listOf(entry(-10f, lengthSeconds = 300), entry(-4f, lengthSeconds = 100), entry(0f)))!!
        // 10·log10((300·0.1 + 100·0.398 + 200·1) / 600)
        assertDb(-3.47f, album.loudnessDb!!)
        assertEquals(400, album.lengthSeconds)
    }

    @Test
    fun tracksWithoutLoudnessAreSkipped() {
        val album = albumEntry(listOf(entry(-3f), entry(null), entry(-3f), entry(50f), entry(Float.NaN)))!!
        assertDb(-3f, album.loudnessDb!!)
        assertNull(albumEntry(listOf(entry(null))))
        assertNull(albumEntry(emptyList()))
    }
}