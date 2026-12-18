package com.simohypers.limusic.media3.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow

/** Integrated loudness volume stabilization brings songs down to, YouTube's and Spotify's reference. */
const val LOUDNESS_TARGET_LUFS = -14f

/**
 * What YouTube's `loudnessDb` is relative to. Undocumented: measured with ffmpeg's `ebur128` on the
 * decoded audio of 20 tracks, every one at `loudnessDb - 7` LUFS within 0.07 dB.
 */
const val YOUTUBE_LOUDNESS_REFERENCE_LUFS = -7f

/**
 * Volume stabilization's gain for a song with YouTube's `loudnessDb`, as a linear factor: a song
 * louder than [LOUDNESS_TARGET_LUFS] is turned down to it, a quieter one is left as it is, as
 * YouTube does. With no peak data a lift could only be made safe by a limiter, so there is none.
 * No value, or one outside ±20 dB, leaves the song as it is.
 */
fun loudnessGain(loudnessDb: Float?): Float {
    if (loudnessDb == null || loudnessDb !in -20f..20f) return 1f
    val gainDb = LOUDNESS_TARGET_LUFS - (loudnessDb + YOUTUBE_LOUDNESS_REFERENCE_LUFS)
    return 10f.pow(minOf(gainDb, 0f) / 20f)
}

/**
 * Media3 [AudioProcessor] for Volume stabilization, one per player, so in a crossfade each song
 * keeps its own gain, the way each desktop deck carries its own `volume` filter. Android's
 * LoudnessEnhancer sat on the audio session every player shares, so the incoming song's gain hit
 * the outgoing one, and rebuilding it per song played a moment unstabilized (#79, #95).
 *
 * [gain] is linear, never above 1, and read fresh on every buffer, so the setting and a late
 * loudness value apply mid-song. PCM 16-bit only, like the other processors in the chain.
 */
@UnstableApi
class LoudnessAudioProcessor(
    private val gain: () -> Float,
) : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    // isActive() is not overridden, as in EqualizerAudioProcessor: active for PCM 16-bit, and a gain
    // of 1 takes the bulk-copy path, since activity is only reconsidered on configure.

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val output = replaceOutputBuffer(remaining)
        val g = gain().coerceIn(0f, 1f)

        if (g == 1f) {
            output.put(inputBuffer)
            output.flip()
            return
        }

        inputBuffer.order(ByteOrder.nativeOrder())
        while (inputBuffer.remaining() >= 2) {
            output.putShort((inputBuffer.short * g).toInt().toShort())
        }
        // Media3 hands over whole frames; this only honours the contract to consume it all.
        while (inputBuffer.hasRemaining()) {
            output.put(inputBuffer.get())
        }

        output.flip()
    }
}
