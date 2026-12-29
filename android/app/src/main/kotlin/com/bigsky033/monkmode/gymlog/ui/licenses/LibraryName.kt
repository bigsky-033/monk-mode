package com.bigsky033.monkmode.gymlog.ui.licenses

/** Lets a line end after each sign in the name of a library. It has no spaces, so a line would end inside a word. */
fun String.withLineBreaks() = replace(sign, "$0\u200B")

private val sign = Regex("[:.-]")
