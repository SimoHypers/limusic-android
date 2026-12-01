package com.simohypers.limusic.domain.extension

import kotlin.test.Test
import kotlin.test.assertEquals

class DecodeHtmlEntitiesTest {
    @Test
    fun decodesCharactersAboveFFFF() {
        assertEquals("\uD855\uDE83", decodeHtmlEntities("&#153219;"))
        assertEquals("\uD855\uDE83", decodeHtmlEntities("&#x25683;"))
    }

    @Test
    fun leavesInvalidCodePointsAlone() {
        assertEquals("&#99999999;", decodeHtmlEntities("&#99999999;"))
    }

    @Test
    fun stillDecodesNormalEntities() {
        assertEquals("é & <", decodeHtmlEntities("&#233; &amp; &lt;"))
    }
}