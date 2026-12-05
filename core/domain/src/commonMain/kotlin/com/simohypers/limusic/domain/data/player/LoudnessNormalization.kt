package com.simohypers.limusic.domain.data.player

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

/**
 * Loudness normalization as Spotify documents it: one fixed gain per track (or per album played in
 * order) towards a target loudness, never a compressor.
 *
 * Turning a track down is never capped. Only [Level.LOUD] turns quiet tracks up, by at most
 * [MAX_BOOST_DB], with a limiter in the audio pipeline holding the peaks under [CEILING_DB].
 */
data class LoudnessNormalization(
    val enabled: Boolean,
    val level: Level = Level.NORMAL,
) {
    /** Spotify's targets. */
    enum class Level(
        val targetLufs: Float,
        val boosts: Boolean,
    ) {
        QUIET(-19f, boosts = false),
        NORMAL(-14f, boosts = false),
        LOUD(-11f, boosts = true),
    }

    /** The fixed gain for [entry] in dB. 0 when off, or when the loudness is unknown or implausible. */
    fun gainDb(entry: TrackLoudness.Entry?): Float {
        if (!enabled) return 0f
        val loudnessDb = plausible(entry?.loudnessDb) ?: return 0f

        val gain = level.targetLufs - (loudnessDb + YOUTUBE_REFERENCE_LUFS)
        if (gain <= 0f) return gain
        return if (level.boosts) minOf(gain, MAX_BOOST_DB) else 0f
    }

    companion object {
        val OFF = LoudnessNormalization(enabled = false)
        const val CEILING_DB = -1f
        const val MAX_BOOST_DB = 12f

        /**
         * What YouTube's `loudnessDb` is relative to. Not documented: measured with ffmpeg's
         * `ebur128` on the decoded audio of 20 tracks, every one at `loudnessDb − 7` LUFS ± 0.07.
         */
        const val YOUTUBE_REFERENCE_LUFS = -7f
    }
}

private const val MAX_PLAUSIBLE_LOUDNESS_DB = 30f

private fun plausible(loudnessDb: Float?): Float? = loudnessDb?.takeIf { it.isFinite() && abs(it) <= MAX_PLAUSIBLE_LOUDNESS_DB }

/**
 * The loudness of an album as one programme: the duration-weighted energy average of its tracks'
 * loudness, standing in for ReplayGain's whole-album measurement. A track of unknown length weighs
 * as much as the album's mean known length; with no length known, every track weighs the same.
 * Null if no track has a plausible loudness.
 */
fun albumEntry(entries: Collection<TrackLoudness.Entry>): TrackLoudness.Entry? {
    val lengths = entries.mapNotNull { entry -> entry.lengthSeconds?.takeIf { it > 0 } }
    val meanLength = if (lengths.isEmpty()) 1.0 else lengths.average()
    var energy = 0.0
    var weight = 0.0
    var seconds = 0
    for (entry in entries) {
        val loudness = plausible(entry.loudnessDb) ?: continue
        val length = entry.lengthSeconds?.takeIf { it > 0 }
        val w = length?.toDouble() ?: meanLength
        energy += w * 10.0.pow(loudness / 10.0)
        weight += w
        seconds += length ?: 0
    }
    if (weight == 0.0) return null

    return TrackLoudness.Entry(
        loudnessDb = (10.0 * log10(energy / weight)).toFloat(),
        lengthSeconds = seconds.takeIf { it > 0 },
    )
}