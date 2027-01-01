package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.BackupImports
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import com.bigsky033.monkmode.gymlog.data.ExportKind
import com.bigsky033.monkmode.gymlog.data.TableMaker
import com.bigsky033.monkmode.gymlog.data.contentOf
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.Period
import com.bigsky033.monkmode.gymlog.domain.hasPerformedSets
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TableExportState(
    /** Null for everything. */
    val period: Period? = null,
    /** Whether there is nothing to export. While the gym log is being read, nobody knows, and it is false. */
    val isEmpty: Boolean = false
)

/** The Period of a Table Export, and its way out of the app. */
@HiltViewModel
class TableExportViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val tables: TableMaker,
    files: ExportFiles,
    imports: BackupImports
) : ViewModel() {
    /** The two dates of the [period]. */
    private val dates = saved.getMutableStateFlow<Pair<LocalDate, LocalDate>?>("dates", null)
    private val period get() = dates.value.toPeriod()

    /** Null when it could not be read. Then an export fails, too, and that tells the user. */
    private val log = viewModelScope.async<Backup?> {
        runCatching { tables.log() }.getOrNull()
    }
    private var choosingDates: Job? = null

    val state: StateFlow<TableExportState> =
        combine(dates, log::await.asFlow().onStart { emit(null) }) { dates, log ->
            val period = dates.toPeriod()
            TableExportState(period, isEmpty = log?.hasPerformedSets(period) == false)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, TableExportState(period))

    val export = ExportByHand(ExportKind.Table, viewModelScope, files, imports) {
        val period = period
        FileToExport(tables.fileName(period)) { contentOf(tables.text(period)) }
    }

    fun chooseEverything() {
        choosingDates?.cancel()
        dates.value = null
    }

    /** Starts with the date of the first Workout and today. */
    fun chooseDates() {
        if (dates.value != null) return
        choosingDates?.cancel()
        choosingDates = viewModelScope.launch {
            val first = log.await()?.workouts?.minOfOrNull { it.workout.date }
            val today = tables.today()
            // The clock of the phone can have been wrong
            dates.value = minOf(first ?: today, today) to today
        }
    }

    /** A date after the last one changes nothing. */
    fun changeFirst(date: LocalDate) =
        dates.update { if (it != null && date <= it.second) date to it.second else it }

    /** A date before the first one changes nothing. */
    fun changeLast(date: LocalDate) =
        dates.update { if (it != null && date >= it.first) it.first to date else it }
}

private fun Pair<LocalDate, LocalDate>?.toPeriod() = this?.let { Period(it.first, it.second) }
