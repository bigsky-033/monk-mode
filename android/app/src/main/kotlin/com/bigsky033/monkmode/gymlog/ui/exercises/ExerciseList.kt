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
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.TextInputState
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput

/**
 * The Exercises with a search, which also offers to create one of the [types] that is not there yet. With [onPick], the
 * user chooses one of them, and creating one also chooses it.
 */
@Composable
fun ExerciseList(
    state: ExercisesState,
    onSearch: (String) -> Unit,
    onPick: ((Exercise) -> Unit)? = null,
    types: List<ExerciseType> = ExerciseType.entries
) {
    val searchText = rememberTextInput(state.searchText, onChange = onSearch)
    var newName by rememberSaveable { mutableStateOf<String?>(null) }

    Exercises(state, searchText, onPick, onCreate = { newName = it })
    newName?.let { name ->
        CreateExerciseSheet(
            name = name,
            types = types,
            onCreated = {
                newName = null
                if (onPick != null) onPick(it) else searchText.clear()
            },
            onClose = { newName = null }
        )
    }
}

@Composable
private fun Exercises(
    state: ExercisesState,
    searchText: TextInputState,
    onPick: ((Exercise) -> Unit)?,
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
        items(state.search.found, key = Exercise::id) { exercise ->
            ExerciseRow(exercise, onClick = onPick?.let { { it(exercise) } })
        }
        if (newName != null) {
            item(key = "create") { CreateRow(newName, onClick = { onCreate(newName) }) }
        }
    }
}

@Composable
private fun ExerciseRow(exercise: Exercise, onClick: (() -> Unit)?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
            .heightIn(min = 60.dp)
            .padding(vertical = 8.dp),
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
