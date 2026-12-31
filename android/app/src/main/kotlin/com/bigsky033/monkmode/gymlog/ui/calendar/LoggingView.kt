package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ValueColumn
import com.bigsky033.monkmode.gymlog.domain.ValueType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.fitsOneRow
import com.bigsky033.monkmode.gymlog.domain.get
import com.bigsky033.monkmode.gymlog.domain.minutesAndSeconds
import com.bigsky033.monkmode.gymlog.domain.partNameOf
import com.bigsky033.monkmode.gymlog.domain.setNumbers
import com.bigsky033.monkmode.gymlog.domain.unitOf
import com.bigsky033.monkmode.gymlog.ui.MenuButton
import com.bigsky033.monkmode.gymlog.ui.NoteInput
import com.bigsky033.monkmode.gymlog.ui.NumberInput
import com.bigsky033.monkmode.gymlog.ui.SmallText
import com.bigsky033.monkmode.gymlog.ui.TextInputState
import com.bigsky033.monkmode.gymlog.ui.exercises.PickExerciseSheet
import com.bigsky033.monkmode.gymlog.ui.hasJustOpened
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput
import com.bigsky033.monkmode.gymlog.ui.shortName
import com.bigsky033.monkmode.gymlog.ui.spaceForMessage
import com.bigsky033.monkmode.gymlog.ui.spokenName
import kotlinx.coroutines.launch

/**
 * The Workout in progress. One entry is open, and the others are one line. [onMenu] opens the menu of an entry or of a Set,
 * and [onHistory] the history of the open Exercise.
 */
@Composable
fun LoggingView(
    state: CalendarState.Logging,
    viewModel: CalendarViewModel,
    onMenu: (id: String) -> Unit,
    onHistory: (exerciseId: String) -> Unit
) {
    val density = LocalDensity.current
    val field = with(density) { FieldHeight.toPx() }
    val spaceBelow = with(density) { maxOf(SpaceBelowField, spaceForMessage()).toPx() }
    val openCard = rememberOpenCard(state.entries)
    CompositionLocalProvider(
        LocalBringIntoViewSpec provides
            remember(field, spaceBelow) { WithSpaceBelow(field, spaceBelow) }
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 8.dp, end = 8.dp, bottom = spaceForMessage())
        ) {
            state.entries.forEach {
                key(it.entry.id) {
                    if (it.isOpen) {
                        OpenEntry(
                            state = it,
                            viewModel = viewModel,
                            onMenu = onMenu,
                            onHistory = onHistory,
                            modifier = Modifier.bringIntoViewRequester(openCard)
                        )
                    } else {
                        ClosedEntry(it, viewModel::open)
                    }
                }
            }
            OutlinedButton(
                onClick = viewModel::startAdding,
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 16.dp)
                    .heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.logging_add_exercise_button))
            }
            // A text with the focus stays as it is, and must not become the note of another date
            key(state.date) {
                NoteInput(
                    note = state.note,
                    label = stringResource(R.string.logging_note_of_day),
                    onChange = { viewModel.changeNote(state.date, it) },
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }
    }
    if (state.isAdding) {
        // After a restart on another date, the search of that one would still have the old text without the key
        key(state.date) {
            PickExerciseSheet(
                title = stringResource(R.string.logging_add_exercise),
                onPick = viewModel::add,
                onClose = viewModel::stopAdding
            )
        }
    }
}

/**
 * The menu of the entry or the Set with this [id]. Every date needs it, also one without [entries]: a menu that was open
 * when Android has ended the app must end there, too. Otherwise it would come back together with its Workout.
 */
@Composable
fun LoggingMenu(
    entries: List<EntryState>,
    id: String?,
    viewModel: CalendarViewModel,
    onHistory: (exerciseId: String) -> Unit,
    onSwap: (entryId: String) -> Unit,
    onClose: () -> Unit
) {
    if (id == null) return
    val state = entries.find { state ->
        state.entry.id == id || state.entry.sets.any { it.id == id }
    }
    // Another date is shown now, such as after midnight
    if (state == null) return onClose()
    val set = state.entry.sets.find { it.id == id }
    if (set == null) {
        val place = entries.indexOf(state) + 1
        EntryMenu(
            state = state,
            place = place,
            count = entries.size,
            viewModel = viewModel,
            onHistory = { onHistory(state.exercise.id) },
            onSwap = { onSwap(id) },
            onClose = onClose
        )
    } else {
        SetMenu(state, set, viewModel, onClose)
    }
}

