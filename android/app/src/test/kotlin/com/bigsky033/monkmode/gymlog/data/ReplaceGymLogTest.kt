package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class ReplaceGymLogTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "gym-log.db") }
    private var database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock(LocalDateTime.of(2030, 5, 14, 19, 0))
    private val catalog = CatalogStore(database, writes)
    private val routines = RoutineStore(database, writes)
    private val workouts = WorkoutStore(database, writes, clock)
    private val data = GymLogData(database, writes, clock)

    @AfterTest
    fun close() = database.close()

    private val date = LocalDate.of(2030, 5, 14)
    private val squat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val wallSit = newExercise("Wall sit", ExerciseType.Time, WeightUnit.Kg)
    private val elliptical = newExercise("Elliptical", ExerciseType.Cardio, WeightUnit.Kg)

    private fun workout(exercise: Exercise, note: String = "", id: String = "") = Workout(
        date = date,
        entries = listOf(
            WorkoutEntry(
                id = "entry$id",
                exerciseId = exercise.id,
                sets = listOf(WorkoutSet("set$id", listOf(PartValues(unit = WeightUnit.Kg))))
            )
        ),
        note = note
    )

    /** Neither the names nor the dates are in order. */
    private val new = Backup(
        exercises = listOf(wallSit, elliptical),
        // Not in the order of their names or IDs either
        routines = listOf(
            Routine("2", "맨몸 데이", listOf(RoutineEntry("b", wallSit.id, 3, "45–60"))),
            Routine("3", "데드리프트 데이"),
            Routine(
                id = "1",
                name = "스쿼트 데이",
                entries = listOf(
                    RoutineEntry("c", elliptical.id, targetSets = 1),
                    RoutineEntry("a", wallSit.id, note = "천천히 내려가기")
                )
            )
        ),
        workouts = listOf(
            SavedWorkout(Workout(date, emptyList()), Instant.parse("2030-05-14T10:31:40.250Z")),
            SavedWorkout(
                Workout(date.minusDays(2), emptyList(), finished = true, note = "출장지 헬스장"),
                Instant.parse("2030-05-12T10:05:00Z")
            )
        )
    )

    @Test
    fun `everything is as in the Backup, also the time of each change`() = runTest {
        catalog.save(squat).getOrThrow()
        workouts.edit(date) { workout(squat) }.getOrThrow()
        routines.add(newRoutine("벤치 데이").add(squat)).getOrThrow()

        data.replaceAll(new) { _, _ -> }

        val expected = Backup(new.exercises.reversed(), new.routines, new.workouts.reversed())
        assertEquals(expected, data.readAll())
    }

    @Test
    fun `what was there before comes first, also what could not be saved`() = runTest {
        catalog.save(squat).getOrThrow()
        workouts.edit(date) { workout(squat) }.getOrThrow()
        val unsaved = workout(squat, note = "벨트 없이")
        workouts.setUnsaved(unsaved)
        var before: Backup? = null

        data.replaceAll(new) { now, _ ->
            before = now
            // Still there, until this has worked
            assertEquals(listOf(squat.id), database.exercises().findAll().map { it.exercise.id })
        }

        assertEquals(
            Backup(listOf(squat), emptyList(), listOf(SavedWorkout(unsaved, clock.instant()))),
            before
        )
    }

    @Test
    fun `nothing changes when the old data cannot be kept`() = runTest {
        catalog.save(squat).getOrThrow()
        val before = data.readAll()

        assertFailsWith<IllegalStateException> {
            data.replaceAll(new) { _, _ -> error("The disk is full") }
        }

        assertEquals(before, data.readAll())
        assertEquals(0, data.replacements())
    }

    /** SQLite only notices the second one when everything else is already there. */
    @Test
    fun `nothing changes when it fails halfway`() = runTest {
        catalog.save(squat).getOrThrow()
        workouts.edit(date) { workout(squat) }.getOrThrow()
        workouts.setUnsaved(workout(squat, note = "벨트 없이"))
        val before = data.readAll()
        val sameDate = SavedWorkout(workout(elliptical), Instant.EPOCH)

        assertFailsWith<Exception> {
            data.replaceAll(new.copy(workouts = new.workouts + sameDate)) { _, _ -> }
        }

        assertEquals(before, data.readAll())
        assertEquals(0, data.replacements())
        assertNull(writes.failure.value)
        // The app goes on as before
        workouts.edit(date) { it?.copy(note = "천천히") }.getOrThrow()
        assertEquals("천천히", workouts.observe(date).first()?.note)
    }

    /** SQLite keeps no half of a letter. It would be another text then. */
    @Test
    fun `nothing changes when the database would have something else`() = runTest {
        catalog.save(squat).getOrThrow()
        val before = data.readAll()
        val halfLetter = wallSit.copy(fixedNote = "\uD83D")

        val failure = assertFailsWith<IllegalStateException> {
            data.replaceAll(Backup(listOf(halfLetter), emptyList(), emptyList())) { _, _ -> }
        }

        assertEquals("The database has something else", failure.message)
        assertEquals(before, data.readAll())
    }

    @Test
    fun `a screen from before writes nothing any more`() = runTest {
        catalog.save(squat).getOrThrow()
        data.replaceAll(new) { _, _ -> }
        val after = data.readAll()

        assertTrue(catalog.save(squat).isFailure)
        assertTrue(catalog.edit(wallSit.id) { it.copy(fixedNote = "안장 4칸") }.isFailure)
        assertTrue(catalog.delete(wallSit.id).isFailure)
        assertTrue(workouts.edit(date) { workout(wallSit) }.isFailure)
        assertTrue(workouts.finishForgotten(onScreen = null).isFailure)
        assertTrue(workouts.bringBack(listOf(workout(wallSit))).isFailure)
        workouts.setUnsaved(workout(squat))
        workouts.setForUndo(listOf(workout(squat)))
        assertTrue(routines.add(newRoutine("벤치 데이")).isFailure)
        assertTrue(routines.edit("1") { it.add(wallSit) }.isFailure)
        assertTrue(routines.move("1", places = -1).isFailure)
        assertTrue(routines.delete("1").isFailure)
        routines.setUnsaved(new.routines.first().add(squat))

        assertEquals(after, data.readAll())
        assertEquals(UnsavedChanges(writes.currentLog), writes.unsaved.value)
        // The change belongs to nothing that is still there, so the user has lost nothing
        assertNull(writes.failure.value)
        WorkoutStore(database, writes, clock).edit(date) { workout(wallSit) }.getOrThrow()
    }

    /** An older one, or one that somebody has made without them. */
    @Test
    fun `a Backup without Routines leaves none behind`() = runTest {
        routines.add(newRoutine("벤치 데이")).getOrThrow()

        data.replaceAll(new.copy(routines = emptyList())) { _, _ -> }

        assertEquals(emptyList(), data.readAll().routines)
    }

    @Test
    fun `counts how often it has worked, also after a restart`() = runTest {
        database.close()
        database = openDatabase(file)
        val stored = GymLogData(database, WriteQueue(), clock)
        assertEquals(0, stored.replacements())
        val numbers = mutableListOf<Int>()

        repeat(2) { stored.replaceAll(new) { _, number -> numbers += number } }
        // The phone has stored it already, and nothing is left for later
        assertEquals(0, File("$file-wal").length())
        assertTrue(stored.waitUntilStored())

        assertEquals(listOf(1, 2), numbers)
        assertEquals(2, stored.replacements())
        database.close()
        database = openDatabase(file)
        assertEquals(2, GymLogData(database, WriteQueue(), clock).replacements())
    }
}
