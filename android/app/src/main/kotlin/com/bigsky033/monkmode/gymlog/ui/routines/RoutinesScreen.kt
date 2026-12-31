package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.ui.MenuButton
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle
import com.bigsky033.monkmode.gymlog.ui.hasJustChanged
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps

@Composable
fun RoutinesScreen(
    onOpen: (routineId: String) -> Unit,
    viewModel: RoutinesViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column {
        ScreenTitle(stringResource(R.string.tab_routines))
        state?.let { Routines(it, viewModel, onOpen) }
    }
    RoutineNameSheet(
        draft = viewModel.newName,
        title = stringResource(R.string.routines_new),
        button = stringResource(R.string.routines_create),
        onSave = viewModel::create,
        onSaved = onOpen
    )
}

@Composable
private fun Routines(
    routines: List<Routine>,
    viewModel: RoutinesViewModel,
    onOpen: (routineId: String) -> Unit
) {
    var menuOf by rememberSaveable { mutableStateOf<String?>(null) }
    var askedAbout by rememberSaveable { mutableStateOf<String?>(null) }
    // The second tap of a double tap on "Delete" would open another one
    val hasSomethingMoved = hasJustChanged(routines.map { it.id })
    LazyColumn(
        modifier = Modifier.ignoreTaps(hasSomethingMoved),
        contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (routines.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.routines_empty),
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(routines, key = Routine::id) {
            RoutineCard(it, onOpen = { onOpen(it.id) }, onMenu = { menuOf = it.id })
        }
        item(key = "new") {
            TextButton(
                onClick = { viewModel.newName.start() },
                modifier = Modifier.heightIn(min = 48.dp),
                // In line with the cards
                contentPadding = PaddingValues()
            ) {
                Text(stringResource(R.string.routines_new_button))
            }
        }
    }
    routines.find { it.id == menuOf }?.let {
        RoutineMenu(
            routine = it,
            place = routines.indexOf(it) + 1,
            count = routines.size,
            viewModel = viewModel,
            onDelete = { askedAbout = it.id },
            onClose = { menuOf = null }
        )
    }
    routines.find { it.id == askedAbout }?.let {
        DeleteRoutineDialog(
            name = it.name,
            onConfirm = { viewModel.delete(it.id) },
            onClose = { askedAbout = null }
        )
    }
}

@Composable
private fun RoutineCard(routine: Routine, onOpen: () -> Unit, onMenu: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceBright,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = routine.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val count = routine.entries.size
                Text(
                    text = pluralStringResource(R.plurals.routines_exercises, count, count),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            MenuButton(routine.name, onMenu)
        }
    }
}
