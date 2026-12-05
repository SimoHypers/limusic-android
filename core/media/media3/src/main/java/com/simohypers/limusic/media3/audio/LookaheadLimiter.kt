package com.simohypers.limusic.media3.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Look-ahead brickwall limiter, after Geraint Luff's "Designing a straightforward limiter"
 * (Signalsmith Audio, 2022): the gain each frame needs is held over the look-ahead window, smoothed
 * on release, box-filtered over the same window and applied to the audio delayed by that window.
 * The hold and the box together make the gain reach every peak's requirement by the time the peak
 * leaves the delay line, so nothing overshoots the ceiling.
 *
 * Under the ceiling every stage sits at exactly 1, so the audio only comes out delayed: there is
 * no gain riding and so no pumping on dense bass.
 *
 * Interleaved float, full scale 1.0, channels linked. Allocates nothing after construction.
 */
internal class LookaheadLimiter(
    sampleRate: Int,
    private val channelCount: Int,
    lookaheadMs: Float = 5f,
    releaseMs: Float = 100f,
) {
    val latencyFrames: Int = (sampleRate * lookaheadMs / 1000f).roundToInt().coerceAtLeast(1)

    private val releaseCoefficient = 1f - exp(-1f / (releaseMs / 1000f * sampleRate))

    private val delay = FloatArray(latencyFrames * channelCount)
    private val delayCeilings = FloatArray(latencyFrames)
    private var delayPosition = 0

    /** Monotonic deque of (gain, frame) for the minimum over the last [latencyFrames] + 1 frames. */
    private val holdCapacity = latencyFrames + 2
    private val holdGains = FloatArray(holdCapacity)
    private val holdFrames = LongArray(holdCapacity)
    private var holdHead = 0
    private var holdSize = 0

    private var envelope = 1f

    private val box = FloatArray(latencyFrames)
    private var boxPosition = 0
    private var boxSum = 0.0
    private var framesSinceBoxRebuild = 0

    private var frame = 0L

    /** Output frames still to drop after a reset: the delay line holding silence rather than audio. */
    private var primingLeft = latencyFrames

    /** Samples the final clamp had to correct beyond rounding error. Always 0 if the design holds. */
    internal var clampedSamples = 0L
        private set

    init {
        reset()
    }

    /**
     * Limits [frames] frames of [samples] in place to [ceiling]; a ceiling of 1 or more only delays.
     * The output is compacted to the front of [samples] and its frame count returned: it lags the
     * input by [latencyFrames], so right after a reset fewer frames come out than went in, and
     * [drain] returns the rest.
     */
    fun process(
        samples: FloatArray,
        frames: Int,
        ceiling: Float,
    ): Int {
        var written = 0
        for (f in 0 until frames) {
            val base = f * channelCount
            var peak = 0f
            for (c in 0 until channelCount) {
                val a = abs(samples[base + c])
                if (a > peak) peak = a
            }
            val gain = nextGain(if (peak > ceiling) ceiling / peak else 1f)

            val delayBase = delayPosition * channelCount
            val outCeiling = delayCeilings[delayPosition]
            delayCeilings[delayPosition] = ceiling
            val outBase = written * channelCount
            val emit = primingLeft == 0
            for (c in 0 until channelCount) {
                val delayed = delay[delayBase + c]
                delay[delayBase + c] = samples[base + c]
                if (emit) samples[outBase + c] = clamp(delayed * gain, outCeiling)
            }
            delayPosition = if (delayPosition + 1 == latencyFrames) 0 else delayPosition + 1
            if (emit) written++ else primingLeft--
        }
        return written
    }

    /**
     * Writes the audio frames still in the delay line into [out], which must hold [latencyFrames]
     * frames, and returns how many: min(frames processed since the last reset or drain,
     * [latencyFrames]).
     */
    fun drain(out: FloatArray): Int {
        if (primingLeft == latencyFrames) return 0
        val ceiling = delayCeilings[if (delayPosition == 0) latencyFrames - 1 else delayPosition - 1]
        out.fill(0f, 0, latencyFrames * channelCount)
        val written = process(out, latencyFrames, ceiling)
        primingLeft = latencyFrames
        return written
    }

    fun reset() {
        delay.fill(0f)
        delayCeilings.fill(1f)
        delayPosition = 0
        holdHead = 0
        holdSize = 0
        envelope = 1f
        box.fill(1f)
        boxPosition = 0
        boxSum = latencyFrames.toDouble()
        framesSinceBoxRebuild = 0
        frame = 0L
        primingLeft = latencyFrames
    }

    private fun nextGain(required: Float): Float {
        // Hold: the minimum requirement over the window, kept in a monotonic deque.
        while (holdSize > 0 && holdGains[(holdHead + holdSize - 1) % holdCapacity] >= required) holdSize--
        val tail = (holdHead + holdSize) % holdCapacity
        holdGains[tail] = required
        holdFrames[tail] = frame
        holdSize++
        while (holdFrames[holdHead] <= frame - (latencyFrames + 1)) {
            holdHead = (holdHead + 1) % holdCapacity
            holdSize--
        }
        val held = holdGains[holdHead]
        frame++

        // Instant attack, exponential release.
        envelope = if (held < envelope) held else envelope + (held - envelope) * releaseCoefficient

        boxSum += envelope - box[boxPosition]
        box[boxPosition] = envelope
        boxPosition = if (boxPosition + 1 == latencyFrames) 0 else boxPosition + 1
        if (++framesSinceBoxRebuild >= BOX_REBUILD_PERIODS * latencyFrames) {
            framesSinceBoxRebuild = 0
            var sum = 0.0
            for (value in box) sum += value
            boxSum = sum
        }
        return (boxSum / latencyFrames).toFloat()
    }

    private fun clamp(
        sample: Float,
        ceiling: Float,
    ): Float {
        if (sample > ceiling) {
            if (sample > ceiling * ROUNDING_TOLERANCE) clampedSamples++
            return ceiling
        }
        if (sample < -ceiling) {
            if (sample < -ceiling * ROUNDING_TOLERANCE) clampedSamples++
            return -ceiling
        }
        return sample
    }

    private companion object {
        /** The running box sum is rebuilt this many windows apart, so float error never builds up. */
        const val BOX_REBUILD_PERIODS = 64
        const val ROUNDING_TOLERANCE = 1.00001f
    }
}