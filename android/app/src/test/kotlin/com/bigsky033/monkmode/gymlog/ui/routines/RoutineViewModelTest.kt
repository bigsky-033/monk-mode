package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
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
        page.add(airSquat)
        writes.run { }

        val saved = saved()
        assertEquals("데드리프트 데이", saved.name)
        val added = saved.entries.last()
        val new = RoutineEntry(added.id, airSquat.id)
        assertEquals(listOf(first, second, new), saved.entries)
    }

    private suspend fun RoutineViewModel.shown() =
        state.filterIsInstance<RoutineState.Shown>().first { it.entries.isNotEmpty() }

    private suspend fun saveAll() {
        listOf(airSquat, wallSit).forEach { catalog.save(it).getOrThrow() }
        routines.add(routine).getOrThrow()
    }

    private suspend fun saved() = routines.observe("1").first()!!
}
