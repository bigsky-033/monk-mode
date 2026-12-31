package com.bigsky033.monkmode.gymlog.data

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteException
import com.bigsky033.monkmode.gymlog.domain.DecodedBackup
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
import com.bigsky033.monkmode.gymlog.domain.decodeBackup
import com.bigsky033.monkmode.gymlog.domain.encodeBackup
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.domain.summary
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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

    @Test
    fun `the Workouts and the Routines have only their other entries, in the same order`() =
        runTest {
            train()
            val before = days.map { workout(it) }
            val routinesBefore = routines.observeAll().first()

            catalog.delete(pullover.id, confirmed = use).getOrThrow()

            assertEquals(
                before[0]?.copy(entries = listOf(before[0]!!.entries[1])),
                workout(days[0])
            )
            assertEquals(before[1]?.copy(entries = before[1]!!.entries.drop(1)), workout(days[1]))
            assertNull(workout(days[2]))
            assertEquals(before[3]?.copy(entries = emptyList()), workout(days[3]))
            assertEquals(before[4]?.copy(entries = emptyList()), workout(days[4]))
            assertEquals(
                listOf(true, true, false),
                listOf(0, 3, 4).map {
                    workout(days[it])?.finished
                }
            )
            assertEquals(days.minus(days[2]).sorted(), workouts.observeDates().first())
            val expected = routinesBefore.map { routine ->
                routine.copy(entries = routine.entries.filter { it.exerciseId != pullover.id })
            }
            assertEquals(expected, routines.observeAll().first())
            assertEquals(listOf(1, 0), expected.map { it.entries.size })
        }

    @Test
    fun `its name is free again, and a new Exercise with it starts without a history`() = runTest {
        train()
        assertTrue(workouts.observeHistory(pullover.id).first().isNotEmpty())
        catalog.delete(pullover.id, confirmed = use).getOrThrow()

        val again = newExercise("풀오버 머신", ExerciseType.WeightAndReps, WeightUnit.Lb)
        assertEquals(Result.success(SaveResult.Saved), catalog.save(again))
        listOf(pullover, again).forEach {
            assertEquals(emptyList(), workouts.observeHistory(it.id).first())
            assertEquals(emptyList(), workouts.observeLabels(it.id, monday.plusDays(1)).first())
        }
        val recent = workouts.observeRecentExerciseIds().first()
        assertEquals(listOf(shrug.id, superset.id), recent)
    }

    @Test
    fun `a Workout that could not be saved loses the Exercise, too, and is saved without it`() =
        runTest {
            train()
            val onScreen = workout(days[1])!!.add(pullover).add(shrug)
            workouts.setUnsaved(onScreen)
            val now = use.copy(sets = use.sets + 1)
            assertEquals(now, catalog.observeUse(pullover.id).first())

            catalog.delete(pullover.id, confirmed = now).getOrThrow()

            val others = onScreen.copy(
                entries = onScreen.entries.filter { it.exerciseId != pullover.id }
            )
            assertEquals(others, writes.unsaved.value.onScreen?.workout)
            // The screen has not heard of it yet
            workouts.edit(days[1]) { onScreen }.getOrThrow()
            assertEquals(others, workout(days[1]))
        }

    @Test
    fun `a Routine that could not be saved loses the Exercise, too`() = runTest {
        train()
        val onScreen = routines.observe("2").first()!!.add(shrug)
        routines.setUnsaved(onScreen)

        catalog.delete(pullover.id, confirmed = use).getOrThrow()

        val others = onScreen.copy(entries = onScreen.entries.drop(1))
        assertEquals(others, routines.observeAll().first().last())
        routines.saveUnsaved()
        assertEquals(others, routines.observe("2").first())
        assertNull(routines.findUnsaved("2"))
    }

    @Test
    fun `a Backup has nothing of it, and can be imported again`() = runTest {
        train()
        catalog.delete(pullover.id, confirmed = use).getOrThrow()
        val data = GymLogData(database, writes, TestClock())
        val backup = data.readAll()
        val file = encodeBackup(backup, OffsetDateTime.parse("2027-01-04T18:00:00Z"))
        assertFalse(pullover.id in file)

        val decoded = decodeBackup { file.byteInputStream() } as DecodedBackup.Complete
        data.replaceAll(decoded.backup) { _, _ -> }

        assertEquals(backup.summary(), data.readAll().summary())
        val again = encodeBackup(data.readAll(), OffsetDateTime.parse("2027-01-04T18:00:00Z"))
        assertEquals(file, again)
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
