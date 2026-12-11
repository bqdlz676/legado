package io.legado.app.core.robust

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 超长文本：五类边界各一条，外加「锚点能回源」。
 * 为什么锚点必须验长度：锚点的唯一用途是「从这儿接着读」，offset 一旦不等于已展示正文长度，
 * 接读就会漏字或重字，而这种错在界面上看不出来，只有用户读着读着发现句子断了才会报。
 */
class TextOverflowTest {

    @Test
    fun `刚好等于上限不截断`() {
        val s = TextOverflow.clip(0, "一二三四五", limit = 5)
        assertFalse(s.overflowed)
        assertNull(s.anchor)
        assertEquals("一二三四五", s.text)
    }

    @Test
    fun `超长有标点切在标点之后`() {
        val s = TextOverflow.clip(2, "一二三四五。六七八九十", limit = 6)
        assertTrue(s.overflowed)
        assertEquals("一二三四五。…", s.text)
        assertEquals(TextOverflow.Anchor(2, 6), s.anchor)
        // 锚点回源：去掉省略号后的正文长度必须等于 offset
        assertEquals(s.anchor!!.offsetInParagraph, s.text.removeSuffix("…").length)
    }

    @Test
    fun `超长无标点退化硬切但仍给锚点`() {
        val s = TextOverflow.clip(0, "一二三四五六七八", limit = 4)
        assertTrue(s.overflowed)
        assertEquals("一二三四…", s.text)
        assertEquals(TextOverflow.Anchor(0, 4), s.anchor)
    }

    @Test
    fun `空串不截断也不给锚点`() {
        val s = TextOverflow.clip(0, "", limit = 5)
        assertFalse(s.overflowed)
        assertNull(s.anchor)
        assertEquals("", s.text)
    }

    @Test
    fun `全空白超长照常截断`() {
        val s = TextOverflow.clip(1, "      ", limit = 3)
        assertTrue(s.overflowed)
        assertEquals("   …", s.text)
        assertEquals(TextOverflow.Anchor(1, 3), s.anchor)
    }

    @Test
    fun `上限为零仍给可接读的锚点`() {
        val s = TextOverflow.clip(3, "正文", limit = 0)
        assertEquals("", s.text)
        assertEquals(TextOverflow.Anchor(3, 0), s.anchor)
    }

    @Test
    fun `多段截断时续读锚点指向段内偏移`() {
        val (shown, pending) = TextOverflow.clipParagraphs(
            paragraphs = listOf("短段", "一二三四五六七八", "第三段"),
            limitPerParagraph = 4,
            maxParagraphs = 3,
        )
        assertEquals(2, shown.size) // 短段整段 + 第二段截断；第三段不再展示
        assertEquals(TextOverflow.Anchor(1, 4), pending)
    }

    @Test
    fun `段数超限时锚点指向下一段开头`() {
        val (shown, pending) = TextOverflow.clipParagraphs(
            paragraphs = listOf("甲", "乙", "丙"),
            limitPerParagraph = 10,
            maxParagraphs = 2,
        )
        assertEquals(2, shown.size)
        assertEquals(TextOverflow.Anchor(2, 0), pending)
    }
}
