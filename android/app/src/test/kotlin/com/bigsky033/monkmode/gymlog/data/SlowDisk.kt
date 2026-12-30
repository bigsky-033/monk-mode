package com.bigsky033.monkmode.gymlog.data

import android.system.ErrnoException
import android.system.Os
import java.io.FileDescriptor
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** Takes every file into its memory at once. What goes wrong only shows when it should really store it. */
@Implements(Os::class)
class SlowDisk {
    companion object {
        var onStore: (FileDescriptor) -> Unit = {}

        fun failWith(problem: Int) {
            onStore = { throw ErrnoException("fsync", problem) }
        }

        @Implementation
        @JvmStatic
        fun fsync(file: FileDescriptor) = onStore(file)
    }
}
