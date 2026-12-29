package com.bigsky033.monkmode.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The page of the Exercise with this [id]. Opens above [Tab.Exercises], and Back leads there. */
@Serializable
data class ExerciseDetails(val id: String) : NavKey
