package com.bigsky033.monkmode.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The libraries in the app. Opens above [Tab.Settings], and Back leads there. */
@Serializable
data object Licenses : NavKey

/** The license of one library. Opens above [Licenses], and Back leads there. */
@Serializable
data class License(val library: String) : NavKey
