package com.bigsky033.monkmode.gymlog.domain

/** Two Tags are the same when they would be the same name. */
fun isSameTag(one: String, other: String): Boolean = nameKey(one) == nameKey(other)

fun Exercise.hasTag(tag: String): Boolean = tags.any { isSameTag(it, tag) }

fun Exercise.addTag(tag: String): Exercise =
    if (hasTag(tag)) this else copy(tags = tags + tag.trim())

fun Exercise.removeTag(tag: String): Exercise =
    copy(tags = tags.filterNot { isSameTag(it, tag) }.toSet())

/** Each Tag once, in alphabetical order. */
fun Iterable<String>.sortedTags(): List<String> = sorted().distinctBy(::nameKey).sortedBy(::nameKey)
