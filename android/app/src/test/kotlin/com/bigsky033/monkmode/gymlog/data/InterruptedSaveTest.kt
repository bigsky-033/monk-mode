package com.bigsky033.monkmode.gymlog.data

import android.content.Context
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Android can end the app at any time. Each new [ExportFiles] here stands for the next start of the app. */
@RunWith(RobolectricTestRunner::class)
class InterruptedSaveTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = RuntimeEnvironment.getApplication()
    private lateinit var documents: TestDocuments

    @BeforeTest
    fun start() {
        documents = TestDocuments.start(folder.root)
        forgetSharedFolder()
    }

    @Test
    fun `the user learns that the last file may be incomplete`() = runTest {
        val hasStarted = CompletableDeferred<Unit>()
        val mayGoOn = CompletableDeferred<Unit>()
        val save = launch(start = CoroutineStart.UNDISPATCHED) {
            ExportFiles(context).save(documents.create("a.json"), ExportKind.Backup) {
                hasStarted.complete(Unit)
                mayGoOn.await()
                contentOf("text")
            }
        }
        hasStarted.await()

        assertEquals(ExportFailure.Interrupted, ExportFiles(context).failure.first { it != null })
        // Until the user has closed the message
        val files = ExportFiles(context)
        files.failure.first { it != null }
        files.clear(ExportFailure.Interrupted)
        files.waitForTurn()
        assertNull(failureAfterStart())

        mayGoOn.complete(Unit)
        save.join()
    }

    @Test
    fun `nothing is said about a save that has worked`() = runTest {
        val place = documents.create("a.json")
        assertTrue(ExportFiles(context).save(place, ExportKind.Backup) { contentOf("text") })

        assertNull(failureAfterStart())
    }

    @Test
    fun `a failure that the user has not seen is not forgotten`() = runTest {
        documents.isFull = true
        val files = ExportFiles(context)
        assertFalse(files.save(documents.create("a.json"), ExportKind.Backup) { contentOf("text") })

        assertEquals(ExportFailure.Interrupted, failureAfterStart())

        files.clear(ExportFailure.NotSaved)
        files.waitForTurn()
        assertNull(failureAfterStart())
    }

    private suspend fun failureAfterStart(): ExportFailure? {
        val files = ExportFiles(context)
        files.waitForTurn()
        return files.failure.value
    }

    /** One thing happens after the other, so everything before this share is done. */
    private suspend fun ExportFiles.waitForTurn() = share("gym-log.json") { contentOf("text") }
}
