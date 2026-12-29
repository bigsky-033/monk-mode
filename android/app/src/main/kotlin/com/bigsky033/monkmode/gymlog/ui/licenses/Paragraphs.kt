package com.bigsky033.monkmode.gymlog.ui.licenses

/**
 * The paragraphs of a license [text]. Its lines were broken to fit a page of about 80 characters, which looks
 * ragged on a phone. So this joins them again. Lines that end early, such as those of a title, stay as they are.
 * Some notices have a frame of equals signs, which is left out.
 */
fun paragraphs(text: String): List<String> {
    val paragraphs = mutableListOf<StringBuilder>()
    var previous = ""
    text.lines().forEach { line ->
        val words = line.trim { it.isWhitespace() || it == '=' }
        when {
            words.isEmpty() -> Unit

            previous.isBlank() || listItem.matchesAt(words, 0) -> paragraphs += StringBuilder(words)

            else -> {
                val wasFull = previous.trimEnd().length >= FULL_LINE
                paragraphs.last().append(if (wasFull) ' ' else '\n').append(words)
            }
        }
        previous = if (words.isEmpty()) "" else line
    }
    return paragraphs.map(StringBuilder::toString)
}

/** A line with at least this many characters ended only because the page did. */
private const val FULL_LINE = 58

private val listItem = Regex("[*-] ")
