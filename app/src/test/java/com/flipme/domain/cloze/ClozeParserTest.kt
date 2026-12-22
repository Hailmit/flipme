package com.flipme.domain.cloze

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClozeParserTest {

    @Test
    fun `extracts sorted distinct cloze numbers`() {
        val text = "Thuật toán {{c2::FSRS}} dùng {{c1::Stability}} và {{c2::Difficulty::độ khó}}."
        assertTrue(ClozeParser.hasCloze(text))
        assertEquals(listOf(1, 2), ClozeParser.extractClozeNumbers(text))
        assertEquals(3, ClozeParser.nextClozeNumber(text))
    }

    @Test
    fun `renders front and back accurately for active cloze index`() {
        val text = "{{c1::FSRS}} optimizes {{c2::memory::trí nhớ}}."

        assertEquals("[...] optimizes memory.", ClozeParser.renderFrontText(text, 1))
        assertEquals("FSRS optimizes memory.", ClozeParser.renderBackText(text, 1))

        assertEquals("FSRS optimizes [trí nhớ].", ClozeParser.renderFrontText(text, 2))
        assertEquals("FSRS optimizes memory.", ClozeParser.renderBackText(text, 2))

        val frontSegments = ClozeParser.renderFrontSegments(text, 2)
        assertTrue(frontSegments.any { it.text == "[trí nhớ]" && it.isHighlighted })
    }

    @Test
    fun `plain text has no cloze`() {
        assertFalse(ClozeParser.hasCloze("Normal flashcard text"))
        assertEquals(1, ClozeParser.nextClozeNumber("Normal flashcard text"))
    }
}
