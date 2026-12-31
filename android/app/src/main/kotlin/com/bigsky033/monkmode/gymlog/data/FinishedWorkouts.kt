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

    /** How often it has happened since the start of the app. */
    val count: StateFlow<Int> = mutableCount.asStateFlow()

    /** Right behind the change, also when that is not saved yet. */
    fun add() = mutableCount.update { it + 1 }
}
