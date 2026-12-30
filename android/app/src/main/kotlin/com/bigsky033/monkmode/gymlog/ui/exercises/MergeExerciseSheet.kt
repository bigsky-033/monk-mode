package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.ui.Sheet

/** Lets the user choose the Exercise that the [removed] one is merged into, and asks before [onMerge]. */
@Composable
fun MergeExerciseSheet(removed: Exercise, onMerge: (into: Exercise) -> Unit, onClose: () -> Unit) {
    Sheet(stringResource(R.string.merge_choose), onClose) {
        val viewModel =
            hiltViewModel<MergeExerciseViewModel, MergeExerciseViewModel.Factory> {
                it.create(removed)
            }
        val state by viewModel.state.collectAsStateWithLifecycle()

        ExerciseList(
            state = state.others,
            onSearch = viewModel::search,
            onTap = viewModel::choose,
            emptyText = when {
                !state.isNothingFound -> null
                state.others.searchText.isBlank() -> stringResource(R.string.merge_no_other)
                else -> stringResource(R.string.merge_nothing_found)
            },
            whyNot = { other -> state.problems[other.id]?.text(other) }
        )
        state.chosen?.let { into ->
            MergeExerciseDialog(
                removed = removed,
                into = into,
                onConfirm = {
                    onClose()
                    onMerge(into)
                },
                onClose = { viewModel.choose(null) }
            )
        }
    }
}
