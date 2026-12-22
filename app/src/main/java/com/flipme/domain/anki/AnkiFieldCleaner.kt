package com.flipme.domain.anki

/**
 * Pure-Kotlin utilities to clean Anki HTML fields and extract image references.
 */
object AnkiFieldCleaner {
    private val IMG_REGEX = Regex("""<img[^>]+src\s*=\s*["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val SOUND_REGEX = Regex("""\[sound:[^\]]+\]""", RegexOption.IGNORE_CASE)
    private val LINE_BREAK_REGEX = Regex("""<\s*(br\s*/?|/p|/div|/li)\s*>""", RegexOption.IGNORE_CASE)
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val MULTI_NEWLINE_REGEX = Regex("""\n{3,}""")

    fun extractFirstImageName(rawHtml: String): String? =
        IMG_REGEX.find(rawHtml)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

    fun toPlainText(rawHtml: String): String {
        var text = rawHtml
        text = SOUND_REGEX.replace(text, "")
        text = IMG_REGEX.replace(text, "")
        text = LINE_BREAK_REGEX.replace(text, "\n")
        text = HTML_TAG_REGEX.replace(text, "")
        text = text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
        text = MULTI_NEWLINE_REGEX.replace(text, "\n\n")
        return text.trim()
    }
}
