import app.cash.licensee.LicenseeTask
import app.cash.licensee.UnusedAction
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.android.apksig.KeyConfig
import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.BuiltArtifactsLoader
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.file.FileSystems
import java.nio.file.Files
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.xml.parsers.DocumentBuilderFactory
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.licensee)
    alias(libs.plugins.room)
    alias(libs.plugins.kover)
}

android {
    namespace = "com.bigsky033.monkmode"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // Can never change: with another ID, Android installs a second app without the data
        applicationId = "com.bigsky033.monkmode"
        minSdk = 29
        targetSdk = 37
        // Raise it by one for every release. Android refuses a lower one than the one on the phone.
        versionCode = 3
        versionName = "0.$versionCode"
    }

    buildTypes {
        debug {
            // So that it is another app for Android. With the ID of the real one, Android Studio would offer to
            // uninstall that one first, because it has another key. The training log would be gone.
            applicationIdSuffix = ".debug"
        }
        release {
            // R8 would make the app smaller, by leaving out and renaming code. A mistake there, for example in how the
            // database or a Backup is read, would show up only in the release, and the tests run with the debug build.
            // The app is installed by hand on one phone, so its size does not matter.
            isMinifyEnabled = false
        }
    }

    // Libraries bring texts in about 80 languages. Without this, a French phone would mix French into the English app.
    androidResources {
        localeFilters += listOf("en", "ko")
        // The languages that Android 13 and newer offer for the app in their own settings
        generateLocaleConfig = true
    }

    buildFeatures {
        compose = true
    }

    lint {
        warningsAsErrors = true
        // A new release somewhere must not break the build. Dependabot reports those.
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }

    // Robolectric needs the app's texts, colors and images
    testOptions.unitTests.isIncludeAndroidResources = true
}

/** The licenses that a library in the app may have, each with words that show that a text is this license. */
val allowedLicenses = mapOf(
    "Apache-2.0" to "Terms and conditions for use, reproduction, and distribution",
    "BSD-2-Clause" to "Redistributions in binary form must reproduce the above copyright notice",
    "BSD-3-Clause" to "endorse or promote products derived from this software",
    "ISC" to "for any purpose with or without fee is hereby granted",
    "MIT" to "Permission is hereby granted, free of charge",
    // In the public domain
    "CC0-1.0" to "CC0 1.0 Universal",
    "Unlicense" to "free and unencumbered software released into the public domain"
)

/**
 * When a library has several licenses, all of them must be allowed. The exception is a library that lets us choose
 * one. It goes here as `"group:name" to "MIT"`, with a comment that says where its project offers the choice.
 */
val chosenLicenses = mapOf<String, String>()

val listLicenses = tasks.register<ListLicenses>("listLicenses") {
    allowed = allowedLicenses
    chosen = chosenLicenses
    additions = layout.projectDirectory.dir("licenses")
    apacheLicense = layout.settingsDirectory.file("../LICENSE")
}

/** Where the key for releases is. The variable is for another place, and for tests with a key to throw away. */
val releaseKey = layout.projectDirectory.dir(
    providers.environmentVariable("MONK_MODE_KEY")
        .orElse(providers.systemProperty("user.home").map { "$it/monk-mode-key" })
)

val checkReleaseKey = tasks.register<CheckReleaseKey>("checkReleaseKey") {
    folder = releaseKey
    repository = layout.settingsDirectory.dir("..")
}

val checkReleaseVersion = tasks.register<CheckReleaseVersion>("checkReleaseVersion") {
    version = android.defaultConfig.versionCode
}

val checkReleaseCode = tasks.register<CheckReleaseCode>("checkReleaseCode")

// A release that must not be made stops before anything is built
tasks.named("preBuild") { mustRunAfter(checkReleaseKey, checkReleaseVersion, checkReleaseCode) }

