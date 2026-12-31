package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.MergeResult
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeDefaultUnit
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.mergeWith
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class ExerciseViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val legExtension =
        newExercise("Leg extension", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val monday = LocalDate.of(2027, 1, 4)
    private val savedState = SavedStateHandle()
    private val viewModel by lazy { page() }

    private val pages = mutableListOf<ExerciseViewModel>()

    private fun page() = ExerciseViewModel(legPress.id, savedState, catalog).also { pages += it }

    /** Ends everything that still uses the database first. Otherwise it fails later, in another test. */
    @AfterTest
    fun close() = runBlocking {
        pages.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() }
        writes.run { }
        database.close()
    }

    @Test
    fun `shows the Exercise, and notices when it is gone`() = runTest {
        catalog.save(legPress)
        assertEquals(legPress, shown { true }.exercise)

        catalog.delete(legPress.id)

        viewModel.state.first { it == ExerciseState.Deleted }
    }

    @Test
    fun `removes one Alias, also with two quick taps`() = runTest {
        catalog.save(legPress.copy(aliases = listOf("레그 프레스", "다리 밀기")))

        repeat(2) { viewModel.removeAlias("레그 프레스") }

        writes.run { }
        assertEquals(listOf("다리 밀기"), saved().aliases)
    }

    @Test
    fun `offers all Tags of the catalog, and gives and takes them with a tap`() = runTest {
        catalog.save(legPress.copy(tags = setOf("하체")))
        val legCurl = newExercise("Leg Curl", ExerciseType.WeightAndReps, WeightUnit.Kg)
        catalog.save(legCurl.copy(tags = setOf("머신", "하체")))
        assertEquals(listOf("머신", "하체"), shown { true }.tags)

        viewModel.setTag("머신", true)
        viewModel.setTag("하체", false)

        shown { it.exercise.tags == setOf("머신") }
    }

    @Test
    fun `a Tag that was taken from the last Exercise can be tapped again`() = runTest {
        catalog.save(legPress.copy(tags = setOf("하체")))
        val screen = launch(Dispatchers.Unconfined) { viewModel.state.collect { } }
        shown { true }

        viewModel.setTag("하체", false)

        assertEquals(listOf("하체"), shown { it.exercise.tags.isEmpty() }.tags)
        screen.cancel()
    }

    @Test
    fun `changes the Default Unit`() = runTest {
        catalog.save(legPress)

        viewModel.changeUnit(legPress.columns.first(), WeightUnit.Lb)

        shown { it.exercise.parts == listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Lb)) }
    }

    @Test
    fun `an unused Exercise can have every type`() = runTest {
        catalog.save(legPress)
        assertEquals(ExerciseType.entries, shown { true }.types)

        viewModel.changeType(ExerciseType.Time)

        shown { it.exercise.parts == listOf(Part(ExerciseType.Time, null)) }
    }

    @Test
    fun `the unit comes back after a type without a weight, also in a new process`() = runTest {
        val weight = legPress.columns.first()
        catalog.save(legPress.changeDefaultUnit(weight, WeightUnit.Lb))
        shown { true }
        viewModel.changeType(ExerciseType.Time)
        shown { it.exercise.parts.single().type == ExerciseType.Time }

        page().changeType(ExerciseType.WeightAndReps)

        shown {
            it.exercise.parts == listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Lb))
        }
    }

    @Test
    fun `the type is fixed once a Workout uses the Exercise`() = runTest {
        catalog.save(legPress)
        shown { !it.isInWorkout }

        use(legPress)

        assertEquals(emptyList(), shown { it.isInWorkout }.types)
    }

    @Test
    fun `in a Routine, the Exercise cannot be deleted, but its type can still change`() = runTest {
        catalog.save(legPress)
        assertTrue(shown { true }.canBeDeleted)

        val routines = RoutineStore(database, writes)
        routines.add(newRoutine("스쿼트 데이").add(legPress)).getOrThrow()

        val state = shown { it.isInRoutine }
        assertFalse(state.canBeDeleted)
        assertEquals(ExerciseType.entries, state.types)
    }

    @Test
    fun `reps only can still become weight and reps, but not go back`() = runTest {
        val pullUp = legPress.changeType(ExerciseType.Reps, WeightUnit.Kg)
        catalog.save(pullUp)
        use(pullUp)
        val types = listOf(ExerciseType.WeightAndReps, ExerciseType.Reps)
        assertEquals(types, shown { it.isInWorkout }.types)

        viewModel.changeType(ExerciseType.WeightAndReps, WeightUnit.Lb)

        val part = Part(ExerciseType.WeightAndReps, WeightUnit.Lb)
        assertEquals(emptyList(), shown { it.exercise.parts == listOf(part) }.types)
    }

    @Test
    fun `a time can still get a weight, but not lose it again`() = runTest {
        val wallSit = legPress.changeType(ExerciseType.Time, WeightUnit.Kg)
        catalog.save(wallSit)
        use(wallSit)
        val types = listOf(ExerciseType.WeightAndTime, ExerciseType.Time)
        assertEquals(types, shown { it.isInWorkout }.types)

        viewModel.changeType(ExerciseType.WeightAndTime, WeightUnit.Lb)

        val part = Part(ExerciseType.WeightAndTime, WeightUnit.Lb)
        assertEquals(emptyList(), shown { it.exercise.parts == listOf(part) }.types)
    }

    @Test
    fun `saves each change of the Fixed Note at once`() = runTest {
        catalog.save(legPress)

        listOf("안", "안장", "안장 4", "안장 4칸").forEach { text ->
            viewModel.changeFixedNote(text)
            writes.run { }
            assertEquals(text, saved().fixedNote)
        }
        viewModel.changeFixedNote("")
        writes.run { }
        assertEquals("", saved().fixedNote)
    }

    @Test
    fun `keeps a Fixed Note that could not be saved, and saves it when the user leaves`() =
        runTest {
            catalog.save(legPress.copy(fixedNote = "안장 3칸"))
            shown { it.fixedNote == "안장 3칸" }
            execute(
                "CREATE TRIGGER refuse BEFORE UPDATE ON exercise " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )

            viewModel.changeFixedNote("안장 4칸")
            writes.failure.first { it != null }
            assertEquals("안장 3칸", saved().fixedNote)
            shown { it.fixedNote == "안장 4칸" }
            // Also after Android has ended the app
            val restored = page().state.filterIsInstance<ExerciseState.Shown>().first()
            assertEquals("안장 4칸", restored.fixedNote)

            execute("DROP TRIGGER refuse")
            viewModel.leave()
            writes.run { }
            assertEquals("안장 4칸", saved().fixedNote)
        }

    @Test
    fun `hides the Exercise and shows it again, and it stays on its page`() = runTest {
        catalog.save(legPress)

        viewModel.setHidden(true)
        shown { it.exercise == legPress.copy(hidden = true) }

        viewModel.setHidden(false)
        shown { it.exercise == legPress }
    }

    @Test
    fun `deletes the Exercise only while no Workout uses it`() = runTest {
        catalog.save(legPress)
        use(legPress)
        viewModel.delete()
        writes.run { }
        assertEquals(legPress, saved())

        workouts.edit(monday) { null }
        viewModel.delete()
        viewModel.state.first { it == ExerciseState.Deleted }
        assertEquals(emptyList(), catalog.observeAll().first())
    }

    @Test
    fun `leaving the page of a deleted Exercise saves nothing, so nothing fails`() = runTest {
        catalog.save(legPress)
        val screen = launch(Dispatchers.Unconfined) { viewModel.state.collect { } }
        viewModel.changeFixedNote("안장 4칸")
        viewModel.delete()
        viewModel.state.first { it == ExerciseState.Deleted }

        viewModel.leave()

        writes.run { }
        assertNull(writes.failure.value)
        screen.cancel()
    }

    @Test
    fun `merges the Exercise, and leads to the other one`() = runTest {
        catalog.save(legPress)
        catalog.save(legExtension)
        val screen = launch(Dispatchers.Unconfined) { viewModel.state.collect { } }
        shown { true }

        viewModel.changeFixedNote("안장 4칸")
        repeat(2) { viewModel.merge(legExtension.id) }
        // Another quick tap, and leaving the page. Both are too late to change the removed one.
        viewModel.setHidden(true)
        viewModel.leave()

        viewModel.state.first { it == ExerciseState.Merged(legExtension.id) }
        writes.run { }
        assertNull(writes.failure.value)
        assertEquals(legExtension.mergeWith(legPress.copy(fixedNote = "안장 4칸")), saved())
        screen.cancel()
    }

    @Test
    fun `says why it was not merged, and then goes on as before`() = runTest {
        catalog.save(legPress)
        catalog.save(legExtension)
        workouts.setUnsaved(Workout(monday).add(legPress))

        viewModel.merge(legExtension.id)

        assertEquals(MergeResult.WorkoutNotSaved, viewModel.refusal.first { it != null })
        viewModel.closeRefusal()
        assertNull(viewModel.refusal.value)
        viewModel.setHidden(true)
        shown { it.exercise.hidden }

        workouts.setUnsaved(null)
        viewModel.merge(legExtension.id)
        viewModel.state.first { it == ExerciseState.Merged(legExtension.id) }
    }

    @Test
    fun `a merge that could not be saved can be tried again, and no typed note is lost`() =
        runTest {
            catalog.save(legPress)
            catalog.save(legExtension)
            shown { true }
            execute(
                "CREATE TRIGGER refuse BEFORE UPDATE ON exercise " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )
            viewModel.changeFixedNote("안장 4칸")

            viewModel.merge(legExtension.id)
            writes.run { }
            assertNull(viewModel.refusal.value)
            shown { it.fixedNote == "안장 4칸" }
            assertEquals(setOf(legPress, legExtension), catalog.observeAll().first().toSet())

            execute("DROP TRIGGER refuse")
            // The page learns of the failure a moment after it, and until then does nothing
            while (catalog.observeAll().first().size > 1) viewModel.merge(legExtension.id)
            viewModel.state.first { it == ExerciseState.Merged(legExtension.id) }
            assertEquals("안장 4칸", saved().fixedNote)
        }

    @Test
    fun `a typed Fixed Note moves to the other one, also when it could not be saved`() = runTest {
        catalog.save(legPress)
        catalog.save(legExtension)
        shown { true }
        execute(
            "CREATE TRIGGER refuse BEFORE UPDATE ON exercise WHEN OLD.id = '${legPress.id}' " +
                "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
        )
        viewModel.changeFixedNote("안장 4칸")
        writes.failure.first { it != null }

        viewModel.merge(legExtension.id)

        viewModel.state.first { it == ExerciseState.Merged(legExtension.id) }
        assertEquals("안장 4칸", saved().fixedNote)
    }

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    private suspend fun use(exercise: Exercise) {
        workouts.edit(monday) { Workout(monday).add(exercise) }
    }

    /** The page as soon as it is as [expected]. */
    private suspend fun shown(expected: (ExerciseState.Shown) -> Boolean) =
        viewModel.state.filterIsInstance<ExerciseState.Shown>().first(expected)

    private suspend fun saved() = catalog.observeAll().first().single()
}
