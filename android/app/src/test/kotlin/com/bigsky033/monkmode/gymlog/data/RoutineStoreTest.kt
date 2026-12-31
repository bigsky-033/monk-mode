package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.moveUp
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.domain.rename
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class RoutineStoreTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val routines = RoutineStore(database, writes)
    private val catalog = CatalogStore(database, writes)

    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
    private val wallSit = newExercise("월 싯", ExerciseType.Time, WeightUnit.Kg)
    private val entries = listOf(
        RoutineEntry("a", wallSit.id, targetSets = 3, targetReps = "45–60"),
        RoutineEntry("b", airSquat.id, targetReps = "20–25", note = "천천히 내려가기"),
        RoutineEntry("c", wallSit.id, targetSets = 1)
    )
    private val bodyweight = Routine("1", "맨몸 데이", entries)
    private val squat = Routine("2", "스쿼트 데이")
    private val bench = Routine("3", "벤치 데이")

    @AfterTest
    fun close() = database.close()

    @Test
    fun `reads back what was saved, in the order it was added`() = runTest {
        save(bodyweight, squat, bench)

        assertEquals(listOf(bodyweight, squat, bench), all())
        assertEquals(bodyweight, routines.observe("1").first())
        assertNull(routines.observe("4").first())
    }

    @Test
    fun `a Routine can be added right below another one`() = runTest {
        save(bodyweight, squat, bench)

        routines.add(newRoutine("맨몸 데이").copy(id = "4"), below = "1").getOrThrow()
        routines.add(newRoutine("벤치 데이").copy(id = "5"), below = "3").getOrThrow()

        assertEquals("14235", order())
    }

    @Test
    fun `moves a Routine by one place, but never past the end`() = runTest {
        save(bodyweight, squat, bench)

        routines.move("3", places = -1).getOrThrow()
        assertEquals("132", order())
        routines.move("3", places = -1).getOrThrow()
        routines.move("3", places = -1).getOrThrow()
        assertEquals("312", order())
        routines.move("1", places = 1).getOrThrow()
        routines.move("1", places = 1).getOrThrow()
        assertEquals("321", order())
        assertEquals(bodyweight, all().last())
    }

    @Test
    fun `after a deletion, a new Routine, a copy and a moved one still get the right place`() =
        runTest {
            save(bodyweight, squat, bench, Routine("4", "데드리프트 데이"))
            listOf("1", "2").forEach { routines.delete(it).getOrThrow() }

            routines.add(newRoutine("맨몸 데이").copy(id = "5")).getOrThrow()
            assertEquals("345", order())
            routines.delete("3").getOrThrow()
            routines.add(newRoutine("맨몸 데이").copy(id = "6"), below = "5").getOrThrow()
            routines.add(newRoutine("데드리프트 데이").copy(id = "7"), below = "4").getOrThrow()
            assertEquals("4756", order())
            routines.delete("4").getOrThrow()
            routines.move("6", places = -1).getOrThrow()
            assertEquals("765", order())
        }

    @Test
    fun `an edit changes only its Routine, which keeps its place`() = runTest {
        save(bodyweight, squat, bench)
        val after = bodyweight.rename("데드리프트 데이").moveUp("b").add(airSquat)

        assertEquals(Result.success(bodyweight), routines.edit("1") { after })

        assertEquals(listOf(after, squat, bench), all())
    }

    @Test
    fun `a Routine that is gone does not come back with an edit`() = runTest {
        save(bodyweight, squat)
        routines.delete("1").getOrThrow()

        assertEquals(Result.success(null), routines.edit("1") { bodyweight })

        assertEquals(listOf(squat), all())
    }

    @Test
    fun `deleting a Routine deletes nothing else`() = runTest {
        save(bodyweight, squat)
        val date = LocalDate.of(2030, 5, 14)
        val workouts = WorkoutStore(database, writes, TestClock())
        val workout = Workout(date).add(airSquat)
        workouts.edit(date) { workout }.getOrThrow()

        routines.delete("1").getOrThrow()

        assertEquals(listOf(squat), all())
        assertEquals(workout, workouts.observe(date).first())
        assertEquals(setOf(airSquat, wallSit), catalog.observeAll().first().toSet())
        // Its entries are gone, too, so nothing uses the Exercise any more
        assertEquals(Result.success(true), catalog.delete(wallSit.id))
    }

    private suspend fun save(vararg all: Routine) {
        listOf(airSquat, wallSit).forEach { catalog.save(it).getOrThrow() }
        all.forEach { routines.add(it).getOrThrow() }
    }

    private suspend fun all() = routines.observeAll().first()

    private suspend fun order() = all().joinToString("") { it.id }
}
