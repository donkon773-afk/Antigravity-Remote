package com.bfailab.antigravity

import com.bfailab.antigravity.ui.components.MarkdownBlock
import com.bfailab.antigravity.ui.components.parseMarkdownBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun parsesHeadingsListsQuotesAndCodeBlocks() {
        val sample = """
            # Заголовок
            Обычный абзац с **жирным** текстом.
            - Первый пункт
            - Второй пункт
            > Важная цитата
            ```kotlin
            fun greet() = println("Antigravity")
            ```
            ---
        """.trimIndent()

        val blocks = parseMarkdownBlocks(sample)
        assertEquals(7, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals("Заголовок", (blocks[0] as MarkdownBlock.Heading).text)
        assertTrue(blocks[1] is MarkdownBlock.Paragraph)
        assertTrue(blocks[2] is MarkdownBlock.BulletItem)
        assertTrue(blocks[3] is MarkdownBlock.BulletItem)
        assertTrue(blocks[4] is MarkdownBlock.Blockquote)
        val code = blocks[5] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertEquals("fun greet() = println(\"Antigravity\")", code.code)
        assertTrue(blocks[6] is MarkdownBlock.Divider)
    }

    @Test
    fun handlesUnclosedCodeBlockMidStream() {
        val partial = "Смотрите код:\n```python\nprint('streaming..."
        val blocks = parseMarkdownBlocks(partial)
        assertEquals(2, blocks.size)
        val code = blocks[1] as MarkdownBlock.CodeBlock
        assertEquals("python", code.language)
        assertEquals("print('streaming...", code.code)
    }
}
