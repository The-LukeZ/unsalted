package com.thelukez.unsalted.domain.text

import java.text.Normalizer
import java.util.Locale

private val CombiningMarks = Regex("\\p{Mn}+")
private val Whitespace = Regex("\\s+")
private val LeadingNumber = Regex("^\\d+")

/** Sort and search key: accents stripped, lowercase, trimmed, runs of whitespace collapsed to one space. */
fun normalizeKey(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(CombiningMarks, "")
        .lowercase(Locale.ROOT)
        .trim()
        .replace(Whitespace, " ")

/** Parses tag numbers like "3", "03" or "3/12". Returns null for blank, non-numeric or non-positive values. */
fun parseTagNumber(raw: String?): Int? {
    val head = raw?.trim()?.substringBefore('/')?.trim() ?: return null
    val digits = LeadingNumber.find(head)?.value ?: return null
    if (digits.length != head.length) return null
    return digits.toIntOrNull()?.takeIf { it > 0 }
}
