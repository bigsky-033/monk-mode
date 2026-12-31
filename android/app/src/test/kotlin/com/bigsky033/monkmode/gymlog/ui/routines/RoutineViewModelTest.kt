package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class RoutineViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val routines = RoutineStore(database, writes)
    private val catalog = CatalogStore(database, writes)

    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
        .copy(hidden = true)
    private val wallSit = newExercise("월 싯", ExerciseType.Time, WeightUnit.Kg)
    private val first = RoutineEntry("a", airSquat.id, 4, "20–25", "천천히 내려가기")
    private val second = RoutineEntry("b", wallSit.id)
    private val routine = Routine("1", "맨몸 데이", listOf(first, second))

    private val pages = mutableListOf<RoutineViewModel>()

    private fun page() =
        RoutineViewModel("1", SavedStateHandle(), routines, catalog).also { pages += it }

    /** Ends everything that still uses the database first. Otherwise it fails later, in another test. */
    @AfterTest
    fun close() = runTest {
        pages.forEach { end(it) }
        writes.run { }
        database.close()
    }

    private suspend fun end(page: RoutineViewModel) =
        page.viewModelScope.coroutineContext.job.cancelAndJoin()

    @Test
    fun `shows the Routine with its Exercises, also a hidden one`() = runTest {
        saveAll()

        val shown = page().shown()

        assertEquals("맨몸 데이", shown.name)
        assertEquals(
            listOf(RoutineEntryState(first, airSquat), RoutineEntryState(second, wallSit)),
            shown.entries
        )
    }

    @Test
    fun `notices when there is no such Routine, or not any more`() = runTest {
        page().state.first { it == RoutineState.Deleted }
        saveAll()
        val page = page()
        page.shown()

        routines.delete("1").getOrThrow()

        page.state.first { it == RoutineState.Deleted }
    }

    @Test
    fun `every change is saved at once`() = runTest {
        saveAll()
        val page = page()
        page.shown()

        page.startRenaming()
        assertEquals("맨몸 데이", page.newName.state.value?.text)
        page.newName.change("데드리프트 데이")
        repeat(2) { page.rename() }
        assertEquals("1", page.newName.state.value?.savedAs)
        page.changeTargetSets("a", "")
        page.changeTargetSets("b", "3")
        page.changeTargetReps("b", "45–60")
        page.changeNote("b", "출장지 헬스장")
        page.moveDown("a")
        page.add(airSquat)
        writes.run { }

        val saved = saved()
        assertEquals("데드리프트 데이", saved.name)
        val added = saved.entries.last()
        val expected = listOf(
            RoutineEntry("b", wallSit.id, 3, "45–60", "출장지 헬스장"),
            first.copy(targetSets = null),
            RoutineEntry(added.id, airSquat.id)
        )
        assertEquals(expected, saved.entries)
        page.moveUp("a")
        writes.run { }
        assertEquals("a", saved().entries.first().id)
    }

    @Test
    fun `Undo brings an entry back to its place, but only until the next change`() = runTest {
        saveAll()
        val page = page()
        page.shown()

        page.removeEntry("a")
        val message = assertNotNull(page.message.value)
        assertEquals(R.string.routine_entry_removed, message.text)
        repeat(2) { page.undo(message) }
        writes.run { }
        assertEquals(routine, saved())
        assertNull(page.message.value)

        page.removeEntry("a")
        val outdated = assertNotNull(page.message.value)
        page.changeTargetSets("b", "3")
        page.undo(outdated)
        page.removeEntry("unknown")
        assertNull(page.message.value)
        writes.run { }
        assertEquals(listOf(second.copy(targetSets = 3)), saved().entries)

        page.removeEntry("b")
        page.leave()
        assertNull(page.message.value)
    }

    @Test
    fun `Undo does nothing, and does not fail, when the removed Exercise was deleted`() = runTest {
        saveAll()
        val page = page()
        page.shown()
        page.removeEntry("a")
        writes.run { }
        val message = assertNotNull(page.message.value)
        assertEquals(Result.success(true), catalog.delete(airSquat.id))

        page.undo(message)

        writes.run { }
        assertEquals(listOf(second), saved().entries)
        assertNull(writes.failure.value)
    }

    @Test
    fun `what could not be saved is there again on the next page, which saves it`() = runTest {
        saveAll()
        val page = page()
        page.shown()
        execute(REFUSE_ENTRIES)
        page.changeTargetReps("b", "45–60")
        page.changeNote("a", "")
        page.leave()
        writes.run { }
        assertEquals(routine, saved())
        end(page)

        // Still not possible
        val second = page()
        val shown = second.shown()
        assertEquals(listOf("20–25", "45–60"), shown.entries.map { it.entry.targetReps })
        assertEquals("", shown.entries.first().entry.note)
        writes.run { }
        assertEquals(routine, saved())
        end(second)

        execute("DROP TRIGGER refuse")
        page().shown()
        writes.run { }
        assertEquals(listOf("20–25", "45–60"), saved().entries.map { it.targetReps })
        assertEquals("", saved().entries.first().note)
        assertNull(routines.findUnsaved("1"))
    }

    @Test
    fun `a change that could not be saved is saved with the next one`() = runTest {
        saveAll()
        val page = page()
        page.shown()
        execute(REFUSE_ENTRIES)
        page.changeTargetSets("b", "3")
        writes.run { }
        execute("DROP TRIGGER refuse")

        page.changeTargetReps("b", "45–60")

        writes.run { }
        assertEquals(second.copy(targetSets = 3, targetReps = "45–60"), saved().entries.last())
    }

    private suspend fun RoutineViewModel.shown() =
        state.filterIsInstance<RoutineState.Shown>().first { it.entries.isNotEmpty() }

    private suspend fun saveAll() {
        listOf(airSquat, wallSit).forEach { catalog.save(it).getOrThrow() }
        routines.add(routine).getOrThrow()
    }

    private suspend fun saved() = routines.observe("1").first()!!

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }
}

private const val REFUSE_ENTRIES = "CREATE TRIGGER refuse BEFORE INSERT ON routine_entry " +
    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
