package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

private val PROTECTED_SYSTEM_SPANS_REGEX = Regex(
    """\b\d{1,2}/\d{1,2}/\d{2,4}(?:\s+\d{1,2}:\d{2}(?::\d{2})?)?\b""" +
        """|\b\d{4}-\d{2}-\d{2}\b""" +
        """|\b\d{1,2}:\d{2}(?::\d{2})?\b""" +
        """|\b[A-Za-z]{1,6}-\d[\w-]*\b""" +
        """|@[A-Za-z0-9._-]+""" +
        """|\bv\d+(?:\.\d+)+\b""" +
        """|\b[0-9a-fA-F]{8,}(?:-[0-9a-fA-F]{4,}){0,4}\b"""
)

private val SYSTEM_MONEY_OR_NUMBER_REGEX = Regex(
    """(?:[+-]\s?)?(?:US\$|C\$|\$)\s?\d[\d,]*(?:\.\d+)?""" +
        """|\b\d[\d,]*(?:\.\d+)?%?"""
)

/**
 * Highlights money amounts (`C$`, `US$`, `$`) in bold monospace and standalone numeric
 * quantities/counts/percentages in bold across the entire app while leaving dates,
 * timestamps, alphanumeric folios, usernames, versions, and UUID/hash strings unbolded.
 *
 * Returns `null` when [text] contains no digits or no highlightable numeric tokens so callers
 * can pass the raw [String] straight to Compose `Text` with zero `AnnotatedString` overhead.
 */
fun highlightSystemMoneyAndNumbersOrNull(
    text: String,
    targetWeight: FontWeight = FontWeight.ExtraBold,
    highlightColor: Color = Color.Unspecified
): AnnotatedString? {
    if (text.isEmpty()) return null
    var hasDigit = false
    for (i in 0 until text.length) {
        val ch = text[i]
        if (ch in '0'..'9') {
            hasDigit = true
            break
        }
    }
    if (!hasDigit) return null

    val protectedRanges = PROTECTED_SYSTEM_SPANS_REGEX.findAll(text).map { it.range }.toList()
    var lastEnd = 0
    var matchedAny = false

    val result = buildAnnotatedString {
        for (match in SYSTEM_MONEY_OR_NUMBER_REGEX.findAll(text)) {
            val start = match.range.first
            val end = match.range.last
            val isProtected = protectedRanges.any { p -> start >= p.first && end <= p.last }
            if (isProtected) continue

            // Skip numbers attached directly to letters or path/ratio punctuation that are part of codes
            val prev = if (start > 0) text[start - 1] else ' '
            val next = if (end + 1 < text.length) text[end + 1] else ' '
            val token = match.value
            val isMoney = token.contains('$')
            if (!isMoney) {
                if (prev.isLetter() || prev == '/' || prev == ':' || prev == '#' && next.isLetter()) continue
                if (next.isLetter() && next != 'x' && next != 'X' || next == '/' || next == ':' || next == '-') continue
            }

            if (start > lastEnd) {
                append(text.substring(lastEnd, start))
            }
            pushStyle(
                SpanStyle(
                    fontWeight = targetWeight,
                    color = highlightColor,
                    fontFamily = if (isMoney) JetBrainsMonoFontFamily else null
                )
            )
            append(token)
            pop()
            matchedAny = true
            lastEnd = end + 1
        }
        if (matchedAny && lastEnd < text.length) {
            append(text.substring(lastEnd))
        }
    }

    return if (matchedAny) result else null
}
