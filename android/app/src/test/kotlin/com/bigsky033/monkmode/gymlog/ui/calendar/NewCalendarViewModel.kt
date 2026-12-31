package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.FinishedWorkouts
import com.bigsky033.monkmode.gymlog.data.GymLogDatabase
import com.bigsky033.monkmode.gymlog.data.InMemorySettings
import com.bigsky033.monkmode.gymlog.data.RestTimer
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.SettingsStore
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import java.time.Clock

/** With stores of its own, as in the app. With the same [saved] and [settings], it is the one after a restart. */
fun newCalendarViewModel(
    database: GymLogDatabase,
    writes: WriteQueue,
    clock: Clock,
    saved: SavedStateHandle = SavedStateHandle(),
    settings: SettingsStore = SettingsStore(InMemorySettings(), writes),
    finished: FinishedWorkouts = FinishedWorkouts()
): CalendarViewModel {
    val workouts = WorkoutStore(database, writes, clock)
    return CalendarViewModel(
        saved,
        workouts,
        CatalogStore(database, writes),
        RoutineStore(database, writes),
        RestTimer(settings, workouts, clock),
        finished,
        clock
    )
}
