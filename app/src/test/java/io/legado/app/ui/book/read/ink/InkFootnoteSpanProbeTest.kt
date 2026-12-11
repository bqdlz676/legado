package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkFootnoteSpanProbe] 纯 JVM 单测（A6 上标扩面 / A7 尾注块聚合）。
 *
 * 覆盖：上标数字归一、圈码归一、符号标号、既有 `[N]`/`〔N〕` 不变、尾注块聚合、
 * 无标题不成块、块内标号段落排除、混合形态同章配对、空文本、尾注段无引用不出条目、
 * 无标号尾注段按顺序与引用配对。
 */
class InkFootnoteSpanProbeTest {

    @Test
    fun `上标数字归一为阿拉伯数字串`() {
        assertEquals("123", InkFootnoteSpanProbe.normalizeToken("¹²³"))
        assertEquals("0", InkFootnoteSpanProbe.normalizeToken("⁰"))
        assertEquals("10", InkFootnoteSpanProbe.normalizeToken("¹⁰"))
    }

    @Test
    fun `圈码归一为序号`() {
        assertEquals("1", InkFootnoteSpanProbe.normalizeToken("①"))
        assertEquals("10", InkFootnoteSpanProbe.normalizeToken("⑩"))
        assertEquals("20", InkFootnoteSpanProbe.normalizeToken("⑳"))
        assertNull(InkFootnoteSpanProbe.normalizeToken("㉑"))
    }

    @Test
    fun `符号标号原样归一为星号匕首双匕首`() {
        assertEquals("*", InkFootnoteSpanProbe.normalizeToken("*"))
        assertEquals("†", InkFootnoteSpanProbe.normalizeToken("†"))
        assertEquals("‡", InkFootnoteSpanProbe.normalizeToken("‡"))
    }

    @Test
    fun `既有方括号与直角括号数字标号归一不变`() {
        val bracket = InkFootnoteSpanProbe.refRegex.find("月色[7]入夜")
        assertTrue(bracket != null)
        assertEquals("7", bracket?.let { InkFootnoteSpanProbe.matchedId(it) })

        val corner = InkFootnoteSpanProbe.refRegex.find("其间〔7〕有星")
        assertTrue(corner != null)
        assertEquals("7", corner?.let { InkFootnoteSpanProbe.matchedId(it) })

        assertEquals("7", InkFootnoteSpanProbe.normalizeToken("7"))
    }

    @Test
    fun `尾注块聚合标题下连续无标号段落成块`() {
        val lines = listOf(
            "正文一段，没有标号。",
            "注",
            "月出东山之上。",
            "风生于地。",
        )
        val blocks = InkFootnoteSpanProbe.tailNoteBlocks(lines)
        assertEquals(1, blocks.size)
        assertEquals(listOf("月出东山之上。", "风生于地。"), blocks[0].paragraphs)
    }

    @Test
    fun `无标题行不聚合成注块`() {
        val lines = listOf("第一段正文。", "第二段正文。")
        assertTrue(InkFootnoteSpanProbe.tailNoteBlocks(lines).isEmpty())
    }

    @Test
    fun `尾注块内显式标号段落不进候选段落`() {
        val lines = listOf(
            "注释",
            "注1：显式标号注文。",
            "无标号续段。",
        )
        val blocks = InkFootnoteSpanProbe.tailNoteBlocks(lines)
        assertEquals(1, blocks.size)
        assertEquals(listOf("无标号续段。"), blocks[0].paragraphs)
    }

    @Test
    fun `混合形态同章抽取上标圈码符号与方括号配对`() {
        val text = buildString {
            appendLine("月色¹〔2〕*，风声†鹤唳。")
            appendLine("注1：月光出处。")
            appendLine("[2] 星官连线。")
            appendLine("* 星号注。")
            appendLine("† 匕首注。")
        }
        val entries = InkFootnoteAnchor.extract(text)
        assertEquals(setOf("1", "2", "*", "†"), entries.map { it.id }.toSet())
        assertEquals("月光出处。", entries.first { it.id == "1" }.text)
        assertEquals("星官连线。", entries.first { it.id == "2" }.text)
    }

    @Test
    fun `空文本与空白标号归一为空`() {
        assertTrue(InkFootnoteAnchor.extract("").isEmpty())
        assertTrue(InkFootnoteAnchor.extract("   \n  ").isEmpty())
        assertNull(InkFootnoteSpanProbe.normalizeToken(""))
        assertNull(InkFootnoteSpanProbe.normalizeToken(null))
        assertNull(InkFootnoteSpanProbe.normalizeToken("¹²*"))
    }

    @Test
    fun `尾注块无引用时不出条目`() {
        val text = buildString {
            appendLine("正文一段，没有任何上标。")
            appendLine("尾注")
            appendLine("这条候选注文没有被引用。")
        }
        assertTrue(InkFootnoteAnchor.extract(text).isEmpty())
    }

    @Test
    fun `无标号尾注段落按顺序与符号上标引用配对`() {
        val text = buildString {
            appendLine("开篇即见*，再见†。")
            appendLine("附注")
            appendLine("星号候选注。")
            appendLine("匕首候选注。")
        }
        val entries = InkFootnoteAnchor.extract(text)
        assertEquals(2, entries.size)
        assertEquals("*", entries[0].id)
        assertEquals("星号候选注。", entries[0].text)
        assertEquals("†", entries[1].id)
        assertEquals("匕首候选注。", entries[1].text)
    }

    @Test
    fun `成对星号被屏蔽 长度不变`() {
        val text = "他说*这很重要*，然后走了"
        val masked = InkFootnoteSpanProbe.maskEmphasis(text)
        assertEquals(text.length, masked.length)
        assertFalse(masked.contains('*'))
    }

    @Test
    fun `单星号保留 用于星号脚注`() {
        val text = "正文一句*"
        assertEquals(text, InkFootnoteSpanProbe.maskEmphasis(text))
    }

    @Test
    fun `跨段不配对 星号原样保留`() {
        val text = "上半段*\n下半段**再来一个"
        val masked = InkFootnoteSpanProbe.maskEmphasis(text)
        assertEquals(text, masked)
    }

    @Test
    fun `屏蔽后 强调内容不再被认作脚注引用`() {
        val text = "他说*这很重要*，然后走了。"
        val masked = InkFootnoteSpanProbe.maskEmphasis(text)
        assertEquals(0, InkFootnoteSpanProbe.refRegex.findAll(masked).count())
        assertEquals(2, InkFootnoteSpanProbe.refRegex.findAll(text).count())
    }

    @Test
    fun `注文内引用按出现顺序去重`() {
        val text = "详见[2]，另见①，重复[2]"
        assertEquals(listOf("2", "1"), InkFootnoteSpanProbe.footnoteRefsIn(text))
    }

    @Test
    fun `注文内强调星号不算引用`() {
        assertEquals(emptyList<String>(), InkFootnoteSpanProbe.footnoteRefsIn("这里是*强调*不是脚注"))
    }
}
