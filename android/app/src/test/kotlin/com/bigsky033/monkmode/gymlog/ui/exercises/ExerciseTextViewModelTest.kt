package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class ExerciseTextViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val legCurl = newExercise("Leg Curl", ExerciseType.WeightAndReps, WeightUnit.Kg)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `half of a new name changes nothing, only the button does`() = runTest {
        val viewModel = typing(ExerciseText.Name)
        assertEquals("Leg Press", viewModel.state.value.text)

        viewModel.change("Leg P")
        writes.run { }
        assertEquals(legPress, saved())

        viewModel.change("Leg Press 45°")
        viewModel.save()
        viewModel.state.first { it.isSaved }
        assertEquals(legPress.copy(name = "Leg Press 45°"), saved())
    }

    @Test
    fun `an empty text cannot be saved`() = runTest {
        val viewModel = typing(ExerciseText.Name)
        listOf("", " ", "\u3000").forEach {
            viewModel.change(it)
            assertFalse(viewModel.state.value.canSave)
            viewModel.save()
        }

        writes.run { }
        assertEquals(legPress, saved())
        assertFalse(viewModel.state.value.isSaved)
    }

    @Test
    fun `says which Exercise has the name, until the text changes`() = runTest {
        val viewModel = typing(ExerciseText.Name)

        viewModel.change("legcurl")
        viewModel.save()

        val refused = viewModel.state.first { it.nameTakenBy != null }
        assertEquals(legCurl, refused.nameTakenBy)
        assertFalse(refused.isSaved)
        assertEquals(legPress, saved())

        viewModel.change("legcurl 2")
        assertNull(viewModel.state.value.nameTakenBy)
    }

    @Test
    fun `shows a hidden Exercise with the name again, and changes nothing else`() = runTest {
        val viewModel = typing(ExerciseText.Name)
        catalog.edit(legCurl.id) { it.copy(hidden = true) }
        viewModel.change("Leg Curl")
        viewModel.save()
        viewModel.state.first { it.nameTakenBy == legCurl.copy(hidden = true) }

        viewModel.showAgain()

        val state = viewModel.state.first { it.nameTakenBy == legCurl }
        assertFalse(state.isSaved)
        assertEquals(setOf(legPress, legCurl), catalog.observeAll().first().toSet())
    }

    @Test
    fun `adds an Alias behind the ones that are there`() = runTest {
        listOf("레그 프레스", " 다리 밀기 ").forEach { alias ->
            val viewModel = typing(ExerciseText.Alias)
            assertEquals("", viewModel.state.value.text)
            viewModel.change(alias)
            viewModel.save()
            viewModel.state.first { it.isSaved }
        }

        assertEquals(legPress.copy(aliases = listOf("레그 프레스", "다리 밀기")), saved())
    }

    @Test
    fun `a second quick tap on the button does nothing`() = runTest {
        val viewModel = typing(ExerciseText.Alias)
        viewModel.change("레그 프레스")

        repeat(2) { viewModel.save() }
        viewModel.state.first { it.isSaved }
        viewModel.save()

        writes.run { }
        // Otherwise it would find its own new Alias, and say that the name is taken
        assertNull(viewModel.state.value.nameTakenBy)
        assertEquals(legPress.copy(aliases = listOf("레그 프레스")), saved())
    }

    @Test
    fun `an Alias cannot be a name that an Exercise has already, also not its own`() = runTest {
        val viewModel = typing(ExerciseText.Alias)

        listOf("leg curl" to legCurl.id, "legpress" to legPress.id).forEach { (alias, owner) ->
            viewModel.change(alias)
            viewModel.save()
            assertEquals(owner, viewModel.state.first { it.nameTakenBy != null }.nameTakenBy?.id)
            viewModel.waitUntilDone()
        }

        assertEquals(legPress, saved())
    }

    @Test
    fun `a new Tag takes the spelling that the catalog has already`() = runTest {
        catalog.save(legCurl.copy(tags = setOf("Leg day")))

        listOf(" Machine ", "LEGDAY", "machine").forEach { tag ->
            val viewModel = typing(ExerciseText.Tag)
            viewModel.change(tag)
            viewModel.save()
            viewModel.state.first { it.isSaved }
        }

        assertEquals(setOf("Leg day", "Machine"), saved().tags)
    }

    @Test
    fun `keeps the text when Android ends the app`() = runTest {
        val savedState = SavedStateHandle()
        typing(ExerciseText.Name, savedState).change("Leg P")

        assertEquals("Leg P", typing(ExerciseText.Name, savedState).state.value.text)
    }

    @Test
    fun `keeps the text when it could not be saved`() = runTest {
        val viewModel = typing(ExerciseText.Name)
        viewModel.change("Leg Press 45°")
        val typed = viewModel.state.value
        database.close()

        viewModel.save()
        writes.failure.first { it != null }

        assertEquals(typed, viewModel.state.value)
    }

    /** With two Exercises in the catalog, the first one on its page. */
    private suspend fun typing(
        kind: ExerciseText,
        savedState: SavedStateHandle = SavedStateHandle()
    ): ExerciseTextViewModel {
        catalog.save(legPress)
        catalog.save(legCurl)
        return ExerciseTextViewModel(legPress, kind, savedState, catalog)
    }

    private suspend fun saved() = catalog.observeAll().first().single { it.id == legPress.id }
}