/** Chooses the Exercise that comes instead of the entry with this [id]. Every date needs it, for the same reason. */
@Composable
fun SwapSheet(
    entries: List<EntryState>,
    id: String?,
    viewModel: CalendarViewModel,
    onClose: () -> Unit
) {
    if (id == null) return
    var isPicked by remember { mutableStateOf(false) }
    // Another date is shown now, as for a menu. After the swap the entry can be gone, too, but the sheet still moves out.
    if (!isPicked && entries.none { it.entry.id == id }) return onClose()
    // Like each date, each entry has a search of its own
    key(id) {
        PickExerciseSheet(
            title = stringResource(R.string.logging_swap),
            onPick = {
                isPicked = true
                viewModel.swap(id, it)
            },
            onClose = onClose
        )
    }
}

/**
 * Brings the open one of the [entries] into view when it has opened or moved, or when the entry that was open above it
 * has closed. Nothing moves when the user only comes back from another screen.
 *
 * It belongs to the view and not to the entry, like the scroll position. So Android restores both of them together.
 */
@Composable
private fun rememberOpenCard(entries: List<EntryState>): BringIntoViewRequester {
    val card = remember { BringIntoViewRequester() }
    val index = entries.indexOfFirst { it.isOpen }
    val id = entries.getOrNull(index)?.entry?.id
    // With the phone turned, the same scroll position shows something else
    val place = Triple(id, index, LocalWindowInfo.current.containerSize.width)
    var placeBefore by rememberSaveable { mutableStateOf<Triple<String?, Int, Int>?>(null) }
    LaunchedEffect(id, index) {
        if (place != placeBefore) card.bringIntoView()
        placeBefore = place
    }
    return card
}

private val FieldHeight = 48.dp

/** Room for the next row and "Add set". */
private val SpaceBelowField = 110.dp

/**
 * Scrolls a bit further than needed, so that what the user needs next is not hidden behind the keyboard.
 */
private class WithSpaceBelow(private val field: Float, private val space: Float) :
    BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // While the user types, only the line in the middle of the field asks for it
        val around = ((field - size) / 2).coerceAtLeast(0f)
        val top = offset - around
        val hiddenBelow = offset + size + around + space - containerSize
        // The top matters most when not everything fits
        return if (top < 0) top else hiddenBelow.coerceIn(0f, top)
    }
}

@Composable
private fun ClosedEntry(state: EntryState, onOpen: (entryId: String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onOpen(state.entry.id) }
            .heightIn(min = 56.dp)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExerciseName(state, Modifier.weight(1f))
        Progress(state)
    }
    HorizontalDivider(Modifier.padding(horizontal = 8.dp))
}

