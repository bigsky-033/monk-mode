package com.bigsky033.monkmode.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The page of the Routine with this [id]. Opens above [Tab.Routines], and Back leads there. */
@Serializable
data class RoutineDetails(val id: String) : NavKey
