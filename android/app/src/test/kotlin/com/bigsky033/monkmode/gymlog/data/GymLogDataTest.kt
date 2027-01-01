package com.bigsky033.monkmode.gymlog.data

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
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
import com.bigsky033.monkmode.gymlog.domain.changeNote
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class GymLogDataTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock(LocalDateTime.of(2030, 5, 12, 19, 0))
    private val catalog = CatalogStore(database, writes)
    private val routines = RoutineStore(database, writes)
    private val workouts = WorkoutStore(database, writes, clock)
    private val data = GymLogData(database, writes, clock)

    @AfterTest
    fun close() = database.close()

    private val squat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg).copy(
        aliases = listOf("백 스쿼트", "바벨 스쿼트"),
        tags = setOf("하체", "바벨"),
        fixedNote = "벨트 없이"
    )
    private val curls = newSuperset(
        "Curls",
        listOf("Preacher", "Hammer").map {
            partOf(ExerciseType.WeightAndReps, WeightUnit.Lb, it)
        },
        sharedWeight = true
    )
    private val elliptical = newExercise("Elliptical", ExerciseType.Cardio, WeightUnit.Kg)
    private val wallSit = newExercise("Wall sit", ExerciseType.Time, WeightUnit.Kg)
        .copy(hidden = true)

    /** So many that Room cannot read them all at once. Straight into the tables, because a store takes too long. */
    @Test
    fun `it has every Workout of a very long gym log`() = runTest {
        val count = 15_000
        catalog.save(wallSit).getOrThrow()
        database.useWriterConnection {
            it.executeSQL(
                "WITH RECURSIVE day(number) AS " +
                    "(SELECT 1 UNION ALL SELECT number + 1 FROM day WHERE number < $count) " +
                    "INSERT INTO workout (date, finished, changed_at, note) " +
                    "SELECT date('2030-05-12', '-' || number || ' days'), 1, 0, number FROM day"
            )
            // More and more seldom. Room needs a new query for each other number of entries that it looks for at once.
            it.executeSQL(
                "INSERT INTO workout_entry (id, workout_date, position, exercise_id, note) " +
                    "SELECT note, date, 0, '${wallSit.id}', '' FROM workout " +
                    "WHERE note % (1 + note / 1000) = 0"
            )
            it.executeSQL(
                "INSERT INTO workout_set " +
                    "(id, entry_id, position, performed, warm_up, label, note) " +
                    "SELECT id, id, 0, 1, 0, '', '' FROM workout_entry"
            )
        }

        val saved = data.readAll().workouts.map { it.workout }

        val numbers = count downTo 1
        val last = LocalDate.of(2030, 5, 12)
        assertEquals(numbers.map { last.minusDays(it.toLong()) }, saved.map { it.date })
        assertEquals(
            numbers.map { if (it % (1 + it / 1_000) == 0) listOf("$it") else emptyList() },
            saved.map { workout -> workout.entries.flatMap { it.sets }.map { it.id } }
        )
    }

    @Test
    fun `it has every Exercise, Routine and Workout, also one in progress`() = runTest {
        // Neither the names nor the dates are in the order of the Backup
        listOf(wallSit, elliptical, squat, curls).forEach { catalog.save(it).getOrThrow() }
        val finished = Workout(
            date = LocalDate.of(2030, 5, 12),
            finished = true,
            note = "출장지 헬스장",
            entries = listOf(
                entry(
                    curls,
                    PartValues(900, WeightUnit.Lb, 12),
                    PartValues(900, WeightUnit.Lb, 11)
                ),
                entry(wallSit, PartValues(seconds = 60)).copy(
                    routineId = "2",
                    targetSets = 3,
                    targetReps = "45–60",
                    routineNote = "벨트 없이"
                ),
                entry(squat, PartValues(6250, WeightUnit.Kg, 5, originalWeight = 13_800))
            ).map { entry -> entry.copy(sets = entry.sets.filter { it.performed }) }
        )
        val inProgress = Workout(
            date = LocalDate.of(2030, 5, 14),
            entries = listOf(
                entry(elliptical, PartValues(seconds = 240, speed = 650, incline = 100))
            )
        )
        val squatDay = Routine("2", "Squat day", listOf(RoutineEntry("a", wallSit.id, 3, "45–60")))
        val benchDay = Routine("1", "Bench day")
        listOf(squatDay, benchDay).forEach { routines.add(it).getOrThrow() }
        clock.time = LocalDateTime.of(2030, 5, 14, 19, 32)
        workouts.edit(inProgress.date) { inProgress }.getOrThrow()
        val firstChange = clock.instant()
        clock.time = LocalDateTime.of(2030, 5, 15, 7, 0, 0, 250_000_000)
        workouts.edit(finished.date) { finished }.getOrThrow()

        assertEquals(
            Backup(
                exercises = listOf(squat, curls, elliptical, wallSit),
                routines = listOf(squatDay, benchDay),
                workouts = listOf(
                    SavedWorkout(finished, clock.instant()),
                    SavedWorkout(inProgress, firstChange)
                )
            ),
            data.readAll()
        )
    }

    @Test
    fun `a finished Workout with an open Set is in progress there, so that an import accepts it`() =
        runTest {
            catalog.save(wallSit).getOrThrow()
            val date = LocalDate.of(2030, 5, 11)
            val open = Workout(date, listOf(entry(wallSit, PartValues(seconds = 60))))
            val finished = open.copy(finished = true)
            // Not through the store, because only an earlier version could do that
            database.workouts().insert(finished, changedAt = 0)
            val inBackup = listOf(SavedWorkout(open, Instant.EPOCH))

            assertEquals(inBackup, data.readAll().workouts)
            workouts.setUnsaved(finished)
            assertEquals(inBackup, data.readAll().workouts)
            workouts.setUnsaved(finished.changeNote("출장지 헬스장"))
            val unsaved = data.readAsImport().workouts.single().workout
            assertEquals(false to "출장지 헬스장", unsaved.finished to unsaved.note)
        }

    @Test
    fun `a gym log with nothing but a Routine is not empty`() = runTest {
        assertTrue(data.isEmpty())

        routines.add(newRoutine("Bench day")).getOrThrow()

        assertFalse(data.isEmpty())
    }

    @Test
    fun `it has more Sets than SQLite allows in one question`() = runTest {
        catalog.save(squat).getOrThrow()
        val sets = List(2_100) { set(PartValues(weight = it, WeightUnit.Kg, reps = 5)) }
        val workout = Workout(
            LocalDate.of(2030, 5, 12),
            sets.map { WorkoutEntry("entry ${it.id}", squat.id, listOf(it)) }
        )
        workouts.edit(workout.date) { workout }.getOrThrow()

        assertEquals(workout, data.readAll().workouts.single().workout)
    }

    @Test
    fun `it has a change that still waits for its turn`() = runTest {
        catalog.save(squat).getOrThrow()

        val mayGoOn = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { mayGoOn.await() } }
        launch(start = CoroutineStart.UNDISPATCHED) {
            catalog.edit(squat.id) { it.copy(fixedNote = "안장 4칸") }
        }
        val backup = async(start = CoroutineStart.UNDISPATCHED) { data.readAll() }
        // Enough real time for a read that does not wait
        withContext(Dispatchers.Default) { withTimeoutOrNull(200) { backup.join() } }
        mayGoOn.complete(Unit)

        assertEquals("안장 4칸", backup.await().exercises.single().fixedNote)
    }

    /** Another connection changes a name and a note together. Between two reads, they would differ. */
    @Test
    fun `it is from one moment`() = runTest {
        val file = folder.newFile("gym-log.db").apply { delete() }
        val database = openDatabase(file)
        val writes = WriteQueue()
        CatalogStore(database, writes).save(squat.copy(name = "0", aliases = emptyList()))
        val date = LocalDate.of(2030, 5, 12)
        WorkoutStore(database, writes, clock).edit(date) { Workout(date, note = "0") }

        val writer = thread {
            BundledSQLiteDriver().open(file.path).use { connection ->
                connection.execSQL("PRAGMA busy_timeout = 3000")
                repeat(2_000) {
                    connection.execSQL("BEGIN IMMEDIATE")
                    connection.execSQL("UPDATE exercise_name SET name = '$it'")
                    connection.execSQL("UPDATE workout SET note = '$it'")
                    connection.execSQL("COMMIT")
                }
            }
        }
        var differences = 0
        val data = GymLogData(database, writes, clock)
        while (writer.isAlive) {
            val backup = data.readAll()
            val name = backup.exercises.single().name
            if (name != backup.workouts.single().workout.note) differences++
        }
        database.close()

        assertEquals(0, differences)
    }

    /**
     * When this fails, there is a new column. Put it into the Backup, and then add it here. A column that does not belong
     * into a Backup needs a reason in the second list.
     */
    @Test
    fun `no column of the database is forgotten`() {
        val schemas = File("schemas/${GymLogDatabase::class.qualifiedName}").listFiles().orEmpty()
        val newest = schemas.maxBy { it.nameWithoutExtension.toInt() }
        val tables = Json.parseToJsonElement(
            newest.readText()
        ).jsonObject.getValue("database").jsonObject
            .getValue("entities").jsonArray.map { it.jsonObject }
        val columns = tables.associate { table ->
            table.getValue("tableName").jsonPrimitive.content to
                table.getValue("fields").jsonArray.map {
                    it.jsonObject.getValue("columnName").jsonPrimitive.content
                }.toSet()
        }

        assertEquals(
            inBackup.mapValues { (table, names) ->
                names + notInBackup[table].orEmpty()
            },
            columns
        )
    }

    private val inBackup = mapOf(
        "exercise" to setOf("id", "shared_weight", "fixed_note", "hidden"),
        "exercise_name" to setOf("exercise_id", "name", "is_main", "position"),
        "exercise_part" to setOf("exercise_id", "position", "name", "type", "default_unit"),
        "exercise_tag" to setOf("exercise_id", "tag"),
        "routine" to setOf("id", "name", "position"),
        "routine_entry" to setOf(
            "routine_id",
            "position",
            "exercise_id",
            "target_sets",
            "target_reps",
            "note"
        ),
        "workout" to setOf("date", "finished", "changed_at", "note"),
        "workout_entry" to setOf(
            "workout_date",
            "position",
            "exercise_id",
            "note",
            "routine_id",
            "target_sets",
            "target_reps",
            "routine_note"
        ),
        "workout_set" to setOf("entry_id", "position", "performed", "warm_up", "label", "note"),
        "set_value" to
            setOf(
                "set_id",
                "part_position",
                "weight",
                "unit",
                "reps",
                "seconds",
                "speed",
                "incline"
            )
    )

    private val notInBackup = mapOf(
        // Comes from the name
        "exercise_name" to setOf("name_key"),
        // An import creates new IDs
        "routine_entry" to setOf("id"),
        "workout_entry" to setOf("id"),
        "workout_set" to setOf("id"),
        // No record of what was done
        "set_value" to setOf("original_weight")
    )

    private fun entry(exercise: Exercise, vararg values: PartValues) = WorkoutEntry(
        id = "entry of ${exercise.id}",
        exerciseId = exercise.id,
        sets = listOf(
            set(*values),
            set(*values).copy(performed = true, warmUp = true, label = "와이드", note = "천천히 내려가기")
        ),
        note = "천천히 내려가기"
    )

    private var lastId = 0

    private fun set(vararg values: PartValues) = WorkoutSet("${++lastId}", values.toList())
}