@Composable
private fun ExerciseName(state: EntryState, modifier: Modifier) {
    Text(
        text = state.exercise.name,
        modifier = modifier.padding(end = 8.dp),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun Progress(state: EntryState) {
    val performed = state.entry.sets.count { it.performed }
    val all = state.entry.sets.size
    val description = stringResource(R.string.logging_progress, performed, all)
    val isDone = performed == all
    Text(
        text = if (isDone) "$performed/$all ✓" else "$performed/$all",
        modifier = Modifier.semantics { contentDescription = description },
        color = with(MaterialTheme.colorScheme) { if (isDone) primary else onSurfaceVariant },
        fontWeight = if (isDone) FontWeight.Bold else null,
        style = MaterialTheme.typography.bodyLarge
    )
}

@Composable
private fun OpenEntry(
    state: EntryState,
    viewModel: CalendarViewModel,
    onMenu: (id: String) -> Unit,
    onHistory: (exerciseId: String) -> Unit,
    modifier: Modifier
) {
    val focus = LocalFocusManager.current
    var isCardOnScreen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { isCardOnScreen = true }
    Surface(
        modifier = modifier.padding(vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(Modifier.padding(vertical = 4.dp)) {
            Row(
                modifier = Modifier.padding(horizontal = CardPadding).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExerciseName(
                    state,
                    Modifier
                        .weight(1f)
                        // The first of two quick taps on the name has opened the entry, and is not meant for this
                        .ignoreTaps(hasJustOpened())
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            onClickLabel = stringResource(R.string.history_see_on_tap),
                            role = Role.Button,
                            onClick = {
                                // Otherwise the keyboard covers the history until the Workout is gone
                                focus.clearFocus()
                                onHistory(state.exercise.id)
                            }
                        )
                        .semantics { heading() }
                        .heightIn(min = 48.dp)
                        .wrapContentHeight()
                )
                MenuButton(state.exercise.name) {
                    onMenu(state.entry.id)
                }
            }
            val colors = MaterialTheme.colorScheme
            EntryText(state.exercise.fixedNote.trim(), colors.onSurfaceVariant)
            EntryText(state.entry.note, colors.onSurface)
            val columns = state.exercise.columns
            if (columns.isNotEmpty()) {
                ColumnNames(state) {
                    // First, because a number with the focus stays as it is
                    focus.clearFocus()
                    viewModel.switchUnit(state.entry.id, it)
                }
            }
            state.entry.sets.zip(state.entry.setNumbers).forEach { (set, number) ->
                key(set.id) {
                    // Added, or brought back with Undo. The first Sets come together with the card.
                    val isLater = remember { isCardOnScreen }
                    val row = remember { BringIntoViewRequester() }
                    LaunchedEffect(Unit) { if (isLater) row.bringIntoView() }
                    Column(Modifier.bringIntoViewRequester(row)) {
                        // Without it, the lines of the Sets would run into each other
                        val hasLines = !state.exercise.fitsOneRow
                        if (hasLines) HorizontalDivider(Modifier.padding(CardPadding, 3.dp))
                        SetRow(number, set, columns, state, viewModel, onMenu)
                        LabelAndNote(set)
                    }
                }
            }
            // An Exercise that is just done is done once
            if (columns.isNotEmpty()) {
                TextButton(
                    onClick = {
                        focus.clearFocus()
                        viewModel.addSet(state.entry.id)
                    },
                    modifier = Modifier.padding(horizontal = CardPadding)
                ) {
                    Text(stringResource(R.string.logging_add_set))
                }
            }
        }
    }
}

/** Something to read before the Sets, if there is any. */
@Composable
private fun EntryText(text: String, color: Color) {
    if (text.isEmpty()) return
    Text(
        text = text,
        modifier = Modifier.padding(start = CardPadding, end = CardPadding, bottom = 6.dp),
        color = color,
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun ColumnNames(state: EntryState, onSwitchUnit: (ValueColumn) -> Unit) {
    SetLayout(state.exercise, number = {
        ColumnName(stringResource(R.string.logging_set))
    }) { column, modifier ->
        val partName = state.exercise.partNameAbove(column)
        val spokenName = ofPart(
            state.exercise.partNameOf(column),
            stringResource(column.type.spokenName)
        )
        when {
            column.type == ValueType.Weight -> UnitButton(state, column, onSwitchUnit, modifier)

            // As in the mockup, a number without a unit is reps
            partName != null && column.type == ValueType.Reps ->
                PartName(partName, modifier, spokenName)

            // Somebody who thinks of two minutes would type a 2 below the name alone
            partName != null ->
                Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                    PartName(partName, spokenName = spokenName)
                    val unit = stringResource(column.type.shortName)
                    ColumnName(unit, Modifier.semantics { hideFromAccessibility() })
                }

            else -> ColumnName(stringResource(column.type.shortName), modifier, spokenName)
        }
    }
}

/** In a line, the name of the Part is there already. */
private fun Exercise.partNameAbove(column: ValueColumn): String? =
    partNameOf(column).takeIf { fitsOneRow }

/** The name of a weight column. A tap switches the unit. When there is nothing to switch, it looks like any other. */
@Composable
private fun UnitButton(
    state: EntryState,
    column: ValueColumn,
    onClick: (ValueColumn) -> Unit,
    modifier: Modifier
) {
    // For a moment, the Sets have none yet when the weight is new
    val unit = state.entry.unitOf(column) ?: return Spacer(modifier)
    val enabled = state.entry.sets.any { !it.performed }
    val color = with(MaterialTheme.colorScheme) { if (enabled) primary else onSurfaceVariant }
    val label =
        ofPart(state.exercise.partNameOf(column), stringResource(R.string.logging_weight_unit))
    val unitName = stringResource(unit.spokenName)
    val switch = when (unit) {
        WeightUnit.Kg -> R.string.logging_switch_to_lb
        WeightUnit.Lb -> R.string.logging_switch_to_kg
    }
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled, onClickLabel = stringResource(switch), role = Role.Button) {
                onClick(column)
            }
            // A screen reader says it again when it changes
            .semantics { stateDescription = unitName },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Without it, this could be the weight of all Parts
        state.exercise.partNameAbove(column)?.let {
            PartName(it, Modifier.semantics { hideFromAccessibility() })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = unit.symbol,
                // Here, because on the button a screen reader would say it together with the text
                modifier = Modifier.semantics { contentDescription = label },
                color = color,
                fontWeight = if (enabled) FontWeight.Bold else null,
                style = MaterialTheme.typography.bodySmall
            )
            if (enabled) {
                Icon(
                    painter = painterResource(R.drawable.switch_unit),
                    contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp).size(16.dp),
                    tint = color
                )
            }
        }
    }
}

