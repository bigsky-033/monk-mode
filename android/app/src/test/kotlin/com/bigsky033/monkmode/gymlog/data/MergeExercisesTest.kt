package com.bigsky033.monkmode.gymlog.data

import androidx.room3.executeSQL
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteException
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.MergeProblem
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.mergeWith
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

class MergeExercisesTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val monday = LocalDate.of(2027, 1, 4)
    private val tuesday = monday.plusDays(1)
    private val merged = Result.success(MergeResult.Merged)

    private val squat = exercise("백 스쿼트", WeightUnit.Kg)
        .copy(aliases = listOf("back squat"), tags = setOf("하체"), fixedNote = "벨트")
    private val duplicate = exercise("바벨 스쿼트", WeightUnit.Lb)
        .copy(aliases = listOf("squat"), tags = setOf("바벨"), fixedNote = "안장 4칸")
    private val deadlift = exercise("데드리프트", WeightUnit.Kg)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `all entries belong to the other one, and nothing else about any Workout changes`() =
        runTest {
            train()
            val before = tables()
            assertEquals(mapOf(squat.id to 2, duplicate.id to 3, deadlift.id to 1), entryCounts())

            assertEquals(merged, catalog.merge(duplicate.id, squat.id))

            assertEquals(mapOf(squat.id to 5, deadlift.id to 1), entryCounts())
            val after = tables()
            listOf("workout", "workout_entry", "workout_set").forEach { table ->
                val rows = before.getValue(table)
                rows.first().keys.forEach { column ->
                    // Otherwise nobody would notice that it is lost
                    assertTrue(rows.any { it[column] !in setOf(null, "", "0") }, "$table.$column")
                }
            }
            listOf("workout", "workout_set", "set_value").forEach {
                assertTrue(before.getValue(it).size > 1, it)
                assertEquals(before[it], after[it])
            }
            val moved = before.getValue("workout_entry").map { row ->
                row.mapValues { (_, value) -> if (value == duplicate.id) squat.id else value }
            }
            assertEquals(moved, after["workout_entry"])
        }

    @Test
    fun `a Workout with both has the other one twice, in the same order`() = runTest {
        train()
        val before = workout(monday)
        assertEquals(
            listOf(duplicate.id, squat.id, deadlift.id, duplicate.id),
            before.entries.map { it.exerciseId }
        )

        catalog.merge(duplicate.id, squat.id)

        val exerciseIds = listOf(squat.id, squat.id, deadlift.id, squat.id)
        assertEquals(exerciseIds, workout(monday).entries.map { it.exerciseId })
        assertEquals(before.entries.map { it.sets }, workout(monday).entries.map { it.sets })
    }

    @Test
    fun `the other one gets the names, the Tags and the note, and keeps its Default Unit`() =
        runTest {
            train()

            catalog.merge(duplicate.id, squat.id)

            val expected = squat.copy(
                aliases = listOf("back squat", "바벨 스쿼트", "squat"),
                tags = setOf("하체", "바벨"),
                fixedNote = "벨트\n안장 4칸"
            )
            assertEquals(setOf(expected, deadlift), exercises())
            listOf("바벨스쿼트", "Squat").forEach {
                assertEquals(
                    Result.success(SaveResult.NameTaken(expected)),
                    catalog.save(exercise(it, WeightUnit.Kg))
                )
            }
        }

    @Test
    fun `the Set Labels of both are on offer for the other one`() = runTest {
        train()
        suspend fun labels() = workouts.observeLabels(squat.id, tuesday.plusDays(1)).first()
        assertEquals(listOf("내로우"), labels())

        catalog.merge(duplicate.id, squat.id)

        assertEquals(listOf("정리", "내로우", "와이드"), labels())
    }

    @Test
    fun `a last change to the removed one is part of the merge`() = runTest {
        train()

        val result = catalog.merge(duplicate.id, squat.id) { it.copy(fixedNote = "62.5kg") }

        assertEquals(merged, result)
        assertEquals("벨트\n62.5kg", exercises().single { it.id == squat.id }.fixedNote)
    }

    @Test
    fun `a hidden Exercise stays hidden, whichever one is merged`() = runTest {
        catalog.save(squat.copy(hidden = true))
        catalog.save(duplicate)
        catalog.save(deadlift.copy(hidden = true))

        assertEquals(merged, catalog.merge(duplicate.id, squat.id))
        assertTrue(exercises().all { it.hidden })

        catalog.edit(squat.id) { it.copy(hidden = false) }
        assertEquals(merged, catalog.merge(deadlift.id, squat.id))
        assertEquals(listOf(false), exercises().map { it.hidden })
    }

    @Test
    fun `can be merged again, and an Exercise without an entry, too`() = runTest {
        train()

        assertEquals(merged, catalog.merge(duplicate.id, squat.id))
        assertEquals(merged, catalog.merge(squat.id, deadlift.id))

        assertEquals(mapOf(deadlift.id to 6), entryCounts())
        val names = listOf("데드리프트", "백 스쿼트", "back squat", "바벨 스쿼트", "squat")
        assertEquals(listOf(names), exercises().map { it.names })

        val unused = exercise("deadlift", WeightUnit.Lb)
        catalog.save(unused)
        assertEquals(merged, catalog.merge(unused.id, deadlift.id))
        assertEquals(mapOf(deadlift.id to 6), entryCounts())
    }

    @Test
    fun `each Part of a Superset keeps its values`() = runTest {
        val curls = superset("프리처 컬 + 해머 컬", listOf("프리처", "해머"), WeightUnit.Kg)
        val other = superset("컬", listOf("Preacher", "Hammer"), WeightUnit.Lb)
        listOf(curls, other).forEach { catalog.save(it) }
        val values = listOf(
            PartValues(900, WeightUnit.Kg, reps = 11),
            PartValues(900, WeightUnit.Kg, reps = 12)
        )
        workouts.edit(monday) {
            Workout(monday, listOf(entry("a", other, WorkoutSet("1", values, performed = true))))
        }

        assertEquals(merged, catalog.merge(other.id, curls.id))

        assertEquals(listOf(curls.mergeWith(other)), exercises().toList())
        assertEquals(curls.parts, exercises().single().parts)
        val entry = workout(monday).entries.single()
        assertEquals(curls.id, entry.exerciseId)
        assertEquals(values, entry.sets.single().values)
    }

    @Test
    fun `Exercises that do not fit are refused, and nothing changes`() = runTest {
        train()
        val shared = superset("컬", listOf("프리처", "해머"), WeightUnit.Kg)
        val separate = shared.copy(id = "2", name = "컬 2", sharedWeight = false)
        val reversed = shared.copy(id = "3", name = "컬 3", parts = shared.parts.reversed())
        val timed = newExercise("월 싯", ExerciseType.Time, WeightUnit.Kg)
        listOf(shared, separate, reversed, timed).forEach { catalog.save(it).getOrThrow() }
        val before = tables()

        listOf(
            Triple(duplicate, timed, MergeProblem.Types),
            Triple(duplicate, shared, MergeProblem.PartCount),
            Triple(shared, squat, MergeProblem.PartCount),
            Triple(separate, shared, MergeProblem.SharedWeight),
            Triple(reversed, shared, MergeProblem.PartOrder)
        ).forEach { (from, into, problem) ->
            val refused = Result.success(MergeResult.DoesNotFit(problem))
            assertEquals(refused, catalog.merge(from.id, into.id))
        }
        assertTrue(catalog.merge(squat.id, squat.id).isFailure)
        assertTrue(catalog.merge("unknown", squat.id).isFailure)
        assertTrue(catalog.merge(squat.id, "unknown").isFailure)

        assertEquals(before, tables())
    }

    @Test
    fun `refused while a Workout with it is not saved, or Undo can bring one back`() = runTest {
        train()
        val onlyOnScreen = Workout(monday.plusDays(2)).add(duplicate)
        val before = tables()

        listOf<(Workout?) -> Unit>(
            { workouts.setUnsaved(it) },
            { workouts.setForUndo(listOfNotNull(it)) }
        ).forEach { tell ->
            tell(onlyOnScreen)
            val refused = Result.success(MergeResult.WorkoutNotSaved)
            assertEquals(refused, catalog.merge(duplicate.id, squat.id))
            assertEquals(before, tables())
            tell(null)
        }

        // The one that stays can be in such a Workout
        workouts.setUnsaved(Workout(monday.plusDays(2)).add(squat))
        assertEquals(merged, catalog.merge(duplicate.id, squat.id))
    }

    @Test
    fun `a merge that fails halfway changes nothing`() = runTest {
        train()
        val lastEntry = workout(tuesday).entries.last().id
        val before = tables()

        listOf(
            // The entries before it have moved already
            "UPDATE ON workout_entry WHEN OLD.id = '$lastEntry'",
            // All entries have moved
            "DELETE ON exercise",
            // The Exercise is gone
            "UPDATE ON exercise",
            // The other one has its own names again, and one of the new ones
            "INSERT ON exercise_name WHEN NEW.name = 'squat'",
            // Only the last Tag is missing
            "INSERT ON exercise_tag WHEN NEW.tag = '바벨'"
        ).forEach { step ->
            execute(
                "CREATE TRIGGER refuse BEFORE $step " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )
            val result = catalog.merge(duplicate.id, squat.id)
            assertTrue(result.exceptionOrNull() is SQLiteException, step)
            assertEquals(before, tables(), step)
            execute("DROP TRIGGER refuse")
        }

        assertEquals(merged, catalog.merge(duplicate.id, squat.id))
    }

    /** Both on two days, with everything that a Workout can have. On Tuesday, it is still in progress. */
    private suspend fun train() {
        listOf(squat, duplicate, deadlift).forEach { catalog.save(it).getOrThrow() }
        val inLb = PartValues(6_500, WeightUnit.Lb, reps = 5)
        val inKg = PartValues(6_250, WeightUnit.Kg, reps = 5)
        val switched = PartValues(900, WeightUnit.Kg, reps = 11, originalWeight = 2_000)
        val empty = PartValues(unit = WeightUnit.Lb)
        val finished = listOf(
            entry(
                "a",
                duplicate,
                set("1", inLb).copy(warmUp = true),
                set("2", inKg).copy(label = "와이드", note = "천천히 내려가기")
            ).copy(note = "벨트 없이"),
            entry("b", squat, set("3", inKg).copy(label = "내로우")),
            entry("c", deadlift, set("4", inKg)),
            entry("d", duplicate, set("5", inLb))
        )
        val inProgress = listOf(
            entry("e", squat, set("6", inKg)),
            entry(
                "f",
                duplicate,
                set("7", inLb).copy(label = "정리"),
                set("8", switched, false),
                set("9", empty, false)
            )
        )
        workouts.edit(monday) {
            Workout(monday, finished, finished = true, note = "출장지 헬스장")
        }.getOrThrow()
        workouts.edit(tuesday) { Workout(tuesday, inProgress) }.getOrThrow()
    }

    private fun exercise(name: String, unit: WeightUnit) =
        newExercise(name, ExerciseType.WeightAndReps, unit)

    /** With a Shared Weight. */
    private fun superset(name: String, partNames: List<String>, unit: WeightUnit) = newSuperset(
        name,
        partNames.map { partOf(ExerciseType.WeightAndReps, unit, it) },
        sharedWeight = true
    )

    private fun entry(id: String, exercise: Exercise, vararg sets: WorkoutSet) =
        WorkoutEntry(id, exercise.id, sets.toList())

    private fun set(id: String, values: PartValues, performed: Boolean = true) =
        WorkoutSet(id, listOf(values), performed)

    private suspend fun workout(date: LocalDate) = checkNotNull(workouts.observe(date).first())

    private suspend fun exercises() = catalog.observeAll().first().toSet()

    private suspend fun entryCounts() = tables().getValue("workout_entry")
        .mapNotNull { it["exercise_id"] }.groupingBy { it }.eachCount()

    /** Everything that is stored. A column that comes later is there, too. */
    private suspend fun tables(): Map<String, List<Map<String, String?>>> {
        val names = rows("SELECT name FROM sqlite_master WHERE type = 'table'")
            .map { it.getValue("name").orEmpty() }
        return names.associateWith { rows("SELECT * FROM $it ORDER BY rowid") }
    }

    private suspend fun rows(sql: String) = database.useReaderConnection { connection ->
        connection.usePrepared(sql) { row ->
            buildList {
                while (row.step()) {
                    add(
                        (0 until row.getColumnCount()).associate {
                            row.getColumnName(it) to if (row.isNull(it)) null else row.getText(it)
                        }
                    )
                }
            }
        }
    }

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }
}
