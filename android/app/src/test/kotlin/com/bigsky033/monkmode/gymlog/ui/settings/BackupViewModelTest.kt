package com.bigsky033.monkmode.gymlog.ui.settings

import android.os.Looper
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.BackupImports
import com.bigsky033.monkmode.gymlog.data.BackupMaker
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.ExportFailure
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import com.bigsky033.monkmode.gymlog.data.ExportKind
import com.bigsky033.monkmode.gymlog.data.GymLogData
import com.bigsky033.monkmode.gymlog.data.PreviousDataFiles
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.TestDocuments
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.contentOf
import com.bigsky033.monkmode.gymlog.data.forgetSharedFolder
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Without the MainDispatcherRule, because Robolectric has a main thread, and the tests of screens need that one. */
@RunWith(RobolectricTestRunner::class)
class BackupViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var documents: TestDocuments
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock(LocalDateTime.of(2030, 5, 14, 19, 32))
    private val files = ExportFiles(RuntimeEnvironment.getApplication())
    private val data = GymLogData(database, writes, clock)
    private val imports = RuntimeEnvironment.getApplication()
        .let { BackupImports(it, data, PreviousDataFiles(it, clock)) }
    private val viewModel = newViewModel()

    @BeforeTest
    fun start() {
        documents = TestDocuments.start(folder.root)
        forgetSharedFolder()
    }

    @AfterTest
    fun close() = database.close()

    /** Each time the user comes to Settings, there is a new one. */
    private fun newViewModel() = BackupViewModel(BackupMaker(data, clock), files, imports)

    @Test
    fun `saves a Backup with the time in its name, and says so`() {
        val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
        runBlocking { CatalogStore(database, writes).save(squat) }
        val name = assertNotNull(viewModel.export.startSaving())
        assertEquals("gym-log-20300514-193200.json", name)

        viewModel.export.save(documents.create(name))

        val message = waitFor { viewModel.state.value.message }
        assertEquals(R.string.backup_saved, message.text)
        assertContains(documents.file(name).readText(), "\"name\": \"백 스쿼트\"")
        assertContains(documents.file(name).readText(), "\"2030-05-14T19:32:00Z\"")

        viewModel.closeMessage(message)
        waitUntil { viewModel.state.value.message == null }
    }

    /**
     * The thread that has saved the file tells all who want to know, one after the other. What changes meanwhile, it tells
     * afterwards. So the message can go a moment later.
     */
    @Test
    fun `a message also goes when it is closed while others still hear of the file`() {
        val mayHear = CountDownLatch(1)
        val slow = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                mayHear.await()
                block.run()
            }
        }
        // After the screen, so it hears later
        val other = CoroutineScope(slow).launch(start = CoroutineStart.UNDISPATCHED) {
            files.saved.collect { }
        }
        viewModel.export.save(documents.create("a.json"))
        val message = waitFor { viewModel.state.value.message }

        viewModel.closeMessage(message)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(message, viewModel.state.value.message)

        mayHear.countDown()
        waitUntil { viewModel.state.value.message == null }
        other.cancel()
    }

    /** Settings shows the message, whatever the user has exported. */
    @Test
    fun `says that a table was saved`() {
        runBlocking {
            files.save(documents.create("a.csv"), ExportKind.Table) { contentOf("date") }
        }

        assertEquals(R.string.table_saved, waitFor { viewModel.state.value.message }.text)
    }

    @Test
    fun `a second tap does nothing until the first export is over`() {
        assertNotNull(viewModel.export.startSaving())
        assertNull(viewModel.export.startSaving())
        viewModel.export.share()

        // Left without a choice
        viewModel.export.save(null)

        assertEquals(BackupState(), viewModel.state.value)
        assertNull(files.failure.value)
        val name = assertNotNull(viewModel.export.startSaving())
        documents.gate.acquire()
        viewModel.export.save(documents.create(name))
        assertNull(viewModel.export.startSaving())
        documents.gate.release()
        waitFor { viewModel.state.value.message }
        assertNotNull(viewModel.export.startSaving())
    }

    @Test
    fun `the share menu opens once, and until it is closed, nothing else starts`() {
        viewModel.export.share()
        viewModel.export.share()
        assertNull(viewModel.export.startSaving())
        val file = waitFor { viewModel.export.toShare.value }
        assertEquals("gym-log-20300514-193200.json", file.lastPathSegment)

        viewModel.export.shareMenuOpened()
        assertNull(viewModel.export.toShare.value)
        assertNull(viewModel.export.startSaving())

        viewModel.export.shareMenuClosed()
        assertNotNull(viewModel.export.startSaving())
    }

    @Test
    fun `an export that fails says nothing of success, and the next one can start`() {
        documents.isFull = true
        val name = assertNotNull(viewModel.export.startSaving())
        viewModel.export.save(documents.create(name))
        assertEquals(ExportFailure.NotSaved, waitFor { files.failure.value })
        assertNull(viewModel.state.value.message)
        assertNotNull(viewModel.export.startSaving())
        viewModel.export.save(null)

        database.close()
        viewModel.export.share()
        waitFor { viewModel.export.startSaving() }
        assertEquals(ExportFailure.NotMade, files.failure.value)
        assertNull(viewModel.export.toShare.value)

        viewModel.export.cannotChoosePlace()
        assertEquals(ExportFailure.NoFileDialog, files.failure.value)
        assertNotNull(viewModel.export.startSaving())
    }

    @Test
    fun `the answer of the file dialog also counts after Android has ended the app`() {
        documents.gate.acquire()
        // No tap on this screen has opened the dialog
        viewModel.export.save(documents.create("a.json"))
        assertNull(viewModel.export.startSaving())
        documents.gate.release()

        waitFor { viewModel.state.value.message }
        assertContains(documents.file("a.json").readText(), "\"format\": \"monk-mode/gym-log\"")
    }

    @Test
    fun `an export goes on when the user leaves Settings, and the next visit says so`() {
        documents.gate.acquire()
        val name = assertNotNull(viewModel.export.startSaving())
        viewModel.export.save(documents.create(name))

        // The old one is still there while the tabs change, and must not keep the news for itself
        val next = newViewModel()
        assertNull(next.export.startSaving())
        next.export.share()
        documents.gate.release()
        waitFor { viewModel.state.value.message }
        viewModel.viewModelScope.cancel()

        next.closeMessage(waitFor { next.state.value.message })
        assertNull(next.export.toShare.value)
        assertNotNull(next.export.startSaving())
        val later = newViewModel()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(later.state.value.message)
    }

    @Test
    fun `a dialog or share menu whose answer never comes holds up nothing on the next visit`() {
        assertNotNull(viewModel.export.startSaving())
        assertNotNull(newViewModel().export.startSaving())

        val sharing = newViewModel()
        sharing.export.share()
        waitFor { sharing.export.toShare.value }
        assertNull(sharing.export.startSaving())
        assertNotNull(newViewModel().export.startSaving())
    }

    private fun waitUntil(condition: () -> Boolean) = waitFor { true.takeIf { condition() } }

    /** Lets the main thread work until [value] is there. */
    private fun <T : Any> waitFor(value: () -> T?): T {
        val end = System.nanoTime() + WAIT_LIMIT * 1_000_000
        while (System.nanoTime() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            value()?.let { return it }
            Thread.sleep(5)
        }
        error("It did not happen in time")
    }
}
