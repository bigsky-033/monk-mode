package com.bigsky033.monkmode.gymlog.data

import androidx.room3.AutoMigration
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL

/**
 * As soon as a version is on a phone, its saved schema in `app/schemas` never changes again. Every later change to the
 * tables is a new version with a migration, and `MigrationTest` gets a filled log of the version before.
 *
 * Room writes a migration itself when it only adds tables, or columns without a link to another table.
 */
@Database(
    version = 3,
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
    // Room writes it itself, from the saved schemas of both versions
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
    setDriver(driver).addMigrations(From2To3).build()

/**
 * A Workout entry can come from a Routine. Room could write this itself, too, but because of the link to the Routine, it
 * would copy all entries into a new table and delete the old one. This only adds to the table that is there.
 */
private val From2To3 = object : Migration(2, 3) {
    override suspend fun migrate(connection: SQLiteConnection) {
        listOf(
            "ALTER TABLE workout_entry ADD COLUMN routine_id TEXT " +
                "REFERENCES routine(id) ON UPDATE NO ACTION ON DELETE SET NULL",
            "ALTER TABLE workout_entry ADD COLUMN target_sets INTEGER",
            "ALTER TABLE workout_entry ADD COLUMN target_reps TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE workout_entry ADD COLUMN routine_note TEXT NOT NULL DEFAULT ''",
            "CREATE INDEX index_workout_entry_routine_id ON workout_entry (routine_id)"
        ).forEach(connection::execSQL)
    }
}
