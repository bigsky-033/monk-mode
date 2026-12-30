package com.bigsky033.monkmode.gymlog.ui.calendar

import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class ForgottenTextTest {
    private val nothingTicked = Workout(LocalDate.of(2027, 1, 4))
    private val ticked = WorkoutSet("1", emptyList(), performed = true).let {
        nothingTicked.copy(entries = listOf(WorkoutEntry("a", "b", listOf(it))))
    }

    @Test
    fun `says whether one or several were finished or deleted`() {
        assertEquals(R.string.forgotten_finished, forgottenText(listOf(ticked)))
        assertEquals(R.string.forgotten_finished_several, forgottenText(listOf(ticked, ticked)))
        assertEquals(R.string.forgotten_deleted, forgottenText(listOf(nothingTicked)))
        assertEquals(
            R.string.forgotten_deleted_several,
            forgottenText(listOf(nothingTicked, nothingTicked))
        )
        assertEquals(
            R.string.forgotten_finished_and_deleted,
            forgottenText(listOf(nothingTicked, ticked))
        )
    }
}
