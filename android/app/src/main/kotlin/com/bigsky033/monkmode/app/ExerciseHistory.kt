package com.bigsky033.monkmode.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The history of the Exercise with this [exerciseId]. Back leads to the screen that it was opened from. */
@Serializable
data class ExerciseHistory(val exerciseId: String) : NavKey
