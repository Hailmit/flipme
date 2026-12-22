package com.flipme.domain.csv

data class CsvCardRow(
    val front: String,
    val back: String,
    val tags: List<String> = emptyList(),
    val frontImage: String = "",
    val backImage: String = ""
)

data class CsvImportResult(
    val importedCount: Int,
    val skippedCount: Int
)

/**
 * Zero-dependency RFC 4180 CSV parser & writer for FlipMe flashcards.
 * Supports UTF-8 BOM, quoted fields, embedded commas, escaped quotes (""),
 * multiline content, and optional header row detection.
 */
object CsvParser {

    private val HEADER_FIRST_COL = setOf(
        "front", "question", "term", "word", "mặt trước", "mat truoc", "câu hỏi", "từ vựng"
    )

    fun parse(rawContent: String): List<CsvCardRow> {
        val content = rawContent.removePrefix("\uFEFF")
        if (content.isBlank()) return emptyList()

        val records = parseRecords(content)
        if (records.isEmpty()) return emptyList()

        val startIndex = if (isHeaderRow(records.first())) 1 else 0
        val result = mutableListOf<CsvCardRow>()

        for (i in startIndex until records.size) {
            val row = records[i]
            val front = row.getOrNull(0)?.trim().orEmpty()
            val back = row.getOrNull(1)?.trim().orEmpty()
            if (front.isEmpty() || back.isEmpty()) continue

            val rawTags = row.getOrNull(2)?.trim().orEmpty()
            val tags = rawTags
                .split(";", "|", " ", ",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()

            val frontImage = row.getOrNull(3)?.trim().orEmpty()
            val backImage = row.getOrNull(4)?.trim().orEmpty()

            result.add(
                CsvCardRow(
                    front = front,
                    back = back,
                    tags = tags,
                    frontImage = frontImage,
                    backImage = backImage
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

    private fun isHeaderRow(row: List<String>): Boolean {
        val first = row.firstOrNull()?.trim()?.lowercase().orEmpty()
        return first in HEADER_FIRST_COL
    }

    private fun parseRecords(text: String): List<List<String>> {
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
                    ',' -> {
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
