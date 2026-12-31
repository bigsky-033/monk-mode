package com.bigsky033.monkmode.gymlog.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Where a screen says that a Workout was finished. So it does not have to know what follows, or wait for it. */
@Singleton
class FinishedWorkouts @Inject constructor() {
    private val mutableCount = MutableStateFlow(0)
    private val mutableCountByUser = MutableStateFlow(0)

    /** How often it has happened since the start of the app. */
    val count: StateFlow<Int> = mutableCount.asStateFlow()

    /** The same, without the Forgotten Workouts. */
    val countByUser: StateFlow<Int> = mutableCountByUser.asStateFlow()

    /** The user has pressed Finish. Right behind the change, also when that is not saved yet. */
    fun add() {
        mutableCount.update { it + 1 }
        mutableCountByUser.update { it + 1 }
    }

    /** The app has finished Forgotten Workouts by itself. */
    fun addForgotten() = mutableCount.update { it + 1 }
}
