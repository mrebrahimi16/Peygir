package com.mrebrahimi.peygir.core

import java.util.Locale

object PersianText {
    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    private val multiSpaceRegex = Regex("\\s+")

    fun toPersianDigits(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '0'..'9' -> sb.append(persianDigits[ch - '0'])
                in '٠'..'٩' -> sb.append(persianDigits[ch - '٠'])
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun normalizeDigits(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Normalizes item names into a canonical key for matching & autocomplete:
     * - unifies Arabic/Persian Yeh (ي/ى -> ی) and Kaf (ك -> ک)
     * - strips ZWNJ, tatweel, and Arabic/Persian diacritics
     * - converts Persian/Arabic digits to ASCII
     * - trims, collapses whitespace, and lowercases Latin letters
     */
    fun normalizeItemKey(input: String): String {
        if (input.isBlank()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '\u064A', '\u0649' -> sb.append('\u06CC') // ي / ى -> ی
                '\u0643' -> sb.append('\u06A9')           // ك -> ک
                '\u200C', '\u0640' -> Unit                // strip ZWNJ and tatweel
                in '\u064B'..'\u065F', '\u0670', in '\u06D6'..'\u06ED' -> Unit // strip diacritics
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
            .trim()
            .replace(multiSpaceRegex, " ")
            .lowercase(Locale.ROOT)
    }
}