/** A screen reader says the [spokenName] instead, so that a short [name] is clear. */
@Composable
private fun ColumnName(name: String, modifier: Modifier = Modifier, spokenName: String = name) {
    Text(
        text = name,
        modifier = modifier
            // A large text may be a bit wider than its column, but stays in one line
            .wrapContentWidth(unbounded = true)
            .semantics { contentDescription = spokenName },
        maxLines = 1,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun SetRow(
    number: Int,
    set: WorkoutSet,
    columns: List<ValueColumn>,
    state: EntryState,
    viewModel: CalendarViewModel,
    onMenu: (setId: String) -> Unit
) {
    val inputs = columns.associateWith {
        key(it) {
            rememberTextInput(
                savedText = set[it]?.let(it.type::textOf).orEmpty(),
                accepts = it.type::accepts,
                onChange = { text -> viewModel.changeValue(set.id, it, text) }
            )
        }
    }
    val focusRequesters = remember(columns) { columns.associateWith { FocusRequester() } }
    val focus = LocalFocusManager.current

    // Asks the fields, because a ticked Set keeps its number when the user empties one
    fun missingOnScreen() = columns.filter {
        val text = inputs.getValue(it).text.text.toString()
        it.type.isRequired && it.type.parse(text) == null
    }

    val places = remember(columns) { columns.associateWith { BringIntoViewRequester() } }
    val scope = rememberCoroutineScope()
    DisposableEffect(set.id, columns) {
        viewModel.showFields(set.id) {
            val missing = missingOnScreen().firstOrNull()
            // The user can have scrolled away from it. The whole Set would be too high for a small screen.
            if (missing != null) scope.launch { places.getValue(missing).bringIntoView() }
            missing != null
        }
        onDispose { viewModel.hideFields(set.id) }
    }

    // Closes the keyboard after it, so that the next number is not typed into a Set that is done
    fun tick() {
        val isTicked = viewModel.tick(set.id, state.exercise)
        val missing = missingOnScreen().firstOrNull()
        when {
            missing != null -> focusRequesters.getValue(missing).requestFocus()
            isTicked -> focus.clearFocus()
        }
    }

    // Without the tick, an empty field counts. Otherwise, the next tick would bring its old number back.
    fun untick() {
        viewModel.untick(set.id)
        missingOnScreen().forEach { viewModel.changeValue(set.id, it, "") }
    }

    SetLayout(
        exercise = state.exercise,
        modifier = Modifier.padding(vertical = 3.dp),
        number = {
            SetNumber(number, set.warmUp, onMark = { viewModel.markWarmUp(set.id, it) })
        },
        menu = {
            MenuButton(setName(number, set.warmUp)) { onMenu(set.id) }
        },
        tick = {
            Tick(
                isTicked = set.performed,
                label = ofSet(
                    number,
                    set.warmUp,
                    R.string.logging_tick_of_set,
                    R.string.logging_tick
                ),
                onChange = { isTicked -> if (isTicked) tick() else untick() }
            )
        }
    ) { column, modifier ->
        val text = inputs.getValue(column)
        val label = ofSet(number, set.warmUp, column.type.labelInSet, column.type.spokenName)
        NumberInput(
            text = text,
            label = ofPart(state.exercise.partNameOf(column), withUnit(label, state, set, column)),
            modifier = modifier.bringIntoViewRequester(places.getValue(column))
                .focusRequester(focusRequesters.getValue(column)),
            isDone = set.performed,
            hasDecimals = column.type.hasDecimals,
            smallText = otherUnit(state.entry, set, column) ?: timeOf(column.type, text),
            onDone = if (column == columns.last()) ::tick else null
        )
    }
}

/** Below the values of the [set], and only when there is something to show. */
@Composable
private fun LabelAndNote(set: WorkoutSet) {
    if (set.label.isEmpty() && set.note.isEmpty()) return
    val labelStyle =
        SpanStyle(MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
    Text(
        text = buildAnnotatedString {
            withStyle(labelStyle) { append(set.label) }
            if (set.label.isNotEmpty() && set.note.isNotEmpty()) append(" · ")
            append(set.note)
        },
        modifier = Modifier.padding(start = NumberWidth, end = CardPadding, bottom = 6.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium
    )
}

/** For a screen reader, with the number of the Set. */
@get:StringRes
private val ValueType.labelInSet: Int
    get() = when (this) {
        ValueType.Weight -> R.string.logging_weight_of_set
        ValueType.Reps -> R.string.logging_reps_of_set
        ValueType.Seconds -> R.string.logging_seconds_of_set
        ValueType.Minutes -> R.string.logging_minutes_of_set
        ValueType.Speed -> R.string.logging_speed_of_set
        ValueType.Incline -> R.string.logging_incline_of_set
    }

/** Null for a value without a unit, and for a weight that the user has left out. */
private fun WorkoutSet.shownUnitOf(column: ValueColumn): WeightUnit? = unitOf(column).takeIf {
    column.type == ValueType.Weight && (this[column] != null || !performed)
}

/** The unit of a weight, when it is not the one above its [column]. */
@Composable
private fun otherUnit(entry: WorkoutEntry, set: WorkoutSet, column: ValueColumn): SmallText? =
    set.shownUnitOf(column)?.takeIf { it != entry.unitOf(column) }
        ?.let { SmallText(it.symbol, stringResource(it.spokenName)) }

/** Whether not all weights on screen have the same unit. */
private val EntryState.hasMixedUnits: Boolean
    get() = entry.sets.flatMap { set -> exercise.columns.mapNotNull(set::shownUnitOf) }
        .distinct().size > 1

/** With mixed units, a screen reader says the one of every weight. An [otherUnit] says itself. */
@Composable
private fun withUnit(
    label: String,
    state: EntryState,
    set: WorkoutSet,
    column: ValueColumn
): String {
    val unit = set.shownUnitOf(column)?.takeIf {
        state.hasMixedUnits && it == state.entry.unitOf(column)
    }
    return if (unit == null) label else "$label, ${stringResource(unit.spokenName)}"
}

/** What the time on screen means. So it changes with every key. */
@Composable
private fun timeOf(type: ValueType, text: TextInputState): SmallText? {
    val time = type.parse(text.text.text.toString())?.let(type::minutesAndSeconds)
    return time?.let { SmallText(it.text, it.spokenText()) }
}

@Composable
private fun Tick(isTicked: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(TickSize)
            .clip(shape)
            .background(if (isTicked) colors.primary else colors.surfaceContainerLowest)
            .border(2.dp, if (isTicked) colors.primary else colors.outline, shape)
            .toggleable(isTicked, role = Role.Checkbox, onValueChange = onChange)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        if (isTicked) {
            Icon(
                painter = painterResource(R.drawable.tick),
                contentDescription = null,
                tint = colors.onPrimary
            )
        }
    }
}
