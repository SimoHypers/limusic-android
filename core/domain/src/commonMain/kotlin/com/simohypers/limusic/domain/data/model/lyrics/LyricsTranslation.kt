package com.simohypers.limusic.domain.data.model.lyrics

/**
 * What the translation settings screen may know. The API keys themselves never come this far:
 * only whether one is saved.
 */
data class TranslationSettings(
    /** Provider ids in the order they are asked, a leading `-` meaning off. Empty is the default order. */
    val order: String = "",
    /** A BCP 47 language tag. */
    val target: String = "en",
    val openAiUrl: String = "",
    val openAiModel: String = "",
    val googleKeySet: Boolean = false,
    val deeplKeySet: Boolean = false,
    val openAiKeySet: Boolean = false,
)

/** The settings a person can write. The keys are write-only. */
enum class TranslationSetting {
    ORDER,
    TARGET,
    OPENAI_URL,
    OPENAI_MODEL,
    GOOGLE_KEY,
    DEEPL_KEY,
    OPENAI_KEY,
}

/**
 * One string per lyric line, in the lines' own order: null where a line has nothing to translate,
 * was already in the target language, or no provider could do it.
 *
 * @param error The code of the failure when some line is missing because a provider failed.
 */
data class TranslationOutcome(
    val lines: List<String?>,
    val error: String? = null,
)
