package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.domain.rename
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

/** As with a Workout, the Backup may be the only place that can still have it. */
class UnsavedRoutineInBackupTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val routines = RoutineStore(database, writes)
    private val data = GymLogData(database, writes, TestClock())

    private val airSquat = newExercise("Air squat", ExerciseType.Reps, WeightUnit.Kg)
    private val bench = newRoutine("Bench day")
    private val squat = newRoutine("Squat day").add(airSquat)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `it is in the Backup as the user has left it, in its place`() = runTest {
        saveAll()
        val changed = squat.rename("Bodyweight day").add(airSquat)

        routines.setUnsaved(changed)

        assertEquals(listOf(changed, bench), data.readAll().routines)
        // Also after an import that has replaced it
        var before = data.readAll()
        data.replaceAll(before.copy(routines = listOf(bench))) { now, _ -> before = now }
        assertEquals(listOf(changed, bench), before.routines)
        assertEquals(listOf(bench), data.readAll().routines)
    }

    @Test
    fun `one that was deleted is not in the Backup`() = runTest {
        saveAll()
        routines.setUnsaved(squat.add(airSquat))
        routines.delete(squat.id).getOrThrow()
        // The screen may tell of it a moment later
        routines.setUnsaved(squat.add(airSquat))

        assertEquals(listOf(bench), data.readAll().routines)
    }

    @Test
    fun `it has the Exercise that a merge has given it`() = runTest {
        saveAll()
        val other = newExercise("맨몸 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
        catalog.save(other).getOrThrow()
        assertEquals(MergeResult.Merged, catalog.merge(airSquat.id, other.id).getOrThrow())

        routines.setUnsaved(squat.rename("Bodyweight day"))

        val routine = data.readAll().routines.first()
        assertEquals("Bodyweight day", routine.name)
        assertEquals(other.id, routine.entries.single().exerciseId)
    }

    private suspend fun saveAll() {
        catalog.save(airSquat).getOrThrow()
        listOf(squat, bench).forEach { routines.add(it).getOrThrow() }
    }
}
