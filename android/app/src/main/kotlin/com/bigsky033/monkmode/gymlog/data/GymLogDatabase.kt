package com.bigsky033.monkmode.gymlog.data

import androidx.room3.AutoMigration
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

@Database(
    version = 2,
    entities = [
        ExerciseRow::class,
        ExerciseNameRow::class,
        ExercisePartRow::class,
        ExerciseTagRow::class,
        WorkoutRow::class,
        WorkoutEntryRow::class,
        WorkoutSetRow::class,
        SetValueRow::class,
        RoutineRow::class,
        RoutineEntryRow::class
    ],
    // Room writes them itself, from the saved schemas of both versions
    autoMigrations = [AutoMigration(from = 1, to = 2)]
)
abstract class GymLogDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao

    abstract fun workouts(): WorkoutDao

    abstract fun routines(): RoutineDao
}

/**
 * The app and the tests both open the database with this, so a migration that Room cannot write itself belongs here. The
 * [driver] of the app is a [BundledSQLiteDriver]. Its SQLite comes with the app, because the one of the phone is older on
 * older phones. The tests have the same SQLite, with a driver that also lets them close a database.
 */
fun RoomDatabase.Builder<GymLogDatabase>.open(driver: SQLiteDriver): GymLogDatabase =
    setDriver(driver).build()
