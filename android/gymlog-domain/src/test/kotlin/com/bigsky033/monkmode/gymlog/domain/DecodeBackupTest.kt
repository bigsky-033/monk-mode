package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import java.io.IOException
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

class DecodeBackupTest {
    /** The stored file has every type of the first release, both units, all marks, notes and a Workout in progress. */
    @Test
    fun `reads everything in the stored file of version 1`() {
        val decoded = decode(sample)

        assertEquals(OffsetDateTime.parse("2030-05-14T19:32:00+09:00"), decoded.madeAt)
        assertEquals(sample, encodeBackup(decoded.backup, decoded.madeAt))
        val (exercises, routines, workouts) = decoded.backup
        assertEquals(7, exercises.size)
        assertEquals(emptyList(), routines)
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
    fun `the largest numbers that the app can have are fine`() {
        val typed = listOf(ValueType.Weight, ValueType.Speed, ValueType.Incline)
            .map { it.parseLargest("9999.99") }
        val minutes = ValueType.Minutes.parseLargest("9999.9")
        val whole = ValueType.Reps.parseLargest("9999")
        assertEquals(whole, ValueType.Seconds.parseLargest("9999"))

        val lifting = exercise("Back squat", ExerciseType.WeightAndReps)
        val elliptical = exercise("Elliptical", ExerciseType.Cardio)
        val wallSit = exercise("Wall sit", ExerciseType.Time)
        val heaviest = entry(lifting, PartValues(typed[0], Kg, whole, originalWeight = null))
        val weight = lifting.columns.first()
        val once = Workout(LocalDate.of(2030, 5, 14), listOf(heaviest))
            .switchUnit(heaviest.id, weight)
        // A Backup has no Original Weight, so the next switch really converts
        val twice = decodeAgain(once, lifting).let { it.switchUnit(it.entries.first().id, weight) }

        listOf(
            once.copy(
                entries = listOf(
                    heaviest,
                    entry(elliptical, PartValues(null, null, null, minutes, typed[1], typed[2])),
                    entry(wallSit, PartValues(seconds = whole))
                )
            ),
            once,
            twice,
            decodeAgain(twice, lifting).let { it.switchUnit(it.entries.first().id, weight) }
        ).forEach { decodeAgain(it, lifting, elliptical, wallSit) }
    }

    /** Fails when the app accepts a larger number one day. Then a Backup must accept it, too. */
    private fun ValueType.parseLargest(text: String): Int {
        val oneMore = (text.toBigDecimal() + text.toBigDecimal().ulp()).toPlainString()
        assertEquals(listOf(true, false), listOf(text, oneMore).map { accepts(it) })
        return parse(text)!!
    }

    private fun decodeAgain(workout: Workout, vararg exercises: Exercise): Workout {
        val saved = SavedWorkout(workout, decode(sample).backup.workouts.first().changedAt)
        val text =
            encodeBackup(
                Backup(exercises.toList(), emptyList(), listOf(saved)),
                decode(sample).madeAt
            )
        return decode(text).backup.workouts.single().workout
    }

    private fun exercise(name: String, type: ExerciseType) = newExercise(name, type, Kg)

    private fun entry(exercise: Exercise, values: PartValues) =
        WorkoutEntry("entry of $exercise", exercise.id, listOf(WorkoutSet("set", listOf(values))))

    @Test
    fun `a file that cannot be read is not called damaged`() {
        assertFailsWith<IOException> { decodeBackup { throw IOException("Gone") } }
    }

    /** Whatever happened to the file, it is read as a whole or refused. It never ends the app. */
    @Test
    fun `a file with random damage is read or refused`() {
        val random = Random(18)
        val bytes = sample.encodeToByteArray()
        repeat(3_000) {
            val damaged = bytes.copyOf()
            repeat(random.nextInt(1, 4)) {
                val place = random.nextInt(bytes.size)
                damaged[place] =
                    if (random.nextBoolean()) random.nextInt().toByte() else bytes.random(random)
            }

            val decoded = decodeBackup { damaged.inputStream() }

            if (decoded is DecodedBackup.Complete) {
                val text = encodeBackup(decoded.backup, decoded.madeAt)
                assertEquals(text, decode(text).let { encodeBackup(it.backup, it.madeAt) })
            }
        }
    }

    private fun decode(text: String) =
        assertIs<DecodedBackup.Complete>(decodeBackup { text.byteInputStream() })
}
