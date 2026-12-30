package com.simohypers.limusic.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SupportedLanguageTest {
    @Test
    fun everyNameHasItsCode() {
        assertEquals(SUPPORTED_LANGUAGE.items.size, SUPPORTED_LANGUAGE.codes.size)
        assertEquals("pt-BR", SUPPORTED_LANGUAGE.getCodeFromLanguage("Português (Brasil)"))
        assertEquals("Português (Portugal)", SUPPORTED_LANGUAGE.getLanguageFromCode("pt-PT"))
    }

    @Test
    fun aTagGetsItsOwnVariantThenItsLanguage() {
        assertEquals("pt-BR", SUPPORTED_LANGUAGE.match("pt-BR"))
        assertEquals("pt-PT", SUPPORTED_LANGUAGE.match("pt-PT"))
        assertEquals("pt-PT", SUPPORTED_LANGUAGE.match("pt"))
        assertEquals("pt-PT", SUPPORTED_LANGUAGE.match("pt-AO"))
        assertEquals("es-ES", SUPPORTED_LANGUAGE.match("es-MX"))
        assertNull(SUPPORTED_LANGUAGE.match("de-DE"))
        assertNull(SUPPORTED_LANGUAGE.match(null))
    }
}
