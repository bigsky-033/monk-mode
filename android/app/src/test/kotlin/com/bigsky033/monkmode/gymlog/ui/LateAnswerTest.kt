package com.bigsky033.monkmode.gymlog.ui

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfEntry
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.ui.calendar.ShownWorkout
import com.bigsky033.monkmode.gymlog.ui.routines.ShownRoutine
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * The screen hears an answer of the database only after a newer one, for a Workout and for a Routine. runBlocking has only
 * one thread, like the main one of the app.
 */
class LateAnswerTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val routines = RoutineStore(database, writes)
    private val catalog = CatalogStore(database, writes)

    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val legExtension =
        newExercise("레그 익스텐션", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val workout = Workout(LocalDate.of(2027, 1, 4)).add(squat)
    private val routine = newRoutine("데드리프트 데이").add(squat)

    @AfterTest
    fun close() = database.close()

    /** What is the same about a Workout and a Routine on screen. */
    private class Page<T : Any>(
        val shown: Shown<T>,
        val content: StateFlow<T?>,
        /** What the database does when it saves a change. */
        val write: String,
        val changeNote: (T, String) -> T,
        val noteAndExercise: (T?) -> Pair<String, String>?
    )

    private fun workoutPage(scope: CoroutineScope): Page<Workout> {
        val shown = ShownWorkout(workout.date, workouts, scope)
        val entryId = workout.entries.single().id
        return Page(
            shown,
            shown.workout,
            write = "INSERT ON workout",
            changeNote = { it, note -> it.changeNoteOfEntry(entryId, note) },
            noteAndExercise = { it?.entries?.single()?.run { note to exerciseId } }
        )
    }

    private fun routinePage(scope: CoroutineScope): Page<Routine> {
        val shown = ShownRoutine(routine.id, routines, scope)
        val entryId = routine.entries.single().id
        return Page(
            shown,
            shown.routine,
            write = "UPDATE ON routine",
            changeNote = { it, note -> it.changeNoteOfEntry(entryId, note) },
            noteAndExercise = { it?.entries?.single()?.run { note to exerciseId } }
        )
    }

    @Test
    fun `after a second try, no older value comes back to a Workout`() = secondTry(::workoutPage)

    @Test
    fun `after a second try, no older value comes back to a Routine`() = secondTry(::routinePage)

    /**
     * A change is refused while a load() waits behind it. The second try is saved. The screen hears of that first, and right
     * after it what load() has read before.
     */
    private fun <T : Any> secondTry(open: (CoroutineScope) -> Page<T>) = onPage(open) { page ->
        val loading = BusyScreen()
        val saving = BusyScreen()
        refuse(page)
        val mayStart = holdQueue()
        page.shown.change { page.changeNote(it, "천천히 내려가기") }
        loading.scope.launch(start = CoroutineStart.UNDISPATCHED) { page.shown.load() }
        mayStart.complete(Unit)
        writes.failure.first { it != null }
        writes.run { }
        execute("DROP TRIGGER refuse")
        val mayTryAgain = holdQueue()
        saving.scope.launch(start = CoroutineStart.UNDISPATCHED) { page.shown.save() }
        mayTryAgain.complete(Unit)

        saving.takeUpNext()
        loading.catchUp()
        assertEquals("천천히 내려가기" to squat.id, page.noteAndExercise(page.content.value))

        saving.catchUp()
        assertEquals("천천히 내려가기" to squat.id, page.noteAndExercise(page.content.value))
    }

    @Test
    fun `a Workout does not show again how it was before a merge`() = twoLoads(::workoutPage)

    @Test
    fun `a Routine does not show again how it was before a merge`() = twoLoads(::routinePage)

    /** A merge comes between two load(). The first one has its answer last. */
    private fun <T : Any> twoLoads(open: (CoroutineScope) -> Page<T>) = onPage(open) { page ->
        val screen = BusyScreen()
        val mayStart = holdQueue()
        screen.scope.launch(start = CoroutineStart.UNDISPATCHED) { page.shown.load() }
        mayStart.complete(Unit)
        catalog.merge(from = squat.id, into = legExtension.id).getOrThrow()

        page.shown.load()
        assertEquals("" to legExtension.id, page.noteAndExercise(page.content.value))
        screen.catchUp()

        assertEquals("" to legExtension.id, page.noteAndExercise(page.content.value))
    }

    @Test
    fun `a Workout shows a merge, also when nobody waits for its save`() = endedSave(::workoutPage)

    @Test
    fun `a Routine shows a merge, also when nobody waits for its save`() = endedSave(::routinePage)

    /**
     * As long as a change cannot be saved, the screen does not show a merge. The change is saved on the way to another date,
     * but then the user turns back.
     */
    private fun <T : Any> endedSave(open: (CoroutineScope) -> Page<T>) = onPage(open) { page ->
        catalog.merge(from = squat.id, into = legExtension.id).getOrThrow()
        refuse(page)
        page.shown.change { page.changeNote(it, "천천히 내려가기") }
        writes.failure.first { it != null }
        page.shown.load()
        execute("DROP TRIGGER refuse")

        val screen = BusyScreen()
        val maySave = holdQueue()
        screen.scope.launch(start = CoroutineStart.UNDISPATCHED) { page.shown.save() }
        val mayRead = holdQueue()
        maySave.complete(Unit)
        // It hears that the change is saved, and wants to read what is there now
        screen.takeUpNext()
        screen.scope.cancel()
        mayRead.complete(Unit)

        page.content.first { page.noteAndExercise(it) == "천천히 내려가기" to legExtension.id }
    }

    private suspend fun refuse(page: Page<*>) = execute(
        "CREATE TRIGGER refuse BEFORE ${page.write} " +
            "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
    )

    private fun <T : Any> onPage(
        open: (CoroutineScope) -> Page<T>,
        test: suspend CoroutineScope.(Page<T>) -> Unit
    ) = runBlocking {
        listOf(squat, legExtension).forEach { catalog.save(it).getOrThrow() }
        workouts.edit(workout.date) { workout }.getOrThrow()
        routines.add(routine).getOrThrow()
        withTimeout(WAIT_LIMIT) { test(open(this@runBlocking).apply { shown.load() }) }
    }

    /** Nothing is read or written until this is completed. So no answer can be there before the screen waits for it. */
    private fun CoroutineScope.holdQueue() = CompletableDeferred<Unit>().also {
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { it.await() } }
    }

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }
}
