package com.flipme.domain.cloze

data class ClozeSegment(
    val text: String,
    val isHighlighted: Boolean
)

/**
 * Pure-Kotlin Anki-compatible Cloze Deletion parser.
 * Supports {{c1::answer}} and {{c1::answer::hint}}.
 */
object ClozeParser {
    private val CLOZE_REGEX = Regex("""\{\{c(\d+)::(.+?)(?:::(.+?))?\}\}""", RegexOption.DOT_MATCHES_ALL)

    fun hasCloze(text: String): Boolean = CLOZE_REGEX.containsMatchIn(text)

    fun extractClozeNumbers(text: String): List<Int> =
        CLOZE_REGEX.findAll(text)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it > 0 }
            .distinct()
            .sorted()
            .toList()

    fun nextClozeNumber(text: String): Int {
        val maxExisting = extractClozeNumbers(text).maxOrNull() ?: 0
        return maxExisting + 1
    }

    fun renderFrontText(rawText: String, activeClozeNumber: Int): String =
        renderFrontSegments(rawText, activeClozeNumber).joinToString("") { it.text }

    fun renderBackText(rawText: String, activeClozeNumber: Int): String =
        renderBackSegments(rawText, activeClozeNumber).joinToString("") { it.text }

    fun renderFrontSegments(rawText: String, activeClozeNumber: Int): List<ClozeSegment> =
        buildSegments(rawText, activeClozeNumber, isFront = true)

    fun renderBackSegments(rawText: String, activeClozeNumber: Int): List<ClozeSegment> =
        buildSegments(rawText, activeClozeNumber, isFront = false)

    private fun buildSegments(
        rawText: String,
        activeClozeNumber: Int,
        isFront: Boolean
    ): List<ClozeSegment> {
        val segments = mutableListOf<ClozeSegment>()
        var lastIndex = 0

        for (match in CLOZE_REGEX.findAll(rawText)) {
            if (match.range.first > lastIndex) {
                segments.add(ClozeSegment(rawText.substring(lastIndex, match.range.first), isHighlighted = false))
            }
            val num = match.groupValues[1].toIntOrNull() ?: 1
            val answer = match.groupValues[2]
            val hint = match.groupValues[3]

            if (num == activeClozeNumber) {
                if (isFront) {
                    val placeholder = if (hint.isNotBlank()) "[$hint]" else "[...]"
                    segments.add(ClozeSegment(placeholder, isHighlighted = true))
                } else {
                    segments.add(ClozeSegment(answer, isHighlighted = true))
                }
            } else {
                segments.add(ClozeSegment(answer, isHighlighted = false))
            }
            lastIndex = match.range.last + 1
        }

        if (lastIndex < rawText.length) {
            segments.add(ClozeSegment(rawText.substring(lastIndex), isHighlighted = false))
        }
        return segments
    }
}
