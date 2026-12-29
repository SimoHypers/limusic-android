package com.simohypers.limusic.lyrics.translate

import com.simohypers.limusic.domain.data.model.lyrics.TranslateProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Everything the providers need, read once per translation. The keys stay inside this module's callers. */
data class TranslationConfig(
    val order: String = "",
    val target: String = "en",
    val googleKey: String = "",
    val deeplKey: String = "",
    val openAiUrl: String = "",
    val openAiModel: String = "",
    val openAiKey: String = "",
) {
    /** The providers to ask, in order: switched on and with what they need. */
    fun activeProviders(): List<TranslateProvider> =
        TranslateProvider
            .parseOrder(order)
            .filter { it.second }
            .map { it.first }
            .filter {
                when (it) {
                    TranslateProvider.GOOGLE -> true
                    TranslateProvider.DEEPL -> deeplKey.isNotBlank()
                    TranslateProvider.OPENAI -> openAiUrl.isNotBlank() && openAiModel.isNotBlank()
                }
            }
}

/** A provider's failure. [code]: `rate_limited`, `auth`, `network`, `http_<status>`, `bad_response`, `mismatch`. */
class TranslationException(
    val code: String,
) : Exception(code)

/** One request to one provider: texts in, the same number of texts out. */
interface TranslationBackend {
    suspend fun translate(
        provider: TranslateProvider,
        texts: List<String>,
        target: String,
    ): List<String>
}

/** Where a finished translation is kept, by [LyricsTranslationEngine.cacheKey]. */
interface TranslationCache {
    suspend fun get(key: String): List<String?>?

    suspend fun put(
        key: String,
        lines: List<String?>,
    )
}

data class TranslationResult(
    val lines: List<String?>,
    val error: String? = null,
)

/**
 * Translates a song's lyric lines. It reads text and answers text by index, so whoever draws the
 * lyrics draws line `i`'s translation inside line `i`, with that line's own timing.
 */
object LyricsTranslationEngine {
    /** What one request holds. DeepL takes 50 texts at most; Google's keyless endpoints are paced to
     *  about a request a second, so a whole song goes in one. */
    internal data class Limits(
        val lines: Int,
        val chars: Int,
    )

    internal fun limits(provider: TranslateProvider) =
        when (provider) {
            TranslateProvider.GOOGLE -> Limits(150, 4000)
            TranslateProvider.DEEPL -> Limits(50, 4000)
            TranslateProvider.OPENAI -> Limits(60, 4000)
        }

    /** Whether a line has anything to translate: a `♪`, a blank or bare punctuation has not. */
    internal fun translatable(text: String): Boolean = text.any { it.isLetter() }

    /** A line without case, spacing and punctuation, to tell a translation that only repeats it. */
    internal fun bare(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

    /** FNV-1a, 64 bit: a cache key, not a security digest. */
    internal fun hash(text: String): String {
        var h = -3750763034362895579L
        for (c in text) {
            h = (h xor c.code.toLong()) * 1099511628211L
        }
        return h.toULong().toString(16)
    }

    internal fun cacheKey(
        videoId: String,
        lines: List<String>,
        config: TranslationConfig,
        providers: List<TranslateProvider>,
    ): String =
        // Song, content, source language (always detected), target and providers.
        hash(
            listOf(
                videoId,
                lines.joinToString("\u0001"),
                "auto",
                config.target,
                providers.joinToString(",") { it.id },
                config.openAiUrl,
                config.openAiModel,
                (config.googleKey.isNotBlank()).toString(),
            ).joinToString("\u0002"),
        )

    internal fun batches(
        texts: List<String>,
        limits: Limits,
    ): List<List<String>> {
        val out = mutableListOf<MutableList<String>>()
        var chars = 0
        for (text in texts) {
            val last = out.lastOrNull()
            if (last == null || last.size >= limits.lines || chars + text.length > limits.chars) {
                out += mutableListOf(text)
                chars = text.length
            } else {
                last += text
                chars += text.length
            }
        }
        return out
    }

    suspend fun translate(
        videoId: String,
        lines: List<String>,
        config: TranslationConfig,
        backend: TranslationBackend,
        cache: TranslationCache,
        onProgress: (List<String?>) -> Unit = {},
    ): TranslationResult {
        val texts = lines.map { it.trim() }
        val result = MutableList<String?>(texts.size) { null }
        val pending = texts.indices.filter { translatable(texts[it]) }.toMutableSet()
        if (pending.isEmpty()) return TranslationResult(result)

        val providers = config.activeProviders()
        val key = cacheKey(videoId, lines, config, providers)
        val cached = runCatchingNotCancelled { cache.get(key) }
        if (cached != null && cached.size == texts.size) return TranslationResult(cached)

        // A translation that only repeats the line (it was in the target already) shows nothing.
        fun settle(
            index: Int,
            translated: String,
        ) {
            result[index] = if (bare(translated) == bare(texts[index])) null else translated
            pending.remove(index)
        }

        var error: String? = null
        for (provider in providers) {
            if (pending.isEmpty()) break
            // A chorus is sent once.
            val queue = ArrayDeque(batches(pending.map { texts[it] }.distinct(), limits(provider)))
            while (queue.isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                val batch = queue.removeFirst()
                try {
                    val out = backend.translate(provider, batch, config.target)
                    if (out.size != batch.size) throw TranslationException("mismatch")
                    batch.forEachIndexed { k, text ->
                        val translated = out[k].trim()
                        if (translated.isEmpty()) return@forEachIndexed
                        for (i in pending.toList()) if (texts[i] == text) settle(i, translated)
                    }
                    onProgress(result.toList())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val code = (e as? TranslationException)?.code ?: "network"
                    // An answer that can't be lined up: ask again in halves, so one odd line costs itself.
                    if (code == "mismatch" && batch.size > 1) {
                        val half = (batch.size + 1) / 2
                        queue.addFirst(batch.drop(half))
                        queue.addFirst(batch.take(half))
                        continue
                    }
                    error = code
                    // Rate limits, bad keys and dead networks fail the next batch too.
                    if (code != "mismatch") break
                }
            }
        }
        // Only a complete answer is kept: a gap is worth another try next time.
        if (pending.isEmpty()) {
            runCatchingNotCancelled { cache.put(key, result.toList()) }
            return TranslationResult(result)
        }
        return TranslationResult(result, error)
    }

    private suspend fun <T> runCatchingNotCancelled(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
}
