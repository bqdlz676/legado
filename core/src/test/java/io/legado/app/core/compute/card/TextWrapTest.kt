package io.legado.app.core.compute.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TextWrap] 切行单测：空文本、单字、超长换行、标点悬挂、首行缩进、半角档位逐条钉死；
 * 纯 JVM，只用 org.junit，不引 kotlin.test，不依赖字体度量。
 */
class TextWrapTest {

    @Test
    fun `blank text produces empty line list`() {
        // 红点：空白文本被切成空行，本断言红。
        assertTrue(TextWrap.wrap("   ", capacityUnits = 10f).isEmpty())
        assertTrue(TextWrap.wrap("", capacityUnits = 10f).isEmpty())
    }

    @Test
    fun `single cjk char stays on one first line`() {
        // 红点：单字被计成半角宽度，或未标段落首行，本断言红。
        val lines = TextWrap.wrap("山", capacityUnits = 1f, indentFirst = false)
        assertEquals(1, lines.size)
        assertEquals("山", lines.single().text)
        assertEquals(TextWrap.CJK_UNITS, lines.single().units, 1e-6f)
        assertTrue(lines.single().isFirst)
    }

    @Test
    fun `long cjk text breaks at capacity per line`() {
        // 红点：三十字未按每行十字切满三行，本断言红。
        val text = "字".repeat(30)
        val lines = TextWrap.wrap(text, capacityUnits = 10f, indentFirst = false)
        assertEquals(3, lines.size)
        assertEquals(10, lines[0].text.length)
        assertEquals(10, lines[1].text.length)
        assertEquals(10, lines[2].text.length)
    }

    @Test
    fun `hanging punctuation never starts a line`() {
        // 红点：逗号 / 句号被挤到行首，或脱离上一行，本断言红。
        val lines = TextWrap.wrap("你好，世界。", capacityUnits = 3f, indentFirst = false)
        assertEquals("你好，世", lines[0].text)
        assertEquals("界。", lines[1].text)
        assertTrue(lines.none { it.text.firstOrNull() in setOf('，', '。', '、', '；', '：', '！', '？') })
    }

    @Test
    fun `first line is shortened by indent units`() {
        // 红点：首行未扣缩进额度，与后续行同宽，本断言红。
        val lines = TextWrap.wrap("一二三四五六七八九十", capacityUnits = 6f, indentFirst = true)
        assertEquals(4, lines[0].text.length)
        assertEquals(6, lines[1].text.length)
        assertTrue(lines[0].isFirst)
        assertTrue(!lines[1].isFirst)
    }

    @Test
    fun `half width latin counts at half units`() {
        // 红点：拉丁字母按全角 1.0 计宽，单行只容一字，本断言红。
        val lines = TextWrap.wrap("abcdef", capacityUnits = 1f, indentFirst = false)
        assertEquals(3, lines.size)
        assertEquals("ab", lines[0].text)
        assertEquals(TextWrap.HALF_UNITS * 2, lines[0].units, 1e-6f)
    }

    @Test
    fun `vertical mode splits columns with same capacity`() {
        // 红点：竖排口径与横排不一致，或方向未随产物带出，本断言红。
        val horizontal = TextWrap.wrap("山高月小水落石出", 4f, indentFirst = false)
        val vertical = TextWrap.wrap("山高月小水落石出", 4f, indentFirst = false, mode = WrapMode.Vertical)
        assertEquals(horizontal.size, vertical.size)
        assertTrue(vertical.all { it.mode == WrapMode.Vertical })
    }

    @Test
    fun `hanging punctuation does not attach across paragraph boundary`() {
        // 红点：段首悬挂标点回挂到上一段末行，破坏段落边界，本断言红。
        val lines = TextWrap.wrap("第一行。\n，第二段", capacityUnits = 4f, indentFirst = false)
        assertEquals(2, lines.size)
        assertTrue(lines.last().text.startsWith("，"))
    }
}
