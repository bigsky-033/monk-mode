package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.isSuperset

@get:StringRes
val ExerciseType.label: Int
    get() = when (this) {
        ExerciseType.WeightAndReps -> R.string.exercise_type_weight_and_reps
        ExerciseType.Reps -> R.string.exercise_type_reps
        ExerciseType.WeightAndTime -> R.string.exercise_type_weight_and_time
        ExerciseType.Time -> R.string.exercise_type_time
        ExerciseType.Cardio -> R.string.exercise_type_cardio
        ExerciseType.Done -> R.string.exercise_type_done
    }

/** Its Exercise Type. The ones of a Superset are on its page, because a row of the list has no room for them. */
@Composable
fun Exercise.typeText(): String =
    stringResource(if (isSuperset) R.string.exercise_type_superset else parts.single().type.label)
