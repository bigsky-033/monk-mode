package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.hold
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.domain.rename
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class RoutinesViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val routines = RoutineStore(database, writes)
    private val savedState = SavedStateHandle()
    private val viewModel = RoutinesViewModel(savedState, routines)
    private val squat = newRoutine("스쿼트 데이")
    private val bench = newRoutine("벤치 데이")
    private val bodyweight = newRoutine("맨몸 데이")

    /** Ends everything that still uses the database first. Otherwise it fails later, in another test. */
    @AfterTest
    fun close() = runBlocking {
        viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
        writes.run { }
        database.close()
    }

    @Test
    fun `has all Routines, in the order of the user`() = runTest {
        listOf(squat, bench).forEach { routines.add(it).getOrThrow() }

        assertEquals(listOf(squat, bench), viewModel.state.first { it != null })
    }

    @Test
    fun `creates one Routine with a double tap, and says which one it is`() = runTest {
        assertEquals(emptyList(), viewModel.state.first { it != null })
        viewModel.newName.start()
        assertFalse(viewModel.newName.state.value!!.canSave)
        viewModel.create()
        viewModel.newName.change(" 스쿼트 데이 ")

        repeat(2) { viewModel.create() }

        val id = viewModel.newName.state.first { it?.savedAs != null }?.savedAs
        viewModel.create()
        writes.run { }
        assertEquals(Routine(id!!, "스쿼트 데이"), saved().single())
        viewModel.newName.close()
        assertNull(viewModel.newName.state.value)
    }

    @Test
    fun `a name that could not be saved stays, and can be saved later`() = runTest {
        viewModel.newName.change("스쿼트 데이")
        execute(REFUSE_ROUTINES)

        viewModel.create()
        assertEquals(RoutineNameState("스쿼트 데이"), viewModel.newName.state.first { !it!!.isSaving })
        assertNotNull(writes.failure.value)

        execute("DROP TRIGGER refuse")
        viewModel.create()
        viewModel.newName.state.first { it?.savedAs != null }
        assertEquals(listOf("스쿼트 데이"), saved().map { it.name })
    }

    @Test
    fun `a slow save gets the name that is on screen, and only once`() = runTest {
        viewModel.newName.start("스쿼트")
        val slowDatabase = hold(writes)
        viewModel.create()

        viewModel.newName.change("스쿼트 데이")
        viewModel.create()
        slowDatabase.complete(Unit)
        val saved = viewModel.newName.state.first { it?.savedAs != null }
        // While the sheet moves out
        viewModel.newName.change("맨몸 데이")
        viewModel.create()
        writes.run { }

        assertEquals(saved, viewModel.newName.state.value)
        assertEquals(listOf(saved?.text), saved().map { it.name })
    }

    @Test
    fun `closing during a slow save waits for the answer`() = runTest {
        viewModel.newName.start("스쿼트 데이")
        val slowDatabase = hold(writes)
        viewModel.create()

        viewModel.newName.close()
        val closed = viewModel.newName.state.value
        slowDatabase.complete(Unit)

        assertEquals("스쿼트 데이", closed?.text)
        val id = viewModel.newName.state.first { it?.savedAs != null }?.savedAs
        assertEquals(id, saved().single().id)
    }

    @Test
    fun `a half typed name is there again after Android has ended the app, but not a saved one`() =
        runTest {
            viewModel.newName.change("스쿼트")
            assertEquals("스쿼트", RoutineNameDraft(savedState).state.value?.text)

            viewModel.create()
            viewModel.newName.state.first { it?.savedAs != null }
            assertNull(RoutineNameDraft(savedState).state.value)
        }

    @Test
    fun `moves a Routine up or down`() = runTest {
        listOf(squat, bench, bodyweight).forEach { routines.add(it).getOrThrow() }

        viewModel.moveUp(bench.id)
        viewModel.moveDown(squat.id)
        writes.run { }

        assertEquals(listOf(bench, bodyweight, squat), saved())
    }

    @Test
    fun `a copy has a name of its own, and is right below`() = runTest {
        listOf(squat, bench).forEach { routines.add(it).getOrThrow() }

        viewModel.copy(squat, "스쿼트 데이 복사본")
        writes.run { }

        assertEquals(listOf("스쿼트 데이", "스쿼트 데이 복사본", "벤치 데이"), saved().map { it.name })
    }

    @Test
    fun `deletes a Routine`() = runTest {
        listOf(squat, bench).forEach { routines.add(it).getOrThrow() }

        viewModel.delete(squat.id)
        writes.run { }

        assertEquals(listOf(bench), saved())
    }

    /** Such as after the phone had no free space for a moment. */
    @Test
    fun `the next change also saves what could not be saved before`() = runTest {
        listOf(squat, bench).forEach { routines.add(it).getOrThrow() }
        routines.setUnsaved(squat.rename("데드리프트 데이"))
        assertEquals(squat, routines.observe(squat.id).first())

        viewModel.moveUp(bench.id)

        assertEquals("데드리프트 데이", routines.observe(squat.id).first { it != squat }?.name)
        writes.run { }
        assertNull(routines.findUnsaved(squat.id))
    }

    private suspend fun saved() = routines.observeAll().first()

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }
}

private const val REFUSE_ROUTINES = "CREATE TRIGGER refuse BEFORE INSERT ON routine " +
    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
