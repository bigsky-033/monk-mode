package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.GymLogDatabase
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import java.time.Clock

/** With stores of its own, as in the app. With the same [saved], it is the one after a restart. */
fun newCalendarViewModel(
    database: GymLogDatabase,
    writes: WriteQueue,
    clock: Clock,
    saved: SavedStateHandle = SavedStateHandle()
) = CalendarViewModel(
    saved,
    WorkoutStore(database, writes, clock),
    CatalogStore(database, writes),
    clock
)
