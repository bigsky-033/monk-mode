package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle

@Composable
fun ExercisesScreen(onOpen: (Exercise) -> Unit, viewModel: ExercisesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column {
        ScreenTitle(stringResource(R.string.tab_exercises))
        ExerciseList(
            state,
            onSearch = viewModel::search,
            onTap = onOpen,
            onFilter = viewModel::filter
        )
    }
}