androidComponents {
    onVariants(selector().withBuildType("release")) { release ->
        tasks.register<MakeRelease>("makeRelease") {
            description = "Checks everything, and makes a signed APK for the phone"
            // Nothing gets on the phone with a failing test
            dependsOn(checkReleaseKey, checkReleaseVersion, checkReleaseCode)
            dependsOn("check", ":check", ":gymlog-domain:check")
            unsigned = release.artifacts.get(SingleArtifact.APK)
            loader = release.artifacts.getBuiltArtifactsLoader()
            keyFolder = releaseKey
            releases = layout.buildDirectory.dir("release")
        }

        val checkPermissions = tasks.register<CheckPermissions>("checkPermissions") {
            manifest = release.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        }
        tasks.named("check") { dependsOn(checkPermissions) }

        val folder = layout.projectDirectory
        val artifacts = release.runtimeConfiguration.incoming
            // Leaves out only our own modules. A jar that comes from no library stays, and has no license.
            .artifactView { componentFilter { it !is ProjectComponentIdentifier } }
            .artifacts.resolvedArtifacts
        listLicenses {
            checked = tasks.named<LicenseeTask>("licenseeAndroidRelease").flatMap { it.jsonOutput }
            libraries = artifacts.map { all -> all.map { it.id.componentIdentifier.displayName } }
            files = artifacts.map { all -> all.map { folder.file(it.file.path) } }
        }
        val released = objects.newInstance<ReleaseLibraries>()
        // Without the filter from above, so that the test also finds what that one leaves out by mistake
        released.names = release.runtimeConfiguration.incoming.artifacts.resolvedArtifacts
            .map { all -> all.map { it.id.componentIdentifier.displayName } }
        tasks.withType<Test>().configureEach { jvmArgumentProviders.add(released) }
    }
    // Every build shows the list of the release, so that the tests check that one
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(listLicenses, ListLicenses::assets)
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors = true
    }
}

// Fails when a library in the app, or one that it brings along, has another license or none. When a library has
// several, Licensee is content with one that is allowed. So listLicenses looks at the others.
licensee {
    allowedLicenses.keys.forEach { allow(it) }
    // Most of them are not needed yet
    unusedAction(UnusedAction.IGNORE)
}

room3 {
    // One file for each version of the database, for the tests of migrations
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(project(":gymlog-domain"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.hilt.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.bundled)
    ksp(libs.androidx.room.compiler)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
}

// Hilt brings jsr305. Four of its classes are under Creative Commons BY 2.5, which is not on our list of licenses,
// although its own metadata names only Apache 2.0. It holds just annotations, and the app runs without them.
configurations.matching {
    it.name == "debugRuntimeClasspath" || it.name == "releaseRuntimeClasspath"
}.configureEach {
    exclude(group = "com.google.code.findbugs", module = "jsr305")
}

// The Android build of SQLite holds no program for computers, and the tests run on one.
configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(module("androidx.sqlite:sqlite-bundled-android"))
            .using(module(libs.androidx.sqlite.bundled.jvm.get().toString()))
    }
}

tasks.withType<Test>().configureEach {
    // The checks on GitHub give the tests more, because they are faster then
    maxHeapSize = providers.gradleProperty("testMemory").getOrElse("768m")
    jvmArgs("-XX:MaxMetaspaceSize=512m")
    testLogging {
        events(TestLogEvent.PASSED, TestLogEvent.SKIPPED, TestLogEvent.FAILED)
        exceptionFormat = TestExceptionFormat.FULL
    }
}

/** The app asks for no permissions. A library could add one, so this reads the merged manifest. */
abstract class CheckPermissions : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    @TaskAction
    fun check() {
        val elements = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(manifest.get().asFile)
            .getElementsByTagName("*")
        val permissions = (0 until elements.length)
            .map { elements.item(it) }
            // Also uses-permission-sdk-23, which asks only on newer phones
            .filter { it.nodeName.startsWith("uses-permission") }
            .map { it.attributes.getNamedItem("android:name").nodeValue }
        if (permissions.isNotEmpty()) {
            throw GradleException(
                "The app must not ask for permissions, but it asks for:\n" +
                    permissions.joinToString("\n") { "  $it" } + "\n" +
                    "To see what adds one, run ./gradlew checkPermissions and search for it in\n" +
                    "app/build/outputs/logs/manifest-merger-release-report.txt"
            )
        }
    }
}

/** Stops when a release could not be signed, and says what to do. */
abstract class CheckReleaseKey : DefaultTask() {
    // Neither the files nor their content are inputs, so that Gradle keeps nothing of them
    @get:Internal
    abstract val folder: DirectoryProperty

    @get:Internal
    abstract val repository: DirectoryProperty

