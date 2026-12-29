package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.addTag
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.removeTag
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class ExercisesViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val database = inMemoryDatabase()
    private val catalog = CatalogStore(database, WriteQueue())
    private val viewModel = ExercisesViewModel(SavedStateHandle(), catalog)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `says that the catalog is empty, but only after reading it`() = runTest {
        assertFalse(viewModel.state.value.isCatalogEmpty)

        viewModel.state.first { it.isCatalogEmpty }
    }

    @Test
    fun `shows a new Exercise at once`() = runTest {
        viewModel.state.first { it.isCatalogEmpty }

        catalog.save(newExercise("Plank", ExerciseType.Time, WeightUnit.Kg))

        val state = viewModel.state.first { !it.isCatalogEmpty && it.search.found.isNotEmpty() }
        assertEquals(listOf("Plank"), state.search.found.map { it.name })
    }

    @Test
    fun `a catalog with only hidden Exercises looks empty`() = runTest {
        val plank = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)
        catalog.save(plank.copy(hidden = true))

        assertEquals(emptyList(), viewModel.state.first { it.isCatalogEmpty }.search.found)
    }

    @Test
    fun `a Tag shows only the Exercises that have it, together with the search`() = runTest {
        saveTagged("백 스쿼트" to "하체", "덤벨 로우" to "등", "덤벨 런지" to "하체")
        viewModel.state.first { it.tags == listOf("등", "하체") }

        viewModel.filter("하체")
        assertEquals(listOf("덤벨 런지", "백 스쿼트"), viewModel.state.first { it.tag != null }.names)

        viewModel.search("덤벨")
        val both = viewModel.state.first { it.names.size == 1 }
        assertEquals(listOf("덤벨 런지"), both.names)
        assertTrue(both.hasMoreWithoutTag)

        viewModel.filter(null)
        assertFalse(viewModel.state.first { it.names.size == 2 }.hasMoreWithoutTag)
    }

    @Test
    fun `a name that only another Tag has is not offered for a new Exercise`() = runTest {
        saveTagged("백 스쿼트" to "하체", "덤벨 로우" to "등")
        viewModel.filter("등")
        viewModel.search("백스쿼트")

        val state = viewModel.state.first { it.hasMoreWithoutTag }
        assertEquals(emptyList(), state.names)
        assertNull(state.search.newName)
    }

    @Test
    fun `shows all when the last Exercise with the Tag loses it or is hidden`() = runTest {
        val (squat, row) = saveTagged("백 스쿼트" to "하체", "덤벨 로우" to "등")
        viewModel.filter("하체")
        viewModel.state.first { it.names == listOf("백 스쿼트") }

        catalog.edit(squat.id) { it.removeTag("하체") }
        val withoutTag = viewModel.state.first { it.names.size == 2 }
        assertNull(withoutTag.tag)
        assertEquals(listOf("등"), withoutTag.tags)

        // Another Exercise with the Tag does not bring the filter back
        catalog.edit(row.id) { it.addTag("하체") }
        val withTagAgain = viewModel.state.first { it.tags == listOf("등", "하체") }
        assertNull(withTagAgain.tag)
        assertEquals(2, withTagAgain.names.size)
        catalog.edit(row.id) { it.removeTag("하체") }

        viewModel.filter("등")
        viewModel.state.first { it.names == listOf("덤벨 로우") }
        catalog.edit(row.id) { it.copy(hidden = true) }
        val withHidden = viewModel.state.first { it.names == listOf("백 스쿼트") }
        assertEquals(emptyList(), withHidden.tags)
    }

    private suspend fun saveTagged(vararg exercises: Pair<String, String>) =
        exercises.map { (name, tag) ->
            newExercise(name, ExerciseType.WeightAndReps, WeightUnit.Kg).addTag(tag)
                .also { catalog.save(it).getOrThrow() }
        }

    private val ExercisesState.names get() = search.found.map { it.name }

    @Test
    fun `shows only what the search finds`() = runTest {
        catalog.save(newExercise("Plank", ExerciseType.Time, WeightUnit.Kg))
        catalog.save(newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg))

        viewModel.search("legpress")

        val state = viewModel.state.first { it.search.found.isNotEmpty() }
        assertEquals(listOf("Leg Press"), state.search.found.map { it.name })
    }
}
