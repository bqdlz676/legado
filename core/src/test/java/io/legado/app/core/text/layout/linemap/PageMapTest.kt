package io.legado.app.core.text.layout.linemap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分页映射单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑩页区间连续无重叠无空页、末页不满也有区间、总行少于一页标 singlePage；
 * 附页容量非法回落默认。
 */
class PageMapTest {

    private fun numbering(total: Int): Numbering {
        val blocks = List(total) { Block.of(BlockKind.PARAGRAPH, lines = 1, heightPx = 0) }
        return Numbering.number(blocks)
    }

    @Test
    fun `每页起止连续无重叠无空页末页不满也有区间`() {
        val map = PageMap.pageMap(numbering(7), linesPerPage = 3)

        assertEquals(3, map.pages.size)
        assertEquals(1, map.pages[0].startLine)
        assertEquals(3, map.pages[0].endLine)
        assertEquals(4, map.pages[1].startLine)
        assertEquals(6, map.pages[1].endLine)
        assertEquals(7, map.pages[2].startLine)
        assertEquals(7, map.pages[2].endLine)

        map.pages.forEach { entry ->
            assertTrue(entry.startLine >= 1)
            assertTrue(entry.endLine >= entry.startLine)
        }
        for (i in 1 until map.pages.size) {
            assertEquals(map.pages[i - 1].endLine + 1, map.pages[i].startLine)
        }
        assertEquals(7, map.pages.last().endLine)
    }

    @Test
    fun `总行少于一页标singlePage且只有一页`() {
        val map = PageMap.pageMap(numbering(2), linesPerPage = 3)

        assertTrue(map.singlePage)
        assertEquals(1, map.pages.size)
        assertEquals(1, map.pages.first().startLine)
        assertEquals(2, map.pages.first().endLine)
    }

    @Test
    fun `页容量非法回落默认不抛`() {
        val map = PageMap.pageMap(numbering(30), linesPerPage = 0)

        assertTrue(map.invalid)
        assertEquals(2, map.pages.size)
        assertEquals(1, map.pages.first().startLine)
        assertEquals(30, map.pages.last().endLine)
        assertFalse(map.singlePage)
    }
}
