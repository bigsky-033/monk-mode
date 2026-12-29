package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import kotlin.test.Test
import kotlin.test.assertEquals

class ConvertWeightTest {
    @Test
    fun `a pound is exactly 0,45359237 kilograms`() {
        assertEquals(0.45359237, convert(1.0, from = Lb, to = Kg))
        assertEquals(1.0, convert(0.45359237, from = Kg, to = Lb))
    }

    @Test
    fun `a weight is not rounded`() {
        assertEquals(45.359237, convert(100.0, from = Lb, to = Kg), absoluteTolerance = 1e-9)
        assertEquals(104.719575, convert(47.5, from = Kg, to = Lb), absoluteTolerance = 1e-6)
    }

    @Test
    fun `a weight stays as it is in its own unit`() {
        WeightUnit.entries.forEach { assertEquals(47.5, convert(47.5, from = it, to = it)) }
    }
}
