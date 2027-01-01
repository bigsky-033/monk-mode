package com.bigsky033.monkmode.gymlog.ui.settings

import android.os.Looper
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.BackupImports
import com.bigsky033.monkmode.gymlog.data.BackupMaker
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import com.bigsky033.monkmode.gymlog.data.ImportProblem
import com.bigsky033.monkmode.gymlog.data.ImportStep
import com.bigsky033.monkmode.gymlog.data.ImportTestPhone
import com.bigsky033.monkmode.gymlog.data.Replacement
import com.bigsky033.monkmode.gymlog.data.forgetSharedFolder
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ImportInSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: ImportTestPhone
    private lateinit var files: ExportFiles
    private lateinit var imports: BackupImports
    private lateinit var viewModel: BackupViewModel

    @BeforeTest
    fun start() {
        phone = ImportTestPhone(folder.root)
        forgetSharedFolder()
        files = ExportFiles(phone.context)
        imports = phone.start()
        viewModel = newViewModel()
    }

    @AfterTest
    fun close() = phone.close()

    private fun newViewModel() =
        BackupViewModel(BackupMaker(phone.data, phone.clock), files, imports)

    @Test
    fun `imports and restores, and says so`() {
        import("Back squat")
        val message = waitFor { viewModel.state.value.message }
        assertEquals(R.string.import_done, message.text)
        assertNull(viewModel.state.value.previousData)
        viewModel.closeMessage(message)
        waitUntil { viewModel.state.value.message == null }

        phone.clock.time = phone.clock.time.plusDays(1)
        import("Wall sit")
        val previous = waitFor { viewModel.state.value.previousData }
        assertEquals(Replacement.Import, previous.replacement)

        viewModel.restore()
        agree()
        waitUntil { viewModel.state.value.message?.text == R.string.import_restored }
        assertEquals(Replacement.Restore, viewModel.state.value.previousData?.replacement)
    }

    @Test
    fun `a message for an old visit does not come again`() {
        import("Back squat")
        val next = newViewModel()

        next.closeMessage(waitFor { next.state.value.message })

        waitUntil { next.state.value.message == null }
        val later = newViewModel()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(later.state.value.message)
    }

    @Test
    fun `nothing else starts while the file dialog is open or an import is going on`() {
        assertTrue(viewModel.startImport())
        assertNothingStarts()

        viewModel.import(phone.file(phone.log("Back squat")))
        assertNothingStarts()
        val question = waitFor { imports.step.value as? ImportStep.Asking }
        assertNothingStarts()

        imports.cancel(question)
        assertNotNull(viewModel.export.startSaving())
    }

    private fun assertNothingStarts() {
        val step = imports.step.value
        assertFalse(viewModel.startImport())
        assertNull(viewModel.export.startSaving())
        viewModel.export.share()
        viewModel.restore()
        assertFalse(files.isRunning)
        assertEquals(step, imports.step.value)
    }

    @Test
    fun `no import starts while an export is going on`() {
        import("Back squat")
        import("Wall sit")
        phone.documents.gate.acquire()
        viewModel.export.startSaving()
        assertFalse(viewModel.startImport())
        viewModel.export.save(phone.documents.create("saved.json"))

        assertFalse(viewModel.startImport())
        viewModel.restore()
        assertNull(imports.step.value)

        phone.documents.gate.release()
        waitUntil { viewModel.state.value.message?.text == R.string.backup_saved }
        assertTrue(viewModel.startImport())
    }

    @Test
    fun `without a choice or a file dialog, the user can try again`() {
        assertTrue(viewModel.startImport())
        viewModel.import(null)
        assertNull(imports.step.value)

        assertTrue(viewModel.startImport())
        viewModel.cannotChooseFile()
        assertEquals(ImportProblem.NoFileDialog, imports.failure.value?.problem)
        assertTrue(viewModel.startImport())
    }

    private fun import(name: String) {
        assertTrue(viewModel.startImport())
        viewModel.import(phone.file(phone.log(name)))
        agree()
    }

    private fun agree() {
        imports.replace(waitFor { imports.step.value as? ImportStep.Asking })
        waitUntil { imports.step.value == null }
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
