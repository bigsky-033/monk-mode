package com.bigsky033.monkmode.gymlog.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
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

    private val file by lazy { File(folder.root, "gym-log.db") }

    @Test
    fun `from version 1 to 2, every row stays as it is`() = runTest {
        createDatabase(file, version = 1, *logOfVersion1)
        val before = rows()
        assertEquals(tablesOfVersion1, before.keys)
        // Otherwise nobody would notice when some of them are lost
        before.forEach { (table, rows) -> assertTrue(rows.size > 1, table) }

        openDatabase(file).use { assertEquals(emptyList(), it.routines().findAll()) }

        val after = rows()
        assertEquals(before, after.filterKeys { it in tablesOfVersion1 })
        assertEquals(setOf("routine", "routine_entry"), after.keys - tablesOfVersion1)
        assertEquals(listOf(listOf("2")), read { it.rows("PRAGMA user_version") })
    }

    @Test
    fun `from version 1 to 2, the number of imports stays`() = runTest {
        createDatabase(file, version = 1, *logOfVersion1, "PRAGMA application_id = 3")

        openDatabase(file).use {
            assertEquals(3, GymLogData(it, WriteQueue(), TestClock()).replacements())
        }
    }

    @Test
    fun `after the migration from version 1, a Routine can have the old Exercises`() = runTest {
        createDatabase(file, version = 1, *logOfVersion1)
        val routine = newRoutine("스쿼트 데이")

        openDatabase(file).use { database ->
            val exercise = CatalogStore(database, WriteQueue()).observeAll().first().first()
            val routines = RoutineStore(database, WriteQueue())
            routines.add(routine).getOrThrow()
            routines.edit(routine.id) { it.add(exercise) }.getOrThrow()
        }

        openDatabase(file).use {
            val saved = RoutineStore(it, WriteQueue()).observeAll().first().single()
            assertEquals(1, saved.entries.size)
        }
    }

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

    /** What is in each table that belongs to the app. */
    private fun rows(): Map<String, List<List<String?>>> = read { connection ->
        val tables = connection.rows(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name != 'room_master_table'"
        )
        tables.map { it.single()!! }.associateWith { connection.rows("SELECT * FROM $it") }
    }

    private fun <T> read(block: (SQLiteConnection) -> T): T =
        BundledSQLiteDriver().open(file.path).use(block)

    private fun SQLiteConnection.rows(sql: String): List<List<String?>> = prepare(sql).use { row ->
        generateSequence { if (row.step()) row else null }.map {
            List(it.getColumnCount()) { column ->
                if (it.isNull(column)) null else it.getText(column)
            }
        }.toList()
    }
}
