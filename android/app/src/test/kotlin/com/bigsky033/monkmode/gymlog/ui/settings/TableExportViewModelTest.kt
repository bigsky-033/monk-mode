package com.bigsky033.monkmode.gymlog.ui.settings

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.ExportFailure
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import com.bigsky033.monkmode.gymlog.data.ExportKind
import com.bigsky033.monkmode.gymlog.data.ImportTestPhone
import com.bigsky033.monkmode.gymlog.data.TableMaker
import com.bigsky033.monkmode.gymlog.data.forgetSharedFolder
import com.bigsky033.monkmode.gymlog.data.trainOn
import com.bigsky033.monkmode.gymlog.domain.Period
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Like [BackupViewModelTest], without the MainDispatcherRule. The phone has May 14, 2030. */
@RunWith(RobolectricTestRunner::class)
class TableExportViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: ImportTestPhone
    private lateinit var files: ExportFiles
    private val saved = SavedStateHandle()
    private val viewModels = mutableListOf<TableExportViewModel>()

    @BeforeTest
    fun start() {
        phone = ImportTestPhone(folder.root)
        files = ExportFiles(phone.context)
        forgetSharedFolder()
    }

    @AfterTest
    fun close() {
        viewModels.forEach { it.viewModelScope.cancel() }
        phone.close()
    }

    /** With Workouts on these days of May 2030. Each has one ticked Set. */
    private fun open(vararg days: Int, notTicked: Int? = null): TableExportViewModel {
        phone.data.trainOn(days.map(::may), notTicked = notTicked?.let(::may))
        return newViewModel()
    }

    private fun newViewModel(): TableExportViewModel {
        val imports = phone.start()
        val tables = TableMaker(phone.data, imports, phone.clock)
        return TableExportViewModel(saved, tables, files, imports).also { viewModels += it }
    }

    @Test
    fun `everything is preselected, and saved with a name that says so`() {
        val viewModel = open(10, 12)
        assertEquals(TableExportState(), viewModel.state.value)

        assertEquals("gym-log-sets-all-20300514-190000.csv", viewModel.save())
        assertEquals(listOf(may(10), may(12)), savedDates())
    }

    @Test
    fun `choosing dates starts with the first Workout and today`() {
        val viewModel = open(10, 12)

        viewModel.chooseDates()

        waitFor { viewModel.state.value.period }
        assertEquals(Period(may(10), may(14)), viewModel.state.value.period)
    }

    @Test
    fun `without a Workout before today, both dates are today`() {
        // The clock of the phone was wrong on that day
        val viewModel = open(20)

        viewModel.chooseDates()

        assertEquals(Period(may(14), may(14)), waitFor { viewModel.state.value.period })
    }

    @Test
    fun `only the chosen period is saved, and its dates are in the name`() {
        val viewModel = open(9, 10, 12, 13)
        viewModel.choose(may(10), may(12))

        val name = viewModel.save()

        assertEquals("gym-log-sets-2030-05-10-to-2030-05-12-20300514-190000.csv", name)
        assertEquals(listOf(may(10), may(12)), savedDates())
    }

    @Test
    fun `the last date cannot be before the first one`() {
        val viewModel = open(10)
        viewModel.choose(may(10), may(12))

        viewModel.changeLast(may(9))
        viewModel.changeFirst(may(13))

        assertEquals(Period(may(10), may(12)), viewModel.state.value.period)
    }

    @Test
    fun `says that a period has nothing ticked`() {
        val viewModel = open(10, notTicked = 12)
        viewModel.choose(may(11), may(14))
        waitFor { viewModel.state.value.isEmpty.takeIf { it } }

        viewModel.changeFirst(may(10))
        waitFor { viewModel.state.value.isEmpty.not().takeIf { it } }

        viewModel.changeFirst(may(12))
        viewModel.chooseEverything()
        waitFor { viewModel.state.value.isEmpty.not().takeIf { it } }
        assertNull(viewModel.state.value.period)
    }

    /** The button is off then, but a tap can be faster than reading the gym log. */
    @Test
    fun `no file is made without a ticked Set`() {
        val viewModel = open(notTicked = 12)

        val name = assertNotNull(viewModel.export.startSaving())
        viewModel.export.save(phone.documents.create(name))

        assertEquals(ExportFailure.NotMade, waitFor { files.failure.value })
        assertFalse(phone.documents.file(name).exists())
    }

    @Test
    fun `shares the chosen period`() {
        val viewModel = open(10, 12)
        viewModel.choose(may(12), may(14))

        viewModel.export.share()

        val file = waitFor { viewModel.export.toShare.value }
        assertEquals(
            "gym-log-sets-2030-05-12-to-2030-05-14-20300514-190000.csv",
            file.lastPathSegment
        )
        val text = phone.context.contentResolver.openInputStream(file)!!.use { it.readBytes() }
        assertEquals(listOf(may(12)), dates(text.decodeToString()))
    }

    @Test
    fun `a chosen place is for the chosen period, also after Android has ended the app`() {
        open(10, 12).choose(may(12), may(14))

        newViewModel().export.save(phone.documents.create(FILE))

        waitFor { files.saved.value }
        assertEquals(listOf(may(12)), savedDates())
    }

    @Test
    fun `an export does not change the gym log`() {
        val viewModel = open(10, notTicked = 12)
        val before = runBlocking { phone.data.readAll() }

        viewModel.save()

        assertEquals(before, runBlocking { phone.data.readAll() })
    }

    private fun TableExportViewModel.choose(first: LocalDate, last: LocalDate) {
        chooseDates()
        waitFor { state.value.period }
        changeLast(last)
        changeFirst(first)
        waitFor { state.value.period.takeIf { it == Period(first, last) } }
    }

    /** Returns the name that it has suggested. */
    private fun TableExportViewModel.save(): String {
        val name = assertNotNull(export.startSaving())
        export.save(phone.documents.create(FILE))
        assertEquals(ExportKind.Table, waitFor { files.saved.value })
        return name
    }

    private fun savedDates() = dates(phone.documents.file(FILE).readText())

    private fun dates(table: String) = table.lines().drop(1).filter { it.isNotEmpty() }
        .map { LocalDate.parse(it.substringBefore(',')) }

    private fun may(day: Int) = LocalDate.of(2030, 5, day)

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

    private companion object {
        const val FILE = "a.csv"
    }
}
