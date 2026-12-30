package com.bigsky033.monkmode.gymlog.data

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.FileOutputStream
import java.io.OutputStream

/** Until here, the phone may have the file only in its memory, and not know yet that there is no free space for it. */
internal fun OutputStream.waitUntilStored() {
    val file = (this as? FileOutputStream)?.fd ?: return
    try {
        Os.fsync(file)
    } catch (failure: ErrnoException) {
        // This one is not a file on the phone, but for example a connection to a server
        if (failure.errno != OsConstants.EINVAL) throw failure
    }
}
