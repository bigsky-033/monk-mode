package com.bigsky033.monkmode.gymlog.ui

import androidx.appcompat.app.AppCompatDelegate

/**
 * Before Android 13, AppCompat keeps the language in memory and, if the manifest says so, in a file. After this, it knows
 * only the file, like after a restart. A test that sets a language has to do this, because the memory would reach the next
 * test.
 */
fun forgetLanguage() {
    AppCompatDelegate::class.java.getDeclaredMethod("resetStaticRequestedAndStoredLocales")
        .apply { isAccessible = true }
        .invoke(null)
}
