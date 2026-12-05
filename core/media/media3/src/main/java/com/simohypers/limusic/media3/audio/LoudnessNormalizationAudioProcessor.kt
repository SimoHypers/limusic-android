package com.simohypers.limusic.media3.audio

import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.simohypers.limusic.common.MERGING_DATA_TYPE
import com.simohypers.limusic.domain.data.player.LoudnessNormalization
import com.simohypers.limusic.domain.data.player.TrackLoudness
import com.simohypers.limusic.logger.Logger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Applies one fixed gain per stream (track or album gain), with a look-ahead limiter that only
 * engages on boosts. PCM16 only.
 *
 * The track is identified from the [AudioProcessor.StreamMetadata] at each stream start, since a
 * gapless join plays two tracks through one player. Its loudness is read once per track, when
 * normalization is first on for it, and kept across flushes of the same track (seeks, speed
 * changes), so loudness learned mid-play never shifts the gain; only a settings change does, ramped
 * over [RAMP_MS]. Not reading it while off keeps an album's gain from locking before its loudness
 * is fetched.
 *
 * While normalization is off the audio passes through untouched, with no limiter delay. Turning it
 * off mid-stream ramps to unity through the limiter, then emits the limiter's delayed frames and
 * passes through; turning it on restarts the limiter and ramps up from unity. The limiter's delayed
 * frames are also drained at each end of stream, so every track keeps its exact frame count.
 */
