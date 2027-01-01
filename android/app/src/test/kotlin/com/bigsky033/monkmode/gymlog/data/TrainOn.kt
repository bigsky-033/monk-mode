package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking

/** Fills the gym log with a Workout on each of the [dates], with one ticked Set. The one on [notTicked] has no tick. */
fun GymLogData.trainOn(dates: List<LocalDate>, notTicked: LocalDate? = null) {
    val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
    val workouts = (dates + listOfNotNull(notTicked)).map { date ->
        val isDone = date != notTicked
        val set = WorkoutSet("$date", listOf(PartValues(reps = 25)), performed = isDone)
        val entry = WorkoutEntry("$date", airSquat.id, listOf(set))
        SavedWorkout(Workout(date, listOf(entry), finished = isDone), Instant.EPOCH)
    }
    runBlocking { replaceAll(Backup(listOf(airSquat), emptyList(), workouts)) { _, _ -> } }
}
