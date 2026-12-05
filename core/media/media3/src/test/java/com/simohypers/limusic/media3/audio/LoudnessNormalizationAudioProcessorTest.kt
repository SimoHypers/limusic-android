package com.simohypers.limusic.media3.audio

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.source.SinglePeriodTimeline
import com.simohypers.limusic.domain.data.player.LoudnessNormalization
import com.simohypers.limusic.domain.data.player.TrackLoudness
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class LoudnessNormalizationAudioProcessorTest {
    private val rate = 48_000
    private val channels = 2
    private val latency = rate * 5 / 1000

    private var settings = LoudnessNormalization(enabled = true)
    private val tracks = mutableMapOf<String, TrackLoudness.Entry>()
    private val albums = mutableMapOf<String, TrackLoudness.Entry>()
    private var albumLookups = 0
    private val processor =
        LoudnessNormalizationAudioProcessor({ settings }, {
            albumLookups++
            albums[it]
        }, { tracks[it] })

    init {
        processor.configure(AudioProcessor.AudioFormat(rate, channels, C.ENCODING_PCM_16BIT))
    }

    private fun metadataFor(mediaId: String): AudioProcessor.StreamMetadata {
        val timeline =
            SinglePeriodTimeline(
                1_000_000L,
                true,
                false,
                false,
                null,
                MediaItem.Builder().setMediaId(mediaId).build(),
            )
        return AudioProcessor.StreamMetadata
            .Builder()
            .setTimeline(timeline)
            .setPeriodUid(timeline.getUidOfPeriod(0))
            .build()
    }

    private fun loud(db: Float) = TrackLoudness.Entry(loudnessDb = db)

    private fun constant(
        frames: Int,
        value: Short = 10_000,
    ) = ShortArray(frames * channels) { value }

    private fun feed(input: ShortArray): ShortArray {
        val buffer = ByteBuffer.allocateDirect(input.size * 2).order(ByteOrder.nativeOrder())
        buffer.asShortBuffer().put(input)
        processor.queueInput(buffer)
        assertEquals(0, buffer.remaining())
        return read(processor.output)
    }

    private fun endStream(): ShortArray {
        processor.queueEndOfStream()
        val out = mutableListOf<Short>()
        while (!processor.isEnded) out += read(processor.output).toList()
        return out.toShortArray()
    }

    /** One whole stream for [mediaId] in [chunk]-frame buffers, end of stream included. */
    private fun play(
        metadata: AudioProcessor.StreamMetadata,
        input: ShortArray,
        chunk: Int = 1_000,
        midway: (() -> Unit)? = null,
    ): ShortArray {
        processor.flush(metadata)
        val out = mutableListOf<Short>()
        var i = 0
        while (i < input.size) {
            val end = minOf(input.size, i + chunk * channels)
            out += feed(input.copyOfRange(i, end)).toList()
            if (i == 0) midway?.invoke()
            i = end
        }
        out += endStream().toList()
        assertEquals(input.size, out.size)
        return out.toShortArray()
    }

    private fun read(buffer: ByteBuffer): ShortArray {
        val shorts = ShortArray(buffer.remaining() / 2)
        buffer.order(ByteOrder.nativeOrder()).asShortBuffer().get(shorts)
        buffer.position(buffer.limit())
        return shorts
    }

    @Test
    fun theGainMatchesTheTracksEntry() {
        tracks["a"] = loud(-1f)
        val out = play(metadataFor("a"), constant(rate / 2))
        assertTrue(out.all { abs(it - 5_012) <= 1 })
    }

    @Test
    fun aVideoIdResolvesToItsSong() {
        tracks["a"] = loud(-1f)
        val out = play(metadataFor("Videoa"), constant(4_000))
        assertTrue(out.all { abs(it - 5_012) <= 1 })
    }

    @Test
    fun noTrackMeansNoGainAndExactSamples() {
        tracks["a"] = loud(-1f)
        val input = ShortArray(8_000) { (it * 37 % 65_536 - 32_768).toShort() }
        assertArrayEquals(input, play(AudioProcessor.StreamMetadata.DEFAULT, input))
    }

    @Test
    fun theNextStreamSwitchesGainAtItsFirstSample() {
        tracks["a"] = loud(-1f)
        tracks["b"] = loud(-7f)
        play(metadataFor("a"), constant(3_000))
        val out = play(metadataFor("b"), constant(3_000))
        assertTrue(out.all { it == 10_000.toShort() })
    }

    @Test
    fun theAlbumEntryBeatsTheTracks() {
        tracks["a"] = loud(-7f)
        albums["a"] = loud(-1f)
        val out = play(metadataFor("a"), constant(3_000))
        assertTrue(out.all { abs(it - 5_012) <= 1 })
    }

    @Test
    fun anEndOfStreamRightAfterAFlushEmitsNothing() {
        tracks["a"] = loud(-7f)
        play(metadataFor("a"), constant(3_000))
        processor.flush(metadataFor("b"))
        assertEquals(0, endStream().size)
    }

    @Test
    fun aShortStreamKeepsItsFrameCount() {
        tracks["a"] = loud(-10f)
        play(metadataFor("a"), constant(latency / 2), chunk = 7)
    }

    @Test
    fun aLevelChangeRampsOver50Ms() {
        tracks["a"] = loud(-1f)
        val out =
            play(metadataFor("a"), constant(rate / 2), chunk = 480) {
                settings = LoudnessNormalization(enabled = true, level = LoudnessNormalization.Level.QUIET)
            }
        // The change lands at the second buffer, frame 480.
        val start = 480 * channels
        val end = start + rate / 20 * channels
        assertTrue(out[start + rate / 40 * channels] in 3_800..4_000)
        assertTrue(out.copyOfRange(end, out.size).all { abs(it - 2_818) <= 1 })
        assertTrue(out.copyOfRange(0, start).all { abs(it - 5_012) <= 1 })
    }

    @Test
    fun aLoudBoostIsLimitedBelowTheCeiling() {
        settings = LoudnessNormalization(enabled = true, level = LoudnessNormalization.Level.LOUD)
        tracks["a"] = loud(-9f)
        val out = play(metadataFor("a"), constant(rate / 4, value = 30_000))
        assertTrue(out.all { it <= 29_205 })
    }

    @Test
    fun offFromTheStartIsBitExact() {
        settings = LoudnessNormalization.OFF
        tracks["a"] = loud(-1f)
        val input = ShortArray(8_000) { (it * 37 % 65_536 - 32_768).toShort() }
        processor.flush(metadataFor("a"))
        // No limiter delay: every buffer comes straight back.
        assertArrayEquals(input.copyOfRange(0, 1_000), feed(input.copyOfRange(0, 1_000)))
        assertArrayEquals(input.copyOfRange(1_000, input.size), feed(input.copyOfRange(1_000, input.size)))
        assertEquals(0, endStream().size)
    }

    @Test
    fun turningOffMidStreamRampsThenPassesThrough() {
        tracks["a"] = loud(-1f)
        val input = ShortArray(rate / 2 * channels) { (it * 37 % 20_000 - 10_000).toShort() }
        val out =
            play(metadataFor("a"), input, chunk = 480) {
                settings = LoudnessNormalization.OFF
            }
        val end = (480 + rate / 20) * channels
        assertArrayEquals(input.copyOfRange(end, input.size), out.copyOfRange(end, out.size))
        // Passthrough: a further buffer comes back whole and undelayed.
        processor.flush(metadataFor("a"))
        assertArrayEquals(input.copyOfRange(0, 960), feed(input.copyOfRange(0, 960)))
    }

    @Test
    fun turningOnMidStreamRampsToTheGain() {
        settings = LoudnessNormalization.OFF
        tracks["a"] = loud(-1f)
        val out =
            play(metadataFor("a"), constant(rate / 2), chunk = 480) {
                settings = LoudnessNormalization(enabled = true)
            }
        assertTrue(out.copyOfRange(0, 480 * channels).all { it == 10_000.toShort() })
        val end = (480 + rate / 20) * channels
        assertTrue(out.copyOfRange(end, out.size).all { abs(it - 5_012) <= 1 })
    }

    @Test
    fun theAlbumIsOnlyAskedOnceNormalizationIsOn() {
        settings = LoudnessNormalization.OFF
        tracks["a"] = loud(-7f)
        albums["a"] = loud(-1f)
        val out =
            play(metadataFor("a"), constant(rate / 2), chunk = 480) {
                assertEquals(0, albumLookups)
                settings = LoudnessNormalization(enabled = true)
            }
        val end = (480 + rate / 20) * channels
        assertTrue(out.copyOfRange(end, out.size).all { abs(it - 5_012) <= 1 })
        assertEquals(1, albumLookups)
    }

    @Test
    fun manyTogglesKeepTheFrameCount() {
        tracks["a"] = loud(-1f)
        var on = true
        processor.flush(metadataFor("a"))
        val input = ShortArray(rate * channels) { (it * 37 % 20_000 - 10_000).toShort() }
        val out = mutableListOf<Short>()
        var i = 0
        var n = 0
        while (i < input.size) {
            if (n++ % 3 == 0) {
                on = !on
                settings = LoudnessNormalization(enabled = on)
            }
            val end = minOf(input.size, i + 1_000 * channels)
            out += feed(input.copyOfRange(i, end)).toList()
            i = end
        }
        out += endStream().toList()
        assertEquals(input.size, out.size)
    }

    @Test
    fun aFlushOfTheSameTrackKeepsItsEntry() {
        tracks["a"] = loud(-1f)
        play(metadataFor("a"), constant(3_000))
        tracks["a"] = loud(-7f)
        val out = play(metadataFor("a"), constant(3_000))
        assertTrue(out.all { abs(it - 5_012) <= 1 })
        play(metadataFor("b"), constant(1_000))
        assertTrue(play(metadataFor("a"), constant(3_000)).all { it == 10_000.toShort() })
    }
}
