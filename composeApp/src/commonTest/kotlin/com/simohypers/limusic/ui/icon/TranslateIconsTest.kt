package com.simohypers.limusic.ui.icon

import kotlin.test.Test
import kotlin.test.assertTrue

class TranslateIconsTest {
    @Test
    fun everyLogosPathIsReadable() {
        // A path that doesn't parse throws only once its icon is drawn: on the Settings page.
        val icons =
            with(LimusicIcons) {
                listOf(Translate, ServerStack, OpenAi, OpenRouter, Gemini, GoogleTranslate, Visibility, VisibilityOff)
            }
        assertTrue(icons.all { it.root.size > 0 })
    }
}
