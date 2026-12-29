package com.bigsky033.monkmode.gymlog.domain

/**
 * Whether this name contains the typed text, or would after some more typing. The name is a [nameKey], and [typedSteps]
 * are the [typingSteps] of the text.
 *
 * A Korean syllable passes through other ones while it is typed: `레그` is `렉` for a moment, because the keyboard does
 * not know yet that a new syllable starts. So this compares the steps of typing and not the syllables. The steps of `렉`
 * are the first ones of `레그`.
 */
internal fun String.containsTyped(typedSteps: String): Boolean =
    // Only from the start of a syllable
    indices.any { typingSteps(substring(it)).startsWith(typedSteps) }

/** The steps in which a keyboard builds [key], which is a [nameKey]. */
internal fun typingSteps(key: String): String = key.map { it.typingSteps }.joinToString("")

/**
 * The steps on the keypad with ㅣ, ㆍ and ㅡ, which builds most letters out of others: ㅍ is ㅂ tapped twice, and ㅏ is ㅣ
 * and ㆍ. The keyboard with a key for each letter needs no table of its own. It also makes ㅘ from ㅗ, only with fewer
 * steps in between.
 */
private val Char.typingSteps: String
    get() = when (this) {
        // Unicode has all syllables in one row, sorted by first consonant, then vowel, then last consonant
        in '가'..'힣' -> {
            val place = this - '가'
            FirstConsonants[place / LastConsonants.size / Vowels.size] +
                Vowels[place / LastConsonants.size % Vowels.size] +
                LastConsonants[place % LastConsonants.size]
        }

        // A consonant without a vowel, as `nameKey` writes it
        in '\u1100'..'\u1112' -> FirstConsonants[this - '\u1100']

        // One and two ㆍ that are not a vowel yet. Google's keyboard writes a colon for two.
        '\u119E' -> "ㆍ"

        '\u11A2', ':' -> "ㆍㆍ"

        else -> toString()
    }

/** The consonants on each key of the keypad. Another tap changes one into the next. */
private val ConsonantKeys = listOf("ㄱㅋㄲ", "ㄴㄹ", "ㄷㅌㄸ", "ㅂㅍㅃ", "ㅅㅎㅆ", "ㅈㅊㅉ", "ㅇㅁ")

private fun String.tapped() = map { consonant ->
    val key = ConsonantKeys.first { consonant in it }
    key.take(key.indexOf(consonant) + 1)
}.joinToString("")

// The three lists below have the order of Unicode

private val FirstConsonants =
    "ㄱ ㄲ ㄴ ㄷ ㄸ ㄹ ㅁ ㅂ ㅃ ㅅ ㅆ ㅇ ㅈ ㅉ ㅊ ㅋ ㅌ ㅍ ㅎ".split(' ').map { it.tapped() }

/** ㅏ ㅐ ㅑ ㅒ ㅓ ㅔ ㅕ ㅖ, then ㅗ ㅘ ㅙ ㅚ ㅛ, then ㅜ ㅝ ㅞ ㅟ ㅠ, then ㅡ ㅢ ㅣ. */
private val Vowels = listOf(
    "ㅣㆍ ㅣㆍㅣ ㅣㆍㆍ ㅣㆍㆍㅣ ㆍㅣ ㆍㅣㅣ ㆍㆍㅣ ㆍㆍㅣㅣ",
    "ㆍㅡ ㆍㅡㅣㆍ ㆍㅡㅣㆍㅣ ㆍㅡㅣ ㆍㆍㅡ",
    "ㅡㆍ ㅡㆍㆍㅣ ㅡㆍㆍㅣㅣ ㅡㆍㅣ ㅡㆍㆍ",
    "ㅡ ㅡㅣ ㅣ"
).flatMap { it.split(' ') }

/** The first one is empty, for a syllable that ends with its vowel. */
private val LastConsonants =
    " ㄱ ㄲ ㄱㅅ ㄴ ㄴㅈ ㄴㅎ ㄷ ㄹ ㄹㄱ ㄹㅁ ㄹㅂ ㄹㅅ ㄹㅌ ㄹㅍ ㄹㅎ ㅁ ㅂ ㅂㅅ ㅅ ㅆ ㅇ ㅈ ㅊ ㅋ ㅌ ㅍ ㅎ"
        .split(' ')
        .map { it.tapped() }
