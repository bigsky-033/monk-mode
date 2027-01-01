package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.MergeResult
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.SaveResult
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.hold
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeNote
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.removeEntry
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import com.bigsky033.monkmode.gymlog.ui.Message
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.fail
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Rule

/**
 * During a slow move to Sunday, the user still takes something away on Monday, and then undoes it on Sunday. Meanwhile,
 * something else happens: a merge, or the next change of the user.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UndoMeanwhileTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val routines = RoutineStore(database, writes)
    private val viewModel by lazy { newCalendarViewModel(database, writes, clock) }

    private val monday = LocalDate.of(2027, 1, 4)
    private val sunday = monday.minusDays(1)
    private val duplicate = newExercise("바벨 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val hipThrust = newExercise("힙 쓰러스트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val onMonday = Workout(monday).add(duplicate).add(hipThrust)
    private val onSunday = Workout(sunday).add(hipThrust).add(squat)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `Undo works when Monday did not know of a merge yet`() = test {
        mergeWhileMoving { viewModel.removeEntry(onMonday.entries.last().id) }
        val merged = onMonday.withSquat()
        assertEquals(merged.removeEntry(onMonday.entries.last().id), saved(monday))

        viewModel.undo(offered())

        assertEquals(merged, saved(monday))
        assertNothingLeft()
    }

    @Test
    fun `Undo brings back an entry that was added with the removed Exercise`() = test {
        var before = onMonday
        mergeWhileMoving {
            viewModel.add(duplicate).join()
            before = assertNotNull(writes.unsaved.value.onScreen).workout
            viewModel.removeEntry(before.entries.last().id)
        }
        assertEquals(onMonday.withSquat(), saved(monday))

        viewModel.undo(offered())

        assertEquals(onMonday.entries.size + 1, before.entries.size)
        assertEquals(before.withSquat(), saved(monday))
        assertNothingLeft()
    }

    @Test
    fun `Undo works when a merge was still waiting before it`() = test {
        whileMoving { viewModel.removeEntry(onMonday.entries.first().id) }
        refuse()
        val again = undoInVain(offered())
        accept()

        val isFree = hold(writes)
        val merging = async(start = CoroutineStart.UNDISPATCHED) { merge() }
        viewModel.undo(again)
        isFree.complete(Unit)

        assertEquals(MergeResult.Merged, merging.await())
        assertEquals(onMonday.withSquat(), saved(monday))
        assertNothingLeft()
    }

    @Test
    fun `Undo leaves out a unit that the Exercise has lost meanwhile`() = test {
        undoBehindNewType(ExerciseType.Reps)

        val (ofSquat, ofHipThrust) = onMonday.entries
        val set = ofSquat.sets.single().copy(values = listOf(PartValues()))
        val expected = onMonday.copy(
            entries = listOf(ofSquat.copy(sets = listOf(set)), ofHipThrust)
        )
        assertEquals(expected, saved(monday))
        assertNothingLeft()
    }

    @Test
    fun `Undo never comes back without a number that was there, but the user is told`() = test {
        val set = onMonday.entries.first().sets.single().id
        val withReps = onMonday.changeValue(set, duplicate.columns.last(), 5)
        workouts.edit(monday) { withReps }.getOrThrow()
        viewModel.state.waitFor { state ->
            (state as? CalendarState.Logging)?.entries?.first()?.entry == withReps.entries.first()
        }

        undoBehindNewType(ExerciseType.Time)

        assertEquals(onMonday.removeEntry(onMonday.entries.first().id), saved(monday))
        assertCannotUndo()
    }

    @Test
    fun `when it is refused late, a newer Undo stays, and then it is offered again`() = test {
        whileMoving { viewModel.removeEntry(onMonday.entries.first().id) }
        refuse(monday)

        val ofSunday = undoLate { viewModel.removeEntry(onSunday.entries.last().id) }

        assertSame(ofSunday, viewModel.message.value)
        // Both can still come back
        assertEquals(MergeResult.WorkoutNotSaved, merge())
        accept()
        viewModel.undo(ofSunday)
        assertEquals(onSunday, saved(sunday))
        assertEquals(MergeResult.WorkoutNotSaved, merge())
        viewModel.undo(offered())
        assertEquals(onMonday, saved(monday))
        assertNothingLeft()
    }

    @Test
    fun `it is offered again also after another change that has an Undo`() = test {
        whileMoving { viewModel.removeEntry(onMonday.entries.first().id) }
        refuse(monday)
        undoLate { viewModel.removeEntry(onSunday.entries.last().id) }
        accept()

        viewModel.removeEntry(onSunday.entries.first().id)
        assertEquals(MergeResult.WorkoutNotSaved, merge())
        viewModel.closeMessage(offered())

        assertEquals(MergeResult.WorkoutNotSaved, merge())
        viewModel.undo(offered())
        assertEquals(onMonday, saved(monday))
        assertEquals(Workout(sunday), saved(sunday))
    }

    @Test
    fun `its Exercises stay used when the newer change comes right before the answer`() = test {
        whileMoving { viewModel.removeEntry(onMonday.entries.first().id) }
        refuse(monday)
        val isFree = hold(writes)
        val undoing = startUndo(offered())
        isFree.complete(Unit)
        // The store knows already that it was refused. Blocking, so that the Calendar does not hear it yet.
        runBlocking {
            withTimeout(WAIT_LIMIT) {
                writes.unsaved.first { all -> all.forUndo.any { it.date == monday } }
            }
        }

        viewModel.removeEntry(onSunday.entries.last().id)
        undoing.joinAll()

        assertEquals(MergeResult.WorkoutNotSaved, merge())
    }

    @Test
    fun `nothing waits any more when the user leaves`() = test {
        whileMoving { viewModel.removeEntry(onMonday.entries.first().id) }
        refuse(monday)
        undoLate { viewModel.removeEntry(onSunday.entries.last().id) }

        viewModel.leave()

        assertNothingLeft()
        assertEquals(MergeResult.Merged, merge())
    }

    @Test
    fun `its Exercises are free when the Calendar ends while it waits`() = test {
        whileMoving { viewModel.removeEntry(onMonday.entries.first().id) }
        refuse(monday)
        undoLate { viewModel.removeEntry(onSunday.entries.last().id) }

        ViewModelStore().also { it.put("calendar", viewModel) }.clear()

        assertEquals(MergeResult.Merged, merge())
    }

    @Test
    fun `it is offered again after the start of an empty Workout`() = test {
        undoBehindDeletedSunday()

        viewModel.startEmpty()

        viewModel.state.waitFor { it is CalendarState.Logging }
        undoNextMessage()
        assertEquals(onMonday, saved(monday))
        assertEquals(Workout(sunday), saved(sunday))
        assertNothingLeft()
    }

    @Test
    fun `it is offered again after the Undo of a start from a Routine`() = test {
        val routine = Routine("1", "스쿼트 데이", listOf(RoutineEntry("a", squat.id)))
        routines.add(routine).getOrThrow()
        undoBehindDeletedSunday()

        viewModel.start(RoutineChoice(routine, listOf(squat)))

        val ofStart = viewModel.message.waitFor { it?.text == R.string.calendar_started }
        viewModel.closeMessage(assertNotNull(ofStart))
        undoNextMessage()
        assertEquals(onMonday, saved(monday))
        assertEquals(squat.id, saved(sunday)?.entries?.single()?.exerciseId)
        assertNothingLeft()
    }

    @Test
    fun `Undo on another date saves again what could not be saved here`() = test {
        whileMoving { viewModel.removeEntry(onMonday.entries.first().id) }
        refuse()
        undoLate { viewModel.removeEntry(onSunday.entries.last().id) }
        accept()
        viewModel.closeMessage(offered())
        assertEquals(onSunday, saved(sunday))

        viewModel.undo(offered())

        assertEquals(onMonday, saved(monday))
        assertEquals(onSunday.removeEntry(onSunday.entries.last().id), saved(sunday))
    }

    @Test
    fun `what cannot be undone is said after a newer Undo`() = test {
        whileMoving { viewModel.removeEntry(onMonday.entries.first().id) }
        val newer = onMonday.changeNote("출장지 헬스장")
        workouts.edit(monday) { newer }.getOrThrow()

        val ofSunday = undoLate { viewModel.removeEntry(onSunday.entries.last().id) }

        assertSame(ofSunday, viewModel.message.value)
        viewModel.undo(ofSunday)
        assertEquals(onSunday, saved(sunday))
        assertCannotUndo()
        assertEquals(newer, saved(monday))
    }

    @Test
    fun `the user is told when they type before Undo is on screen`() = test {
        offerAgainOnMonday()

        val isFree = hold(writes)
        viewModel.undo(offered())
        viewModel.changeNote(monday, "출장지")
        isFree.complete(Unit)

        assertCannotUndo()
        val told = viewModel.message.value
        viewModel.changeNote(monday, "출장지 헬스장")
        // What was typed is newer, so it stays
        val typed = onMonday.removeEntry(onMonday.entries.first().id).changeNote("출장지 헬스장")
        assertEquals(typed, saved(monday))
        // There is time to read it, and it comes only once
        assertSame(told, viewModel.message.value)
        viewModel.closeMessage(assertNotNull(told))
        assertNothingLeft()
    }

    @Test
    fun `they are also told when Undo is saved already, but not on screen yet`() = test {
        offerAgainOnMonday()

        val isFree = hold(writes)
        viewModel.undo(offered())
        // The screen asks for what came back only behind this
        val mayRead = hold(writes)
        isFree.complete(Unit)
        workouts.observe(monday).waitFor { it == onMonday }
        runCurrent()
        viewModel.changeNote(monday, "출장지")
        mayRead.complete(Unit)

        assertCannotUndo()
        val typed = onMonday.removeEntry(onMonday.entries.first().id).changeNote("출장지")
        assertEquals(typed, saved(monday))
    }

    @Test
    fun `they are told later when that change has an Undo`() = test {
        offerAgainOnMonday()

        val isFree = hold(writes)
        viewModel.undo(offered())
        viewModel.removeEntry(onMonday.entries.last().id)
        isFree.complete(Unit)
        assertEquals(Workout(monday), saved(monday))

        viewModel.undo(offered())

        assertEquals(onMonday.removeEntry(onMonday.entries.first().id), saved(monday))
        assertCannotUndo()
        assertNothingIsSaidOfTyping()
    }

    @Test
    fun `they are told only once that something newer is there`() = test {
        offerAgainOnMonday()
        workouts.edit(monday) { it?.changeNote("출장지") }.getOrThrow()
        viewModel.state.waitFor { it is CalendarState.Logging && it.note == "출장지" }

        startUndo(offered()).joinAll()

        assertCannotUndo()
        assertNothingIsSaidOfTyping()
    }

    @Test
    fun `nothing is said when they type after Undo was refused`() = test {
        offerAgainOnMonday()
        refuse()
        undoInVain(offered())
        accept()

        assertNothingIsSaidOfTyping()
    }

    @Test
    fun `nothing is said when they type after Undo has changed nothing`() = test {
        offerAgainOnMonday()
        val use = catalog.observeUse(duplicate.id).first()
        assertEquals(Result.success(true), catalog.delete(duplicate.id, confirmed = use))

        startUndo(offered()).joinAll()

        assertNothingIsSaidOfTyping()
    }

    @Test
    fun `nothing is said when they type after Undo is on screen`() = test {
        offerAgainOnMonday()

        viewModel.undo(offered())
        viewModel.state.waitFor { (it as? CalendarState.Logging)?.entries?.size == 2 }
        viewModel.changeNote(monday, "출장지 헬스장")

        assertEquals(onMonday.changeNote("출장지 헬스장"), saved(monday))
        assertNothingLeft()
    }

    /** The [duplicate] gets another [type] between an Undo that was refused and the next one. */
    private suspend fun TestScope.undoBehindNewType(type: ExerciseType) {
        whileMoving { viewModel.removeEntry(onMonday.entries.first().id) }
        refuse()
        val again = undoInVain(offered())
        accept()

        val isFree = hold(writes)
        val changing = async(start = CoroutineStart.UNDISPATCHED) {
            catalog.edit(duplicate.id) { it.changeType(type, WeightUnit.Kg) }
        }
        viewModel.undo(again)
        isFree.complete(Unit)
        assertEquals(Result.success(SaveResult.Saved), changing.await())
    }

    /** Monday is on screen again without its first entry, and an Undo that was refused before is offered. */
    private suspend fun TestScope.offerAgainOnMonday() {
        whileMoving { viewModel.removeEntry(onMonday.entries.first().id) }
        refuse()
        undoInVain(offered())
        accept()
        viewModel.goTo(monday).join()
        viewModel.state.waitFor { it is CalendarState.Logging && it.date == monday }
    }

    /** Undo on Monday was refused, and waits for the Undo of a Sunday that the user has deleted. */
    private suspend fun TestScope.undoBehindDeletedSunday() {
        whileMoving { viewModel.removeEntry(onMonday.entries.first().id) }
        refuse(monday)
        undoLate { viewModel.delete(sunday) }
        accept()
    }

    private suspend fun undoNextMessage() {
        val message = assertNotNull(viewModel.message.waitFor { it != null })
        assertEquals(R.string.logging_entry_removed, message.text)
        viewModel.undo(message)
    }

    /** The user does [change] while the app is on its way to Sunday, and then Sunday is on screen. */
    private suspend fun TestScope.whileMoving(change: suspend () -> Unit) {
        val isFree = hold(writes)
        move(isFree, change)
    }

    /** The same, but Monday still has the [duplicate] during the [change], and the database does not. */
    private suspend fun TestScope.mergeWhileMoving(change: suspend () -> Unit) {
        val mayMerge = hold(writes)
        val merging = async(start = CoroutineStart.UNDISPATCHED) { merge() }
        val isFree = hold(writes)
        move(isFree) {
            mayMerge.complete(Unit)
            assertEquals(MergeResult.Merged, merging.await())
            change()
        }
    }

    private suspend fun TestScope.move(
        isFree: CompletableDeferred<Unit>,
        change: suspend () -> Unit
    ) {
        val moving = viewModel.goTo(sunday)
        runCurrent()
        change()
        isFree.complete(Unit)
        moving.join()
        viewModel.state.waitFor { it is CalendarState.OfDate && it.date == sunday }
    }

    /** The database refuses [undo]. Returns the message that offers it again. */
    private suspend fun undoInVain(undo: Message): Message {
        viewModel.undo(undo)
        return assertNotNull(viewModel.message.waitFor { it != null && it != undo })
    }

    /** Taps Undo, and does [change] before the database has answered. Returns the message of the [change]. */
    private suspend fun TestScope.undoLate(change: () -> Unit): Message {
        val isFree = hold(writes)
        val undoing = startUndo(offered())
        change()
        val ofChange = offered()
        isFree.complete(Unit)
        undoing.joinAll()
        return ofChange
    }

    /**
     * Returns what ends when the Calendar has heard the answer. To wait for the [writes] is not enough, because the next
     * one can be over before that.
     */
    private fun startUndo(message: Message): List<Job> {
        val ofCalendar = viewModel.viewModelScope.coroutineContext.job
        val others = ofCalendar.children.toSet()
        viewModel.undo(message)
        return ofCalendar.children.toList() - others
    }

    private fun offered(): Message {
        val message = assertNotNull(viewModel.message.value)
        assertNotNull(message.undo)
        return message
    }

    private suspend fun assertCannotUndo() {
        val said = viewModel.message.waitFor { it != null }
        assertEquals(R.string.forgotten_changed, said?.text)
        assertNull(said?.undo)
    }

    /** Typing ends any other message. One that says that something cannot be undone would stay. */
    private suspend fun TestScope.assertNothingIsSaidOfTyping() {
        viewModel.message.value?.let(viewModel::closeMessage)
        viewModel.changeNote(monday, "출장지 헬스장")
        assertEquals("출장지 헬스장", saved(monday)?.note)
        assertNothingLeft()
    }

    private suspend fun TestScope.assertNothingLeft() {
        writes.run { }
        runCurrent()
        assertNull(viewModel.message.value)
        assertEquals(emptyList(), writes.unsaved.value.forUndo)
    }

    private suspend fun merge() = catalog.merge(from = duplicate.id, into = squat.id).getOrThrow()

    private fun Workout.withSquat() = copy(
        entries = entries.map {
            if (it.exerciseId == duplicate.id) it.copy(exerciseId = squat.id) else it
        }
    )

    private suspend fun saved(date: LocalDate): Workout? {
        writes.run { }
        return workouts.observe(date).first()
    }

    /** Fails when it does not come. In real time, because the database does not know the time of the test. */
    private suspend fun <T> Flow<T>.waitFor(isExpected: (T) -> Boolean): T =
        withContext(Dispatchers.Default) {
            withTimeoutOrNull(WAIT_LIMIT) { listOf(first(isExpected)) }
        }?.single() ?: fail("It does not come")

    private suspend fun refuse(date: LocalDate? = null) = execute(
        "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
            (if (date == null) "" else "WHEN NEW.date = '$date' ") +
            "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
    )

    private suspend fun accept() = execute("DROP TRIGGER refuse")

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    /** Runs [test] with Monday on screen, and ends everything that still uses the database. */
    private fun test(test: suspend TestScope.() -> Unit) = runTest {
        listOf<Exercise>(duplicate, squat, hipThrust).forEach { catalog.save(it).getOrThrow() }
        listOf(onSunday, onMonday).forEach { workouts.edit(it.date) { _ -> it }.getOrThrow() }
        val screen = launch { viewModel.state.collect { } }
        try {
            viewModel.comeToFront().join()
            viewModel.state.waitFor { it is CalendarState.Logging }
            test()
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
