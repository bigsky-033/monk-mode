package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.finishForgotten

/** What has become of the [forgotten] Workouts, which are here as they were before. There is at least one. */
@StringRes
fun forgottenText(forgotten: List<Workout>): Int {
    val isOne = forgotten.size == 1
    val (deleted, finished) = forgotten.partition { it.finishForgotten() == null }
    return when {
        deleted.isEmpty() ->
            if (isOne) R.string.forgotten_finished else R.string.forgotten_finished_several

        finished.isEmpty() ->
            if (isOne) R.string.forgotten_deleted else R.string.forgotten_deleted_several

        else -> R.string.forgotten_finished_and_deleted
    }
}
