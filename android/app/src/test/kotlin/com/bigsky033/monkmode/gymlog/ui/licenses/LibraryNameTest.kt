package com.bigsky033.monkmode.gymlog.ui.licenses

import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryNameTest {
    @Test
    fun `a line can end after each sign in the name of a library`() {
        val possibleLines = "org.example:some-library".withLineBreaks().split("\u200B")

        assertEquals(listOf("org.", "example:", "some-", "library"), possibleLines)
    }
}
