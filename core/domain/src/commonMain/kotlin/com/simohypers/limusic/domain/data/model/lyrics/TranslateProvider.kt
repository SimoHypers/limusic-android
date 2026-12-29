package com.simohypers.limusic.domain.data.model.lyrics

/** The online services that can translate lyric lines, in their default order. */
enum class TranslateProvider(
    val id: String,
) {
    GOOGLE("google"),
    DEEPL("deepl"),
    OPENAI("openai"),
    ;

    companion object {
        fun fromId(id: String): TranslateProvider? = entries.firstOrNull { it.id == id }

        /** `"deepl,-google"` as (provider, on) in order; providers it doesn't name follow, switched on. */
        fun parseOrder(setting: String): List<Pair<TranslateProvider, Boolean>> {
            val out = mutableListOf<Pair<TranslateProvider, Boolean>>()
            val tokens = setting.split(',').map { it.trim() } + entries.map { it.id }
            for (token in tokens) {
                val off = token.startsWith("-")
                val provider = fromId(token.removePrefix("-")) ?: continue
                if (out.none { it.first == provider }) out += provider to !off
            }
            return out
        }

        fun serializeOrder(order: List<Pair<TranslateProvider, Boolean>>): String =
            order.joinToString(",") { (provider, on) -> if (on) provider.id else "-${provider.id}" }
    }
}
