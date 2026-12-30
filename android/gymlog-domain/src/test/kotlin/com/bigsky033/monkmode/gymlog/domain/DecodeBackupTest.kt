package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import java.io.IOException
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

class DecodeBackupTest {
    /** The stored file has every type, both units, all marks, notes and a Workout in progress. */
    @Test
    fun `reads everything in the stored file of version 1`() {
        val decoded = decode(sample)

        assertEquals(OffsetDateTime.parse("2030-05-14T19:32:00+09:00"), decoded.madeAt)
        assertEquals(sample, encodeBackup(decoded.backup, decoded.madeAt))
        val (exercises, workouts) = decoded.backup
        assertEquals(7, exercises.size)
        assertEquals(setOf("하체", "바벨"), exercises[1].tags)
        assertEquals(LocalDate.of(2030, 5, 12), workouts.first().workout.date)
        val squat = workouts.first().workout.entries[1]
        assertEquals(PartValues(6250, Kg, reps = 4), squat.sets[1].values.single())
    }

    @Test
    fun `every entry and every Set gets its own ID`() {
        val entries = decode(sample).backup.workouts.flatMap { it.workout.entries }
        val ids = entries.map { it.id } + entries.flatMap { it.sets }.map { it.id }

        assertEquals(ids.distinct(), ids)
        assertNotEquals("", ids.first())
    }

    @Test
    fun `a field that nobody knows changes nothing`() {
        val deep = "[".repeat(100_000) + "]".repeat(100_000)

        val text = sample.replaceOnce("\"finished\": true", "\"finished\": true, \"mood\": $deep")

        assertEquals(sample, decode(text).let { encodeBackup(it.backup, it.madeAt) })
    }

    @Test
    fun `an empty weight without a unit gets the Default Unit`() {
        val text = sample.replaceOnce("\\{\n *\"unit\": \"lb\"\n *}".toRegex(), "{}")

        val set = decode(text).backup.workouts.last().workout.entries.last().sets.single()
        assertEquals(PartValues(unit = Lb), set.values.single())
    }

    @Test
    fun `a file that cannot be read is not called damaged`() {
        assertFailsWith<IOException> { decodeBackup { throw IOException("Gone") } }
    }

    private fun decode(text: String) =
        assertIs<DecodedBackup.Complete>(decodeBackup { text.byteInputStream() })
}
