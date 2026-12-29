package com.simohypers.limusic.domain.data.model.lyrics

/**
 * Who translates lyrics: Google's free translator, or a service that speaks OpenAI's chat API, with
 * the listener's own key. [url] is where its API is; empty for [OTHER], whose address is typed in.
 */
enum class TranslateService(
    val id: String,
    val displayName: String,
    val url: String,
) {
    GOOGLE("google", "Google Translate", ""),
    OPENAI("openai", "OpenAI", "https://api.openai.com/v1"),
    GEMINI("gemini", "Gemini", "https://generativelanguage.googleapis.com/v1beta/openai"),
    OPENROUTER("openrouter", "OpenRouter", "https://openrouter.ai/api/v1"),
    OTHER("other", "OpenAI-compatible", ""),
    ;

    companion object {
        fun fromId(id: String?): TranslateService = entries.firstOrNull { it.id == id } ?: GOOGLE
    }
}

data class TranslationSettings(
    /** Null until the listener has answered once: nothing is sent before that. */
    val on: Boolean? = null,
    /** The language lyrics are translated into, a BCP 47 tag. The app's own unless picked. */
    val target: String = "en-US",
    val service: TranslateService = TranslateService.GOOGLE,
    val url: String = "",
    val model: String = "",
    /** The key itself stays behind the repository. */
    val keySaved: Boolean = false,
)

/** Why a song has no translation. */
enum class TranslationError {
    OFFLINE,

    /** Asked too often, or the key has no credit left. */
    LIMITED,

    /** The key was refused. */
    KEY,

    /** No address or model yet, or the service knows no such one. */
    SETUP,

    /** Any other answer that is no translation. */
    REFUSED,
}

class TranslationException(
    val error: TranslationError,
) : Exception(error.name)
