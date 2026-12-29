package com.simohypers.limusic.media3.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Integrated loudness volume stabilization brings songs to, YouTube's and Spotify's reference. */
const val LOUDNESS_TARGET_LUFS = -14f

/**
 * What YouTube's `loudnessDb` is relative to. Undocumented: measured with ffmpeg's `ebur128` on the
 * decoded audio of 20 tracks, every one at `loudnessDb - 7` LUFS within 0.07 dB. That is WEB_REMIX's;
 * what another client answers is brought to it before it is stored (`AudioConfig.musicLoudnessDb`).
 */
const val YOUTUBE_LOUDNESS_REFERENCE_LUFS = -7f

/** Most a song quieter than the target is lifted. */
const val MAX_LOUDNESS_BOOST_DB = 6f

/**
 * Volume stabilization's gain for a song with YouTube's `loudnessDb`, as a linear factor: a song
 * louder than [LOUDNESS_TARGET_LUFS] is turned down to it, a quieter one lifted by at most
 * [MAX_LOUDNESS_BOOST_DB]. No value, or one outside ±20 dB, leaves the song as it is.
 */
fun loudnessGain(loudnessDb: Float?): Float {
    if (loudnessDb == null || loudnessDb !in -20f..20f) return 1f
    val gainDb = LOUDNESS_TARGET_LUFS - (loudnessDb + YOUTUBE_LOUDNESS_REFERENCE_LUFS)
    return 10f.pow(minOf(gainDb, MAX_LOUDNESS_BOOST_DB) / 20f)
}

/**
 * Media3 [AudioProcessor] for Volume stabilization, one per player, so in a crossfade each song
 * keeps its own gain, the way each desktop deck carries its own `volume` filter. Android's
 * LoudnessEnhancer sat on the audio session every player shares, so the incoming song's gain hit
 * the outgoing one, and rebuilding it per song played a moment unstabilized (#79, #95).
 *
 * [gainFor] gives the linear gain for the song [song] says the output is on. Both are read fresh
 * on every buffer, so the setting and a late loudness value apply mid-song, ramped over [RAMP_MS] so
 * the step does not click. A new song, or a flush, takes its gain at once: at a gapless join or a
 * seek a ramp would play the start at the wrong level. Above 1 a peak limiter keeps the lifted
 * samples off full scale: instant attack, so no sample clips, and a short release back to no
 * reduction. PCM 16-bit only, like the other processors in the chain.
 */
@UnstableApi
class LoudnessAudioProcessor(
    private val song: () -> String?,
    private val gainFor: (song: String?) -> Float,
) : BaseAudioProcessor() {
    private var channelCount = 0
    private var rampFrames = 1

    /** Whether [appliedSong] and [gain] hold anything yet; false after a flush. */
    private var started = false
    private var appliedSong: String? = null
    private var gain = 1f
    private var targetGain = 1f
    private var gainStep = 0f
    private var rampFramesLeft = 0

    /** Reduction the limiter holds, 1 = none. */
    private var reduction = 1f

    /** Per-frame step of the release back toward 1. */
    private var release = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        channelCount = inputAudioFormat.channelCount
        rampFrames = (inputAudioFormat.sampleRate * RAMP_MS / 1000).coerceAtLeast(1)
        release = 1f - exp(-1f / (RELEASE_S * inputAudioFormat.sampleRate))
        return inputAudioFormat
    }

    // isActive() is not overridden, as in EqualizerAudioProcessor: active for PCM 16-bit, and a gain
    // of 1 takes the bulk-copy path, since activity is only reconsidered on configure.

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val id = song()
        val target = gainFor(id)
        if (!started || id != appliedSong) {
            started = true
            appliedSong = id
            gain = target
            targetGain = target
            rampFramesLeft = 0
        } else if (target != targetGain) {
            targetGain = target
            rampFramesLeft = rampFrames
            gainStep = (target - gain) / rampFrames
        }

        val output = replaceOutputBuffer(remaining)
        if (gain == 1f && rampFramesLeft == 0 && reduction == 1f) {
            output.put(inputBuffer)
            output.flip()
            return
        }

        inputBuffer.order(ByteOrder.nativeOrder())
        val frameBytes = 2 * channelCount
        while (inputBuffer.remaining() >= frameBytes) {
            if (rampFramesLeft > 0) {
                gain = if (--rampFramesLeft == 0) targetGain else gain + gainStep
            }
            var frameGain = gain
            // Back at 1 or below, the limiter still lets go over its own time: dropped at once, it clicks.
            if (gain > 1f || reduction < 1f) {
                // One reduction for the whole frame, from its loudest channel: a peak on one side turns
                // both down, so the stereo image doesn't shift.
                val start = inputBuffer.position()
                var peak = 0f
                for (c in 0 until channelCount) peak = max(peak, abs(inputBuffer.getShort(start + 2 * c) * gain))
                val released = reduction + (1f - reduction) * release
                // The last steps are too small for a float to take, so it would never quite reach 1.
                reduction = min(if (peak > PCM16_MAX) PCM16_MAX / peak else 1f, if (released > RELEASED) 1f else released)
                frameGain = gain * reduction
            }
            repeat(channelCount) {
                output.putShort((inputBuffer.short * frameGain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            }
        }
        // Media3 hands over whole frames; this only honours the contract to consume it all.
        while (inputBuffer.hasRemaining()) {
            output.put(inputBuffer.get())
        }

        output.flip()
    }

    override fun onFlush() {
        started = false
        reduction = 1f
    }

    override fun onReset() {
        started = false
        appliedSong = null
        gain = 1f
        targetGain = 1f
        rampFramesLeft = 0
        reduction = 1f
        release = 0f
        channelCount = 0
        rampFrames = 1
    }

    private companion object {
        const val RAMP_MS = 50
        const val PCM16_MAX = 32767f
        const val RELEASE_S = 0.1f

        /** Close enough to no reduction: a step of 0.004 dB. */
        const val RELEASED = 0.9995f
    }
}
