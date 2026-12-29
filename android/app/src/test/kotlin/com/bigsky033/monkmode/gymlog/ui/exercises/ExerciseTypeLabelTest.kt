package com.bigsky033.monkmode.gymlog.ui.exercises

import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import kotlin.test.Test
import kotlin.test.assertEquals

class ExerciseTypeLabelTest {
    @Test
    fun `every Exercise Type has its own label`() {
        val labels = ExerciseType.entries.map { it.label }

        assertEquals(labels.distinct(), labels)
    }
}
