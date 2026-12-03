package io.legado.app.core.text.layout.linemap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全局行号编排单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单④行号从 1 起连续无 0 无负；⑤空块列表标 empty 返空；⑥超上限标 overCap 仍算完。
 */
class NumberingTest {

    private fun block(lines: Int) = Block.of(BlockKind.PARAGRAPH, lines = lines, heightPx = 0)

    @Test
    fun `全局行号从一起连续无零无负`() {
        val numbering = Numbering.number(
            listOf(
                block(3),
                Block.of(BlockKind.BLANK, lines = 1, heightPx = 0),
                Block.of(BlockKind.FIGURE, lines = 0, heightPx = 48),
            ),
        )

        assertFalse(numbering.empty)
        assertEquals(1, numbering.spans.first().startLine)
        assertEquals(6, numbering.totalLines)

        numbering.spans.forEach { span ->
            assertTrue(span.startLine >= 1)
            assertTrue(span.endLine >= 1)
            assertTrue(span.endLine >= span.startLine)
        }
        for (i in 1 until numbering.spans.size) {
            assertEquals(numbering.spans[i - 1].endLine + 1, numbering.spans[i].startLine)
        }
        assertEquals(6, numbering.spans.last().endLine)
    }

    @Test
    fun `空块列表标empty返空`() {
        val numbering = Numbering.number(emptyList())
        assertTrue(numbering.empty)
        assertTrue(numbering.spans.isEmpty())
        assertEquals(0, numbering.totalLines)
        assertFalse(numbering.overCap)
    }

    @Test
    fun `块数超上限标overCap但行号照算完`() {
        val blocks = List(5) { block(1) }
        val numbering = Numbering.number(blocks, cap = 3)

        assertTrue(numbering.overCap)
        assertEquals(5, numbering.spans.size)
        assertEquals(5, numbering.totalLines)
        // 不截断：末块末端行号必须等于总行数。
        assertEquals(numbering.totalLines, numbering.spans.last().endLine)
    }
}
