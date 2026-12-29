import app.cash.licensee.UnusedAction
import com.android.build.api.artifact.SingleArtifact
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

androidComponents {
    onVariants(selector().withBuildType("release")) { release ->
        val checkPermissions = tasks.register<CheckPermissions>("checkPermissions") {
            manifest = release.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        }
        tasks.named("check") { dependsOn(checkPermissions) }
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

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlinx.serialization.json)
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
