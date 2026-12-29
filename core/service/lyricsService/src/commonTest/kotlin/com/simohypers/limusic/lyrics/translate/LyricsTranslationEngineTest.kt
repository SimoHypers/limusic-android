package com.simohypers.limusic.lyrics.translate

import com.simohypers.limusic.domain.data.model.lyrics.TranslateProvider
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LyricsTranslationEngineTest {
    private class Fake(
        private val answer: (TranslateProvider, List<String>) -> List<String> = { _, texts -> texts.map { "en:$it" } },
    ) : TranslationBackend,
        TranslationCache {
        val calls = mutableListOf<Pair<TranslateProvider, List<String>>>()
        val stored = mutableMapOf<String, List<String?>>()

        override suspend fun translate(
            provider: TranslateProvider,
            texts: List<String>,
            target: String,
        ): List<String> {
            calls += provider to texts
            return answer(provider, texts)
        }

        override suspend fun get(key: String) = stored[key]

        override suspend fun put(
            key: String,
            lines: List<String?>,
        ) {
            stored[key] = lines
        }
    }

    private val config = TranslationConfig()

    private fun translateLines(
        lines: List<String>,
        fake: Fake,
        config: TranslationConfig = this.config,
        videoId: String = "a",
    ) = runBlocking { LyricsTranslationEngine.translate(videoId, lines, config, fake, fake) }

    @Test
    fun theSavedOrderLeadsAndASwitchedOffProviderStaysOff() {
        assertEquals(TranslateProvider.DEEPL, TranslateProvider.parseOrder("deepl,-google,nope")[0].first)
        assertEquals(false, TranslateProvider.parseOrder("deepl,-google")[1].second)
        assertEquals(3, TranslateProvider.parseOrder("").size, "every provider by default")
        assertEquals("deepl,-google,openai", TranslateProvider.serializeOrder(TranslateProvider.parseOrder("deepl,-google")))
    }

    @Test
    fun eachLineKeepsItsIndexAndRepeatsAreSentOnce() {
        val fake = Fake()
        val out = translateLines(listOf("空", "", "♪", "海", "空"), fake)
        assertEquals(listOf("en:空", null, null, "en:海", "en:空"), out.lines)
        assertEquals(listOf(TranslateProvider.GOOGLE to listOf("空", "海")), fake.calls)
        assertNull(out.error)
    }

    @Test
    fun theSecondPlayComesFromTheCacheAndEachInputHasItsOwnEntry() {
        val fake = Fake()
        translateLines(listOf("空"), fake)
        translateLines(listOf("空"), fake)
        assertEquals(1, fake.calls.size)
        translateLines(listOf("空"), fake, videoId = "b")
        translateLines(listOf("空"), fake, config.copy(target = "fr"))
        translateLines(listOf("山"), fake)
        assertEquals(4, fake.calls.size, "song, target and content each have their own entry")
    }

    @Test
    fun aLineThatOnlyRepeatsItselfShowsNothing() {
        val out = translateLines(listOf("Hello, world"), Fake { _, texts -> texts })
        assertEquals(listOf(null), out.lines)
    }

    @Test
    fun aFailureIsReportedNotCachedAndTheNextProviderIsTried() {
        val failing = Fake { _, _ -> throw TranslationException("rate_limited") }
        val out = translateLines(listOf("空"), failing)
        assertEquals(listOf<String?>(null), out.lines)
        assertEquals("rate_limited", out.error)
        assertTrue(failing.stored.isEmpty(), "a failure is not cached")

        val fallback =
            Fake { provider, texts ->
                if (provider == TranslateProvider.GOOGLE) throw TranslationException("network")
                texts.map { "d:$it" }
            }
        val ok = translateLines(listOf("空"), fallback, config.copy(deeplKey = "k"))
        assertEquals(listOf<String?>("d:空"), ok.lines)
        assertNull(ok.error)
    }

    @Test
    fun aMisalignedAnswerIsRetriedInHalves() {
        val fake =
            Fake { _, texts ->
                if ("x" in texts && texts.size > 1) listOf("joined") else texts.map { "e$it" }
            }
        assertEquals(listOf("ea", "ex", "ec"), translateLines(listOf("a", "x", "c"), fake).lines)
    }

    @Test
    fun requestsAreAsBigAsTheProviderAllows() {
        val many = List(120) { "line $it" }
        val google = Fake()
        translateLines(many, google)
        assertEquals(1, google.calls.size, "a whole song is one request to Google")
        val deepl = Fake()
        translateLines(many, deepl, config.copy(order = "deepl", deeplKey = "k"))
        assertEquals(listOf(50, 50, 20), deepl.calls.map { it.second.size })
    }

    @Test
    fun aProviderWithoutWhatItNeedsIsSkipped() {
        assertEquals(listOf(TranslateProvider.GOOGLE), config.activeProviders())
        assertEquals(
            listOf(TranslateProvider.OPENAI, TranslateProvider.GOOGLE),
            config.copy(order = "openai,google", openAiUrl = "https://x", openAiModel = "m").activeProviders(),
        )
    }

    @Test
    fun googleAnswersAreSplitAtTheNewlinesThatWereSent() {
        val sentences = Json.parseToJsonElement("""[[["One. ","a"],["Two.\n","b"],["Three.","c"]],null,"ja"]""")
        assertEquals(listOf("One. Two.", "Three."), HttpTranslationBackend.splitSentences(sentences, 2))
        assertFailsWith<TranslationException> { HttpTranslationBackend.splitSentences(sentences, 3) }

        val perQuery = Json.parseToJsonElement("""[["one","ja"]," two "]""")
        assertEquals(listOf("one", "two"), HttpTranslationBackend.splitPerQuery(perQuery, 2))
        assertFailsWith<TranslationException> { HttpTranslationBackend.splitPerQuery(perQuery, 3) }
    }

    @Test
    fun aModelsAnswerIsMatchedByNumber() {
        val fenced = "```json\n{\"2\": \"two\", \"1\": \"one\"}\n```"
        assertEquals(listOf("one", "two", ""), HttpTranslationBackend.byNumber(fenced, 3))
        assertFailsWith<TranslationException> { HttpTranslationBackend.byNumber("{\"4\": \"x\"}", 3) }
        assertFailsWith<TranslationException> { HttpTranslationBackend.byNumber("sorry", 1) }
    }

    @Test
    fun deeplWantsItsOwnLanguageCodes() {
        assertEquals("EN-US", HttpTranslationBackend.deeplLang("en"))
        assertEquals("ZH-HANS", HttpTranslationBackend.deeplLang("zh-CN"))
        assertEquals("FR", HttpTranslationBackend.deeplLang("fr"))
    }
}
