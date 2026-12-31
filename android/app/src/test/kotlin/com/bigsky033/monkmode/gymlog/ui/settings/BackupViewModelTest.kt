package com.bigsky033.monkmode.gymlog.ui.settings

import android.os.Looper
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.BackupImports
import com.bigsky033.monkmode.gymlog.data.BackupMaker
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.ExportFailure
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import com.bigsky033.monkmode.gymlog.data.GymLogData
import com.bigsky033.monkmode.gymlog.data.PreviousDataFiles
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.TestDocuments
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.forgetSharedFolder
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.cancel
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

    /** Not while the [imports] still read at their start. SQLite can crash when its database is closed below a read. */
    @AfterTest
    fun close() {
        runBlocking { imports.start.join() }
        database.close()
    }

    /** Each time the user comes to Settings, there is a new one. */
    private fun newViewModel() = BackupViewModel(BackupMaker(data, clock), files, imports)

    @Test
    fun `saves a Backup with the time in its name, and says so`() {
        val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
        runBlocking { CatalogStore(database, writes).save(squat) }
        val name = assertNotNull(viewModel.startSaving())
        assertEquals("gym-log-20300514-193200.json", name)

        viewModel.save(documents.create(name))

        val message = waitFor { viewModel.state.value.message }
        assertEquals(R.string.backup_saved, message.text)
        assertContains(documents.file(name).readText(), "\"name\": \"백 스쿼트\"")
        assertContains(documents.file(name).readText(), "\"2030-05-14T19:32:00Z\"")

        viewModel.closeMessage(message)
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(viewModel.state.value.message)
    }

    @Test
    fun `a second tap does nothing until the first export is over`() {
        assertNotNull(viewModel.startSaving())
        assertNull(viewModel.startSaving())
        viewModel.share()

        // Left without a choice
        viewModel.save(null)

        assertEquals(BackupState(), viewModel.state.value)
        assertNull(files.failure.value)
        val name = assertNotNull(viewModel.startSaving())
        documents.gate.acquire()
        viewModel.save(documents.create(name))
        assertNull(viewModel.startSaving())
        documents.gate.release()
        waitFor { viewModel.state.value.message }
        assertNotNull(viewModel.startSaving())
    }

    @Test
    fun `the share menu opens once, and until it is closed, nothing else starts`() {
        viewModel.share()
        viewModel.share()
        assertNull(viewModel.startSaving())
        val file = waitFor { viewModel.state.value.toShare }
        assertEquals("gym-log-20300514-193200.json", file.lastPathSegment)

        viewModel.shareMenuOpened()
        assertNull(viewModel.state.value.toShare)
        assertNull(viewModel.startSaving())

        viewModel.shareMenuClosed()
        assertNotNull(viewModel.startSaving())
    }

    @Test
    fun `an export that fails says nothing of success, and the next one can start`() {
        documents.isFull = true
        val name = assertNotNull(viewModel.startSaving())
        viewModel.save(documents.create(name))
        assertEquals(ExportFailure.NotSaved, waitFor { files.failure.value })
        assertNull(viewModel.state.value.message)
        assertNotNull(viewModel.startSaving())
        viewModel.save(null)

        close()
        viewModel.share()
        waitFor { viewModel.startSaving() }
        assertEquals(ExportFailure.NotMade, files.failure.value)
        assertNull(viewModel.state.value.toShare)

        viewModel.cannotChoosePlace()
        assertEquals(ExportFailure.NoFileDialog, files.failure.value)
        assertNotNull(viewModel.startSaving())
    }

    @Test
    fun `the answer of the file dialog also counts after Android has ended the app`() {
        documents.gate.acquire()
        // No tap on this screen has opened the dialog
        viewModel.save(documents.create("a.json"))
        assertNull(viewModel.startSaving())
        documents.gate.release()

        waitFor { viewModel.state.value.message }
        assertContains(documents.file("a.json").readText(), "\"format\": \"monk-mode/gym-log\"")
    }

    @Test
    fun `an export goes on when the user leaves Settings, and the next visit says so`() {
        documents.gate.acquire()
        val name = assertNotNull(viewModel.startSaving())
        viewModel.save(documents.create(name))

        // The old one is still there while the tabs change, and must not keep the news for itself
        val next = newViewModel()
        assertNull(next.startSaving())
        next.share()
        documents.gate.release()
        waitFor { viewModel.state.value.message }
        viewModel.viewModelScope.cancel()

        next.closeMessage(waitFor { next.state.value.message })
        assertNull(next.state.value.toShare)
        assertNotNull(next.startSaving())
        val later = newViewModel()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(later.state.value.message)
    }

    @Test
    fun `a dialog or share menu whose answer never comes holds up nothing on the next visit`() {
        assertNotNull(viewModel.startSaving())
        assertNotNull(newViewModel().startSaving())

        val sharing = newViewModel()
        sharing.share()
        waitFor { sharing.state.value.toShare }
        assertNull(sharing.startSaving())
        assertNotNull(newViewModel().startSaving())
    }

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
