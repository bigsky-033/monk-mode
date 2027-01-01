package com.bigsky033.monkmode.gymlog.data

import android.system.OsConstants
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SaveFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var documents: TestDocuments
    private val files = ExportFiles(RuntimeEnvironment.getApplication())
    private val text = "벨트 없이 💪 \"천천히\"\n".repeat(10_000)
    private val content = contentOf(text)

    @BeforeTest
    fun start() {
        documents = TestDocuments.start(folder.root)
    }

    @Test
    fun `the file has the whole text`() = runTest {
        assertTrue(files.save(documents.create("a.json"), ExportKind.Backup) { content })

        assertEquals(text, documents.file("a.json").readText())
        assertNull(files.failure.value)
    }

    @Test
    fun `nothing of a longer file stays when the user replaces it`() = runTest {
        documents.file("a.json").writeText("longer".repeat(100))

        assertTrue(files.save(documents.create("a.json"), ExportKind.Backup) { contentOf("short") })

        assertEquals("short", documents.file("a.json").readText())
    }

    @Test
    fun `a new file that is not complete is no success, and goes away`() = runTest {
        val troubles = listOf<(Boolean) -> Unit>(
            { documents.isReadOnly = it },
            { documents.isFull = it },
            { documents.failsAfter = if (it) 1_000 else null },
            { documents.failsOnClose = it }
        )
        troubles.forEachIndexed { number, hasTrouble ->
            hasTrouble(true)
            val name = "$number.json"

            assertFalse(files.save(documents.create(name), ExportKind.Backup) { content })

            assertEquals(ExportFailure.NotSaved, files.failure.value, name)
            assertFalse(documents.file(name).exists(), name)
            files.clear(ExportFailure.NotSaved)
            hasTrouble(false)
        }
    }

    @Test
    @Config(shadows = [SlowDisk::class])
    fun `a disk that finds out later that it is full is no success either`() = runTest {
        SlowDisk.failWith(OsConstants.ENOSPC)
        assertFalse(files.save(documents.create("a.json"), ExportKind.Backup) { content })
        assertEquals(ExportFailure.NotSaved, files.failure.value)
        assertFalse(documents.file("a.json").exists())

        // Not a disk at all
        SlowDisk.failWith(OsConstants.EINVAL)
        assertTrue(files.save(documents.create("a.json"), ExportKind.Backup) { content })
        assertEquals(text, documents.file("a.json").readText())
    }

    @Test
    fun `the user learns that the file to replace is lost`() = runTest {
        documents.file("a.json").writeText("an older Backup")
        documents.failsAfter = 1_000

        assertFalse(files.save(documents.create("a.json"), ExportKind.Backup) { content })

        assertEquals(ExportFailure.ReplacedFileLost, files.failure.value)
        assertFalse(documents.file("a.json").exists())
    }

    @Test
    fun `the file to replace stays as long as nothing is written`() = runTest {
        documents.file("a.json").writeText("an older Backup")
        assertFalse(files.save(documents.create("a.json"), ExportKind.Backup) { error("Damaged") })
        assertEquals(ExportFailure.NotMade, files.failure.value)
        assertEquals("an older Backup", documents.file("a.json").readText())

        documents.isReadOnly = true
        assertFalse(files.save(documents.create("a.json"), ExportKind.Backup) { content })
        assertEquals(ExportFailure.NotSaved, files.failure.value)
        assertEquals("an older Backup", documents.file("a.json").readText())
    }

    @Test
    fun `the user learns of a file that is not complete and cannot be removed`() = runTest {
        documents.isFull = true
        documents.canDelete = false

        assertFalse(files.save(documents.create("a.json"), ExportKind.Backup) { content })

        assertEquals(ExportFailure.BrokenFileLeft, files.failure.value)
    }

    @Test
    fun `a file that is different when it is read again is no success, but stays`() = runTest {
        documents.isForgetful = true

        assertFalse(files.save(documents.create("a.json"), ExportKind.Backup) { content })

        assertEquals(ExportFailure.BrokenFileLeft, files.failure.value)
        assertEquals(text, documents.file("a.json").readText())
    }

    @Test
    fun `the empty file of the dialog goes away when there is no text for it`() = runTest {
        assertFalse(
            files.save(documents.create("a.json"), ExportKind.Backup) {
                throw OutOfMemoryError()
            }
        )
        assertEquals(ExportFailure.NotMade, files.failure.value)
        assertFalse(documents.file("a.json").exists())

        documents.canDelete = false
        assertFalse(files.save(documents.create("b.json"), ExportKind.Backup) { error("Damaged") })
        assertEquals(ExportFailure.EmptyFileLeft, files.failure.value)
    }

    @Test
    fun `it goes on when the screen is left, and the app learns of a failure`() = runTest {
        documents.isFull = true
        val mayWrite = CompletableDeferred<Unit>()
        val screen = launch(start = CoroutineStart.UNDISPATCHED) {
            files.save(documents.create("a.json"), ExportKind.Backup) {
                mayWrite.await()
                content
            }
        }

        screen.cancelAndJoin()
        mayWrite.complete(Unit)

        assertEquals(ExportFailure.NotSaved, files.failure.first { it != null })
        assertFalse(documents.file("a.json").exists())
    }

    @Test
    fun `a failure stays until the user knows of it`() {
        files.report(ExportFailure.NotSaved)
        files.report(ExportFailure.BrokenFileLeft)

        files.clear(ExportFailure.NotSaved)
        assertEquals(ExportFailure.BrokenFileLeft, files.failure.value)

        files.clear(ExportFailure.BrokenFileLeft)
        assertNull(files.failure.value)
    }

    @Test
    fun `it never works on the thread of the caller, which can be the main thread`() = runTest {
        val caller = Thread.currentThread()
        var worker: Thread? = caller

        files.save(documents.create("a.json"), ExportKind.Backup) {
            worker = Thread.currentThread()
            content
        }

        assertNotEquals(caller, worker)
    }

    @Test
    fun `it is running until its result is known`() = runTest {
        val mayWrite = CompletableDeferred<Unit>()
        val isSaved = async(start = CoroutineStart.UNDISPATCHED) {
            files.save(documents.create("a.json"), ExportKind.Backup) {
                mayWrite.await()
                content
            }
        }
        assertTrue(files.isRunning)
        assertNull(files.saved.value)

        mayWrite.complete(Unit)

        assertTrue(isSaved.await())
        assertFalse(files.isRunning)
        assertEquals(ExportKind.Backup, files.saved.value)

        assertFalse(files.save(documents.create("a.json"), ExportKind.Backup) { error("Damaged") })
        assertFalse(files.isRunning)
        assertNull(files.saved.value)
    }
}
