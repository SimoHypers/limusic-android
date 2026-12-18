package com.simohypers.limusic.media3.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class LoudnessAudioProcessorTest {
    private fun run(
        gain: Float,
        samples: ShortArray,
    ): ShortArray {
        val processor = LoudnessAudioProcessor { gain }
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { input.putShort(it) }
        input.flip()
        processor.queueInput(input)
        val output = processor.output.order(ByteOrder.nativeOrder())
        return ShortArray(output.remaining() / 2) { output.short }
    }

    @Test
    fun gainBringsLoudSongsDownToTheTargetAndNeverLifts() {
        assertEquals(1f, loudnessGain(null), 0f)
        assertEquals(1f, loudnessGain(25f), 0f)
        // loudnessDb 0 is a -7 LUFS master: 7 dB down to -14 LUFS.
        assertEquals(0.4467f, loudnessGain(0f), 0.001f)
        assertEquals(0.2239f, loudnessGain(6f), 0.001f)
        // Already at the target, or quieter: left alone.
        assertEquals(1f, loudnessGain(-7f), 0f)
        assertEquals(1f, loudnessGain(-12f), 0f)
    }

    @Test
    fun turnsDownAndPassesThrough() {
        assertEquals(listOf<Short>(5000, -5000), run(0.5f, shortArrayOf(10000, -10000)).toList())
        assertEquals(listOf<Short>(12345, -321), run(1f, shortArrayOf(12345, -321)).toList())
    }

    @Test
    fun aGainAboveOneIsIgnored() {
        assertEquals(listOf<Short>(30000, -30000), run(2f, shortArrayOf(30000, -30000)).toList())
    }
}
