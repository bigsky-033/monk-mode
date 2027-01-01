package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EncodeTableTest {
    /** What is in the others is never a text of the user. */
    private val typedColumns =
        "routine exercise part label set_note entry_note workout_note tags".split(' ')
    private val squat = Exercise("ex-1", "백 스쿼트", listOf(partOf(ExerciseType.WeightAndReps, Kg)))
    private val jumps = Exercise(
        id = "ex-2",
        name = "박스 점프 + 버피",
        parts = listOf("박스 점프", "버피").map { partOf(ExerciseType.Reps, Kg, it) }
    )

    @Test
    fun `only ticked Sets are in the table, and only they are counted`() {
        val sets = listOf(
            squatSet(reps = 8).copy(warmUp = true),
            // A number that is filled in but not ticked
            squatSet(reps = 7).copy(performed = false),
            squatSet(reps = 5)
        )
        val inProgress = workout(WorkoutEntry("en-1", squat.id, sets))

        val rows = rows(log(inProgress))

        assertEquals(listOf("8", "5"), rows.map { it["reps"] })
        assertEquals(listOf("1", "2"), rows.map { it["set"] })
        assertEquals(listOf("true", "false"), rows.map { it["warm_up"] })
    }

    @Test
    fun `a Superset has one row for each Part, with the same number`() {
        val round = done(PartValues(reps = 10), PartValues(reps = 9))
        val next = done(PartValues(reps = 9), PartValues(reps = 7))

        val rows = rows(log(workout(WorkoutEntry("en-1", jumps.id, listOf(round, next)))))

        assertEquals(List(4) { "박스 점프 + 버피" }, rows.map { it["exercise"] })
        assertEquals(listOf("박스 점프", "버피", "박스 점프", "버피"), rows.map { it["part"] })
        assertEquals(listOf("1", "1", "2", "2"), rows.map { it["set"] })
        assertEquals(listOf("10", "9", "9", "7"), rows.map { it["reps"] })
    }

    @Test
    fun `an empty weight has no unit`() {
        val set = done(PartValues(unit = Kg, reps = 20))

        val row = rows(log(workout(WorkoutEntry("en-1", squat.id, listOf(set))))).single()

        assertEquals("", row["weight"])
        assertEquals("", row["unit"])
        assertEquals("20", row["reps"])
    }

    @Test
    fun `an Original Weight is not in the table`() {
        val set = done(PartValues(4500, Kg, reps = 5, originalWeight = 10000))

        val text = encodeTable(log(workout(WorkoutEntry("en-1", squat.id, listOf(set)))))

        assertFalse("100" in assertNotNull(text))
    }

    @Test
    fun `an entry whose Routine was deleted has none`() {
        val entry = WorkoutEntry("en-1", squat.id, listOf(squatSet(reps = 5)), routineId = null)

        assertEquals("", rows(log(workout(entry))).single()["routine"])
    }

    @Test
    fun `commas, quotes and line breaks stay inside their field`() {
        val notes = listOf("벨트 없이, 천천히", "안장 \"4칸\"", "벨트 없이\n천천히", "벨트 없이\r\n천천히")
        notes.forEach { note ->
            val set = squatSet(reps = 5).copy(note = note)

            val rows = rows(log(workout(WorkoutEntry("en-1", squat.id, listOf(set)))))

            assertEquals(note, rows.single()["set_note"])
            assertEquals("5", rows.single()["reps"])
        }
    }

    @Test
    fun `text that a spreadsheet could run as a formula is harmless in every column`() {
        listOf("=1+1", "+1", "-1", "@SUM(1)", "=1+1,\"2\"\n3").forEach { text ->
            val jumps = Exercise(
                id = "ex-1",
                name = text,
                parts = listOf(text, "버피").map { partOf(ExerciseType.Reps, Kg, it) },
                tags = setOf(text)
            )
            val values = listOf(PartValues(reps = 10), PartValues(reps = 9))
            val set = WorkoutSet("", values, performed = true, label = text, note = text)
            val entry = WorkoutEntry("en-1", jumps.id, listOf(set), text, routineId = "ro-1")
            val log = Backup(
                exercises = listOf(jumps),
                routines = listOf(Routine("ro-1", text)),
                workouts = listOf(SavedWorkout(workout(entry).copy(note = text), Instant.EPOCH))
            )

            val row = rows(log).first()

            val (typed, others) = row.entries.partition { it.key in typedColumns }
            assertEquals(typedColumns.size, typed.size)
            assertTrue(typed.all { it.value == "'$text" }, "$typed")
            assertTrue(others.all { it.value.take(1) !in listOf("=", "+", "-", "@") }, "$others")
        }
    }

    @Test
    fun `such a character inside a text changes nothing`() {
        val set = squatSet(reps = 5).copy(note = "8-12")

        val row = rows(log(workout(WorkoutEntry("en-1", squat.id, listOf(set))))).single()

        assertEquals("8-12", row["set_note"])
    }

    @Test
    fun `without a ticked Set there is no table`() {
        val notDone = squatSet(reps = 5).copy(performed = false)

        assertNull(encodeTable(log()))
        assertNull(encodeTable(log(workout(WorkoutEntry("en-1", squat.id, listOf(notDone))))))
    }

    private fun squatSet(reps: Int) = done(PartValues(6250, Kg, reps = reps))

    private fun done(vararg values: PartValues) = WorkoutSet("", values.toList(), performed = true)

    private fun workout(vararg entries: WorkoutEntry) =
        Workout(LocalDate.of(2030, 5, 14), entries.toList())

    private fun log(vararg workouts: Workout) = Backup(
        exercises = listOf(squat, jumps),
        routines = emptyList(),
        workouts = workouts.map { SavedWorkout(it, Instant.EPOCH) }
    )

    /** Each row by the names of the columns, read as RFC 4180 says. */
    private fun rows(log: Backup): List<Map<String, String>> {
        val lines = readCsv(assertNotNull(encodeTable(log)).removePrefix("\uFEFF"))
        return lines.drop(1).map { lines.first().zip(it).toMap() }
    }
}
