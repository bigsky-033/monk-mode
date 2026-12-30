package com.bigsky033.monkmode.gymlog.data

import android.content.Context
import android.net.Uri
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.asInFile
import com.bigsky033.monkmode.gymlog.domain.encodeBackup
import com.bigsky033.monkmode.gymlog.domain.newExercise
import java.io.File
import java.time.LocalDateTime
import java.time.OffsetDateTime
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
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
    val workouts get() = WorkoutStore(database, writes, clock)

    /** Each one stands for the next start of the app. */
    fun start() = BackupImports(context, data, PreviousDataFiles(context, clock))

    /** A gym log that differs from the one with another [name]. */
    fun log(name: String): Backup {
        val exercise = newExercise(name, ExerciseType.WeightAndReps, WeightUnit.Kg)
        val workout = Workout(clock.time.toLocalDate(), emptyList(), note = name)
        return Backup(listOf(exercise), listOf(SavedWorkout(workout, clock.instant())))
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

    override fun close() = database.close()
}

suspend fun BackupImports.question(): ImportStep.Asking =
    step.filterIsInstance<ImportStep.Asking>().first()

/** Waits until nothing is going on any more. */
suspend fun BackupImports.end() {
    replacements.first { it != null }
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
