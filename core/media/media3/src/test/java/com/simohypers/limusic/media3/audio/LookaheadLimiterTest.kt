package com.simohypers.limusic.media3.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

class LookaheadLimiterTest {
    private val rate = 48_000
    private val ceiling = 10f.pow(-1f / 20f)

    /** Runs [input] through in [chunk]-frame buffers, then drains, and returns everything that came out. */
    private fun run(
        limiter: LookaheadLimiter,
        input: FloatArray,
        channels: Int,
        chunk: Int = 1_024,
        ceiling: Float = this.ceiling,
    ): FloatArray {
        val out = ArrayList<Float>(input.size)
        val frames = input.size / channels
        val buffer = FloatArray(chunk * channels)
        var f = 0
        while (f < frames) {
            val n = minOf(chunk, frames - f)
            input.copyInto(buffer, 0, f * channels, (f + n) * channels)
            val written = limiter.process(buffer, n, ceiling)
            for (i in 0 until written * channels) out += buffer[i]
            f += n
        }
        val tail = FloatArray(limiter.latencyFrames * channels)
        val drained = limiter.drain(tail)
        for (i in 0 until drained * channels) out += tail[i]
        return out.toFloatArray()
    }

    private fun sine(
        hz: Double,
        amplitude: Float,
        seconds: Double,
        channels: Int = 2,
    ): FloatArray {
        val frames = (rate * seconds).toInt()
        return FloatArray(frames * channels) { i -> (amplitude * sin(2 * PI * hz * (i / channels) / rate)).toFloat() }
    }

    @Test
    fun underTheCeilingTheAudioComesOutUnchanged() {
        val input = sine(50.0, 0.88f, 3.0)
        assertArrayEquals(input, run(LookaheadLimiter(rate, 2), input, 2, chunk = 333), 0f)
    }

    @Test
    fun boostedFullScaleSignalsNeverExceedTheCeiling() {
        val boosted = sine(60.0, 2f, 2.0)
        val square = FloatArray(rate * 2 * 2) { i -> if ((i / 2) / 400 % 2 == 0) 2f else -2f }
        for (input in listOf(boosted, square)) {
            val limiter = LookaheadLimiter(rate, 2)
            val output = run(limiter, input, 2, chunk = 512)
            assertTrue(output.all { abs(it) <= ceiling })
            assertEquals(0L, limiter.clampedSamples)
        }
    }

    @Test
    fun theGainRecoversAfterASingleTransient() {
        val frames = rate * 1
        val input = FloatArray(frames) { 0.5f }
        input[1_000] = 2f
        val output = run(LookaheadLimiter(rate, 1), input, 1)
        val after = 1_000 + 5 * rate / 10 + 10
        val recovered = 10f.pow(-0.1f / 20f)
        for (i in after until frames) assertTrue("frame $i", output[i] / input[i] >= recovered)
        assertTrue(output[1_000] <= ceiling)
    }

    @Test
    fun processAndDrainReturnAsManyFramesAsWentIn() {
        val limiter = LookaheadLimiter(rate, 2)
        for (frames in listOf(1, 100, limiter.latencyFrames, 10_000)) {
            limiter.reset()
            val input = sine(440.0, 1.5f, frames.toDouble() / rate)
            assertEquals(input.size, run(limiter, input, 2, chunk = 77).size)
        }
    }

    @Test
    fun drainingRightAfterAResetReturnsNothing() {
        val limiter = LookaheadLimiter(rate, 2)
        assertEquals(0, limiter.drain(FloatArray(limiter.latencyFrames * 2)))
    }

    @Test
    fun resetClearsTheState() {
        val limiter = LookaheadLimiter(rate, 2)
        run(limiter, sine(60.0, 2f, 0.5), 2)
        limiter.reset()
        val quiet = sine(60.0, 0.5f, 0.5)
        assertArrayEquals(quiet, run(limiter, quiet, 2), 0f)
    }
}