package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.annotation.StringRes
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.ExerciseType

@get:StringRes
val ExerciseType.label: Int
    get() = when (this) {
        ExerciseType.WeightAndReps -> R.string.exercise_type_weight_and_reps
        ExerciseType.Reps -> R.string.exercise_type_reps
        ExerciseType.Time -> R.string.exercise_type_time
        ExerciseType.Cardio -> R.string.exercise_type_cardio
        ExerciseType.Done -> R.string.exercise_type_done
    }
