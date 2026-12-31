package com.simohypers.limusic.lyrics.translate

import com.simohypers.limusic.domain.data.model.lyrics.AiAccess
import com.simohypers.limusic.domain.data.model.lyrics.TranslateService
import com.simohypers.limusic.domain.data.model.lyrics.TranslationError
import com.simohypers.limusic.domain.data.model.lyrics.TranslationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LyricsTranslatorTest {
    private val google = Translator(TranslateService.GOOGLE)

    @Test
    fun eachLineGetsItsOwnTranslationAndAChorusIsSentOnce() =
        runBlocking {
            var sent = emptyList<String>()
            val out =
                LyricsTranslator.translate(listOf("空", "", "♪", " 海", "Hello!", "空"), "en-US", google, false) { texts ->
                    sent = texts
                    listOf("sky", "", "hello")
                }
            assertEquals(listOf("空", "海", "Hello!"), sent)
            // Skipped by the service, and already in the language: nothing to show under either.
            assertEquals(listOf("sky", null, null, null, null, "sky"), out)
        }

    @Test
    fun aTranslationIsKeptByItsWordsLanguageAndTranslator() {
        val key = LyricsTranslator.key(listOf("空"), "en-US", google)
        assertEquals(key, LyricsTranslator.key(listOf(" 空"), "en-US", google.copy(key = "k")))
        assertNotEquals(key, LyricsTranslator.key(listOf("海"), "en-US", google))
        // It is kept line by line, so where a line comes back matters.
        assertNotEquals(LyricsTranslator.key(listOf("空", "海", "空"), "en-US", google), LyricsTranslator.key(listOf("空", "空", "海"), "en-US", google))
        assertNotEquals(key, LyricsTranslator.key(listOf("空"), "fr-FR", google))
        assertNotEquals(key, LyricsTranslator.key(listOf("空"), "en-US", Translator(TranslateService.OPENAI, "https://x", "m")))
    }

    @Test
    fun googlesPiecesLandOnTheirLines() {
        // Line one in two pieces, two and three in one, the last with a break Google lost.
        val pieces = """[[["The lamp. ","a. "],["It hums\n","b\n"],["cat\ndog\n","c\nd\n"],["end","e"],[null,null,"reading"]]]"""
        assertEquals(listOf("The lamp. It hums", "cat", "dog", "end"), LyricsTranslator.googleLines(Json.parseToJsonElement(pieces), 4))
        val lost = """[[["one two","a\nb\n"],["three","c"]]]"""
        assertEquals(listOf("one two", "", "three"), LyricsTranslator.googleLines(Json.parseToJsonElement(lost), 3))
        assertNull(LyricsTranslator.googleLines(Json.parseToJsonElement("[[]]"), 2))
        assertNull(LyricsTranslator.googleLines(Json.parseToJsonElement("""{"error":1}"""), 2))
    }

    @Test
    fun anAisAnswerGoesByItsNumbers() {
        assertEquals(listOf("la lampe | verte", "", "le chat"), LyricsTranslator.aiLines("Sure:\n1| la lampe | verte\n3| le chat\n9| rien\n", 3))
        assertNull(LyricsTranslator.aiLines("1| la lampe", 3), "most of the song is missing")
        assertNull(LyricsTranslator.aiLines("I can't help with that", 1))
    }

    @Test
    fun longSongsGoInPartsAndLoseNoLine() {
        assertEquals(listOf(4, 4, 2), LyricsTranslator.parts(List(10) { "x".repeat(1000) }).map { it.size })
        assertTrue(LyricsTranslator.parts(emptyList()).isEmpty())
    }

    @Test
    fun plainEnglishIsNotSentForAReaderOfEnglish() {
        val en = "the green lamp is singing in my kitchen and you count the clocks with me"
        assertFalse(LyricsTranslator.worthTranslating(listOf(en), "en-US"))
        assertTrue(LyricsTranslator.worthTranslating(listOf(en), "fr-FR"))
        assertTrue(LyricsTranslator.worthTranslating(listOf(en, "緑のランプ"), "en-US"), "a line in Japanese still needs one")
        assertTrue(LyricsTranslator.worthTranslating(listOf("the lamp"), "en-US"), "too little to tell")
        val nl = "de lamp is groen en we tellen in de nacht of in de dag op een boot"
        assertTrue(LyricsTranslator.worthTranslating(listOf(nl), "en-US"), "words it shares with English are no sign of it")
        assertFalse(LyricsTranslator.worthTranslating(listOf("♪", ""), "fr-FR"))
    }

    @Test
    fun aServicesModelsComeNewestFirstWithoutTheOnesThatWriteNoText() {
        val json =
            """{"data":[{"id":"old-chat","created":1},{"id":"text-embedding-3","created":9},{"id":"new-chat","created":5},""" +
                """{"id":"models/gemini-x"},{"object":"model"}]}"""
        assertEquals(listOf("new-chat", "old-chat", "gemini-x"), LyricsTranslator.modelNames(Json.parseToJsonElement(json)))
        assertNull(LyricsTranslator.modelNames(Json.parseToJsonElement("""{"error":"no"}""")))
    }

    @Test
    fun aKeyStaysWithTheServerItWasTypedFor() {
        val ai = AiAccess("https://a.example/v1", "m", "k")
        assertEquals("k", ai.at("https://a.example/v2").key)
        assertEquals("", ai.at("https://b.example/v1").key)
        assertEquals("k", AiAccess(key = "k").at("https://b.example/v1").key, "typed before the address")
    }

    @Test
    fun googleTakesItsOwnLanguageCodes() {
        assertEquals(listOf("pt", "zh-TW", "no", "hi"), listOf("pt-BR", "zh-TW", "nb", "hi").map(LyricsTranslator::googleLanguage))
    }

    @Test
    fun aGoogleClientThatRefusesHandsOverToTheNext() =
        runBlocking {
            val asked = mutableListOf<String>()
            suspend fun ask(vararg refuses: Pair<String, TranslationError>): Result<String> {
                asked.clear()
                return runCatching {
                    LyricsTranslator.eachGoogle { (_, client) ->
                        asked += client
                        refuses.toMap()[client]?.let { throw TranslationException(it) } ?: client
                    }
                }
            }
            assertEquals("dict-chrome-ex", ask("gtx" to TranslationError.LIMITED).getOrThrow())
            assertEquals(listOf("gtx", "dict-chrome-ex"), asked)
            ask()
            assertEquals(listOf("dict-chrome-ex"), asked, "the one that answered goes first")
            val all = ask("gtx" to TranslationError.REFUSED, "at" to TranslationError.KEY, "dict-chrome-ex" to TranslationError.REFUSED)
            assertEquals(TranslationError.LIMITED, (all.exceptionOrNull() as TranslationException).error)
            assertEquals(3, asked.size)
            assertEquals("gtx", ask("dict-chrome-ex" to TranslationError.OFFLINE, "at" to TranslationError.LIMITED).getOrThrow())
            val offline = ask("gtx" to TranslationError.OFFLINE, "at" to TranslationError.OFFLINE, "dict-chrome-ex" to TranslationError.OFFLINE)
            assertEquals(TranslationError.OFFLINE, (offline.exceptionOrNull() as TranslationException).error)
            assertEquals(listOf("gtx", "dict-chrome-ex"), asked, "one try an address")
        }
}
