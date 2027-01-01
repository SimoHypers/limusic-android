package com.simohypers.limusic

import org.w3c.dom.Comment
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals

/** Weblate shows translators the comment right above a string, and it is all they know about it. */
class StringNotesTest {
    @Test
    fun everyStringSaysWhereItShows() {
        val files =
            listOf(
                "src/commonMain/composeResources/values/strings.xml",
                "../core/media/media3/src/main/res/values/strings.xml",
            )
        val without =
            files.flatMap { path ->
                val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path)).documentElement
                generateSequence(root.firstChild) { it.nextSibling }
                    .filterIsInstance<Element>()
                    .filter { it.getAttribute("translatable") != "false" && it.nodeBefore() !is Comment }
                    .map { it.getAttribute("name") }
                    .toList()
            }
        assertEquals(emptyList(), without, "Strings without a note for translators above them")
    }

    private fun Node.nodeBefore(): Node? = generateSequence(previousSibling) { it.previousSibling }.firstOrNull { it.nodeType != Node.TEXT_NODE }
}
