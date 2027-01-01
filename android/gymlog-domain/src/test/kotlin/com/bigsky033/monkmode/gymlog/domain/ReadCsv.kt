package com.bigsky033.monkmode.gymlog.domain

/** Reads a table as strictly as RFC 4180 describes it. It fails for everything that a program could read in two ways. */
fun readCsv(text: String): List<List<String>> {
    val field = Regex("\"((?:[^\"]|\"\")*)\"|([^\",\r\n]*)")
    val lines = mutableListOf<List<String>>()
    var line = mutableListOf<String>()
    var place = 0
    while (place < text.length) {
        val match = checkNotNull(field.matchAt(text, place))
        val isQuoted = match.value.startsWith('"')
        line += if (isQuoted) match.groupValues[1].replace("\"\"", "\"") else match.value
        place = match.range.last + 1
        if (text.startsWith(",", place)) {
            place++
        } else {
            check(text.startsWith("\r\n", place)) {
                "Neither a comma nor the end of a row at $place"
            }
            place += 2
            lines += line
            line = mutableListOf()
        }
    }
    check(line.isEmpty()) { "The last row has no end" }
    check(lines.all { it.size == lines.first().size }) { "A row has more or less columns" }
    return lines
}
