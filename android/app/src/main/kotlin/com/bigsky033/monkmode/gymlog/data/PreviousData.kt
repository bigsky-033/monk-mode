package com.bigsky033.monkmode.gymlog.data

import android.content.Context
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.BackupSummary
import com.bigsky033.monkmode.gymlog.domain.DecodedBackup
import com.bigsky033.monkmode.gymlog.domain.asInFile
import com.bigsky033.monkmode.gymlog.domain.decodeBackup
import com.bigsky033.monkmode.gymlog.domain.encodeBackup
import com.bigsky033.monkmode.gymlog.domain.summary
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.time.LocalDate
import java.time.OffsetDateTime
import javax.inject.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

/** What puts other data in the place of the whole gym log. */
enum class Replacement {
    /** A Backup from a file. */
    Import,

    /** The Previous Data. */
    Restore
}

/** The gym log as it was at one [time], and how much is in it. */
data class PreviousData(
    val time: OffsetDateTime,
    /** What it would undo. After an import, that is always the import, also when the data is from before an earlier one. */
    val replacement: Replacement,
    val content: BackupSummary
)

/** What becomes of the data in the app when other data takes its place. */
enum class Kept {
    /** There is none. If there is Previous Data, it stays. */
    Nothing,

    /** It becomes the Previous Data, and there was none. */
    Now,

    /** It becomes the Previous Data in the place of the older one. */
    NowInsteadOfOlder,

    /** The Previous Data stays. The user has not changed what the last import has brought, so that is in a file. */
    Older
}

/**
 * Keeps the Previous Data. It is a Backup in a private folder, which is not part of Android's own backup. That one has a
 * limit of 25 MB, and the gym log itself needs the space.
 *
 * Each replacement has a number, as in [GymLogData.replacements], and up to two files with it: the Previous Data, and notes
 * about it. They are there before the database changes. As soon as the database has the number too, they count, and the ones
 * from before can go. So there is no moment without Previous Data, whenever the phone goes off.
 */
