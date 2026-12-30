package com.simohypers.limusic.extension

import com.simohypers.limusic.domain.data.model.metadata.Line
import com.simohypers.limusic.domain.extension.decodeHtmlEntities
import com.simohypers.limusic.ui.component.lyrics.BREAK_NOTE

/**
 * Represents a single word with its timing information for rich sync lyrics
 */
data class WordTiming(
    val text: String,
    val startTimeMs: Long,
    /** When the singer lets go of it, if the source said; else the word runs to the next one. */
    val endTimeMs: Long? = null,
    /** No space before it: it continues the word before it ("Psilo|cybin", or any Japanese line). */
    val glued: Boolean = false,
)

/**
 * Represents a parsed rich sync line with all word timings
 */
data class ParsedRichSyncLine(
    val words: List<WordTiming>,
    val lineStartTimeMs: Long,
    val lineEndTimeMs: Long,
)

/**
 * Parses rich sync lyrics format into word-level timing data
 *
 * Expected format: <MM:SS.mm> word <MM:SS.mm> word ...
 * Example: <00:16.62> Và <00:16.64> em <00:16.68> nói
 * No space between two of them means one word in pieces: <00:16.62>Psilo<00:16.90>cybin
 * A stamp with no text after it is when the word before it ends: <00:16.62>Và<00:16.63> <00:16.64>em
 *
 * @param words The rich sync string containing timestamps and words
 * @param lineStartTimeMs The start time of the line as a string
 * @param lineEndTimeMs The end time of the line as a string
 * @return ParsedRichSyncLine if parsing succeeds, null if parsing fails or input is invalid
 */
fun parseRichSyncWords(
    words: String,
    lineStartTimeMs: String,
    lineEndTimeMs: String,
): ParsedRichSyncLine? {
    // Handle edge cases
    if (words.isBlank()) {
        println("[parseRichSyncWords] Input is blank")
        return null
    }

    println("[parseRichSyncWords] Input preview: ${words.take(100)}")

    // Strategy: Find all timestamps first, then extract text between them
    // Regex to match timestamp only: <MM:SS.mm> or <MM:SS.mmm>
    val timestampRegex = Regex("""<(\d{2}):(\d{2})\.(\d{2,3})>""")

    val wordTimings = mutableListOf<WordTiming>()
    var spaced = true

    // Find all timestamp matches with their positions
    val timestamps = timestampRegex.findAll(words).toList()

    timestamps.forEachIndexed { index, match ->
        val (minutes, seconds, fraction) = match.destructured

        // Convert time to milliseconds
        // If 2 digits (centiseconds): multiply by 10 to get ms (e.g., 62 -> 620ms)
        // If 3 digits (milliseconds): use as-is (e.g., 620 -> 620ms)
        val fractionMs = fraction.toLongOrNull() ?: 0L
        val timeMs =
            (minutes.toLongOrNull() ?: 0L) * 60000L +
                (seconds.toLongOrNull() ?: 0L) * 1000L +
                if (fraction.length == 2) fractionMs * 10L else fractionMs

        // Extract text after this timestamp until the next timestamp (or end of string)
        val startPos = match.range.last + 1
        val endPos =
            if (index < timestamps.size - 1) {
                timestamps[index + 1].range.first
            } else {
                words.length
            }

        val between = words.substring(startPos, endPos)

        if (between.isNotBlank()) {
            wordTimings.add(
                WordTiming(
                    text = decodeHtmlEntities(between.trim()),
                    startTimeMs = timeMs,
                    glued = !spaced && !between.first().isWhitespace(),
                ),
            )
            spaced = between.last().isWhitespace()
        } else {
            if (wordTimings.isNotEmpty() && wordTimings.last().endTimeMs == null) {
                wordTimings[wordTimings.lastIndex] = wordTimings.last().copy(endTimeMs = timeMs)
            }
            if (between.isNotEmpty()) spaced = true
        }
    }

    // If no valid words were parsed, return null (fallback to LINE_SYNCED)
    if (wordTimings.isEmpty()) {
        println("[parseRichSyncWords] No words matched the regex")
        return null
    }

    println("[parseRichSyncWords] Successfully parsed ${wordTimings.size} words")

    // Parse line timing
    val lineStart = lineStartTimeMs.toLongOrNull() ?: 0L
    val lineEnd = lineEndTimeMs.toLongOrNull() ?: Long.MAX_VALUE

    return ParsedRichSyncLine(
        words = wordTimings,
        lineStartTimeMs = lineStart,
        lineEndTimeMs = lineEnd,
    )
}

/** Where a line sits: its singer's side, or the middle when everyone sings it. */
enum class LyricSide { NEAR, FAR, MIDDLE }

/**
 * Where each line sits, desktop's `voices()`. Sides go by the singer's number, not by who sings
 * first: the lowest is near, the next far, and so on in turn. Lines for everyone (`v1000`) are in
 * the middle, unless they are the whole song; lines for nobody named stay near. Empty when no line
 * leaves the near side, so every other lyric pays nothing.
 */
fun lyricSides(lines: List<Line>): List<LyricSide> {
    fun singer(agent: String?): Int? =
        agent
            ?.takeIf { it.length in 2..5 && it[0] == 'v' && it.drop(1).all(Char::isDigit) }
            ?.drop(1)
            ?.toInt()
    val singers = lines.mapNotNull { singer(it.agent) }.filter { it != EVERYONE }.distinct().sorted()
    val solos = lines.any { singer(it.agent) != EVERYONE && !it.isBreak() }
    val sides =
        lines.map {
            val n = singer(it.agent)
            when {
                n == EVERYONE && solos -> LyricSide.MIDDLE
                singers.indexOf(n) % 2 == 1 -> LyricSide.FAR
                else -> LyricSide.NEAR
            }
        }
    return if (sides.all { it == LyricSide.NEAR }) emptyList() else sides
}

private const val EVERYONE = 1000

private fun Line.isBreak() = background == null && (words.isBlank() || words == BREAK_NOTE)

/** For a line that is only background vocals: an empty lead line for them to hang under. */
fun ParsedRichSyncLine.emptyLead() = ParsedRichSyncLine(emptyList(), lineStartTimeMs, lineEndTimeMs)
