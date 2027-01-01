package com.bigsky033.monkmode.gymlog.data

import android.net.Uri
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import java.io.File
import java.io.OutputStream
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A Backup is written piece by piece. Wherever that stops, nothing may look like a good one. */
@RunWith(RobolectricTestRunner::class)
class WritingStopsTest {
    @get:Rule
    val root = TemporaryFolder()

    private lateinit var phone: BackupTestPhone
    private lateinit var files: ExportFiles
    private lateinit var backups: BackupMaker

    @BeforeTest
    fun start() {
        phone = BackupTestPhone(root.root)
        files = ExportFiles(phone.phone.context)
        backups = BackupMaker(phone.phone.data, phone.clock)
        runBlocking {
            phone.chooseFolder()
            phone.phone.data.replaceAll(longLog()) { _, _ -> }
        }
    }

    @AfterTest
    fun close() = phone.close()

    /** Long enough for several pieces. */
    private fun longLog(): Backup {
        val log = phone.phone.log("백 스쿼트", isDone = true)
        val (workout, changedAt) = log.workouts.single()
        val entry = workout.entries.single()
        val workouts = List(60) {
            val sets = entry.sets.map { set -> set.copy(id = "set $it") }
            workout.copy(
                date = workout.date.minusDays(it.toLong()),
                entries = listOf(entry.copy(id = "entry $it", sets = sets))
            )
        }
        return log.copy(workouts = workouts.map { SavedWorkout(it, changedAt) })
    }

    private suspend fun save(to: Uri) = files.save(to, ExportKind.Backup, backups::content)

    /** From nothing at all to everything but the last byte. */
    private suspend fun stops(): List<Int> {
        assertTrue(save(phone.documents.create("complete.json")))
        val size = phone.documents.file("complete.json").length().toInt()
        assertTrue(size > 3 * DEFAULT_BUFFER_SIZE, "$size")
        return listOf(0, 1, DEFAULT_BUFFER_SIZE, DEFAULT_BUFFER_SIZE + 1, size / 2, size - 1)
    }

    @Test
    fun `a new file goes away, and the user learns of it`() = runTest {
        stops().forEach {
            phone.documents.failsAfter = it

            assertFalse(save(phone.documents.create("new.json")), "$it")

            assertEquals(ExportFailure.NotSaved, files.failure.value, "$it")
            assertFalse(phone.documents.file("new.json").exists(), "$it")
            files.clear(ExportFailure.NotSaved)
        }
    }

    @Test
    fun `half of a file never stays in the place of an older one`() = runTest {
        stops().forEach {
            phone.documents.file("old.json").writeText("an older Backup")
            phone.documents.failsAfter = it

            assertFalse(save(phone.documents.create("old.json")), "$it")

            assertEquals(ExportFailure.ReplacedFileLost, files.failure.value, "$it")
            assertFalse(phone.documents.file("old.json").exists(), "$it")
            files.clear(ExportFailure.ReplacedFileLost)
        }
    }

    @Test
    fun `the user is warned of a file that cannot be removed`() = runTest {
        val stops = stops()
        phone.documents.canDelete = false
        stops.forEach {
            phone.documents.failsAfter = it

            assertFalse(save(phone.documents.create("$it.json")), "$it")

            assertEquals(ExportFailure.BrokenFileLeft, files.failure.value, "$it")
            files.clear(ExportFailure.BrokenFileLeft)
        }
    }

    @Test
    fun `an Automatic Backup goes away, and all others stay`() = runTest {
        val before = phone.addBackups(3)
        stops().forEach {
            phone.documents.failsAfter = it

            assertFails("$it") { phone.saver.saveTo(phone.folder) }

            assertEquals(before, phone.backups(), "$it")
        }
        phone.documents.failsAfter = null
        assertNotNull(phone.saver.saveTo(phone.folder))
        assertEquals(before.size + 1, phone.backups().size)
    }

    @Test
    fun `one different byte is enough, and so is one more or one less`() = runTest {
        val file = phone.documents.file("a.json")
        val changes = listOf<(ByteArray) -> ByteArray>(
            { it.copyOf(it.size - 1) },
            { it + 0 },
            { it.apply { this[size / 2]++ } }
        )
        changes.forEachIndexed { number, change ->
            file.delete()
            phone.documents.onRead = {
                if (file.length() > 0) file.writeBytes(change(file.readBytes()))
            }

            assertFalse(save(phone.documents.create("a.json")), "$number")

            assertEquals(ExportFailure.BrokenFileLeft, files.failure.value, "$number")
            files.clear(ExportFailure.BrokenFileLeft)
        }
    }

    /** For example because the memory is full at that moment. */
    private class Failing(private val times: Int) : FileContent {
        private var count = 0

        override fun writeTo(file: OutputStream) {
            file.write(ByteArray(10_000))
            if (++count > times) throw OutOfMemoryError()
            file.write(ByteArray(10_000))
        }
    }

    @Test
    fun `an older file stays when the app cannot make all of the new one`() = runTest {
        phone.documents.file("old.json").writeText("an older Backup")
        val place = phone.documents.create("old.json")

        assertFalse(files.save(place, ExportKind.Backup) { Failing(0) })

        assertEquals(ExportFailure.NotMade, files.failure.value)
        assertEquals("an older Backup", phone.documents.file("old.json").readText())
    }

    @Test
    fun `nothing stays when the app fails while it writes`() = runTest {
        val place = phone.documents.create("new.json")
        assertFalse(files.save(place, ExportKind.Backup) { Failing(1) })
        assertEquals(ExportFailure.NotSaved, files.failure.value)
        assertFalse(phone.documents.file("new.json").exists())

        assertNull(files.share("new.json") { Failing(0) })
        assertEquals(ExportFailure.NotShared, files.failure.value)
        assertFalse(File(phone.phone.context.cacheDir, "shared").exists())
    }
}
