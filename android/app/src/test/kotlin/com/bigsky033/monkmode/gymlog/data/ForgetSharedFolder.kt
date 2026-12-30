package com.bigsky033.monkmode.gymlog.data

import androidx.core.content.FileProvider

/**
 * The FileProvider looks up its folder only once, and keeps it in memory. On a phone, that folder never changes, but here
 * every test has its own. So a test that shares a file calls this first.
 */
fun forgetSharedFolder() {
    val folders = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
    (folders.get(null) as MutableMap<*, *>).clear()
}
