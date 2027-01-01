package com.bigsky033.monkmode.gymlog.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the user can export by hand. */
enum class ExportKind(val mimeType: String) {
    Backup("application/json"),
    Table("text/csv")
}

/**
 * What to write into a file. It can do that piece by piece, so that not all of it has to be in memory. When it is asked
 * again, it writes the same again.
 */
fun interface FileContent {
    fun writeTo(file: OutputStream)
}

/** A [text] that is short enough to be in memory as a whole. */
fun contentOf(text: String): FileContent {
    val bytes = text.encodeToByteArray()
    return FileContent { it.write(bytes) }
}

/** Why an export has failed. It never says what was in the file. */
enum class ExportFailure {
    /** The app could not make the content, so nothing was written. */
    NotMade,

    /** The same, and the empty file that Android's file dialog has created is still there. */
    EmptyFileLeft,

    /** The phone has no file dialog. */
    NoFileDialog,

    /** The chosen place did not take the file. An older one that it should replace is still there. */
    NotSaved,

    /** The chosen place did not take the file, and the older one that it should replace is gone. */
    ReplacedFileLost,

    /** Something is there, but it is not the whole export. */
    BrokenFileLeft,

    /** The app was ended before the user knew how the last save went. */
    Interrupted,

    /** There is no file to share. */
    NotShared
}

/**
 * Puts the files that the app makes where the user wants them, one after the other. Leaving the screen does not stop
 * this. Otherwise, half a file could stay behind, and nobody would know.
 */
@Singleton
class ExportFiles @Inject constructor(@ApplicationContext private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val turn = Mutex()
    private val running = AtomicInteger()
    private val resolver get() = context.contentResolver

    /** Whether an export is going on, whichever screen has started it. */
    val isRunning get() = running.get() > 0

    private val mutableSaved = MutableStateFlow<ExportKind?>(null)

    /** What the last save has saved, until the user knows of it. Null when it has not worked. */
    val saved: StateFlow<ExportKind?> = mutableSaved.asStateFlow()

    private val mutableFailure = MutableStateFlow<ExportFailure?>(null)

    /** Why the last export has failed, until the user knows of it. The app shows it, whichever screen is open. */
    val failure: StateFlow<ExportFailure?> = mutableFailure.asStateFlow()

    /**
     * An empty file that is there from the start of a save until it has worked, or until the user knows that it has not.
     * So the app can still say it after Android has ended it. Not in Android's own backup, because it means nothing on
     * another phone.
     */
    private val marker by lazy { File(context.noBackupFilesDir, "unfinished-save") }

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            inTurn {
                if (marker.exists()) mutableFailure.compareAndSet(null, ExportFailure.Interrupted)
            }
        }
    }

    /** The user knows that the file was saved. */
    fun clearSaved() {
        mutableSaved.value = null
    }

    /** Tells the user that an export has failed before there was anything to write. */
    fun report(failure: ExportFailure) {
        mutableFailure.value = failure
    }

    /** The user knows of [failure]. A newer one stays. */
    fun clear(failure: ExportFailure) {
        if (!mutableFailure.compareAndSet(failure, null)) return
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            // The next save can have failed by then
            inTurn { if (mutableFailure.value == null) marker.delete() }
        }
    }

    /**
     * Writes what [makeContent] returns to the file [to], which the user has chosen. Returns whether all of it is there. The
     * user learns of it through [saved] or [failure].
     */
    suspend fun save(to: Uri, kind: ExportKind, makeContent: suspend () -> FileContent): Boolean {
        val problem = export(tell = { tellIfSaved(kind, it) }) {
            // From an earlier save. It must not look like the result of this one.
            clearSaved()
            // Without free space, this fails, too. But the chosen place can be somewhere else.
            runCatching { marker.createNewFile() }
            write(to, makeContent).also { if (it == null) marker.delete() }
        }
        return problem == null
    }

    private fun tellIfSaved(kind: ExportKind, problem: ExportFailure?) {
        if (problem == null) mutableSaved.value = kind else report(problem)
    }

    private suspend fun write(to: Uri, makeContent: suspend () -> FileContent): ExportFailure? {
        val (content, expected) = runCatching {
            // This goes through all of it once. So what cannot be made fails here, and not when an older file is gone.
            makeContent().let { it to fingerprint(it::writeTo) }
        }.getOrElse {
            // An older file that the user wants to replace is not empty, and stays
            val isLeft = isEmpty(to) && !delete(to)
            return if (isLeft) ExportFailure.EmptyFileLeft else ExportFailure.NotMade
        }
        val isReplacing = !isEmpty(to)
        var isChanged = false
        val isWritten = runCatching {
            // Without the "t", the end of a longer file would stay
            checkNotNull(resolver.openOutputStream(to, "wt")).use {
                isChanged = true
                content.writeTo(it)
                it.waitUntilStored()
            }
        }.isSuccess
        return when {
            isWritten && has(to, expected) -> null

            // Perhaps it is only not there yet, for example on a server. So it may be good, and has to stay.
            isWritten -> ExportFailure.BrokenFileLeft

            !isChanged && !isEmpty(to) -> ExportFailure.NotSaved

            !delete(to) -> ExportFailure.BrokenFileLeft

            isReplacing -> ExportFailure.ReplacedFileLost

            else -> ExportFailure.NotSaved
        }
    }

    /**
     * Writes what [makeContent] returns to a file with this [name] for the share menu, and returns its address. The files of
     * earlier shares go away. Returns null when it fails, and then the user learns of it through [failure].
     */
    suspend fun share(name: String, makeContent: suspend () -> FileContent): Uri? = export {
        val folder = File(context.cacheDir, "shared")
        folder.deleteRecursively()
        val content = runCatching { makeContent() }.getOrElse {
            report(ExportFailure.NotMade)
            return@export null
        }
        runCatching {
            check(folder.mkdirs()) { "There is no folder for it" }
            val file = File(folder, name)
            file.outputStream().use(content::writeTo)
            FileProvider.getUriForFile(context, "${context.packageName}.shared", file)
        }.onFailure {
            folder.deleteRecursively()
            report(ExportFailure.NotShared)
        }.getOrNull()
    }

    /**
     * Undispatched, so that [isRunning] is true before the caller goes on. It is false again before [tell] says how it went,
     * so that the user can start the next export at once.
     */
    private suspend fun <T> export(tell: (T) -> Unit = {}, work: suspend () -> T): T =
        scope.async(start = CoroutineStart.UNDISPATCHED) {
            running.incrementAndGet()
            inTurn {
                try {
                    work()
                } finally {
                    running.decrementAndGet()
                }.also(tell)
            }
        }.await()

    /** Never on the main thread, also when the caller is there. */
    private suspend fun <T> inTurn(work: suspend () -> T): T =
        turn.withLock { withContext(Dispatchers.IO) { work() } }

    /** Whether the [file] has what the [expected] fingerprint stands for, and nothing else. */
    private fun has(file: Uri, expected: String) = runCatching {
        checkNotNull(resolver.openInputStream(file)).use { content ->
            fingerprint { content.copyTo(it) } == expected
        }
    }.getOrDefault(false)

    /** Android's file dialog creates a new file before the app has written anything. */
    private fun isEmpty(file: Uri) =
        runCatching { checkNotNull(resolver.openInputStream(file)).use { it.read() } }
            .getOrNull() == -1

    private fun delete(file: Uri) =
        runCatching { DocumentsContract.deleteDocument(resolver, file) }.getOrDefault(false)
}
