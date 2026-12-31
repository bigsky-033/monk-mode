package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.performedSets
import com.bigsky033.monkmode.gymlog.domain.tick
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest

/** Sets with the numbers of last time, but without a tick, are not training done. */
class FilledInSetsTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock()
    private val workouts = WorkoutStore(database, writes, clock)
    private val data = GymLogData(database, writes, clock)

    private val shrug = newExercise("덤벨 슈러그", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val monday = LocalDate.of(2027, 1, 4)
    private val lastTime = Workout(
        monday.minusDays(7),
        listOf(
            WorkoutEntry(
                "a",
                shrug.id,
                List(3) {
                    WorkoutSet("$it", listOf(PartValues(2_200, WeightUnit.Kg, 15)), true)
                }
            )
        ),
        finished = true
    )
    private val filledIn = Workout(monday).add(shrug, lastTime.entries)
    private val set = filledIn.entries.single().sets.first()

    @BeforeTest
    fun train() = runBlocking {
        CatalogStore(database, writes).save(shrug).getOrThrow()
        clock.time = monday.atTime(18, 0)
        listOf(lastTime, filledIn).forEach { workout ->
            workouts.edit(workout.date) { workout }.getOrThrow()
        }
    }

    @AfterTest
    fun close() = database.close()

    @Test
    fun `the history and the next last time do not have them`() = runTest {
        assertEquals(3, filledIn.entries.single().sets.size)
        assertEquals(lastTime.performedSets, history())
        assertEquals(lastTime.entries, candidates())

        workouts.edit(monday) { it?.tick(set.id, shrug) }.getOrThrow()

        assertEquals(listOf(set.copy(performed = true)) + lastTime.performedSets, history())
        assertEquals(listOf(set.copy(performed = true)), candidates().single().sets)
    }

    @Test
    fun `a Forgotten Workout with nothing else is deleted`() = runTest {
        clock.time = clock.time.plusDays(1)

        assertEquals(listOf(filledIn), workouts.finishForgotten(onScreen = null).getOrThrow())

        assertNull(workouts.observe(monday).first())
    }

    @Test
    fun `a Forgotten Workout only keeps the ticked ones`() = runTest {
        workouts.edit(monday) { it?.tick(set.id, shrug) }.getOrThrow()
        clock.time = clock.time.plusDays(1)

        workouts.finishForgotten(onScreen = null).getOrThrow()

        val finished = workouts.observe(monday).first()
        assertEquals(listOf(set.copy(performed = true)), finished?.entries?.single()?.sets)
    }

    @Test
    fun `a Backup brings them back without a tick`() = runTest {
        val backup = data.readAll()
        workouts.edit(monday) { null }.getOrThrow()

        data.replaceAll(backup) { _, _ -> }

        assertEquals(filledIn, workouts.observe(monday).first())
        assertEquals(lastTime.performedSets, history())
    }

    private suspend fun history() = workouts.observeHistory(shrug.id).first().map { it.set }

    private suspend fun candidates() =
        workouts.fillInCandidates(setOf(shrug.id), before = monday.plusDays(1))
}