    @TaskAction
    fun check() {
        val folder = folder.get().asFile.canonicalFile
        val key = ReleaseKey(folder)
        if (folder.startsWith(repository.get().asFile.canonicalFile)) {
            throw GradleException(
                "The key for releases must not be in the folder of the project, because the\n" +
                    "project is public. Move this folder to another place:\n" +
                    "  $folder"
            )
        }
        if (!key.file.isFile || !key.password.isFile) {
            throw GradleException(
                "There is no key to sign the release with. These two files should be there:\n" +
                    "  ${key.file}\n" +
                    "  ${key.password}\n" +
                    "If you have never made a release, create them. docs/releases.md says how,\n" +
                    "under \"Create the key\".\n" +
                    "If you have, copy both back from your password manager. Do not create a\n" +
                    "new key: the phone would refuse the update, and removing the app deletes\n" +
                    "the training log."
            )
        }
        if (key.isOpenToOthers) {
            throw GradleException(
                "Others on this computer can read the key for releases. To change that, run:\n" +
                    "  chmod 700 '$folder'"
            )
        }
        runCatching { key.open() }.onFailure {
            throw GradleException(
                "The password does not open the key for releases, or a file is damaged:\n" +
                    "  ${key.file}\n" +
                    "  ${key.password}\n" +
                    "Copy both back from your password manager. Do not create a new key: the\n" +
                    "phone would refuse the update, and removing the app deletes the training log."
            )
        }
    }
}

/** The key that signs a release, and the file with its password. */
class ReleaseKey(private val folder: File) {
    val file = folder.resolve("key.p12")
    val password = folder.resolve("password.txt")

    /** Windows has no such permissions. */
    val isOpenToOthers
        get() = "posix" in FileSystems.getDefault().supportedFileAttributeViews() &&
            Files.getPosixFilePermissions(folder.toPath()).any { !it.name.startsWith("OWNER") }

    fun open(): KeyStore.PrivateKeyEntry {
        val password = password.useLines { it.first() }.toCharArray()
        val store = KeyStore.getInstance("PKCS12")
        file.inputStream().use { store.load(it, password) }
        val protection = KeyStore.PasswordProtection(password)
        return store.getEntry(store.aliases().toList().single(), protection)
            as KeyStore.PrivateKeyEntry
    }
}

/** Reads from the repository. */
class Git(private val processes: ExecOperations) {
    fun lines(vararg arguments: String): List<String> {
        val output = ByteArrayOutputStream()
        processes.exec {
            commandLine("git", *arguments)
            standardOutput = output
        }
        return output.toString().lines().filter { it.isNotEmpty() }
    }
}

/**
 * Stops when the version was already released. The phone refuses a lower one, but it would take the same one again, and then
 * nobody knows which of the two it has. Each GitHub release has a tag such as v0.2.
 */
abstract class CheckReleaseVersion @Inject constructor(processes: ExecOperations) : DefaultTask() {
    private val git = Git(processes)

    @get:Input
    abstract val version: Property<Int>

    @TaskAction
    fun check() {
        // The last number of the name is the version code
        val released = Regex("""v\d+\.(\d+)""")
        val last = git.lines("tag", "--list")
            .mapNotNull { released.matchEntire(it)?.groupValues?.last()?.toInt() }
            .maxOrNull() ?: return
        if (version.get() <= last) {
            throw GradleException(
                "The versionCode is ${version.get()}, but release $last is already on GitHub.\n" +
                    "Raise it to ${last + 1} in android/app/build.gradle.kts, as\n" +
                    "docs/releases.md says under \"Raise the version\"."
            )
        }
    }
}

/**
 * Stops when a file is not committed. With a half-finished change of the database, the phone would get one that no later
 * version knows, so none could read the training log.
 */
abstract class CheckReleaseCode @Inject constructor(processes: ExecOperations) : DefaultTask() {
    private val git = Git(processes)

    @TaskAction
    fun check() {
        val files = git.lines("status", "--porcelain").map { it.drop(3) }
        if (files.isNotEmpty()) {
            throw GradleException(
                "A release needs code that is committed, but these files are not:\n" +
                    files.joinToString("") { "  $it\n" } +
                    "If they belong to the release, commit them, and take them into main as\n" +
                    "docs/releases.md says under \"Raise the version\". If not, put them aside\n" +
                    "with \"git stash -u\". Later, \"git stash pop\" brings them back."
            )
        }
    }
}

