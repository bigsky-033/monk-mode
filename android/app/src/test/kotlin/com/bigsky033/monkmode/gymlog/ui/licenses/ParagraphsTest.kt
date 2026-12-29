package com.bigsky033.monkmode.gymlog.ui.licenses

import kotlin.test.Test
import kotlin.test.assertEquals

class ParagraphsTest {
    @Test
    fun `joins the lines of a paragraph`() {
        val text = """
            |   Anyone may use, copy and change the example library, and may pass
            |   it on, also for money.
            |
            |   There is no warranty of any kind.
        """.trimMargin()

        assertEquals(
            listOf(
                "Anyone may use, copy and change the example library, and may pass it on, also for money.",
                "There is no warranty of any kind."
            ),
            paragraphs(text)
        )
    }

    @Test
    fun `keeps short lines apart`() {
        val text = """
            |                Example License
            |             Version 1, January 2027
        """.trimMargin()

        assertEquals(listOf("Example License\nVersion 1, January 2027"), paragraphs(text))
    }

    @Test
    fun `starts a paragraph for each item of a list`() {
        val text = """
            |You may pass on the library when you meet these conditions:
            |  * Whoever receives it from you also receives a copy of this whole
            |    license.
            |  - You say what you changed.
        """.trimMargin()

        assertEquals(
            listOf(
                "You may pass on the library when you meet these conditions:",
                "* Whoever receives it from you also receives a copy of this whole license.",
                "- You say what you changed."
            ),
            paragraphs(text)
        )
    }

    @Test
    fun `leaves out the frame of a notice`() {
        val text = """
            |  ==============================================================
            |  ==  This notice belongs to the example library, which       ==
            |  ==  anyone may use.                                         ==
            |  ==============================================================
            |  Copyright 2027 Example
        """.trimMargin()

        assertEquals(
            listOf(
                "This notice belongs to the example library, which anyone may use.",
                "Copyright 2027 Example"
            ),
            paragraphs(text)
        )
    }

    @Test
    fun `ignores empty lines at both ends`() {
        assertEquals(listOf("Example"), paragraphs("\n\nExample\n \n"))
    }
}
