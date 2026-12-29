package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.domain.Workout
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CalendarState {
    /** While the database is read. */
    data object Loading : CalendarState

    data class NoWorkout(val date: LocalDate) : CalendarState

    data class Logging(val date: LocalDate) : CalendarState
}

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val workouts: WorkoutStore,
    private val clock: Clock
) : ViewModel() {
    private val shown = MutableStateFlow<ShownWorkout?>(null)
    private var following: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<CalendarState> = shown.filterNotNull()
        .flatMapLatest { shown -> shown.workout.map { stateOf(shown.date, it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendarState.Loading)

    private fun stateOf(date: LocalDate, workout: Workout?) =
        if (workout == null) CalendarState.NoWorkout(date) else CalendarState.Logging(date)

    /** Chooses the date. Only when the screen comes to the front, so it never changes under the user's hands. */
    fun comeToFront() = viewModelScope.launch { show(workouts.currentDate()) }

    private fun show(date: LocalDate) {
        if (shown.value?.date == date) return
        following?.cancel()
        following = viewModelScope.launch {
            val workout = ShownWorkout(date, workouts, viewModelScope)
            workout.load()
            shown.value = workout
            workout.follow()
        }
    }

    private var starting: Job? = null

    /** Starts a Workout today, also when midnight has passed since the date was chosen. */
    fun startEmpty() {
        if (starting?.isActive == true) return
        starting = viewModelScope.launch {
            val today = LocalDate.now(clock)
            workouts.edit(today) { it ?: Workout(today) }.onSuccess { show(today) }
        }
    }
}
