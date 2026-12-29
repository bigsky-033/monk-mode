package com.bigsky033.monkmode.gymlog.ui

import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import kotlin.test.Test
import kotlin.test.assertEquals

class WeightUnitNameTest {
    @Test
    fun `every unit has its own name`() {
        val names = WeightUnit.entries.map { it.spokenName }

        assertEquals(names.distinct(), names)
    }
}
