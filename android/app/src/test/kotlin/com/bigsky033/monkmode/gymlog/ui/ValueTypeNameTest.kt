package com.bigsky033.monkmode.gymlog.ui

import com.bigsky033.monkmode.gymlog.domain.ValueType
import kotlin.test.Test
import kotlin.test.assertEquals

class ValueTypeNameTest {
    @Test
    fun `every value has its own names`() {
        val names = ValueType.entries.map { it.shortName }
        val spokenNames = ValueType.entries.map { it.spokenName }

        assertEquals(names.distinct(), names)
        assertEquals(spokenNames.distinct(), spokenNames)
    }
}
