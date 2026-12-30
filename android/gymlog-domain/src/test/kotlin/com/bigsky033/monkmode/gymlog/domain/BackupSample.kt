package com.bigsky033.monkmode.gymlog.domain

import java.io.File
import kotlin.test.assertEquals

/** What the app has written as version 1. A test can change it a little. */
internal val sample = File("src/test/resources/backup-version-1.json").readText().trimEnd()

/** Fails when [old] is not there, or more than once. So no test changes nothing, or something else. */
internal fun String.replaceOnce(old: String, new: String) =
    replaceOnce(Regex.fromLiteral(old), Regex.escapeReplacement(new))

internal fun String.replaceOnce(old: Regex, new: String): String {
    assertEquals(1, old.findAll(this).count(), "$old")
    return replace(old, new)
}
