package com.bigsky033.monkmode.gymlog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TagsTest {
    private val legPress =
        newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg).addTag(" Leg day ")

    @Test
    fun `a Tag is the same in another spelling`() {
        assertEquals(setOf("Leg day"), legPress.tags)
        listOf("Leg day", "legday", "ＬＥＧ day").forEach {
            assertTrue(legPress.hasTag(it), it)
            assertEquals(legPress, legPress.addTag(it))
            assertEquals(emptySet(), legPress.removeTag(it).tags)
        }
    }

    @Test
    fun `another Tag is added and removed without touching the first one`() {
        val both = legPress.addTag("Machine")

        assertEquals(setOf("Leg day", "Machine"), both.tags)
        assertEquals(legPress, both.removeTag("machine"))
        // Half of a Tag is another Tag
        assertFalse(both.hasTag("Leg"))
    }

    @Test
    fun `lists each Tag once, in alphabetical order`() {
        val tags = listOf("하체", "machine", "바벨", "Barbell", "하 체", "Machine", "바벨")

        assertEquals(listOf("Barbell", "Machine", "바벨", "하 체"), tags.sortedTags())
        assertEquals(tags.sortedTags(), tags.reversed().sortedTags())
    }
}
