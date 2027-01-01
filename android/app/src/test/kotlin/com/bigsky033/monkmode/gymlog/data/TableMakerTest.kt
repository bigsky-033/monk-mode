package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Period
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The phone has May 14, 2030. */
@RunWith(RobolectricTestRunner::class)
class TableMakerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: ImportTestPhone
    private lateinit var imports: BackupImports
    private lateinit var tables: TableMaker
    private val workoutDay = LocalDate.of(2030, 5, 12)

    @BeforeTest
    fun start() {
        phone = ImportTestPhone(folder.root)
        phone.data.trainOn(listOf(workoutDay))
        imports = phone.start()
        tables = TableMaker(phone.data, imports, phone.clock)
    }

    @AfterTest
    fun close() = phone.close()

    @Test
    fun `makes the table and its name from the gym log and the clock of the phone`() = runTest {
        assertEquals(LocalDate.of(2030, 5, 14), tables.today())
        assertEquals("gym-log-sets-all-20300514-190000.csv", tables.fileName(null))
        assertContains(tables.text(null), "\r\n2030-05-12,,에어 스쿼트,")
    }

    @Test
    fun `fails instead of making a table without a row`() = runTest {
        val dayAfter = workoutDay.plusDays(1)

        assertFailsWith<IllegalStateException> { tables.text(Period(dayAfter, dayAfter)) }
    }

    @Test
    fun `waits for the end of an import`() = runTest {
        imports.read(phone.file(phone.log("월 싯")))
        val question = imports.question()

        val text = async(start = CoroutineStart.UNDISPATCHED) { tables.text(null) }
        // Long enough to read such a small gym log many times
        withContext(Dispatchers.IO) { delay(300) }
        assertFalse(text.isCompleted)

        imports.cancel(question)
        assertContains(text.await(), "에어 스쿼트")
    }
}
