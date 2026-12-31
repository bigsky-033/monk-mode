package com.bigsky033.monkmode.gymlog.data

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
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
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

        // The screen tells of a change that it has made meanwhile
        routines.setUnsaved(bodyweight)
        assertEquals(Result.success(null), routines.edit("1") { bodyweight })

        assertEquals(listOf(squat), all())
        assertNull(routines.findUnsaved("1"))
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

    @Test
    fun `what is not saved is known until the very same is saved`() = runTest {
        save(squat)
        val first = squat.add(airSquat)
        val second = first.add(wallSit)
        val firstAgain = first.copy()
        val mayWrite = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { mayWrite.await() } }

        val edits = listOf(first, second, firstAgain).map {
            routines.setUnsaved(it)
            async(start = CoroutineStart.UNDISPATCHED) { routines.edit("2") { _ -> it } }
        }
        val waiting = async(start = CoroutineStart.UNDISPATCHED) {
            writes.read { routines.findUnsaved("2") }
        }
        assertSame(firstAgain, routines.findUnsaved("2"))
        mayWrite.complete(Unit)
        edits.first().await()
        assertTrue(routines.findUnsaved("2").let { it == null || it === firstAgain })

        assertNull(waiting.await())
        assertEquals(listOf(first), all())
    }

    @Test
    fun `what could not be saved stays known, also when something else is saved`() = runTest {
        save(bodyweight, squat)
        val unsaved = squat.add(airSquat)
        routines.setUnsaved(unsaved)
        execute(
            "CREATE TEMP TRIGGER refuse BEFORE INSERT ON routine_entry " +
                "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
        )

        assertTrue(routines.edit("2") { unsaved }.isFailure)
        assertTrue(routines.move("2", places = -1).isSuccess)
        assertTrue(routines.edit("2") { it }.isSuccess)

        assertSame(unsaved, routines.findUnsaved("2"))
        assertEquals(squat, routines.observe("2").first())
        // The list has it as the user has left it
        assertEquals(listOf(unsaved, bodyweight), all())

        execute("DROP TRIGGER refuse")
        routines.saveUnsaved()
        assertEquals(unsaved, routines.observe("2").first())
        assertNull(routines.findUnsaved("2"))
        assertEquals(listOf(unsaved, bodyweight), all())
    }

    @Test
    fun `saving again does not bring back what the user has changed meanwhile`() = runTest {
        save(bodyweight, squat)
        listOf(bodyweight, squat).forEach { routines.setUnsaved(it.add(wallSit)) }
        val mayWrite = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { mayWrite.await() } }

        val again = async(start = CoroutineStart.UNDISPATCHED) { routines.saveUnsaved() }
        val newer = squat.add(airSquat)
        routines.setUnsaved(newer)
        val edit = async(start = CoroutineStart.UNDISPATCHED) { routines.edit("2") { newer } }
        mayWrite.complete(Unit)
        again.await()
        edit.await().getOrThrow()

        assertEquals(newer, routines.observe("2").first())
        assertNull(routines.findUnsaved("2"))
    }

    @Test
    fun `what could not be saved is forgotten together with its Routine`() = runTest {
        save(squat)
        routines.setUnsaved(squat.add(airSquat))

        routines.delete("2").getOrThrow()

        assertNull(routines.findUnsaved("2"))
        assertEquals(Result.success(true), catalog.delete(airSquat.id))
    }

    /** Such as a letter that was typed before the screen knew of the merge. */
    @Test
    fun `an entry keeps the Exercise that a merge has given it`() = runTest {
        save(bodyweight)
        val squats = newExercise("맨몸 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
        catalog.save(squats).getOrThrow()
        assertEquals(MergeResult.Merged, catalog.merge(airSquat.id, squats.id).getOrThrow())

        routines.edit("1") { bodyweight.rename("데드리프트 데이") }.getOrThrow()

        val saved = all().single()
        assertEquals("데드리프트 데이", saved.name)
        assertEquals(
            listOf(wallSit.id, squats.id, wallSit.id),
            saved.entries.map { it.exerciseId }
        )
    }

    private suspend fun save(vararg all: Routine) {
        listOf(airSquat, wallSit).forEach { catalog.save(it).getOrThrow() }
        all.forEach { routines.add(it).getOrThrow() }
    }

    private suspend fun all() = routines.observeAll().first()

    private suspend fun order() = all().joinToString("") { it.id }

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }
}
