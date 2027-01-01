package com.bigsky033.monkmode.gymlog.data

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

/** A screen can still have an entry of an Exercise that a merge has removed a moment ago. */
class WorkoutAfterMergeTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val monday = LocalDate.of(2027, 1, 4)
    private val tuesday = monday.plusDays(1)
    private val merged = Result.success(MergeResult.Merged)
    private val refused = Result.success(MergeResult.WorkoutNotSaved)

    private val duplicate = newExercise("바벨 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val deadlift = newExercise("데드리프트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val curls = superset("프리처 컬 + 해머 컬", listOf("프리처", "해머"), WeightUnit.Kg)
    private val otherCurls = superset("컬", listOf("Preacher", "Hammer"), WeightUnit.Lb)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `its entry is saved exactly as if it had been there before the merge`() = runTest {
        save(duplicate, squat, otherCurls, curls)
        fun before(date: LocalDate) =
            Workout(date, listOf(entry("$date a", duplicate), entry("$date b", otherCurls)))
        workouts.edit(monday) { before(monday) }.getOrThrow()

        assertEquals(merged, catalog.merge(duplicate.id, squat.id))
        assertEquals(merged, catalog.merge(otherCurls.id, curls.id))
        workouts.edit(tuesday) { before(tuesday) }.getOrThrow()

        listOf(monday, tuesday).forEach { date ->
            val expected = before(date).entries.zip(listOf(squat, curls)) { entry, exercise ->
                entry.copy(exerciseId = exercise.id)
            }
            assertEquals(expected, workout(date)?.entries)
        }
    }

    @Test
    fun `after two merges in a row, all entries go to the last Exercise`() = runTest {
        save(duplicate, squat, deadlift)
        val onScreen = Workout(
            monday,
            listOf(entry("a", duplicate), entry("b", squat), entry("c", deadlift))
        )

        assertEquals(merged, catalog.merge(duplicate.id, squat.id))
        assertEquals(merged, catalog.merge(squat.id, deadlift.id))
        workouts.edit(monday) { onScreen }.getOrThrow()

        val expected = onScreen.entries.map { it.copy(exerciseId = deadlift.id) }
        assertEquals(expected, workout(monday)?.entries)
        // The same Workout again, when its entries are saved already
        workouts.edit(monday) { onScreen.copy(note = "출장지 헬스장") }.getOrThrow()
        assertEquals(onScreen.copy(entries = expected, note = "출장지 헬스장"), workout(monday))
    }

    @Test
    fun `its entry is left out when the other Exercise was deleted later`() = runTest {
        save(duplicate, squat, deadlift)

        assertEquals(merged, catalog.merge(duplicate.id, squat.id))
        catalog.delete(squat.id, confirmed = ExerciseUse()).getOrThrow()
        val others = listOf(entry("b", deadlift))
        workouts.edit(monday) { Workout(monday, listOf(entry("a", duplicate)) + others) }
            .getOrThrow()

        assertEquals(others, workout(monday)?.entries)
    }

    @Test
    fun `until it is saved, the other Exercise counts as used, and a Backup has it`() = runTest {
        save(duplicate, squat, deadlift)
        assertEquals(merged, catalog.merge(duplicate.id, squat.id))
        val onScreen = Workout(monday, listOf(entry("a", duplicate)))
        val expected =
            onScreen.copy(entries = listOf(entry("a", duplicate).copy(exerciseId = squat.id)))

        workouts.setUnsaved(onScreen)
        val backup = GymLogData(database, writes, TestClock()).readAll()
        assertEquals(listOf(expected), backup.workouts.map { it.workout })
        assertEquals(refused, catalog.merge(squat.id, deadlift.id))

        workouts.setUnsaved(null)
        workouts.setForUndo(listOf(onScreen))
        assertEquals(listOf(expected), writes.unsaved.value.forUndo)
        assertEquals(refused, catalog.merge(squat.id, deadlift.id))
    }

    @Test
    fun `nothing is kept of an Undo that fails when its screen has ended`() = runTest {
        save(duplicate, squat)
        assertEquals(merged, catalog.merge(duplicate.id, squat.id))
        refuse("INSERT ON workout")
        val isFree = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { isFree.await() } }

        val before = Workout(monday, listOf(entry("a", duplicate)))
        val screen = launch(start = CoroutineStart.UNDISPATCHED) {
            workouts.bringBack(listOf(before), after = { null })
        }
        screen.cancelAndJoin()
        isFree.complete(Unit)
        writes.run { }

        assertNotNull(writes.failure.value)
        assertEquals(emptyList(), writes.unsaved.value.forUndo)
    }

    @Test
    fun `a merge that did not happen changes no entry`() = runTest {
        val wallSit = newExercise("월 싯", ExerciseType.Time, WeightUnit.Kg)
        save(duplicate, squat, wallSit)
        val onScreen = Workout(monday, listOf(entry("a", duplicate)))

        val doesNotFit = catalog.merge(duplicate.id, wallSit.id).getOrThrow()
        assertTrue(doesNotFit is MergeResult.DoesNotFit)
        refuse("DELETE ON exercise")
        assertTrue(catalog.merge(duplicate.id, squat.id).isFailure)
        workouts.edit(monday) { onScreen }.getOrThrow()

        assertEquals(onScreen, workout(monday))
    }

    @Test
    fun `after an import, no merge from before counts`() = runTest {
        save(duplicate, squat)
        val data = GymLogData(database, writes, TestClock())
        val backup = data.readAll()
        assertEquals(merged, catalog.merge(duplicate.id, squat.id))

        data.replaceAll(backup) { _, _ -> }
        val onScreen = Workout(monday, listOf(entry("a", duplicate), entry("b", squat)))
        WorkoutStore(database, writes, TestClock()).edit(monday) { onScreen }.getOrThrow()

        assertEquals(onScreen, workout(monday))
    }

    private suspend fun save(vararg exercises: Exercise) =
        exercises.forEach { catalog.save(it).getOrThrow() }

    /** With a Shared Weight. */
    private fun superset(name: String, partNames: List<String>, unit: WeightUnit) = newSuperset(
        name,
        partNames.map { partOf(ExerciseType.WeightAndReps, unit, it) },
        sharedWeight = true
    )

    /** With everything that an entry can have. Its second Set is still empty. */
    private fun entry(id: String, exercise: Exercise): WorkoutEntry {
        val done = exercise.parts.mapIndexed { place, part ->
            PartValues(6_500, part.defaultUnit, reps = 5 + place, originalWeight = 2_000)
        }
        val empty = exercise.parts.map { PartValues(unit = it.defaultUnit) }
        return WorkoutEntry(
            id,
            exercise.id,
            listOf(
                WorkoutSet("$id 1", done, performed = true, warmUp = true, "와이드", "천천히 내려가기"),
                WorkoutSet("$id 2", empty)
            ),
            note = "벨트 없이",
            targetSets = 4,
            targetReps = "8–12"
        )
    }

    private suspend fun workout(date: LocalDate) = workouts.observe(date).first()

    private suspend fun refuse(write: String) = database.useWriterConnection {
        it.executeSQL(
            "CREATE TRIGGER refuse BEFORE $write " +
                "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
        )
    }
}