@UnstableApi
class LoudnessNormalizationAudioProcessor(
    private val settings: () -> LoudnessNormalization,
    private val albumEntryFor: (mediaId: String) -> TrackLoudness.Entry?,
    private val trackEntryFor: (mediaId: String) -> TrackLoudness.Entry? = TrackLoudness::get,
) : BaseAudioProcessor() {
    private val period = Timeline.Period()
    private val window = Timeline.Window()

    private var limiter: LookaheadLimiter? = null
    private var limiterRate = 0
    private var channelCount = 0
    private var samples = FloatArray(0)
    private var tail = FloatArray(0)
    private var tailPending = false

    /** Input is copied straight to the output: normalization is off and the gain has settled at 1. */
    private var passthrough = false

    private var mediaId: String? = null
    private var entry: TrackLoudness.Entry? = null
    private var entryIsAlbum = false
    private var entryResolved = false
    private var appliedSettings: LoudnessNormalization? = null
    private var gain = 1f
    private var targetGain = 1f
    private var gainStep = 0f
    private var rampFramesLeft = 0

    private var loggedId: String? = null
    private var loggedGainDb = Float.NaN

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        // The limiter is rebuilt in onFlush, when this format takes effect: the stream before it
        // still has to drain its tail through the current one.
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        val format = inputAudioFormat
        if (format.encoding != C.ENCODING_PCM_16BIT) return
        if (limiter == null || limiterRate != format.sampleRate || channelCount != format.channelCount) {
            limiterRate = format.sampleRate
            channelCount = format.channelCount
            limiter =
                LookaheadLimiter(limiterRate, channelCount, LOOKAHEAD_MS, RELEASE_MS).also {
                    tail = FloatArray(it.latencyFrames * channelCount)
                }
        } else {
            limiter?.reset()
        }
        tailPending = false

        val id = mediaIdOf(streamMetadata)
        if (id == null || id != mediaId) {
            mediaId = id
            entry = null
            entryIsAlbum = false
            entryResolved = false
        }

        val config = settings()
        appliedSettings = config
        passthrough = !config.enabled
        if (config.enabled) resolveEntry()
        val gainDb = config.gainDb(entry)
        gain = dbToLinear(gainDb)
        targetGain = gain
        rampFramesLeft = 0

        if (config.enabled && id != null && (id != loggedId || gainDb != loggedGainDb)) {
            loggedId = id
            loggedGainDb = gainDb
            val lufs = entry?.loudnessDb?.let { "%.1f LUFS".format(Locale.ROOT, it + LoudnessNormalization.YOUTUBE_REFERENCE_LUFS) }
            Logger.i(
                "Playback",
                "normalizing $id: ${if (entryIsAlbum) "album" else "track"} at ${lufs ?: "unknown loudness"}, " +
                    "gain ${"%.2f".format(Locale.ROOT, gainDb)} dB (${config.level})",
            )
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val limiter = limiter ?: return passThrough(inputBuffer)

        syncSettings()
        if (passthrough) return passThrough(inputBuffer)
        val frames = remaining / (2 * channelCount)
        val count = frames * channelCount
        if (samples.size < count) samples = FloatArray(count)

        inputBuffer.order(ByteOrder.nativeOrder())
        var i = 0
        for (f in 0 until frames) {
            if (rampFramesLeft > 0) {
                gain = if (--rampFramesLeft == 0) targetGain else gain + gainStep
            }
            for (c in 0 until channelCount) {
                samples[i++] = inputBuffer.short * gain / PCM16_SCALE
            }
        }
        // A partial frame cannot arrive from Media3; consumed so the buffer is never re-offered.
        inputBuffer.position(inputBuffer.limit())

        val ceiling = if (gain > 1f || targetGain > 1f) CEILING else 1f
        val written = limiter.process(samples, frames, ceiling)
        if (appliedSettings?.enabled == false && rampFramesLeft == 0 && gain == 1f) {
            // Ramped down to unity: flush the delayed frames ahead of the passthrough audio.
            passthrough = true
            tailPending = false
            writeOutput(samples, written, limiter.drain(tail))
        } else {
            tailPending = true
            writeOutput(samples, written)
        }
    }

    /** After end of stream, once the last buffer is out: the limiter's delayed frames, once. */
    override fun getOutput(): ByteBuffer {
        if (tailPending && super.isEnded()) {
            tailPending = false
            limiter?.let { writeOutput(tail, it.drain(tail)) }
        }
        return super.getOutput()
    }

    override fun isEnded(): Boolean = super.isEnded() && !tailPending

    override fun onReset() {
        limiter = null
        limiterRate = 0
        channelCount = 0
        samples = FloatArray(0)
        tail = FloatArray(0)
        tailPending = false
        passthrough = false
        mediaId = null
        entry = null
        entryIsAlbum = false
        entryResolved = false
        appliedSettings = null
        gain = 1f
        targetGain = 1f
        rampFramesLeft = 0
    }

    /**
     * A new settings object retargets this stream's locked entry and ramps there. Leaving
     * passthrough restarts the limiter at unity gain.
     */
    private fun syncSettings() {
        val config = settings()
        if (config === appliedSettings) return
        appliedSettings = config
        if (passthrough) {
            if (!config.enabled) return
            passthrough = false
            limiter?.reset()
            gain = 1f
            targetGain = 1f
        }
        if (config.enabled) resolveEntry()
        val target = dbToLinear(config.gainDb(entry))
        if (target == targetGain) return
        targetGain = target
        rampFramesLeft = (limiterRate * RAMP_MS / 1000).coerceAtLeast(1)
        gainStep = (target - gain) / rampFramesLeft
        Logger.i("Playback", "normalizing $mediaId: gain now ${"%.2f".format(Locale.ROOT, 20 * log10(target))} dB")
    }

    private fun resolveEntry() {
        if (entryResolved) return
        entryResolved = true
        val id = mediaId ?: return
        val album = albumEntryFor(id)
        entry = album ?: trackEntryFor(id)
        entryIsAlbum = album != null
    }

    /** Writes [frames] frames of [source], then [tailFrames] frames of [tail], as one buffer. */
    private fun writeOutput(
        source: FloatArray,
        frames: Int,
        tailFrames: Int = 0,
    ) {
        val count = frames * channelCount
        val tailCount = tailFrames * channelCount
        if (count + tailCount == 0) return
        val output = replaceOutputBuffer((count + tailCount) * 2)
        for (i in 0 until count) output.putShort(toPcm16(source[i]))
        for (i in 0 until tailCount) output.putShort(toPcm16(tail[i]))
        output.flip()
    }

    private fun toPcm16(sample: Float): Short =
        (sample * PCM16_SCALE).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

    private fun passThrough(inputBuffer: ByteBuffer) {
        val output = replaceOutputBuffer(inputBuffer.remaining())
        output.put(inputBuffer)
        output.flip()
    }

    private fun mediaIdOf(streamMetadata: AudioProcessor.StreamMetadata): String? {
        val timeline = streamMetadata.timeline
        val uid = streamMetadata.periodUid ?: return null
        if (timeline.isEmpty) return null
        val index = timeline.getIndexOfPeriod(uid)
        if (index == C.INDEX_UNSET) return null
        timeline.getPeriod(index, period)
        val id = timeline.getWindow(period.windowIndex, window).mediaItem.mediaId
        return id.removePrefix(MERGING_DATA_TYPE.VIDEO)
    }

    private companion object {
        const val LOOKAHEAD_MS = 5f
        const val RELEASE_MS = 100f
        const val RAMP_MS = 50
        const val PCM16_SCALE = 32_768f
        val CEILING = dbToLinear(LoudnessNormalization.CEILING_DB)

        fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)
    }
}