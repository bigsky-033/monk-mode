package com.bigsky033.monkmode.gymlog.data

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteException
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class DeleteUsedExerciseTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val routines = RoutineStore(database, writes)

    private val pullover = newExercise("풀오버 머신", ExerciseType.WeightAndReps, WeightUnit.Lb)
        .copy(aliases = listOf("풀오버"), tags = setOf("등", "머신"), fixedNote = "안장 4칸")
    private val shrug = newExercise("덤벨 슈러그", ExerciseType.WeightAndReps, WeightUnit.Kg)
        .copy(tags = setOf("등"))

    /** With a Part of the same name as an Exercise. */
    private val superset = newSuperset(
        "풀오버 + 슈러그",
        listOf("풀오버 머신", "덤벨 슈러그").map {
            partOf(ExerciseType.WeightAndReps, WeightUnit.Kg, it)
        }
    )

    private val monday = LocalDate.of(2027, 1, 4)
    private val days = List(5) { monday.minusDays(it.toLong()) }

    /** On all [days], and in both Routines. */
    private val use = ExerciseUse(workouts = 5, sets = 9, lostWorkouts = 1, routines = 2)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `everything of the Exercise goes, and nothing else changes`() = runTest {
        train()
        val before = database.tables()
        assertEquals(use, catalog.observeUse(pullover.id).first())

        assertEquals(Result.success(true), catalog.delete(pullover.id, confirmed = use))

        // Finished with nothing else and without a note
        val lost = days[2].toString()
        val entries = before.idsOf("workout_entry") { it["exercise_id"] == pullover.id }
        val sets = before.idsOf("workout_set") { it["entry_id"] in entries }
        assertEquals(use.sets, sets.size)
        val expected = before.mapValues { (table, rows) ->
            rows.filterNot { row ->
                when (table) {
                    "exercise" -> row["id"] == pullover.id
                    "workout" -> row["date"] == lost
                    "workout_set" -> row["id"] in sets
                    "set_value" -> row["set_id"] in sets
                    else -> row["exercise_id"] == pullover.id
                }
            }
        }
        val after = database.tables()
        assertEquals(expected, after)
        // Otherwise, nobody would notice that a table is not looked at
        val isOfUser = setOf("exercise", "workout", "routine")
        assertTrue(isOfUser.all { type -> after.any { (table) -> table.startsWith(type) } })
        assertEquals(setOf(shrug, superset), catalog.observeAll().first().toSet())
    }

    @Test
    fun `a deletion that fails in the middle changes nothing`() = runTest {
        train()
        val before = database.tables()
        val lastEntry = workout(days[4])?.entries?.single()

        listOf(
            // The first step
            "DELETE ON workout",
            // The one that is lost is gone, and so are the entries before this one
            "DELETE ON workout_entry WHEN OLD.id = '${lastEntry?.id}'",
            "DELETE ON set_value WHEN OLD.set_id = '${lastEntry?.sets?.single()?.id}'",
            // Nothing is left in the Workouts
            "DELETE ON routine_entry WHEN OLD.id = 'in the second'",
            // Nothing uses the Exercise any more
            "DELETE ON exercise",
            "DELETE ON exercise_tag"
        ).forEach { step ->
            execute(
                "CREATE TRIGGER refuse BEFORE $step " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )
            val result = catalog.delete(pullover.id, confirmed = use)
            assertTrue(result.exceptionOrNull() is SQLiteException, step)
            assertEquals(before, database.tables(), step)
            execute("DROP TRIGGER refuse")
        }

        // It is still there for whatever is saved next
        workouts.edit(days[4]) { it?.add(pullover) }.getOrThrow()
        assertEquals(2, workout(days[4])?.entries?.size)
        val more = use.copy(sets = use.sets + 1)
        assertEquals(Result.success(true), catalog.delete(pullover.id, confirmed = more))
    }

    @Test
    fun `nothing is deleted when it is not exactly what the user has confirmed`() = runTest {
        train()
        val before = database.tables()

        listOf(
            ExerciseUse(),
            use.copy(workouts = 4),
            use.copy(sets = 8),
            use.copy(sets = 10),
            use.copy(lostWorkouts = 0),
            use.copy(routines = 1)
        ).forEach { confirmed ->
            assertEquals(Result.success(false), catalog.delete(pullover.id, confirmed))
            assertEquals(before, database.tables())
        }
    }

    /** The [pullover] is twice in the first one, and alone in the last three. */
    private suspend fun train() {
        listOf(shrug, pullover, superset).forEach { catalog.save(it).getOrThrow() }
        listOf(
            Workout(
                days[0],
                listOf(entry("a", pullover, 3), entry("b", shrug, 3), entry("c", pullover, 1)),
                finished = true,
                note = "출장지 헬스장"
            ),
            Workout(days[1], listOf(entry("d", pullover, 2), entry("e", superset, 2))),
            Workout(days[2], listOf(entry("f", pullover, 1)), finished = true),
            Workout(days[3], listOf(entry("g", pullover, 1)), finished = true, note = "벨트 없이"),
            Workout(days[4], listOf(entry("h", pullover, 1)))
        ).forEach { workout -> workouts.edit(workout.date) { workout }.getOrThrow() }
        listOf(
            Routine(
                "1",
                "데드리프트 데이",
                listOf(
                    RoutineEntry("in the first", pullover.id, 4, "12–15"),
                    RoutineEntry("other", shrug.id, 3, "15", "천천히 내려가기")
                )
            ),
            Routine("2", "맨몸 데이", listOf(RoutineEntry("in the second", pullover.id)))
        ).forEach { routines.add(it).getOrThrow() }
    }

    /** The last Set has everything that a Set can have. */
    private fun entry(id: String, exercise: Exercise, sets: Int): WorkoutEntry {
        val values = exercise.parts.map { PartValues(7_500, it.defaultUnit, reps = 15) }
        val all = List(sets) { WorkoutSet("$id$it", values, performed = true) }
        val last = all.last().copy(warmUp = true, label = "와이드", note = "벨트 없이")
        return WorkoutEntry(id, exercise.id, all.dropLast(1) + last, note = "벤치 낮은 쪽")
    }

    private fun Map<String, List<Map<String, String?>>>.idsOf(
        table: String,
        isIncluded: (Map<String, String?>) -> Boolean
    ) = getValue(table).filter(isIncluded).map { it.getValue("id") }

    private suspend fun workout(date: LocalDate) = workouts.observe(date).first()

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }
}
