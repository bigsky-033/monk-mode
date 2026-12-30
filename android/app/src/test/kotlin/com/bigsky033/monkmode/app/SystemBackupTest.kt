package com.bigsky033.monkmode.app

import android.app.backup.BackupAgent.FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED
import android.app.backup.BackupAgent.FLAG_DEVICE_TO_DEVICE_TRANSFER
import android.content.Context
import android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.os.LocaleListCompat
import com.bigsky033.monkmode.gymlog.data.Theme
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.forgetLanguage
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers.ClassParameter
import org.robolectric.util.ReflectionHelpers.callConstructor
import org.robolectric.util.ReflectionHelpers.callInstanceMethod
import org.robolectric.util.ReflectionHelpers.setField

/**
 * What Android's own backup takes. It says nothing when a path is wrong or a condition is missing, so this asks the class
 * in Android that reads the rules.
 */
@RunWith(RobolectricTestRunner::class)
class SystemBackupTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val language =
        "files/androidx.appcompat.app.AppCompatDelegate.application_locales_record_file"

    private val files = setOf(
        "databases/gym-log.db",
        // Holds the newest changes. Android adds this one and the next by itself.
        "databases/gym-log.db-wal",
        "databases/gym-log.db-journal",
        "files/datastore/settings.preferences_pb",
        language
    )

    @Test
    fun `is on`() {
        assertNotEquals(0, app.activity.applicationInfo.flags and FLAG_ALLOW_BACKUP)
    }

    @Test
    fun `takes the gym log and the settings to Google, only with encryption`() {
        val rules = rules(CLOUD)

        assertEquals(files.associateWith { listOf(0) }, rules.files())
        val condition = callInstanceMethod<Int>(rules, "getRequiredTransportFlags")
        assertEquals(FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED, condition)
    }

    @Test
    fun `takes the same to a new phone`() {
        assertEquals(files.associateWith { listOf(0) }, rules(DEVICE_TRANSFER).files())
    }

    @Test
    @Config(sdk = [29])
    fun `takes the same on Android 10, either with encryption or to a new phone`() {
        val conditions = listOf(FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED, FLAG_DEVICE_TO_DEVICE_TRANSFER)

        assertEquals(files.associateWith { conditions }, rules().files())
    }

    /** On Android 10, because newer versions keep the language themselves. */
    @Test
    @Config(sdk = [29])
    fun `leaves out nothing that the app keeps`() {
        val settings = (app.activity.application as MonkModeApplication).settings
        runBlocking { settings.saveTheme(Theme.Dark) }
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ko"))
        app.waitUntil(WAIT_LIMIT) { language in kept() }

        val onlyForNow = setOf("databases/gym-log.db-shm", "databases/gym-log.db.lck")
        assertEquals(files - "databases/gym-log.db-journal", kept() - onlyForNow)
    }

    @AfterTest
    fun forget() = forgetLanguage()

    private fun kept(): Set<String> {
        val folder = app.activity.dataDir
        return folder.walk().filter { it.isFile }.map { it.toRelativeString(folder) }.toSet()
    }

    /** The rules for one of Android's destinations. Android 10 knows only one kind of rules, and no destination. */
    private fun rules(destination: Int? = null): Any {
        val parameters = listOfNotNull(
            ClassParameter.from(Context::class.java, app.activity),
            destination?.let { ClassParameter.from(Int::class.java, it) }
        )
        if (destination != null) readNewerAttribute()
        val parser = Class.forName("android.app.backup.FullBackup\$BackupScheme")
        return callConstructor(parser, *parameters.toTypedArray())
    }

    /** Robolectric does not take this one over from the manifest. */
    private fun readNewerAttribute() =
        app.activity.assets.openXmlResourceParser("AndroidManifest.xml").use { manifest ->
            while (manifest.name != "application") manifest.next()
            val namespace = "http://schemas.android.com/apk/res/android"
            val rules = manifest.getAttributeResourceValue(namespace, "dataExtractionRules", 0)
            setField(app.activity.applicationInfo, "dataExtractionRulesRes", rules)
        }

    /** Every file that is included, with the conditions of each of its rules. */
    private fun Any.files(): Map<String, List<Int>> {
        // The parser asks for the folder in this way. Robolectric then has another one.
        val storage: Context =
            callInstanceMethod(app.activity, "createCredentialProtectedStorageContext")
        val folder = storage.dataDir.canonicalFile
        val rules: Map<String, Set<Any>> =
            callInstanceMethod(this, "maybeParseAndGetCanonicalIncludePaths")
        return rules.values.flatten().groupBy(
            { File(callInstanceMethod<String>(it, "getPath")).toRelativeString(folder) },
            { callInstanceMethod<Int>(it, "getRequiredFlags") }
        ).mapValues { it.value.sorted() }
    }
}

// From Android's BackupDestination
private const val CLOUD = 0
private const val DEVICE_TRANSFER = 1
