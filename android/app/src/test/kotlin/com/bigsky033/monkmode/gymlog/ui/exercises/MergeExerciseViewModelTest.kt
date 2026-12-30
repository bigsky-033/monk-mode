package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.MergeProblem
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class MergeExerciseViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val database = inMemoryDatabase()
    private val catalog = CatalogStore(database, WriteQueue())
    private val savedState = SavedStateHandle()
    private val removed = newExercise("바벨 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
    private val boxJump = newExercise("박스 점프", ExerciseType.Reps, WeightUnit.Kg)
    private val deadlift = newExercise("데드리프트", ExerciseType.WeightAndReps, WeightUnit.Kg)
        .copy(aliases = listOf("deadlift"))
    private val curls = newSuperset(
        "프리처 컬 + 해머 컬",
        listOf("프리처", "해머").map { partOf(ExerciseType.WeightAndReps, WeightUnit.Kg, it) }
    )
    private val viewModel by lazy { sheet() }

    private fun sheet() = MergeExerciseViewModel(removed, savedState, catalog)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `finds all others, first those that fit, and says why the rest does not`() = merging {
        val state = shown { it.others.search.found.size == 5 }

        // In the order of their names, "박스 점프" would be the second one
        val names = listOf("데드리프트", "백 스쿼트", "박스 점프", "에어 스쿼트", "프리처 컬 + 해머 컬")
        assertEquals(names, state.names)
        val problems = mapOf(
            boxJump.id to MergeProblem.Types,
            airSquat.id to MergeProblem.Types,
            curls.id to MergeProblem.PartCount
        )
        assertEquals(problems, state.problems)
        assertFalse(state.isNothingFound)
    }

    @Test
    fun `the search looks into Aliases, and offers no new Exercise`() = merging {
        viewModel.search("스쿼트")
        assertEquals(listOf("백 스쿼트", "에어 스쿼트"), shown { it.names.size == 2 }.names)

        viewModel.search("deadl")
        assertNull(shown { it.names == listOf("데드리프트") }.others.search.newName)

        // Its own name
        viewModel.search("바벨 스쿼트")
        assertNull(shown { it.isNothingFound }.others.search.newName)
    }

    @Test
    fun `a hidden Exercise is not there until it is shown again`() = merging {
        catalog.edit(squat.id) { it.copy(hidden = true) }
        shown { squat.name !in it.names && it.names.size == 4 }

        catalog.edit(squat.id) { it.copy(hidden = false) }
        shown { squat.name in it.names }
    }

    @Test
    fun `asks about the chosen one, also in a new process, until the user does not want it`() =
        merging {
            viewModel.choose(squat)
            shown { it.chosen == squat }
            assertEquals(squat, sheet().state.first { it.chosen != null }.chosen)

            viewModel.choose(null)
            shown { it.chosen == null }
        }

    @Test
    fun `never asks about one that does not fit`() = merging {
        viewModel.choose(airSquat)

        assertNull(shown { airSquat.id in it.problems }.chosen)
    }

    private fun merging(test: suspend () -> Unit) = runTest {
        listOf(removed, squat, airSquat, boxJump, deadlift, curls)
            .forEach { catalog.save(it).getOrThrow() }
        test()
    }

    private suspend fun shown(expected: (MergeExerciseState) -> Boolean) =
        viewModel.state.first(expected)

    private val MergeExerciseState.names get() = others.search.found.map { it.name }
}
