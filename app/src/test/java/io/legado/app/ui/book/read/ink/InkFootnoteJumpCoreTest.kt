package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkFootnoteJumpCore] 纯 JVM 单测（A7 脚注：跨度 / 注文位 / 页反解 / 自证 / 裁决）。
 */
class InkFootnoteJumpCoreTest {

    private val chapter = """
        第一段提到月色[1]，又说风声[2]。
        注1：月色即月光，见《文选》。
        注2：风声出《庄子》。
    """.trimIndent()

    @Test
    fun `索引给出上标跨度与注文起始位`() {
        val index = InkFootnoteJumpCore.index(chapter)
        assertEquals(listOf("1", "2"), index.entries.map { it.id })
        assertEquals(2, index.refSpans.size)
        assertEquals(chapter.indexOf("月色即月光"), index.bodyStartById.getValue("1"))
        assertEquals(chapter.indexOf("风声出《庄子》"), index.bodyStartById.getValue("2"))
    }

    @Test
    fun `跨度按文档序且上标边界都可命中`() {
        val index = InkFootnoteJumpCore.index(chapter)
        val first = index.refSpans.first { it.id == "1" }
        assertEquals("1", InkFootnoteJumpCore.refAt(index, first.start)?.id)
        assertEquals("1", InkFootnoteJumpCore.refAt(index, first.end)?.id)
        assertNull(InkFootnoteJumpCore.refAt(index, first.start - 1))
        assertNull(InkFootnoteJumpCore.refAt(index, first.end + 1))
    }

    @Test
    fun `无注文段或无上标引用时不出索引`() {
        assertTrue(InkFootnoteJumpCore.index("").refSpans.isEmpty())
        assertTrue(InkFootnoteJumpCore.index("正文提到[1]，但章内没有注文段。").entries.isEmpty())
        assertTrue(InkFootnoteJumpCore.index("注1：只有注文，正文没有引用。").refSpans.isEmpty())
    }

    @Test
    fun `有注文无引用时注文位仍记录但不出条目`() {
        val index = InkFootnoteJumpCore.index("注1：只有注文，正文没有引用。")
        assertEquals(1, index.bodyStartById.size)
        assertTrue(index.entries.isEmpty())
        assertNull(InkFootnoteJumpCore.entryOf(index, "1"))
    }

    @Test
    fun `页偏移按页字数累计反解并夹取边界`() {
        val sizes = listOf(10, 10, 10)
        assertEquals(0, InkFootnoteJumpCore.pageIndexByOffset(sizes, 0))
        assertEquals(0, InkFootnoteJumpCore.pageIndexByOffset(sizes, 9))
        assertEquals(1, InkFootnoteJumpCore.pageIndexByOffset(sizes, 10))
        assertEquals(2, InkFootnoteJumpCore.pageIndexByOffset(sizes, 25))
        assertEquals(2, InkFootnoteJumpCore.pageIndexByOffset(sizes, 999))
        assertEquals(0, InkFootnoteJumpCore.pageIndexByOffset(sizes, -5))
        assertEquals(-1, InkFootnoteJumpCore.pageIndexByOffset(emptyList(), 3))
    }

    @Test
    fun `零字数页按一字兜底不吞后续页`() {
        val sizes = listOf(0, 5)
        assertEquals(1, InkFootnoteJumpCore.pageIndexByOffset(sizes, 1))
    }

    @Test
    fun `目标页自证：命中才认，空页不认`() {
        val head = InkFootnoteJumpCore.bodyHead("月色即月光，见《文选》")
        assertTrue(InkFootnoteJumpCore.pageAccepts("……月色即月光，见《文选》。", head))
        assertTrue(InkFootnoteJumpCore.pageAccepts("月 色 即 月光", InkFootnoteJumpCore.bodyHead("月色即月")))
        assertFalse(InkFootnoteJumpCore.pageAccepts("另一页正文", head))
        assertFalse(InkFootnoteJumpCore.pageAccepts(null, head))
        assertFalse(InkFootnoteJumpCore.pageAccepts("", head))
        assertTrue(InkFootnoteJumpCore.pageAccepts("任意页", ""))
    }

    @Test
    fun `自证失败或同页时不给跳页决策`() {
        assertNull(InkFootnoteJumpCore.decide("1", 20, 0, 3, targetAccepted = false))
        assertNull(InkFootnoteJumpCore.decide("1", 20, 2, 2, targetAccepted = true))
        assertNull(InkFootnoteJumpCore.decide("1", 20, 0, -1, targetAccepted = true))
        assertNull(InkFootnoteJumpCore.decide(" ", 20, 0, 3, targetAccepted = true))
        val ok = InkFootnoteJumpCore.decide("1", 20, 0, 3, targetAccepted = true)
        assertEquals(3, ok?.targetPageIndex)
        assertEquals(20, ok?.bodyStart)
        assertEquals("1", ok?.footnoteId)
    }
}
