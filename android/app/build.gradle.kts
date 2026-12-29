import app.cash.licensee.LicenseeTask
import app.cash.licensee.UnusedAction
import com.android.build.api.artifact.SingleArtifact
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.io.InputStream
import java.util.zip.ZipInputStream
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
        versionCode = 1
        versionName = "0.1"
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

val listLicenses = tasks.register<ListLicenses>("listLicenses") {
    additions = layout.projectDirectory.dir("licenses")
    apacheLicense = layout.settingsDirectory.file("../LICENSE")
}

androidComponents {
    onVariants(selector().withBuildType("release")) { release ->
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

// Fails when a library in the app, or one that it brings along, has another license or none
licensee {
    allow("Apache-2.0")
    allow("BSD-2-Clause")
    allow("BSD-3-Clause")
    allow("ISC")
    allow("MIT")
    // In the public domain
    allow("CC0-1.0")
    allow("Unlicense")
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
    maxHeapSize = "512m"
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
    /** The report of Licensee, which exists only for allowed licenses. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val checked: RegularFileProperty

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
            val license = licenses[library].orEmpty().ifEmpty {
                throw GradleException(
                    "$library is in the release build, but no license was checked for it.\n" +
                        "Every file must come from a library in a repository such as Maven\n" +
                        "Central, which names its license."
                )
            }
            val own = files.flatMap { it.inputStream().use(::textsIn) }.distinct()
            completeTexts(library.substringBeforeLast(':'), license, own)
        }
        val texts = textsOf.values.flatten().distinct()
        val content = mapOf(
            "libraries" to textsOf.map { (library, needed) ->
                mapOf(
                    "name" to library.substringBeforeLast(':'),
                    "version" to library.substringAfterLast(':'),
                    "license" to licenses[library],
                    "texts" to needed.map(texts::indexOf)
                )
            },
            // Each text only once, because most libraries have the same
            "texts" to texts
        )
        assets.file("licenses.json").get().asFile.writeText(JsonOutput.toJson(content))
    }

    /** The name of the license for each `group:name:version`. */
    private fun readLicenses(): Map<String, String> {
        @Suppress("UNCHECKED_CAST")
        val report = JsonSlurper().parse(checked.get().asFile) as List<Map<String, Any>>
        return report.associate { library ->
            @Suppress("UNCHECKED_CAST")
            val licenses = library["spdxLicenses"] as List<Map<String, String>>?
            "${library["groupId"]}:${library["artifactId"]}:${library["version"]}" to
                licenses.orEmpty().joinToString { it.getValue("name") }
        }
    }

    private fun completeTexts(name: String, license: String, own: List<String>): List<String> {
        val addition = additions.file("${name.replace(':', '.')}.txt").get().asFile
        val texts = listOf(addition).filter { it.exists() }.map { it.readText().clean() } + own
        if (license.startsWith("Apache") && texts.none { "TERMS AND CONDITIONS FOR USE" in it }) {
            return texts + apacheLicense.get().asFile.readText().clean()
        }
        val namesHolder = texts.any { Regex("(?i)copyright (\\(c\\)|\\d)") in it }
        val needsHolder = listOf("BSD", "ISC", "MIT").any(license::startsWith)
        if (texts.isEmpty() || (needsHolder && !namesHolder)) {
            throw GradleException(
                "$name is under the $license, but its files lack the text of it or the\n" +
                    "copyright holder. Copy what is missing from the project of the library to\n" +
                    "$addition"
            )
        }
        return texts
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
}
