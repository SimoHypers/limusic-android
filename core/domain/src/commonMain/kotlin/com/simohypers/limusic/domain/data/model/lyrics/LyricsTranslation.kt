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
    OTHER("other", "Other", ""),
    ;

    companion object {
        fun fromId(id: String?): TranslateService = entries.firstOrNull { it.id == id } ?: GOOGLE
    }
}

data class TranslationSettings(
    /** Off until the listener switches it on: the lines leave the phone. */
    val on: Boolean = false,
    /** Translations are shown, else they are hidden and nothing is sent. The player's button. */
    val shown: Boolean = true,
    /** A translation lights up along with the words being sung. */
    val lit: Boolean = true,
    /** The language lyrics are translated into, a BCP 47 tag: [picked], else the app's own. */
    val target: String = "en-US",
    val picked: String? = null,
    val service: TranslateService = TranslateService.GOOGLE,
    /** [service]'s address and model. */
    val url: String = "",
    val model: String = "",
    /** The services with a key. The keys themselves stay out of here. */
    val withKey: Set<TranslateService> = emptySet(),
) {
    /** Who the lines are sent to: a service of the listener's own goes by its host. */
    val sentTo: String
        get() = if (service == TranslateService.OTHER) url.substringAfter("://").substringBefore('/').ifEmpty { service.displayName } else service.displayName
}

/** What the listener set for one AI service. */
class AiAccess(
    val url: String = "",
    val model: String = "",
    val key: String = "",
) {
    /** At another address. A key never goes to a server it was not typed for, so another server drops it. */
    fun at(url: String): AiAccess = AiAccess(url, model, if (this.url.isBlank() || serverOf(this.url) == serverOf(url)) key else "")

    private fun serverOf(url: String) = url.trim().split('/').take(3)
}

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
