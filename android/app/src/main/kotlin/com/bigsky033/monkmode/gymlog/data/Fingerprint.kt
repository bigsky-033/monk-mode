package com.bigsky033.monkmode.gymlog.data

import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest

/**
 * Stands for everything that [write] writes, without having it in memory. Only the same content has the same one, on every
 * phone and at any time.
 */
internal fun fingerprint(write: (OutputStream) -> Unit): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val nowhere = object : OutputStream() {
        override fun write(byte: Int) = Unit
    }
    DigestOutputStream(nowhere, digest).use(write)
    return digest.digest().joinToString("") { "%02x".format(it) }
}
