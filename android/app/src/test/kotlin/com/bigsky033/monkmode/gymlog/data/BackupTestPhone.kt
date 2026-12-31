package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.DecodedBackup
import com.bigsky033.monkmode.gymlog.domain.asInFile
import com.bigsky033.monkmode.gymlog.domain.automaticBackupName
import com.bigsky033.monkmode.gymlog.domain.decodeBackup
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.first

/** A phone with a folder for Automatic Backups, and with other files in it. */
class BackupTestPhone(root: File) : AutoCloseable {
    val phone = ImportTestPhone(root)
    val documents = phone.documents
    val clock = phone.clock
    val settingsFile = InMemorySettings()
    val settings = SettingsStore(settingsFile, phone.writes)
    val saver = BackupSaver(phone.data, settings, clock)
    val finished = FinishedWorkouts()
    val imports = phone.start()

    val address = documents.createFolder("Backups")
    val folder = BackupFolder(phone.context.contentResolver, address)

    /** What the user has in there: a folder too, and names that are similar to that of an Automatic Backup. */
    private val others = listOf(
        "gym-log-20300501-193200.json",
        "gym-log-auto-20300501-193200.json (1)",
        "gym-log-auto-20300501-193200 (1).json",
        "gym-log-auto-20300501-193200.json.bak",
        "GYM-LOG-AUTO-20300501-193200.JSON",
        "gym-log-auto-20300501-193201.json/holiday.jpg",
        "gym-log-auto-20300502-193200.json/gym-log-auto-20300501-193200.json",
        "holiday.jpg"
    )

    init {
        folder.keepAccess()
        others.forEach {
            file(it).parentFile!!.mkdirs()
            file(it).writeText(it)
        }
    }

    /** Each one stands for the next start of the app. */
    fun start(settings: SettingsStore = this.settings, finished: FinishedWorkouts = this.finished) =
        AutomaticBackups(
            phone.context,
            BackupSaver(phone.data, settings, clock),
            phone.data,
            settings,
            imports,
            finished
        )

    fun file(name: String) = documents.file("Backups/$name")

    /** Without the first Backup, which only [AutomaticBackups] saves. */
    suspend fun chooseFolder() =
        settings.saveBackupFolder(ChosenFolder("$address", "Backups")).getOrThrow()

    /** Automatic Backups from the first days of a [month]. This app has saved them. */
    suspend fun addBackups(count: Int, month: Int = 5): List<String> =
        addForeignBackups(count, month).also { names ->
            val new = names.map(::addressOf)
            settings.changeBackup { it.copy(files = it.files + new) }.getOrThrow()
        }

    /** They look the same, but the app has not saved them, or does not know it any more. */
    fun addForeignBackups(count: Int, month: Int = 5): List<String> = (1..count).map { day ->
        val time = clock.time.withMonth(month).withDayOfMonth(day)
        automaticBackupName(time, emptyList()).also { file(it).writeText("a Backup") }
    }

    fun addressOf(file: String) = "${folder.content().first { it.name == file }.address}"

    /** The names of the Automatic Backups. Everything else has to be there still, with its content. */
    fun backups(): List<String> {
        others.forEach { assertEquals(it, file(it).readText()) }
        val top = others.map { it.substringBefore('/') }.toSet()
        return file("").list().orEmpty().filter { it !in top }.sorted()
    }

    /** Whether a [file] has the whole gym log as it is now. */
    suspend fun assertHasLog(file: String) {
        val decoded = assertIs<DecodedBackup.Complete>(decodeBackup { file(file).inputStream() })
        assertEquals(phone.content(), decoded.backup.asInFile())
    }

    suspend fun status() = settings.backup.first()

    /** What the screen does after a Workout, here for one with an Exercise of this [name]. */
    suspend fun finish(name: String) {
        phone.edit(name)
        finished.add()
    }

    override fun close() = phone.close()
}
