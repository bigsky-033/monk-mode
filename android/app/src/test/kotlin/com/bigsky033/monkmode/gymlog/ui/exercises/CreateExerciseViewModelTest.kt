package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class CreateExerciseViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val viewModel = CreateExerciseViewModel("", SavedStateHandle(), catalog)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `weight and reps in kg is preselected`() = runTest {
        viewModel.changeName("Leg Press")
        viewModel.create()
        viewModel.state.first { it.created != null }

        assertEquals(listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Kg)), savedParts())
    }

    @Test
    fun `saves the chosen Exercise Type and Default Unit`() = runTest {
        viewModel.changeName("Leg Press")
        viewModel.changeType(ExerciseType.Reps)
        viewModel.changeType(ExerciseType.WeightAndReps)
        viewModel.changeUnit(WeightUnit.Lb)
        viewModel.create()
        val created = viewModel.state.first { it.created != null }.created

        assertEquals(listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Lb)), savedParts())
        assertEquals(listOf(created), catalog.observeAll().first())
    }

    @Test
    fun `needs a name`() {
        assertFalse(viewModel.state.value.canCreate)

        viewModel.changeName(" ")
        assertFalse(viewModel.state.value.canCreate)
        viewModel.create()

        viewModel.changeName("Leg Press")
        assertTrue(viewModel.state.value.canCreate)
    }

    @Test
    fun `says which Exercise has the name, until the name changes`() = runTest {
        val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg)
        catalog.save(legPress)

        viewModel.changeName("legpress")
        viewModel.create()

        val refused = viewModel.state.first { it.nameTakenBy != null }
        assertEquals(legPress, refused.nameTakenBy)
        assertNull(refused.created)

        viewModel.changeName("legpress 2")
        assertNull(viewModel.state.value.nameTakenBy)
    }

    @Test
    fun `shows a hidden Exercise with the name again, with everything it had`() = runTest {
        val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)
            .copy(aliases = listOf("레그 프레스"), tags = setOf("하체"), fixedNote = "안장 4칸")
        catalog.save(legPress.copy(hidden = true))
        viewModel.changeName("레그프레스")
        viewModel.changeType(ExerciseType.Time)
        viewModel.create()
        assertTrue(viewModel.state.first { it.nameTakenBy != null }.nameTakenBy?.hidden == true)
        viewModel.waitUntilDone()

        repeat(2) { viewModel.showAgain() }

        assertEquals(legPress, viewModel.state.first { it.created != null }.created)
        assertEquals(listOf(legPress), catalog.observeAll().first())
    }

    @Test
    fun `a visible Exercise with the name is not chosen instead`() = runTest {
        catalog.save(newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg))
        viewModel.changeName("Leg Press")
        viewModel.create()
        viewModel.state.first { it.nameTakenBy != null }
        viewModel.waitUntilDone()

        viewModel.showAgain()

        writes.run { }
        assertNull(viewModel.state.value.created)
    }

    @Test
    fun `keeps what was entered when it could not be saved`() = runTest {
        viewModel.changeName("Leg Press")
        val entered = viewModel.state.value
        database.close()

        viewModel.create()
        writes.failure.first { it != null }

        assertEquals(entered, viewModel.state.value)
    }

    @Test
    fun `a second quick tap does not save a second time`() = runTest {
        val mayWrite = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { mayWrite.await() } }
        val states = CopyOnWriteArrayList<CreateExerciseState>()
        val watching = launch(Dispatchers.Unconfined) { viewModel.state.toList(states) }

        viewModel.changeName("Leg Press")
        viewModel.create()
        viewModel.create()
        mayWrite.complete(Unit)
        viewModel.state.first { it.created != null }
        // A tap while the sheet closes
        viewModel.create()
        // Everything the taps have started is done after this
        writes.run { }
        watching.cancel()

        assertTrue(states.none { it.nameTakenBy != null })
    }

    @Test
    fun `a Superset starts with two Parts that share a weight, and each needs a name`() = runTest {
        viewModel.changeName("Preacher curl + Hammer curl")
        viewModel.changeType(null)
        assertFalse(viewModel.state.value.canCreate)
        val (first, second) = viewModel.state.value.superset.parts
        nameParts("Preacher", " ")
        assertFalse(viewModel.state.value.canCreate)
        viewModel.create()

        viewModel.changeSuperset { it.changePart(second.id) { it.copy(name = "Hammer ") } }
        assertTrue(viewModel.state.value.canCreate)
        viewModel.changeSuperset { it.changePart(first.id) { it.copy(unit = WeightUnit.Lb) } }
        viewModel.create()
        val created = viewModel.state.first { it.created != null }.created

        val superset = catalog.observeAll().first().single()
        assertEquals(created, superset)
        assertTrue(superset.sharedWeight)
        assertEquals(
            listOf("Preacher", "Hammer").map {
                Part(ExerciseType.WeightAndReps, WeightUnit.Lb, it)
            },
            superset.parts
        )
    }

    @Test
    fun `refuses two Parts with the same name, and says which one, until a Part changes`() =
        runTest {
            viewModel.changeName("Curls")
            viewModel.changeType(null)
            viewModel.changeSuperset { it.addPart() }
            nameParts("Preacher", "Hammer", "preacher ")

            viewModel.create()

            val third = viewModel.state.value.superset.parts.last()
            assertEquals(third, viewModel.state.value.partWithTakenName)
            assertEquals(emptyList(), catalog.observeAll().first())

            nameParts("Preacher", "Hammer", "Shrug")
            assertNull(viewModel.state.value.partWithTakenName)
            viewModel.create()
            viewModel.state.first { it.created != null }
            assertEquals(listOf("Preacher", "Hammer", "Shrug"), savedParts().map { it.name })
        }

    @Test
    fun `the Parts do not matter for an Exercise with a type`() = runTest {
        viewModel.changeName("Wall sit")
        viewModel.changeType(null)
        nameParts("Wall sit", "Wall sit")
        viewModel.changeType(ExerciseType.Time)

        viewModel.create()

        viewModel.state.first { it.created != null }
        assertEquals(listOf(Part(ExerciseType.Time, null)), savedParts())
    }

    private fun nameParts(vararg names: String) = viewModel.changeSuperset { superset ->
        superset.copy(
            parts = superset.parts.zip(names.toList()) { part, name -> part.copy(name = name) }
        )
    }

    private suspend fun savedParts() = catalog.observeAll().first().single().parts
}
