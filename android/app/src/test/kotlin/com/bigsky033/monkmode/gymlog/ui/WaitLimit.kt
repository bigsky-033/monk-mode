package com.bigsky033.monkmode.gymlog.ui

/**
 * How many milliseconds of real time a test waits for a screen. The default of Compose is only one second. That is
 * not always enough for a write to a file or a new Activity, because the computer may be busy with other work.
 */
const val WAIT_LIMIT = 10_000L
