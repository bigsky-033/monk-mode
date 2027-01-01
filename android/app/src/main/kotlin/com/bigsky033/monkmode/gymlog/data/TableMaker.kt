package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.Period
import com.bigsky033.monkmode.gymlog.domain.encodeTable
import com.bigsky033.monkmode.gymlog.domain.tableFileName
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Makes the file of a Table Export. It only reads the gym log, and never while an import replaces it. */
class TableMaker @Inject constructor(
    private val data: GymLogData,
    private val imports: BackupImports,
    private val clock: Clock
) {
    fun today(): LocalDate = LocalDate.now(clock)

    /** What is in the gym log now. A long one takes a moment, so it is never read on the main thread. */
    suspend fun log(): Backup = withContext(Dispatchers.IO) {
        imports.withoutImport { data.readAll() }
    }

    fun fileName(period: Period?): String = tableFileName(period, LocalDateTime.now(clock))

    /** Fails when the [period] has no performed Set. So there is never a file without a row. */
    suspend fun text(period: Period?): String =
        checkNotNull(encodeTable(log(), period)) { "There is nothing to export" }
}
