package com.flipme.domain.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnkiFieldCleanerTest {

    @Test
    fun `extracts first image filename and strips html and sound tags`() {
        val raw = """<div><b>Apple</b><br><img src="apple_01.jpg">[sound:apple.mp3]&nbsp;&amp; pie</div>"""
        assertEquals("apple_01.jpg", AnkiFieldCleaner.extractFirstImageName(raw))
        assertEquals("Apple\n & pie", AnkiFieldCleaner.toPlainText(raw))
    }

    @Test
    fun `returns null when no image tag exists`() {
        assertNull(AnkiFieldCleaner.extractFirstImageName("Plain text only"))
    }
}
