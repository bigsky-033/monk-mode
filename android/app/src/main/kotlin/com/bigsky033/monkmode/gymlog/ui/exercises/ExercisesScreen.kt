package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput

@Composable
fun ExercisesScreen(viewModel: ExercisesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val searchText = rememberTextInput(state.searchText, viewModel::search)
    var newName by rememberSaveable { mutableStateOf<String?>(null) }

    Column {
        ScreenTitle(stringResource(R.string.tab_exercises))
        Exercises(state, searchText, onCreate = { newName = it })
    }
    newName?.let { name ->
        CreateExerciseSheet(
            name = name,
            onCreated = {
                newName = null
                searchText.clearText()
            },
            onClose = { newName = null }
        )
    }
}

@Composable
private fun Exercises(
    state: ExercisesState,
    searchText: TextFieldState,
    onCreate: (name: String) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        item(key = "search") {
            TextInput(
                text = searchText,
                modifier = Modifier.padding(bottom = 8.dp),
                label = stringResource(R.string.exercises_search),
                imeAction = ImeAction.Search
            )
        }
        val newName = state.search.newName
        if (state.isCatalogEmpty && newName == null) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.exercises_empty),
                    modifier = Modifier.padding(vertical = 16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(state.search.found, key = Exercise::id) { ExerciseRow(it) }
        if (newName != null) {
            item(key = "create") { CreateRow(newName, onClick = { onCreate(newName) }) }
        }
    }
}

@Composable
private fun ExerciseRow(exercise: Exercise) {
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(exercise.name, fontWeight = FontWeight.SemiBold)
        Text(
            text = exercise.parts.map { stringResource(it.type.label) }.joinToString(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
    }
    HorizontalDivider()
}

@Composable
private fun CreateRow(name: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = stringResource(R.string.exercises_create, name),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
}
