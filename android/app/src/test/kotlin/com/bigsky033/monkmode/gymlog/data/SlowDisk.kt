package com.bigsky033.monkmode.gymlog.data

import android.system.ErrnoException
import android.system.Os
import java.io.FileDescriptor
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** Takes every file into its memory at once, and has a [problem] only when it should really store it. */
@Implements(Os::class)
class SlowDisk {
    companion object {
        var problem = 0

        @Implementation
        @JvmStatic
        fun fsync(@Suppress("UNUSED_PARAMETER") file: FileDescriptor): Unit =
            throw ErrnoException("fsync", problem)
    }
}
