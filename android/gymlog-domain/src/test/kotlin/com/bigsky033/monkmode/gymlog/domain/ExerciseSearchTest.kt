package com.bigsky033.monkmode.gymlog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExerciseSearchTest {
    @Test
    fun `finds a name typed with other spaces or in another case`() {
        val catalog = catalogOf("레그프레스", "Leg Press")

        assertEquals(listOf("레그프레스"), catalog.search("레그 프레스").names)
        assertEquals(listOf("Leg Press"), catalog.search("legpress").names)
    }

    @Test
    fun `finds a part of a name`() {
        val catalog = catalogOf("Leg Press", "Leg Curl", "Bench Press")

        assertEquals(listOf("Bench Press", "Leg Press"), catalog.search("press").names)
    }

    @Test
    fun `finds everything without a text`() {
        val catalog = catalogOf("Leg Press", "Plank")

        assertEquals(listOf("Leg Press", "Plank"), catalog.search(" ").names)
    }

    @Test
    fun `sorts alphabetically, without looking at spaces and case, and English before Korean`() {
        val catalog = catalogOf("풀업", "plank", "Leg Press", "레그 프레스", "legcurl", "Pull-up", "레그컬")

        assertEquals(
            listOf("legcurl", "Leg Press", "plank", "Pull-up", "레그컬", "레그 프레스", "풀업"),
            catalog.search("").names
        )
    }

    @Test
    fun `offers the typed name when no Exercise has exactly this name`() {
        val catalog = catalogOf("Leg Press Machine")

        assertEquals("Leg Press", catalog.search(" Leg Press ").newName)
    }

    @Test
    fun `offers no new name when an Exercise has it, also in another spelling`() {
        assertNull(catalogOf("레그프레스").search("레그 프레스").newName)
    }

    @Test
    fun `offers no new name without a text`() {
        assertNull(catalogOf().search("").newName)
        assertNull(catalogOf().search("  ").newName)
    }

    private fun catalogOf(vararg names: String) = names.map {
        newExercise(it, ExerciseType.Reps, WeightUnit.Kg)
    }

    private val ExerciseSearch.names get() = found.map { it.name }
}
