package com.bigsky033.monkmode.gymlog.data

import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

@Database(
    version = 1,
    entities = [
        ExerciseRow::class,
        ExerciseNameRow::class,
        ExercisePartRow::class,
        ExerciseTagRow::class,
        WorkoutRow::class,
        WorkoutEntryRow::class,
        WorkoutSetRow::class,
        SetValueRow::class
    ]
)
abstract class GymLogDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao

    abstract fun workouts(): WorkoutDao
}

/**
 * The app and the tests both open the database with this, so migrations belong here. The SQLite is the one that comes
 * with the app, because the one of the phone is older on older phones.
 */
fun RoomDatabase.Builder<GymLogDatabase>.open(): GymLogDatabase =
    setDriver(BundledSQLiteDriver()).build()
