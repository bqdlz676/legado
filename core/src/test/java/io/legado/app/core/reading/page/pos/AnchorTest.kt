package io.legado.app.core.reading.page.pos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReadAnchor] / [AnchorCodec] / [AnchorCompare] / [AnchorRepair] 单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：四字段齐备才有效；脏串回落非法锚不抛异常；
 * 比较序 书 → 章 → 字符 → 页；修复夹末章 / 章尾 / 末页并逐条写痕。
 */
class AnchorTest {

    private fun anchor(
        bookId: String = "b1",
        chapter: Int = 2,
        char: Int = 10,
        page: Int = 1,
    ): ReadAnchor = ReadAnchor(bookId, chapter, char, page)

    @Test
    fun `四字段齐备判有效`() {
        // 红点：任一合法字段被误判非法，有效断言会红。
        assertTrue(anchor().isValid)
    }

    @Test
    fun `空白 bookId 判非法`() {
        assertFalse(anchor(bookId = " ").isValid)
    }

    @Test
    fun `负章号判非法`() {
        assertFalse(anchor(chapter = -1).isValid)
    }

    @Test
    fun `负字符偏移判非法`() {
        assertFalse(anchor(char = -1).isValid)
    }

    @Test
    fun `负页号判非法`() {
        assertFalse(anchor(page = -1).isValid)
    }

    @Test
    fun `invalid 回落锚四字段无效`() {
        val bad = ReadAnchor.invalid()
        assertFalse(bad.isValid)
        assertEquals(-1, bad.chapterIndex)
        assertEquals(-1, bad.charIndex)
        assertEquals(-1, bad.pageIndex)
    }

    @Test
    fun `编码解码原路往返相等`() {
        val a = anchor()
        assertEquals(a, AnchorCodec.decode(AnchorCodec.encode(a)))
    }

    @Test
    fun `null 串解码回落非法`() {
        assertFalse(AnchorCodec.decode(null).isValid)
    }

    @Test
    fun `空白串解码回落非法`() {
        assertFalse(AnchorCodec.decode("  ").isValid)
    }

    @Test
    fun `段数不足解码回落非法`() {
        assertFalse(AnchorCodec.decode("v1:b1:2").isValid)
    }

    @Test
    fun `非数字下标解码回落非法`() {
        assertFalse(AnchorCodec.decode("v1:b1:x:10:1").isValid)
    }

    @Test
    fun `版本不符解码回落非法`() {
        assertFalse(AnchorCodec.decode("v2:b1:2:10:1").isValid)
    }

    @Test
    fun `跨章比较章号优先`() {
        assertTrue(AnchorCompare.isBefore(anchor(chapter = 0), anchor(chapter = 1)))
        assertTrue(AnchorCompare.isAfter(anchor(chapter = 3), anchor(chapter = 1)))
    }

    @Test
    fun `章不同字符偏移不参与外层比较`() {
        // 红点：内层偏移抢外层章序，第 0 章尾被排到第 1 章首之后。
        assertTrue(AnchorCompare.isBefore(anchor(chapter = 0, char = 999), anchor(chapter = 1, char = 0)))
    }

    @Test
    fun `同章字符偏移定序`() {
        assertTrue(AnchorCompare.isBefore(anchor(chapter = 1, char = 4), anchor(chapter = 1, char = 8)))
    }

    @Test
    fun `同章同字符页号定序`() {
        assertTrue(
            AnchorCompare.isBefore(
                anchor(chapter = 1, char = 4, page = 0),
                anchor(chapter = 1, char = 4, page = 2),
            ),
        )
    }

    @Test
    fun `bookId 优先于章号`() {
        assertTrue(AnchorCompare.isBefore(anchor(bookId = "a", chapter = 5), anchor(bookId = "b", chapter = 0)))
    }

    @Test
    fun `同位锚判相等`() {
        assertTrue(AnchorCompare.samePlace(anchor(), anchor()))
    }

    @Test
    fun `章被删夹末章并写痕`() {
        val out = AnchorRepair.repair(anchor(chapter = 9), 3, listOf(20, 30, 40), listOf(2, 3, 4))
        assertEquals(2, out.anchor.chapterIndex)
        assertTrue(out.traces.any { it.contains("夹末章") })
    }

    @Test
    fun `字符与页号越界夹章尾末页`() {
        val out = AnchorRepair.repair(
            anchor(chapter = 1, char = 999, page = 99),
            3,
            listOf(20, 30, 40),
            listOf(2, 3, 4),
        )
        assertEquals(30, out.anchor.charIndex)
        assertEquals(2, out.anchor.pageIndex)
        assertEquals(2, out.traces.size)
    }

    @Test
    fun `负未知字段置 0 并逐条写痕`() {
        val out = AnchorRepair.repair(
            anchor(chapter = -1, char = -2, page = -3),
            3,
            listOf(20, 30, 40),
            listOf(2, 3, 4),
        )
        assertEquals(0, out.anchor.chapterIndex)
        assertEquals(0, out.anchor.charIndex)
        assertEquals(0, out.anchor.pageIndex)
        assertEquals(3, out.traces.size)
    }

    @Test
    fun `空目录回落书首`() {
        val out = AnchorRepair.repair(anchor(), 0, emptyList(), emptyList())
        assertEquals(0, out.anchor.chapterIndex)
        assertEquals(0, out.anchor.charIndex)
        assertEquals(0, out.anchor.pageIndex)
        assertTrue(out.traces.isNotEmpty())
    }
}
