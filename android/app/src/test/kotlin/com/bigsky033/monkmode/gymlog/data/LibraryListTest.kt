package com.bigsky033.monkmode.gymlog.data

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LibraryListTest {
    private val libraries =
        runBlocking { LibraryList(RuntimeEnvironment.getApplication()).read() }

    @Test
    fun `has every library in the release build, and no other`() {
        // From the build file
        val inRelease = System.getProperty("releaseLibraries").orEmpty().split(",")
            .filterNot { it.startsWith("project ") }

        assertEquals(inRelease.sorted(), libraries.map { "${it.name}:${it.version}" }.sorted())
    }

    @Test
    fun `has a whole license text for every library`() {
        val withoutText = libraries.filter { library ->
            library.texts.none { "WITHOUT WARRANTIES" in it || "ANY EXPRESS OR IMPLIED" in it }
        }

        assertEquals(emptyList(), withoutText)
    }

    @Test
    fun `names the copyright holder of a library under a BSD license`() {
        val protobuf = library("androidx.datastore:datastore-preferences-external-protobuf")

        assertEquals("BSD 3-Clause \"New\" or \"Revised\" License", protobuf.license)
        assertContains(protobuf.texts.first(), "Copyright 2008 Google Inc.")
    }

    @Test
    fun `passes on the notice of a library`() {
        assertContains(library("jakarta.inject:jakarta.inject-api").texts.last(), "# Notices for")
    }

    @Test
    fun `passes on the notices that the kotlinx libraries have only in their projects`() {
        val kotlinx = libraries.filter { it.name.startsWith("org.jetbrains.kotlinx:") }

        assertTrue(kotlinx.isNotEmpty())
        kotlinx.forEach { assertContains(it.texts.first(), "NOTICE file corresponding to") }
    }

    @Test
    fun `has the license of code that a library took from another project`() {
        assertContains(library("org.jetbrains.kotlin:kotlin-stdlib").texts.first(), "ThreeTenBp")
    }

    /** The check of the licenses cannot find it, because its own metadata names only Apache 2.0. */
    @Test
    fun `does not have jsr305, which is partly under a license that is not allowed`() {
        assertEquals(emptyList(), libraries.map { it.name }.filter { "jsr305" in it })
    }

    private fun library(name: String) = libraries.single { it.name == name }
}
