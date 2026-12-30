package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** The screen tells the store of a Workout that is not saved, for example because the phone has no free space. */
class UnsavedWorkoutInBackupTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock(LocalDateTime.of(2030, 5, 14, 19, 0))
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, clock)
    private val data = GymLogData(database, writes, clock)

    @AfterTest
    fun close() = database.close()

    private val squat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val airSquat = newExercise("Air squat", ExerciseType.Reps, WeightUnit.Kg)
    private val date = LocalDate.of(2030, 5, 14)
    private val saved = Workout(
        date,
        listOf(
            WorkoutEntry(
                "entry",
                squat.id,
                listOf(WorkoutSet("set", listOf(PartValues(6250, WeightUnit.Kg, reps = 5))))
            )
        )
    )

    @Test
    fun `it is in the Backup as it is on screen`() = runTest {
        saveAll()
        val before = Workout(date.minusDays(2), note = "출장지 헬스장")
        val after = Workout(date.plusDays(1), note = "출장지 헬스장")
        listOf(after, before).forEach { workout -> workouts.edit(workout.date) { workout } }
        val savedAt = clock.instant()
        clock.time = clock.time.plusMinutes(5)

        val onScreen = saved.copy(note = "벨트 없이")
        workouts.setUnsaved(onScreen)

        assertEquals(
            listOf(
                SavedWorkout(before, savedAt),
                SavedWorkout(onScreen, clock.instant()),
                SavedWorkout(after, savedAt)
            ),
            data.readAll().workouts
        )
    }

    @Test
    fun `its time is only as exact as that of a saved one`() = runTest {
        saveAll()
        clock.time = clock.time.withNano(250_999_999)
        workouts.setUnsaved(saved.copy(note = "벨트 없이"))

        assertEquals(250_000_000, data.readAll().workouts.single().changedAt.nano)
    }

    @Test
    fun `it is in the Backup when nothing of it was ever saved`() = runTest {
        catalog.save(squat).getOrThrow()

        workouts.setUnsaved(saved)

        assertEquals(listOf(SavedWorkout(saved, clock.instant())), data.readAll().workouts)
    }

    @Test
    fun `a Workout stays in the Backup when it could not be deleted`() = runTest {
        saveAll()
        assertTrue(workouts.edit(date) { error("The disk is full") }.isFailure)

        // The screen shows none, and has nothing to save but that
        workouts.setUnsaved(null)

        assertEquals(listOf(SavedWorkout(saved, clock.instant())), data.readAll().workouts)
    }

    @Test
    fun `it keeps the time of its last change when it is saved after all`() = runTest {
        saveAll()
        val savedAt = clock.instant()
        clock.time = clock.time.plusMinutes(5)

        workouts.setUnsaved(saved)

        assertEquals(listOf(SavedWorkout(saved, savedAt)), data.readAll().workouts)
    }

    @Test
    fun `it has the Exercise that a merge has given it, and not one that is gone`() = runTest {
        val other = newExercise("Squat", ExerciseType.WeightAndReps, WeightUnit.Kg)
        saveAll()
        catalog.save(other).getOrThrow()
        assertEquals(MergeResult.Merged, catalog.merge(squat.id, other.id).getOrThrow())

        workouts.setUnsaved(saved.copy(note = "벨트 없이"))

        val backup = data.readAll()
        assertEquals(listOf(other.id), backup.exercises.map { it.id })
        assertEquals(other.id, backup.workouts.single().workout.entries.single().exerciseId)
    }

    @Test
    fun `it has a unit for a weight that the Exercise has got meanwhile`() = runTest {
        catalog.save(airSquat).getOrThrow()
        catalog.edit(airSquat.id) {
            newExercise(it.name, ExerciseType.WeightAndReps, WeightUnit.Lb).copy(id = it.id)
        }.getOrThrow()

        val set = WorkoutSet("set", listOf(PartValues(weight = 900, reps = 25)))
        workouts.setUnsaved(Workout(date, listOf(WorkoutEntry("entry", airSquat.id, listOf(set)))))

        val entry = data.readAll().workouts.single().workout.entries.single()
        assertEquals(
            PartValues(900, WeightUnit.Lb, reps = 25),
            entry.sets.single().values.single()
        )
    }

    private suspend fun saveAll() {
        catalog.save(squat).getOrThrow()
        workouts.edit(date) { saved }.getOrThrow()
    }
}
