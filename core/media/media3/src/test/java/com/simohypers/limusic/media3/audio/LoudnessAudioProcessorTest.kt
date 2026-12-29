package com.simohypers.limusic.media3.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class LoudnessAudioProcessorTest {
    private var song: String? = "a"
    private var gain = 1f

    // Mono at 1 kHz: the 50 ms ramp is 50 frames.
    private val processor =
        LoudnessAudioProcessor({ song }) { gain }.apply {
            configure(AudioProcessor.AudioFormat(1_000, 1, C.ENCODING_PCM_16BIT))
            flush()
        }

    private fun play(samples: ShortArray): ShortArray {
        val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { input.putShort(it) }
        input.flip()
        processor.queueInput(input)
        val output = processor.output.order(ByteOrder.nativeOrder())
        return ShortArray(output.remaining() / 2) { output.short }
    }

    private fun play(
        value: Short,
        frames: Int,
    ) = play(ShortArray(frames) { value })

    @Test
    fun gainBringsSongsToTheTargetAndCapsTheLift() {
        assertEquals(1f, loudnessGain(null), 0f)
        assertEquals(1f, loudnessGain(25f), 0f)
        // loudnessDb 0 is a -7 LUFS master: 7 dB down to -14 LUFS.
        assertEquals(0.4467f, loudnessGain(0f), 0.001f)
        assertEquals(0.2239f, loudnessGain(6f), 0.001f)
        assertEquals(1f, loudnessGain(-7f), 0f)
        assertEquals(1.4125f, loudnessGain(-10f), 0.001f)
        assertEquals(1.9953f, loudnessGain(-16f), 0.001f)
    }

    @Test
    fun turnsDownAndPassesThrough() {
        gain = 0.5f
        assertEquals(listOf<Short>(5000, -5000), play(shortArrayOf(10000, -10000)).toList())
        processor.flush()
        gain = 1f
        assertEquals(listOf<Short>(12345, -321), play(shortArrayOf(12345, -321)).toList())
    }

    @Test
    fun aLiftNeverClipsAndLeavesQuietSamplesAlone() {
        gain = 2f
        assertEquals(listOf<Short>(2000, -2000), play(shortArrayOf(1000, -1000)).toList())
        val out = play(ShortArray(4_000) { (if (it % 2 == 0) 30_000 else -30_000).toShort() })
        // Held near full scale rather than clipped flat at 60000 or squashed far below it.
        assertTrue(out.all { abs(it.toInt()) in 32_001..32_767 })
    }

    @Test
    fun bothChannelsOfAFrameTakeTheReductionItsLoudestOneNeeds() {
        gain = 2f
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        val (left, right) = play(shortArrayOf(10000, 30000))
        assertEquals(10922f, left.toFloat(), 2f)
        assertEquals(32767f, right.toFloat(), 2f)
    }

    @Test
    fun theFirstBufferTakesItsGainAtOnce() {
        gain = 0.5f
        assertTrue(play(10000, 10).all { it == 5000.toShort() })
    }

    @Test
    fun aChangeWithinASongIsRamped() {
        play(10000, 10)
        gain = 0.5f
        val out = play(10000, 100)
        assertEquals(100, out.size)
        // Steps down evenly over 50 frames, then holds.
        assertTrue(out.take(50).zipWithNext().all { (a, b) -> b < a })
        assertTrue(out[0] > 9800)
        assertTrue(out.drop(49).all { it == 5000.toShort() })
    }

    @Test
    fun theLimiterLetsGoSmoothlyWhenTheGainComesBackToOne() {
        gain = 2f
        play(30000, 10)
        gain = 1f
        val out = play(30000, 1_000)
        assertEquals(1_000, out.size)
        assertTrue(out.toList().zipWithNext().all { (a, b) -> abs(a - b) < 1_000 })
        assertEquals(30000.toShort(), out.last())
    }

    @Test
    fun aNewSongTakesItsGainAtOnce() {
        play(10000, 10)
        song = "b"
        gain = 0.5f
        val out = play(10000, 10)
        assertEquals(10, out.size)
        assertTrue(out.all { it == 5000.toShort() })
    }

    @Test
    fun aFlushTakesTheGainAtOnce() {
        play(10000, 10)
        gain = 0.5f
        processor.flush()
        assertTrue(play(10000, 10).all { it == 5000.toShort() })
    }
}
