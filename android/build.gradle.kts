import kotlinx.kover.gradle.plugin.dsl.CoverageUnit
import kotlinx.kover.gradle.plugin.dsl.GroupingEntityType

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.kotlin.compose) apply false
    // Also makes the Android plugin compile with this Kotlin version instead of its own default
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.licensee) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.kover)
    alias(libs.plugins.spotless)
}

dependencies {
    kover(project(":app"))
    kover(project(":gymlog-domain"))
}

kover {
    reports {
        filters {
            excludes {
                // Dependency injection setup
                annotatedBy("dagger.Module")
                // Code that Hilt and Room generate. ktlint allows no underscore in our own class names.
                classes("*_*")
                // Composables. Kover would still count the lambdas inside them, so the files that hold them are left
                // out as a whole. Add a new file here only when it holds nothing but composables.
                annotatedBy("androidx.compose.runtime.Composable")
                listOf(
                    "Screen",
                    "ScreenTitle",
                    "Sheet",
                    "Dialog",
                    "TextInput",
                    "NameInput",
                    "NumberInput",
                    "NoteInput",
                    "Keyboard",
                    "Choice",
                    "CalendarCard",
                    "RoutineCard",
                    "StartWorkout",
                    "AddRoutineSheet",
                    "CalendarAboveWorkout",
                    "MessageBar",
                    "ExerciseList",
                    "LoggingView",
                    "PartName",
                    "ReadingView",
                    "RestTimerBar",
                    "BackupRow",
                    "ExportDialogs",
                    "FolderPicker",
                    "ExportRow",
                    "ImportRows",
                    "LinkRow",
                    "TimeText",
                    "SetLayout",
                    "SetNumber",
                    "SpokenSet",
                    "SpokenTime",
                    "SupersetInput",
                    "TableRow",
                    "HistoryColumns",
                    "HistoryTable",
                    "UnitChoice",
                    "Menu",
                    "MonkModeApp",
                    "AnewAfterReplacement",
                    "Theme"
                ).forEach {
                    classes("com.bigsky033.monkmode.*${it}Kt", "com.bigsky033.monkmode.*${it}Kt\$*")
                }
            }
        }
        verify {
            rule("Covered lines overall") {
                minBound(90, CoverageUnit.LINE)
            }
            rule("Covered branches overall") {
                minBound(80, CoverageUnit.BRANCH)
            }
            rule("Covered lines in every class") {
                groupBy = GroupingEntityType.CLASS
                minBound(70, CoverageUnit.LINE)
            }
        }
    }
}

spotless {
    kotlin {
        target("*/src/**/*.kt")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        target("*.gradle.kts", "*/*.gradle.kts")
        ktlint(libs.versions.ktlint.get())
    }
}
