package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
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
    private val viewModel = RoutinesViewModel(routines)
    private val squat = newRoutine("스쿼트 데이")
    private val bench = newRoutine("벤치 데이")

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
}