/**
 * Signs the release build. The Android plugin could do that, too, but it would keep the password in files. Without a key it
 * would make an unsigned APK, and say nothing.
 */
@DisableCachingByDefault(because = "The key is not an input")
abstract class MakeRelease : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val unsigned: DirectoryProperty

    @get:Internal
    abstract val loader: Property<BuiltArtifactsLoader>

    @get:Internal
    abstract val keyFolder: DirectoryProperty

    /** Holds only the newest release. */
    @get:OutputDirectory
    abstract val releases: DirectoryProperty

    init {
        // It could be another key than the last time
        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun make() {
        val app = checkNotNull(loader.get().load(unsigned.get())).elements.single()
        val folder = releases.get().asFile
        check(folder.deleteRecursively() && folder.mkdirs()) { "Cannot empty $folder" }
        val apk = folder.resolve("monk-mode-${app.versionName}.apk")

        val key = ReleaseKey(keyFolder.get().asFile).open()
        val certificates = key.certificateChain.map { it as X509Certificate }
        val signer = ApkSigner.SignerConfig
            .Builder("monk-mode", KeyConfig.Jca(key.privateKey), certificates)
            .build()
        ApkSigner.Builder(listOf(signer))
            .setInputApk(File(app.outputFile))
            .setOutputApk(apk)
            // Only older versions than Android 7 read the first one. The fourth is a file of its own, for games.
            .setV1SigningEnabled(false)
            .setV4SigningEnabled(false)
            .build()
            .sign()

        val result = ApkVerifier.Builder(apk).build().verify()
        check(result.isVerified) { "The signature is not valid: ${result.allErrors}" }
        val certificate = result.signerCertificates.single()
        val fingerprint = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
            .joinToString(":") { "%02X".format(it) }
        logger.lifecycle(
            "\nVersion ${app.versionName} is ready for the phone:\n" +
                "  $apk\n" +
                "It is signed with your key. Everybody can read these two:\n" +
                "  Name: ${certificate.subjectX500Principal}\n" +
                "  SHA-256 fingerprint: $fingerprint\n"
        )
    }
}

/** Tells the tests what is in the release build, also our own modules, to compare it with the list in the app. */
abstract class ReleaseLibraries : CommandLineArgumentProvider {
    @get:Input
    abstract val names: ListProperty<String>

    override fun asArguments() =
        listOf("-DreleaseLibraries=" + names.get().distinct().joinToString(","))
}

/**
 * Writes `licenses.json` for the app: every library in the release build, its license, and all texts that must be
 * passed on with it. Many licenses name the copyright holder, so the texts come from the libraries themselves.
 */
@CacheableTask
abstract class ListLicenses : DefaultTask() {
    /** The report of Licensee. It is written before the check, so it also has licenses that are not allowed. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val checked: RegularFileProperty

    /** The identifiers of the licenses, each with words from its text. */
    @get:Input
    abstract val allowed: MapProperty<String, String>

    /** The license that we take from a library with a choice, for its `group:name`. */
    @get:Input
    abstract val chosen: MapProperty<String, String>

    /** For each of the [files], its library as `group:name:version`. A file from no library has only its own name. */
    @get:Input
    abstract val libraries: ListProperty<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val files: ListProperty<RegularFile>

