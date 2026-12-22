package com.flipme.domain.csv

import com.flipme.domain.cloze.ClozeParser

data class CsvCardRow(
    val front: String,
    val back: String,
    val tags: List<String> = emptyList(),
    val frontImage: String = "",
    val backImage: String = "",
    val deck: String = ""
)

data class CsvImportResult(
    val importedCount: Int,
    val skippedCount: Int
)

/**
 * Zero-dependency RFC 4180 CSV/TSV/TXT parser & writer for FlipMe flashcards.
 * Supports:
 * - UTF-8 BOM, quoted fields, embedded delimiters, escaped quotes (""), multiline fields
 * - Auto-detection of delimiter: Tab (\t), Semicolon (;), or Comma (,)
 * - Anki .txt header directives (#separator:tab, #html:true, etc.)
 * - 1-column Cloze lines ({{c1::...}}) with optional/empty Back field
 */
object CsvParser {

    private val HEADER_FIRST_COL = setOf(
        "front", "question", "term", "word", "text", "cloze",
        "mặt trước", "mat truoc", "câu hỏi", "từ vựng", "nội dung"
    )

    private val DECK_HEADER_COL = setOf(
        "deck", "group", "subdeck", "topic", "bộ thẻ", "nhóm", "chủ đề"
    )

    fun parse(rawContent: String): List<CsvCardRow> {
        val content = rawContent.removePrefix("\uFEFF")
        if (content.isBlank()) return emptyList()

        val lines = content.lines()
        var explicitDelimiter: Char? = null
        val filteredLines = mutableListOf<String>()
        var readingHeaderComments = true

        for (line in lines) {
            val trimmed = line.trim()
            if (readingHeaderComments && trimmed.startsWith("#")) {
                if (trimmed.startsWith("#separator:", ignoreCase = true)) {
                    val spec = trimmed.substringAfter(":").trim().lowercase()
                    explicitDelimiter = when (spec) {
                        "tab", "\\t" -> '\t'
                        "semicolon", ";" -> ';'
                        "comma", "," -> ','
                        "pipe", "|" -> '|'
                        else -> explicitDelimiter
                    }
                }
                continue
            }
            readingHeaderComments = false
            filteredLines.add(line)
        }

        val cleanedContent = filteredLines.joinToString("\n")
        if (cleanedContent.isBlank()) return emptyList()

        val delimiter = explicitDelimiter ?: detectDelimiter(cleanedContent)
        val records = parseRecords(cleanedContent, delimiter)
        if (records.isEmpty()) return emptyList()

        val firstHeader = records.first().firstOrNull()?.trim()?.lowercase().orEmpty()
        val hasDeckColumn = firstHeader in DECK_HEADER_COL
        val startIndex = if (hasDeckColumn || firstHeader in HEADER_FIRST_COL) 1 else 0
        val offset = if (hasDeckColumn) 1 else 0
        val result = mutableListOf<CsvCardRow>()

        for (i in startIndex until records.size) {
            val row = records[i]
            val deck = if (hasDeckColumn) row.getOrNull(0)?.trim().orEmpty() else ""
            val front = row.getOrNull(offset)?.trim().orEmpty()
            val back = row.getOrNull(offset + 1)?.trim().orEmpty()
            val isCloze = ClozeParser.hasCloze(front)

            if (front.isEmpty()) continue
            if (!isCloze && back.isEmpty()) continue

            val rawTags = row.getOrNull(offset + 2)?.trim().orEmpty()
            val tags = rawTags
                .split(";", "|", " ", ",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()

            val frontImage = row.getOrNull(offset + 3)?.trim().orEmpty()
            val backImage = row.getOrNull(offset + 4)?.trim().orEmpty()

            result.add(
                CsvCardRow(
                    front = front,
                    back = back,
                    tags = tags,
                    frontImage = frontImage,
                    backImage = backImage,
                    deck = deck
                )
            )
        }
        return result
    }

    fun export(rows: List<CsvCardRow>): String {
        val hasImages = rows.any { it.frontImage.isNotBlank() || it.backImage.isNotBlank() }
        val sb = StringBuilder()
        if (hasImages) sb.appendLine("Front,Back,Tags,FrontImage,BackImage")
        else sb.appendLine("Front,Back,Tags")

        rows.forEach { row ->
            sb.append(escapeField(row.front))
            sb.append(',')
            sb.append(escapeField(row.back))
            sb.append(',')
            sb.append(escapeField(row.tags.joinToString(" ")))
            if (hasImages) {
                sb.append(',')
                sb.append(escapeField(row.frontImage))
                sb.append(',')
                sb.append(escapeField(row.backImage))
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    private fun detectDelimiter(text: String): Char {
        val sampleLines = text.lineSequence().filter { it.isNotBlank() }.take(5).toList()
        if (sampleLines.isEmpty()) return ','
        val tabCount = sampleLines.sumOf { line -> line.count { it == '\t' } }
        val commaCount = sampleLines.sumOf { line -> line.count { it == ',' } }
        val semiCount = sampleLines.sumOf { line -> line.count { it == ';' } }

        return when {
            tabCount >= sampleLines.size && tabCount >= commaCount -> '\t'
            semiCount >= sampleLines.size && semiCount > commaCount -> ';'
            else -> ','
        }
    }

    private fun isHeaderRow(row: List<String>): Boolean {
        val first = row.firstOrNull()?.trim()?.lowercase().orEmpty()
        return first in HEADER_FIRST_COL
    }

    private fun parseRecords(text: String, delimiter: Char): List<List<String>> {
        val records = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()

        var i = 0
        var inQuotes = false
        val len = text.length

        while (i < len) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && text[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < len && text[i + 1] == '\n') i++
                        currentRow.add(field.toString())
                        field.setLength(0)
                        if (currentRow.any { it.isNotBlank() }) {
                            records.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        if (currentRow.any { it.isNotBlank() }) {
                            records.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotBlank() }) {
                records.add(currentRow.toList())
            }
        }
        return records
    }

    private fun escapeField(value: String): String {
        val needsQuoting = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuoting) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
