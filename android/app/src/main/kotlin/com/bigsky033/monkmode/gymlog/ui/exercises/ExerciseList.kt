package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.sortedTags
import com.bigsky033.monkmode.gymlog.ui.OptionChip
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.TextInputState
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput

/**
 * The Exercises with a search, which also offers to create one that is not there yet. Without [onCreated], creating one
 * ends the search and the filter, so that it is visible in the list.
 *
 * The [emptyText] is there instead of Exercises. An Exercise for which [whyNot] has a text shows it, and cannot be tapped.
 */
@Composable
fun ExerciseList(
    state: ExercisesState,
    onSearch: (String) -> Unit,
    onTap: (Exercise) -> Unit,
    onFilter: (tag: String?) -> Unit = {},
    onCreated: ((Exercise) -> Unit)? = null,
    emptyText: String? = stringResource(R.string.exercises_empty)
        .takeIf { state.isCatalogEmpty && state.search.newName == null },
    whyNot: @Composable (Exercise) -> String? = { null }
) {
    val searchText = rememberTextInput(state.searchText, onChange = onSearch)
    var newName by rememberSaveable { mutableStateOf<String?>(null) }

    Exercises(
        state,
        searchText,
        onTap,
        onFilter,
        onCreate = { newName = it },
        emptyText,
        whyNot
    )
    newName?.let { name ->
        CreateExerciseSheet(
            name = name,
            onCreated = {
                newName = null
                if (onCreated != null) {
                    onCreated(it)
                } else {
                    searchText.clear()
                    onFilter(null)
                }
            },
            onClose = { newName = null }
        )
    }
}

@Composable
private fun Exercises(
    state: ExercisesState,
    searchText: TextInputState,
    onTap: (Exercise) -> Unit,
    onFilter: (tag: String?) -> Unit,
    onCreate: (name: String) -> Unit,
    emptyText: String?,
    whyNot: @Composable (Exercise) -> String?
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
        if (state.tags.isNotEmpty()) {
            item(key = "tags") { TagFilter(state.tags, state.tag, onFilter) }
        }
        if (emptyText != null) {
            item(key = "empty") {
                Text(
                    text = emptyText,
                    modifier = Modifier.padding(vertical = 16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(state.search.found, key = Exercise::id) { exercise ->
            // Not while the screen fades in. It would take the second of two quick taps on Back.
            ExerciseRow(
                exercise,
                onClick = dropUnlessResumed { onTap(exercise) },
                whyNot = whyNot(exercise)
            )
        }
        if (state.hasMoreWithoutTag) {
            item(key = "more") {
                ActionRow(
                    text = stringResource(R.string.exercises_search_all),
                    onClick = { onFilter(null) }
                )
            }
        }
        val newName = state.search.newName
        if (newName != null) {
            item(key = "create") {
                ActionRow(
                    text = stringResource(R.string.exercises_create, newName),
                    onClick = { onCreate(newName) }
                )
            }
        }
    }
}

@Composable
private fun TagFilter(tags: List<String>, selected: String?, onFilter: (tag: String?) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        (listOf(null) + tags).forEach { tag ->
            OptionChip(
                text = tag ?: stringResource(R.string.exercises_all),
                isSelected = tag == selected,
                onClick = { onFilter(tag) },
                modifier = Modifier.semantics { role = Role.RadioButton }
            )
        }
    }
}

@Composable
private fun ExerciseRow(exercise: Exercise, onClick: () -> Unit, whyNot: String?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = whyNot == null, role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        val colors = MaterialTheme.colorScheme
        Text(
            text = exercise.name,
            color = if (whyNot == null) Color.Unspecified else colors.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        val type = (listOf(exercise.typeText()) + exercise.tags.sortedTags()).joinToString(" · ")
        listOfNotNull(type, whyNot).forEach {
            Text(
                text = it,
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
    HorizontalDivider()
}

@Composable
private fun ActionRow(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
}