    /** What a library should contain but does not, as `group.name.txt`. It goes above the texts of the library. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val additions: DirectoryProperty

    /** For the many libraries that only name this license. Its text is the same for all of them. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val apacheLicense: RegularFileProperty

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @TaskAction
    fun list() {
        val licenses = readLicenses()
        val filesOf = libraries.get().zip(files.get()).groupBy({ it.first }, { it.second.asFile })
        val sorted = filesOf.toSortedMap(compareBy { it.substringBeforeLast(':') })
        val textsOf = sorted.mapValues { (library, files) ->
            val names = licenses[library].orEmpty().ifEmpty {
                throw GradleException(
                    "$library is in the release build, but no license was checked for it.\n" +
                        "Every file must come from a library in a repository such as Maven\n" +
                        "Central, which names its license."
                )
            }
            if (!allowed.get().keys.containsAll(names.keys)) {
                throw GradleException(
                    "$library has several licenses, and not all of them are allowed:\n" +
                        names.values.distinct().joinToString("\n") { "  $it" } + "\n" +
                        "If its project lets us choose one of them, add it to chosenLicenses."
                )
            }
            val own = files.flatMap { it.inputStream().use(::textsIn) }.distinct()
            completeTexts(library.substringBeforeLast(':'), names, own)
        }
        val texts = textsOf.values.flatten().distinct()
        val content = mapOf(
            "libraries" to textsOf.map { (library, needed) ->
                mapOf(
                    "name" to library.substringBeforeLast(':'),
                    "version" to library.substringAfterLast(':'),
                    "license" to licenses.getValue(library).values.distinct().joinToString(),
                    "texts" to needed.map(texts::indexOf)
                )
            },
            // Each text only once, because most libraries have the same
            "texts" to texts
        )
        assets.file("licenses.json").get().asFile.writeText(JsonOutput.toJson(content))
    }

    /** The licenses of each `group:name:version`, as identifiers with their names. */
    private fun readLicenses(): Map<String, Map<String, String>> {
        @Suppress("UNCHECKED_CAST")
        val report = JsonSlurper().parse(checked.get().asFile) as List<Map<String, Any>>
        return report.associate { library ->
            val name = "${library["groupId"]}:${library["artifactId"]}"
            val known = licensesIn(library["spdxLicenses"])
                .associate { it.getValue("identifier") to it.getValue("name") }
            // Licensee does not know these, so they have no identifier
            val unknown = licensesIn(library["unknownLicenses"])
                .map { it["url"] ?: it["name"] ?: "a license without a name" }
                .associateWith { it }
            val choice = chosen.get()[name]
            val needed = (known + unknown).filterKeys { choice == null || it == choice }
            "$name:${library["version"]}" to needed
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun licensesIn(list: Any?) = (list as List<Map<String, String>>?).orEmpty()

    /** Adds what is missing in the [own] texts of a library, and fails when the text of one of its [licenses] still is. */
    private fun completeTexts(
        name: String,
        licenses: Map<String, String>,
        own: List<String>
    ): List<String> {
        val addition = additions.file("${name.replace(':', '.')}.txt").get().asFile
        val texts = listOf(addition).filter { it.exists() }.map { it.readText().clean() } + own
        val missing = licenses.filterKeys { license ->
            val words = allowed.get().getValue(license)
            texts.none { it.replace(Regex("\\s+"), " ").contains(words, ignoreCase = true) }
        }
        val namesHolder = texts.any { Regex("(?i)copyright (\\(c\\)|\\d)") in it }
        val needsHolder = licenses.keys.any { it.startsWith("BSD") || it == "ISC" || it == "MIT" }
        if ((missing - APACHE).isNotEmpty() || (needsHolder && !namesHolder)) {
            throw GradleException(
                "$name is under ${licenses.values.joinToString()}, but its files lack\n" +
                    "the text of a license or the copyright holder. Copy what is missing\n" +
                    "from the project of the library to\n" +
                    "$addition"
            )
        }
        if (APACHE !in missing) return texts
        return texts + apacheLicense.get().asFile.readText().clean()
    }

    /** The files for licenses and notices, also those in a jar inside the library. */
    private fun textsIn(library: InputStream): List<String> = ZipInputStream(library).run {
        generateSequence { nextEntry }.flatMap { entry ->
            val name = entry.name.substringAfterLast('/')
            when {
                name.endsWith(".jar") -> textsIn(this)
                fileName.matches(name) -> listOf(readBytes().decodeToString().clean())
                else -> emptyList()
            }
        }.toList()
    }

    /** Such as `LICENSE`, `LICENSE-2.0.txt` or `NOTICE.md`, but not `LicenseView.class`. */
    private val fileName
        get() = Regex(
            "(?i)[-\\w]*(licen[cs]e|notice|copying|copyright|third.?party)[-\\w]*" +
                "(\\.\\d+)?(\\.(txt|md|html))?"
        )

    private fun String.clean() = replace("\r\n", "\n").trim('\n')

    private companion object {
        const val APACHE = "Apache-2.0"
    }
}
