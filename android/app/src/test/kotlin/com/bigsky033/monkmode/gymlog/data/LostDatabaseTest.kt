package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.Workout
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** When the database is gone, the Previous Data is the only copy of the gym log. */
@RunWith(RobolectricTestRunner::class)
class LostDatabaseTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: ImportTestPhone

    @BeforeTest
    fun start() {
        phone = ImportTestPhone(folder.root)
    }

    @AfterTest
    fun close() = phone.close()

    private val fileNames get() = phone.previousData.list().orEmpty().sorted()

    /** The next start of the app has a new database, or one with this [content]. */
    private fun loseDatabase(content: ByteArray? = null) {
        phone.close()
        listOf("", "-wal", "-shm").forEach { File(folder.root, "gym-log.db$it").delete() }
        content?.let { File(folder.root, "gym-log.db").writeBytes(it) }
        phone = ImportTestPhone(folder.root)
    }

    private suspend fun BackupImports.previous() = previousData.first { it != null }

    /** Everything up to the moment before the database changes. Then the app is gone. */
    private suspend fun keepOnly(new: Backup) {
        PreviousDataFiles(phone.context, phone.clock).keep(
            phone.data.readAll(),
            new,
            Replacement.Import,
            phone.data.replacements() + 1
        )
    }

    @Test
    fun `the Previous Data is still there, and the next import does not touch it`() = runTest {
        phone.start().import(phone.file(phone.log("Wall sit")))
        phone.start().import(phone.file(phone.log("Elliptical")))
        phone.edit("Back squat")
        val before = phone.content()
        phone.start().import(phone.file(phone.log("Air squat")))
        loseDatabase()

        val imports = phone.start()

        assertEquals(Replacement.Import, imports.previous()?.replacement)
        assertNull(imports.failure.value)
        assertEquals(Kept.Nothing, imports.import(phone.file(phone.log("Wall sit"))))
        imports.restore()
        assertEquals(before, phone.content())
        // Also from now on
        assertNotNull(phone.start().previous())
        assertNull(phone.start().also { it.end() }.failure.value)
    }

    @Test
    fun `when the newest data is not complete, the older one is still there`() = runTest {
        phone.edit("Back squat")
        val before = phone.content()
        phone.start().import(phone.file(phone.log("Wall sit")))
        phone.edit("Elliptical")
        keepOnly(phone.log("Air squat"))
        val newest = phone.previousData.resolve("2.json")
        newest.writeText(newest.readText().dropLast(20))
        loseDatabase()

        val imports = phone.start()

        imports.previous()
        assertNull(imports.failure.value)
        assertEquals(listOf("1.json", "1.notes"), fileNames)
        imports.restore()
        assertEquals(before, phone.content())
    }

    /** It looks the same as a lost database. And the only place that has the Workout is this one. */
    @Test
    fun `the very first Workout, which could not be saved, is still there`() = runTest {
        val workout = Workout(phone.clock.time.toLocalDate(), emptyList(), note = "천천히")
        phone.workouts.setUnsaved(workout)
        keepOnly(phone.log("Wall sit"))
        val next = ImportTestPhone(folder.newFolder())

        val imports = next.start()

        assertEquals(1, imports.previous()?.content?.workouts)
        imports.restore()
        assertEquals(listOf(workout), next.content().workouts.map { it.workout })
        next.close()
    }

    @Test
    fun `an unfinished import does not take the place of data that counts`() = runTest {
        phone.edit("Back squat")
        val before = phone.content()
        phone.start().import(phone.file(Backup(emptyList(), emptyList(), emptyList())))
        // The database is empty, but it is not lost
        val workout = Workout(phone.clock.time.toLocalDate(), emptyList(), note = "천천히")
        phone.workouts.setUnsaved(workout)
        keepOnly(phone.log("Wall sit"))
        phone.workouts.setUnsaved(null)
        assertEquals(listOf("1.json", "1.notes", "2.json", "2.notes"), fileNames)

        val imports = phone.start()

        assertEquals(ImportProblem.Interrupted, imports.failure.first { it != null }?.problem)
        imports.end()
        assertEquals(listOf("1.json", "1.notes"), fileNames)
        imports.restore()
        assertEquals(before, phone.content())
    }

    @Test
    fun `an unfinished import is nothing to keep while the gym log is there`() = runTest {
        phone.edit("Back squat")
        val before = phone.content()
        keepOnly(phone.log("Wall sit"))

        val imports = phone.start()

        assertEquals(ImportProblem.Interrupted, imports.failure.first { it != null }?.problem)
        imports.end()
        assertEquals(emptyList(), fileNames)
        assertEquals(0, imports.replacements.value)
        assertEquals(before, phone.content())
    }

    /** By the next start, the user has entered something, and the database does not look lost any more. */
    @Test
    fun `it stays also when a read fails at the first start`() = runTest {
        phone.edit("Back squat")
        phone.start().import(phone.file(phone.log("Wall sit")))
        val reads = listOf("SELECT EXISTS (SELECT 1 FROM exercise) +", "PRAGMA application_id")
        reads.forEach { read ->
            loseDatabase()
            val left = AtomicInteger(1)
            phone.driver.refuses = { sql, _ -> sql.startsWith(read) && left.getAndDecrement() > 0 }
            phone.start().end()
            assertTrue(left.get() < 1, read)
            phone.edit("Elliptical")

            val imports = phone.start()
            imports.end()

            assertEquals(listOf("1.json", "1.notes"), fileNames, read)
            assertNotNull(imports.previousData.value, read)
        }
    }

    @Test
    fun `when the database cannot be read, everything stays, and the user hears why`() = runTest {
        phone.edit("Back squat")
        phone.start().import(phone.file(phone.log("Wall sit")))
        loseDatabase(content = Random(1).nextBytes(8_192))

        val imports = phone.start()
        imports.end()
        assertNull(imports.failure.value)
        assertEquals(listOf("1.json", "1.notes"), fileNames)

        imports.read(phone.file(phone.log("Air squat")))

        assertEquals(ImportProblem.LogNotRead, imports.failure.first { it != null }?.problem)
        assertEquals(listOf("1.json", "1.notes"), fileNames)
    }
}
