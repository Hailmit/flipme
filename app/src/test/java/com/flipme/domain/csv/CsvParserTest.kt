package com.flipme.domain.csv

import org.junit.Assert.assertEquals
import org.junit.Test

class CsvParserTest {

    @Test
    fun `parses standard csv with header and tags`() {
        val csv = listOf(
            "Front,Back,Tags",
            "Apple,Quả táo,fruit basic",
            "\"Hello, world\",\"Xin chào, \"\"bạn\"\"\",greeting;en"
        ).joinToString("\n")

        val rows = CsvParser.parse(csv)
        assertEquals(2, rows.size)
        assertEquals("Apple", rows[0].front)
        assertEquals("Quả táo", rows[0].back)
        assertEquals(listOf("fruit", "basic"), rows[0].tags)

        assertEquals("Hello, world", rows[1].front)
        assertEquals("Xin chào, \"bạn\"", rows[1].back)
        assertEquals(listOf("greeting", "en"), rows[1].tags)
    }

    @Test
    fun `handles UTF-8 BOM and multiline quoted fields`() {
        val csv = "\uFEFFMặt trước,Mặt sau\n\"Resilient\",\"Kiên cường\nVí dụ: Stay resilient.\""
        val rows = CsvParser.parse(csv)

        assertEquals(1, rows.size)
        assertEquals("Resilient", rows[0].front)
        assertEquals("Kiên cường\nVí dụ: Stay resilient.", rows[0].back)
    }

    @Test
    fun `round-trip export and parse preserves data`() {
        val original = listOf(
            CsvCardRow("Term, 1", "Line 1\nLine \"2\"", listOf("ielts", "vocab")),
            CsvCardRow("Simple", "Đơn giản", emptyList())
        )
        val exported = CsvParser.export(original)
        val reparsed = CsvParser.parse(exported)

        assertEquals(original, reparsed)
    }
}
