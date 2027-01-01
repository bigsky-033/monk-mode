package com.bigsky033.monkmode.gymlog.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/**
 * Starts with a file as an older version of the app has left it on the phone of a user. When Room opens it, it also checks
 * that the tables are those of today.
 */
class MigrationTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `from every older version, every row stays as it is`() = runTest {
        logs.forEach { (version, log) ->
            val file = create(version, log)
            val before = rows(file)
            // Otherwise nobody would notice when some of them are lost
            before.forEach { (table, rows) -> assertTrue(rows.size > 1, table) }

            openDatabase(file).use { it.exercises().findAll() }

            val after = rows(file)
            before.forEach { (table, rows) ->
                val columns = rows.first().keys
                val same = after.getValue(table).map { row -> row.filterKeys { it in columns } }
                assertEquals(rows, same, "$table of version $version")
            }
            assertEquals(tablesOfVersion1 + tablesOfVersion2, after.keys)
            assertEquals("3", read(file, "PRAGMA user_version").single().values.single())
        }
    }

    @Test
    fun `entries from before version 3 have no Routine, no Target and no note from there`() =
        runTest {
            logs.forEach { (version, log) ->
                val file = create(version, log)

                openDatabase(file).use { database ->
                    val workouts = WorkoutStore(database, WriteQueue(), TestClock())
                    val entries = listOf(12, 14).flatMap {
                        workouts.observe(LocalDate.of(2030, 5, it)).first()!!.entries
                    }
                    val withoutRoutine =
                        entries.map { WorkoutEntry(it.id, it.exerciseId, it.sets, it.note) }
                    assertEquals(3, entries.size)
                    assertEquals(withoutRoutine, entries)
                }
            }
        }

    @Test
    fun `from every older version, the number of imports stays`() = runTest {
        logs.forEach { (version, log) ->
            val file = create(version, log + "PRAGMA application_id = 3")

            openDatabase(file).use {
                assertEquals(3, GymLogData(it, WriteQueue(), TestClock()).replacements())
            }
        }
    }

    @Test
    fun `after the migration, a Routine and a Workout can have the old Exercises`() = runTest {
        logs.forEach { (version, log) ->
            val file = create(version, log)
            val routine = newRoutine("스쿼트 데이")
            val date = LocalDate.of(2030, 5, 15)

            openDatabase(file).use { database ->
                val exercises = CatalogStore(database, WriteQueue()).observeAll().first()
                val routines = RoutineStore(database, WriteQueue())
                routines.add(routine).getOrThrow()
                routines.edit(routine.id) { it.add(exercises.first()) }.getOrThrow()
                val full = routines.observe(routine.id).first()!!
                WorkoutStore(database, WriteQueue(), TestClock())
                    .edit(date) { Workout(date).add(full, exercises) }.getOrThrow()
            }

            openDatabase(file).use { database ->
                val workouts = WorkoutStore(database, WriteQueue(), TestClock())
                assertEquals(
                    routine.id,
                    workouts.observe(date).first()!!.entries.single().routineId
                )
                RoutineStore(database, WriteQueue()).delete(routine.id).getOrThrow()
                assertNull(workouts.observe(date).first()!!.entries.single().routineId)
            }
        }
    }

    private fun create(version: Int, log: Array<String>) =
        File(folder.root, "version-$version.db").also { createDatabase(it, version, *log) }

    private val tablesOfVersion1 = setOf(
        "exercise",
        "exercise_name",
        "exercise_part",
        "exercise_tag",
        "workout",
        "workout_entry",
        "workout_set",
        "set_value"
    )
    private val tablesOfVersion2 = setOf("routine", "routine_entry")

    private val logOfVersion1 = arrayOf(
        "INSERT INTO exercise VALUES ('sq', 0, '벤치 낮은 쪽', 0), ('ch', 1, '', 1)",
        "INSERT INTO exercise_name VALUES ('백스쿼트', 'sq', '백 스쿼트', 1, 0), " +
            "('backsquat', 'sq', 'back squat', 0, 1), " +
            "('프리처컬+해머컬', 'ch', '프리처 컬 + 해머 컬', 1, 0)",
        "INSERT INTO exercise_part VALUES ('sq', 0, '', 'WeightAndReps', 'Kg'), " +
            "('ch', 0, '프리처', 'WeightAndReps', 'Lb'), ('ch', 1, '해머', 'WeightAndReps', 'Lb')",
        "INSERT INTO exercise_tag VALUES ('sq', '하체'), ('sq', '바벨'), ('ch', '팔')",
        "INSERT INTO workout VALUES ('2030-05-12', 1, 1904810700000, '출장지 헬스장'), " +
            "('2030-05-14', 0, 1904985100250, '')",
        "INSERT INTO workout_entry VALUES ('e1', '2030-05-12', 0, 'sq', ''), " +
            "('e2', '2030-05-12', 1, 'ch', '천천히 내려가기'), ('e3', '2030-05-14', 0, 'sq', '')",
        "INSERT INTO workout_set VALUES ('s1', 'e1', 0, 1, 1, '', ''), " +
            "('s2', 'e1', 1, 1, 0, '와이드', '벨트 없이'), ('s3', 'e2', 0, 1, 0, '', ''), " +
            "('s4', 'e3', 0, 0, 0, '', '')",
        "INSERT INTO set_value VALUES ('s1', 0, 2500, 'Kg', 8, NULL, NULL, NULL, NULL), " +
            "('s2', 0, 6250, 'Kg', 4, NULL, NULL, NULL, NULL), " +
            "('s3', 0, 900, 'Lb', 12, NULL, NULL, NULL, NULL), " +
            "('s3', 1, 900, 'Lb', 11, NULL, NULL, NULL, NULL), " +
            "('s4', 0, 4536, 'Kg', NULL, NULL, NULL, NULL, 10000)"
    )

    private val logOfVersion2 = logOfVersion1 + arrayOf(
        "INSERT INTO routine VALUES ('A', '스쿼트 데이', 0), ('C', '맨몸 데이', 1)",
        "INSERT INTO routine_entry VALUES ('r1', 'A', 0, 'sq', 4, '5', ''), " +
            "('r2', 'A', 1, 'ch', NULL, '10–12', '천천히 내려가기'), " +
            "('r3', 'C', 0, 'sq', NULL, '', '')"
    )

    /** What each older version can have left on a phone. */
    private val logs = mapOf(1 to logOfVersion1, 2 to logOfVersion2)

    /** What is in each table that belongs to the app, by its columns. */
    private fun rows(file: File): Map<String, List<Map<String, String?>>> {
        val tables = read(
            file,
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name != 'room_master_table'"
        )
        return tables.map {
            it.getValue("name")!!
        }.associateWith { read(file, "SELECT * FROM $it") }
    }

    private fun read(file: File, sql: String): List<Map<String, String?>> =
        BundledSQLiteDriver().open(file.path).use { connection ->
            connection.prepare(sql).use { row ->
                generateSequence { if (row.step()) row else null }.map {
                    (0 until it.getColumnCount()).associate { column ->
                        val value = if (it.isNull(column)) null else it.getText(column)
                        it.getColumnName(column) to value
                    }
                }.toList()
            }
        }
}
