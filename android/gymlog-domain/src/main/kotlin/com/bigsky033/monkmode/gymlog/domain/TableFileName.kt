package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDateTime

/**
 * The name for the file of a Table Export from this [time], such as `gym-log-sets-all-20300514-193200.csv`. Instead of
 * `all`, it has the two dates of a [period].
 */
fun tableFileName(period: Period?, time: LocalDateTime): String {
    val dates = period?.let { "${it.first}-to-${it.last}" } ?: "all"
    return "gym-log-sets-$dates-${FileTime.format(time)}.csv"
}
