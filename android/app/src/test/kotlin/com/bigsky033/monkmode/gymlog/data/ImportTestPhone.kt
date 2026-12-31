package com.bigsky033.monkmode.gymlog.data

import android.content.Context
import android.net.Uri
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.asInFile
import com.bigsky033.monkmode.gymlog.domain.encodeBackup
import com.bigsky033.monkmode.gymlog.domain.newExercise
import java.io.File
import java.time.Duration
import java.time.LocalDateTime
import java.time.OffsetDateTime
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.robolectric.RuntimeEnvironment

/** The storage of a phone, with an app that can import. */
class ImportTestPhone(folder: File) : AutoCloseable {
    val context: Context = RuntimeEnvironment.getApplication()
    val documents = TestDocuments.start(folder)
    val clock = TestClock(LocalDateTime.of(2030, 5, 14, 19, 0))
    val previousData = File(context.noBackupFilesDir, "previous-data")

    private var fileCount = 0
    private val database = openDatabase(File(folder, "gym-log.db"))
    val writes = WriteQueue()
    val data = GymLogData(database, writes, clock)

    /** As every screen, a new one after each import. */
    val catalog get() = CatalogStore(database, writes)
    val routines get() = RoutineStore(database, writes)
    val workouts get() = WorkoutStore(database, writes, clock)

    private val started = mutableListOf<BackupImports>()

    /** Each one stands for the next start of the app. */
    fun start() = BackupImports(context, data, PreviousDataFiles(context, clock))
        .also { started += it }

    /**
     * A gym log that differs from the one with another [name]. Its Workout is in progress, and either has only a note, or
     * one Set that [isDone].
     */
    fun log(name: String, daysAgo: Long = 0, isDone: Boolean = false): Backup {
        val exercise = newExercise(name, ExerciseType.WeightAndReps, WeightUnit.Kg)
        val set = WorkoutSet("set", listOf(PartValues(6250, WeightUnit.Kg, 4)), performed = true)
        val workout = Workout(
            date = clock.time.toLocalDate().minusDays(daysAgo),
            entries = listOf(WorkoutEntry("entry", exercise.id, listOf(set))).filter { isDone },
            note = if (isDone) "" else name
        )
        val changedAt = clock.instant().minus(Duration.ofDays(daysAgo))
        return Backup(listOf(exercise), emptyList(), listOf(SavedWorkout(workout, changedAt)))
    }

    /** What the user does in the app, without an import. */
    suspend fun edit(name: String) {
        catalog.save(log(name).exercises.single()).getOrThrow()
    }

    fun file(backup: Backup): Uri = file(encodeBackup(backup, OffsetDateTime.now(clock)))

    fun file(text: String): Uri {
        val name = "${fileCount++}.json"
        return documents.create(name).also { documents.file(name).writeText(text) }
    }

    /** What is in the app now, without the IDs that no file has. */
    suspend fun content(): Backup = data.readAll().asInFile()

    /**
     * Waits until no import uses the database any more, also when the test does not care about its end. When somebody closes
     * a database during a read, SQLite can crash the whole process, or damage its memory for the tests after this one.
     */
    override fun close() {
        runBlocking {
            started.forEach { imports ->
                imports.start.join()
                imports.step.first { it == null || it is ImportStep.Asking }
            }
        }
        database.close()
    }
}

suspend fun BackupImports.question(): ImportStep.Asking =
    step.filterIsInstance<ImportStep.Asking>().first()

/** Waits until nothing is going on any more, not even with the files. */
suspend fun BackupImports.end() {
    start.join()
    step.first { it == null }
}

/** The whole way, with a user who agrees. */
suspend fun BackupImports.import(file: Uri): Kept {
    read(file)
    return question().also(::replace).kept.also { end() }
}

suspend fun BackupImports.restore(): Kept {
    replacements.first { it != null }
    readPreviousData()
    return question().also(::replace).kept.also { end() }
}