class PreviousDataFiles @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock
) {
    private val folder by lazy { File(context.noBackupFilesDir, "previous-data") }

    private fun data(number: Int) = File(folder, "$number.json")

    private fun notes(number: Int) = File(folder, "$number.notes")

    /** Throws when the [folder] cannot be read. So nobody takes it for an empty one, and puts something in its place. */
    private val all: List<File>
        get() = if (folder.exists()) checkNotNull(folder.listFiles()).toList() else emptyList()

    private val File.number get() = nameWithoutExtension.toInt()

    private val numbersOfData get() = all.filter { it.extension == "json" }.map { it.number }

    /** The number of the Previous Data after the replacement [last]. */
    private fun numberOfData(last: Int) = numbersOfData.filter { it <= last }.maxOrNull()

    /** Null when they are not there, or damaged. Nothing that counts may depend on them. */
    private fun readNotes(number: Int) =
        runCatching { Json.decodeFromString<Notes>(notes(number).readText()) }.getOrNull()

    private fun readData(number: Int) =
        decodeBackup { data(number).inputStream() } as? DecodedBackup.Complete

    /** The Previous Data, if there is some. [last] is the number of the last replacement. */
    fun find(last: Int): PreviousData? {
        val number = numberOfData(last) ?: return null
        val notes = readNotes(number)
        // The older data has stayed, or there was nothing to keep
        val isFromLast = number == last
        val replacement = notes?.replacement?.takeIf { isFromLast } ?: Replacement.Import
        if (notes != null) return PreviousData(notes.time, replacement, notes.content)
        // The data knows the same, but reading all of it takes longer
        return readData(number)?.let {
            PreviousData(it.madeAt, replacement, it.backup.summary())
        }
    }

    fun open(last: Int): InputStream = data(checkNotNull(numberOfData(last))).inputStream()

    /** What the next [replacement] does to the data that is there [now]. */
    fun planFor(now: Backup, replacement: Replacement, last: Int): Kept {
        val hasOlder = find(last) != null
        // Whoever has chosen the wrong file chooses the right one next. That must not take away the data from before both.
        val isFromFile = replacement == Replacement.Import && hasOlder &&
            readNotes(last)?.imported?.isSameAs(now) == true
        return when {
            now.summary().isEmpty -> Kept.Nothing
            isFromFile -> Kept.Older
            hasOlder -> Kept.NowInsteadOfOlder
            else -> Kept.Now
        }
    }

    /**
     * Stores what is there [now] before the [replacement] with the number [next] puts [new] in its place. It is only done
     * when the phone has really stored the data, and when all of it can be read again. Otherwise it throws.
     */
    fun keep(now: Backup, new: Backup, replacement: Replacement, next: Int) {
        check(folder.isDirectory || folder.mkdirs()) { "There is no folder for it" }
        val last = next - 1
        val time = OffsetDateTime.now(clock)
        val imported = when (replacement) {
            Replacement.Import -> ImportedData(new)
            Replacement.Restore -> readNotes(last)?.imported
        }
        // First, so that an interrupted replacement leaves something behind in any case
        store(notes(next)) {
            val notes = Notes(replacement, time, now.summary(), imported)
            it.write(Json.encodeToString(notes).toByteArray())
        }
        val plan = planFor(now, replacement, last)
        if (plan == Kept.Now || plan == Kept.NowInsteadOfOlder) {
            store(data(next)) { encodeBackup(now, time, it) }
            check(readData(next)?.backup?.asInFile() == now.asInFile()) {
                "The file has something else"
            }
        }
    }

    private fun store(file: File, write: (OutputStream) -> Unit) = file.outputStream().use {
        write(it)
        it.waitUntilStored()
    }

    /**
     * The number of the newest data that can be read, when there is some, but none counts after the replacement [last]. Next
     * to an empty gym log, that one is all that is left: an empty gym log never becomes Previous Data, so the database was
     * lost, or it has never got what the user has entered.
     */
    fun findLeft(last: Int): Int? = numbersOfData.sortedDescending()
        .takeIf { numberOfData(last) == null }
        ?.firstOrNull { readData(it) != null }

    /**
     * Deletes what belongs to a replacement after the [last] one, because that has not happened. Returns what it would have
     * been, or null if there was none.
     */
    fun deleteUnfinished(last: Int): Replacement? {
        val unfinished = all.filter { it.number > last }.ifEmpty { return null }
        val notes = readNotes(unfinished.first().number)
        unfinished.forEach { it.delete() }
        return notes?.replacement ?: Replacement.Import
    }

    /** What nobody needs any more after the replacement [last]. */
    fun findOutdated(last: Int): List<File> {
        val data = numberOfData(last)
        // The notes of the last one also say what the last import has brought
        return all.filter { it.number < last && it.number != data }
    }
}

/**
 * What the app wants to know about a replacement later, without reading all of the data again: what was there at its [time],
 * and what is there since then. When a part of it is damaged, none of it can be read.
 */
@Serializable
private class Notes(
    val replacement: Replacement,
    private val madeAt: String,
    private val exercises: Int,
    private val workouts: Int,
    private val firstDate: String?,
    private val lastDate: String?,
    /** Missing in the notes of an app that had no Routines yet. */
    private val routines: Int = 0,
    /** What the last import has brought. A restore that goes back behind it does not change this. */
    val imported: ImportedData?
) {
    constructor(
        replacement: Replacement,
        time: OffsetDateTime,
        content: BackupSummary,
        imported: ImportedData?
    ) : this(
        replacement = replacement,
        madeAt = "$time",
        exercises = content.exercises,
        routines = content.routines,
        workouts = content.workouts,
        firstDate = content.dates?.start?.toString(),
        lastDate = content.dates?.endInclusive?.toString(),
        imported = imported
    )

    @Transient
    val time: OffsetDateTime = OffsetDateTime.parse(madeAt)

    @Transient
    val content = BackupSummary(
        exercises = exercises,
        routines = routines,
        workouts = workouts,
        dates = firstDate?.let { LocalDate.parse(it)..LocalDate.parse(lastDate) }
    )
}
