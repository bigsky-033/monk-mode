package com.bigsky033.monkmode.gymlog.domain

import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class NameKeyTest {
    private val defaultLocale = Locale.getDefault()

    @AfterTest
    fun restoreDefaultLocale() = Locale.setDefault(defaultLocale)

    @Test
    fun `ignores spaces`() {
        assertEquals(nameKey("레그프레스"), nameKey(" 레그 프레스 "))
        assertEquals(nameKey("legpress"), nameKey("leg\u3000press\u00A0\t"))
    }

    @Test
    fun `ignores upper and lower case`() {
        assertEquals(nameKey("leg press"), nameKey("Leg PRESS"))
    }

    @Test
    fun `ignores upper and lower case on a phone in Turkish`() {
        Locale.setDefault(Locale.forLanguageTag("tr"))

        assertEquals("incline", nameKey("INCLINE"))
    }

    @Test
    fun `treats full-width letters like normal ones`() {
        assertEquals(nameKey("RDL 2"), nameKey("ＲＤＬ　２"))
    }

    @Test
    fun `treats Korean typed as separate letters like whole syllables`() {
        assertEquals(nameKey("풀업"), nameKey("\u1111\u116E\u11AF\u110B\u1165\u11B8"))
    }

    @Test
    fun `keeps different names apart`() {
        assertNotEquals(nameKey("박스 점프"), nameKey("박스 점프 + 버피"))
    }
}
