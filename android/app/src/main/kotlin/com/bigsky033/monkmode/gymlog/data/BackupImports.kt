package com.bigsky033.monkmode.gymlog.data

import android.content.Context
import android.net.Uri
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.BackupProblem
import com.bigsky033.monkmode.gymlog.domain.BackupSummary
import com.bigsky033.monkmode.gymlog.domain.DecodedBackup
import com.bigsky033.monkmode.gymlog.domain.decodeBackup
import com.bigsky033.monkmode.gymlog.domain.summary
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.time.OffsetDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How far a [replacement] is. Nothing has changed until the last step. */
sealed interface ImportStep {
    val replacement: Replacement

    class Reading(override val replacement: Replacement) : ImportStep

    /** The user has to decide. */
    class Asking(
        override val replacement: Replacement,
        val madeAt: OffsetDateTime,
        val new: BackupSummary,
        val now: BackupSummary,
        val kept: Kept,
        /** The one from before, if there is one. */
        val previousData: PreviousData?,
        internal val backup: Backup
    ) : ImportStep

    class Replacing(override val replacement: Replacement) : ImportStep
}

/** Why a [replacement] did not happen. Everything is as it was before. */
class ImportFailure(val replacement: Replacement, val problem: ImportProblem)

sealed interface ImportProblem {
    data class Refused(val reason: BackupProblem) : ImportProblem

    /** The phone has no file dialog. */
    data object NoFileDialog : ImportProblem

    /** The app does not get to the file. */
    data object NotRead : ImportProblem

    /** The app does not get to its own data. */
    data object LogNotRead : ImportProblem

    /** The phone has too little memory for it. */
    data object TooLarge : ImportProblem

    /** The data in the app could not be kept as Previous Data. */
    data object NotKept : ImportProblem

    /** The database did not take the new data. */
    data object NotReplaced : ImportProblem

    /** The app was ended before it was done. */
    data object Interrupted : ImportProblem
}

/**
 * Replaces the whole gym log with a Backup or with the Previous Data. It reads the file, asks, keeps the data that is there
 * as Previous Data, and only then replaces it. Leaving the screen does not stop this.
 */
