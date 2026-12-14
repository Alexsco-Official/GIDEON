package com.gideon.bridge

import android.graphics.Color
import android.text.SpannableString
import android.text.style.ForegroundColorSpan

// ================================================================
// LIGHTWEIGHT SYNTAX HIGHLIGHTER
// ----------------------------------------------------------------
// Deliberately NOT a real tokenizer/parser — that's a much bigger
// component (proper lexing per-language, AST-aware). This is regex
// coloring over four categories that account for most of what makes
// code visually readable: comments, strings, numbers, keywords.
// Good enough to look like a real editor; not good enough to claim
// full correctness on edge cases (e.g. a "#" inside a string will
// still get miscolored as a comment start). Fine for a read-only
// display view — not fine if this ever becomes an editable buffer.
// ================================================================

private val KEYWORDS = setOf(
    // covers Python + Kotlin + JS/TS common surface, since we don't
    // know the language ahead of time from just a filename extension
    // in every case
    "def","fun","class","if","else","elif","return","import","from",
    "for","while","in","try","except","catch","finally","val","var",
    "const","let","function","new","null","None","True","False",
    "true","false","break","continue","public","private","internal",
    "override","suspend","async","await","interface","enum","object",
    "when","switch","case","default","throw","print","println"
)

private val COLOR_KEYWORD = Color.parseColor("#569CD6")
private val COLOR_STRING = Color.parseColor("#CE9178")
private val COLOR_COMMENT = Color.parseColor("#6A9955")
private val COLOR_NUMBER = Color.parseColor("#B5CEA8")
private val COLOR_DEFAULT = Color.parseColor("#D4D4D4")

fun highlightCode(source: String): SpannableString {
    val spannable = SpannableString(source)
    spannable.setSpan(ForegroundColorSpan(COLOR_DEFAULT), 0, source.length, 0)

    // Order matters: comments and strings are checked per-line first
    // so keyword/number matching never bleeds into them.
    var lineStart = 0
    for (line in source.split("\n")) {
        val lineEnd = lineStart + line.length

        val hashIdx = line.indexOf('#')
        val slashIdx = line.indexOf("//")
        val commentStart = listOf(hashIdx, slashIdx).filter { it >= 0 }.minOrNull()

        val codePart = if (commentStart != null) line.substring(0, commentStart) else line

        // Strings (simple single/double-quoted, no escape handling)
        Regex("\"[^\"]*\"|'[^']*'").findAll(codePart).forEach { m ->
            spannable.setSpan(ForegroundColorSpan(COLOR_STRING),
                lineStart + m.range.first, lineStart + m.range.last + 1, 0)
        }

        // Numbers
        Regex("\\b\\d+(\\.\\d+)?\\b").findAll(codePart).forEach { m ->
            spannable.setSpan(ForegroundColorSpan(COLOR_NUMBER),
                lineStart + m.range.first, lineStart + m.range.last + 1, 0)
        }

        // Keywords
        Regex("\\b\\w+\\b").findAll(codePart).forEach { m ->
            if (m.value in KEYWORDS) {
                spannable.setSpan(ForegroundColorSpan(COLOR_KEYWORD),
                    lineStart + m.range.first, lineStart + m.range.last + 1, 0)
            }
        }

        // Comment, if any, colored last so it isn't overridden
        if (commentStart != null) {
            spannable.setSpan(ForegroundColorSpan(COLOR_COMMENT),
                lineStart + commentStart, lineEnd, 0)
        }

        lineStart = lineEnd + 1 // +1 for the '\n' consumed by split
    }

    return spannable
}

/** Small file-type icon glyph, since we have no real icon set to draw from. */
fun fileGlyph(fileName: String): String = when (fileName.substringAfterLast('.', "")) {
    "py" -> "🐍"
    "kt" -> "🔶"
    "js", "ts" -> "🟨"
    "java" -> "☕"
    "json" -> "📋"
    "md" -> "📝"
    "csv" -> "📊"
    else -> "📄"
}