@Singleton
class BackupImports @Inject constructor(
    @ApplicationContext private val context: Context,
    private val data: GymLogData,
    private val previous: PreviousDataFiles
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val mutableStep = MutableStateFlow<ImportStep?>(null)

    /** What is going on. Null most of the time. Only one import can go on at a time. */
    val step: StateFlow<ImportStep?> = mutableStep.asStateFlow()

    /** How many [withoutImport] are running. */
    private val others = MutableStateFlow(0)

    /**
     * Runs [work], such as an Automatic Backup, while no import is going on. Otherwise it waits for the end of that one. The
     * next import waits until [work] is done, before it reads anything. So [work] has to end at some time.
     */
    suspend fun <T> withoutImport(work: suspend () -> T): T {
        while (true) {
            step.first { it == null }
            // Both sides first say that they start, and then look at the other one. So at least one of them notices.
            others.update { it + 1 }
            try {
                if (step.value == null) return work()
            } finally {
                others.update { it - 1 }
            }
        }
    }

    private val mutableFailure = MutableStateFlow<ImportFailure?>(null)

    /** Why the last one did not happen, until the user knows of it. */
    val failure: StateFlow<ImportFailure?> = mutableFailure.asStateFlow()

    private val mutableDone = MutableStateFlow<Replacement?>(null)

    /** The last one that has worked, until the user knows of it. */
    val done: StateFlow<Replacement?> = mutableDone.asStateFlow()

    private val mutablePreviousData = MutableStateFlow<PreviousData?>(null)
    val previousData: StateFlow<PreviousData?> = mutablePreviousData.asStateFlow()

    private val mutableReplacements = MutableStateFlow<Int?>(null)

    /**
     * How often the gym log was replaced. With each change, all screens have to start anew, because what they hold belongs to
     * the old one. The app does that for them. Whatever lives longer than a screen and holds something of the gym log has to
     * look at this itself. Null for a moment after the start of the app.
     */
    val replacements: StateFlow<Int?> = mutableReplacements.asStateFlow()

    /** What it does first. Until it is over, nothing else reads or writes the files of the Previous Data. */
    internal val start = scope.launch {
        runCatching {
            // Nobody knows whether one was going on when the database was lost
            val wasLost = keepWhatIsLeft()
            deleteUnfinished().takeUnless { wasLost }
        }.getOrNull()?.let { report(it, ImportProblem.Interrupted) }
        // If the database does not open, the screens are there anyway, and say so as they always do
        settle(runCatching { data.replacements() }.getOrDefault(0))
    }

    /**
     * When the database was lost, the Previous Data is the only copy of the gym log. From now on it counts again, so nothing
     * deletes it, and the next replacement has a number of its own. Returns whether this was so.
     */
    private suspend fun keepWhatIsLeft(): Boolean {
        // This comes first, before the user can enter anything. Reading a copy can take seconds.
        // Without an answer, it can have been lost. Then it is better to keep a copy that nobody needs.
        val isEmpty = readOrNull { data.isEmpty() } ?: true
        if (!isEmpty) return false
        val left = previous.findLeft(askForReplacements()) ?: return false
        data.countOnFrom(left)
        return true
    }

    /** Does not give up at once. The next start is too late, because the gym log may not be empty any more then. */
    private suspend fun askForReplacements(): Int {
        repeat(2) {
            readOrNull { data.replacements() }?.let { return it }
            delay(1.seconds)
        }
        return data.replacements()
    }

    /** Only the database knows which ones have happened. If it does not say so, everything stays. */
    private suspend fun deleteUnfinished() = previous.deleteUnfinished(data.replacements())

    /** Reads the [file] of a Backup, and then asks. */
    fun read(file: Uri) = read(Replacement.Import) { context.contentResolver.openInputStream(file) }

    fun readPreviousData() = read(Replacement.Restore) { previous.open(last()) }

    private fun last() = checkNotNull(replacements.value)

    private fun read(replacement: Replacement, open: () -> InputStream?) {
        val reading = ImportStep.Reading(replacement)
        if (!mutableStep.compareAndSet(null, reading)) return
        mutableDone.value = null
        scope.launch {
            start.join()
            others.first { it == 0 }
            val result = runCatching {
                val file = decodeBackup {
                    val stream = open() ?: throw IOException("There is no such file")
                    FileOfBackup(stream, isNeeded = { step.value === reading })
                }
                when (file) {
                    is DecodedBackup.Refused -> throw Failed(ImportProblem.Refused(file.problem))

                    is DecodedBackup.Complete -> runCatching { question(replacement, file) }
                        .getOrElse { throw Failed(it.problem(or = ImportProblem.LogNotRead)) }
                }
            }
            // The user may have cancelled it meanwhile
            if (!mutableStep.compareAndSet(reading, result.getOrNull())) return@launch
            result.onFailure { report(replacement, it.problem(or = ImportProblem.NotRead)) }
        }
    }

    private suspend fun question(
        replacement: Replacement,
        file: DecodedBackup.Complete
    ): ImportStep.Asking {
        val last = data.replacements()
        val now = data.readAll()
        return ImportStep.Asking(
            replacement = replacement,
            madeAt = file.madeAt,
            new = file.backup.summary(),
            now = now.summary(),
            kept = previous.planFor(now, replacement, last),
            previousData = previous.find(last),
            backup = file.backup
        )
    }

    /** The user does not want it. Once the data is being replaced, it is too late for that. */
    fun cancel(step: ImportStep) {
        if (step !is ImportStep.Replacing) mutableStep.compareAndSet(step, null)
    }

    /** The answer to a [question]. The second of two quick taps does nothing. */
    fun replace(question: ImportStep.Asking) {
        val replacement = question.replacement
        if (!mutableStep.compareAndSet(question, ImportStep.Replacing(replacement))) return
        scope.launch {
            var next = last()
            runCatching {
                data.replaceAll(question.backup) { now, number ->
                    runCatching { previous.keep(now, question.backup, replacement, number) }
                        .onFailure { throw Failed(it.problem(or = ImportProblem.NotKept)) }
                    next = number
                }
            }.onSuccess {
                settle(next)
                mutableDone.value = replacement
            }.onFailure {
                runCatching { deleteUnfinished() }
                report(replacement, it.problem(or = ImportProblem.NotReplaced))
            }
            mutableStep.value = null
        }
    }

    /** The replacement [last] has happened, whatever goes wrong here. */
    private suspend fun settle(last: Int) {
        mutableReplacements.value = last
        runCatching {
            mutablePreviousData.value = previous.find(last)
            val outdated = previous.findOutdated(last)
            // If the phone goes off before that, it can still have the old gym log, and with it the older Previous Data
            if (outdated.isNotEmpty() && data.waitUntilStored()) outdated.forEach { it.delete() }
        }
    }

    /** The user must hear that a [replacement] did not happen. */
    fun report(replacement: Replacement, problem: ImportProblem) {
        mutableFailure.value = ImportFailure(replacement, problem)
    }

    /** The user knows that it has failed. A newer [failure] stays. */
    fun clear(failure: ImportFailure) {
        mutableFailure.compareAndSet(failure, null)
    }

    /** The user knows that it has worked. */
    fun clearDone() {
        mutableDone.value = null
    }
}

private class Failed(val problem: ImportProblem) : Exception()

private fun Throwable.problem(or: ImportProblem) = when (this) {
    is Failed -> problem
    is OutOfMemoryError -> ImportProblem.TooLarge
    else -> or
}

/** Stops when nobody waits for it any more, or when it is larger than what fits into the memory of the phone. */
private class FileOfBackup(file: InputStream, private val isNeeded: () -> Boolean) :
    FilterInputStream(file) {
    private var left = Runtime.getRuntime().maxMemory() / 4

    override fun read(): Int = super.read().also { count(1) }

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int =
        super.read(bytes, offset, length).also(::count)

    private fun count(bytes: Int) {
        if (!isNeeded()) throw IOException("Cancelled")
        left -= bytes
        if (left < 0) throw Failed(ImportProblem.TooLarge)
    }
}
