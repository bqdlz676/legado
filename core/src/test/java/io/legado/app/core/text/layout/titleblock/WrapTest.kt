package io.legado.app.core.text.layout.titleblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 题排行单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单③调用时校验可排宽；④换行只落整字边界、拼回逐字等于原题；⑤单词内不断；
 * ⑥超行数上限标 tooManyLines 且文字全保留。
 */
class WrapTest {

    private fun spec(
        width: Float = 200f,
        size: Float = 18f,
        gap: Float = 2f,
        lineH: Float = 30f,
    ): TitleSpec = TitleSpec.of(size, gap, width, lineH, 0f)

    @Test
    fun `自带宽非正且调用方 availPx 非正时判 invalid`() {
        // 改坏：无可排宽仍硬排，行宽测算落到负区。
        val deferred = spec(width = 0f)
        val bad = Wrap.wrap("天下", deferred, availPx = 0f)
        assertTrue(bad.invalid)
        assertEquals(0, bad.lineCount)

        // 调用方校验路径：规格可信、自带宽挂空，availPx ≤0 同样判 invalid。
        val callSide = TitleSpec(
            charSizePx = 18f, charGapPx = 2f, maxWidthPx = 0f,
            lineHeightPx = 30f, indentPx = 0f, invalid = false, clamped = false,
        )
        val noWidth = Wrap.wrap("天下", callSide, availPx = -1f)
        assertTrue(noWidth.invalid)

        val ok = Wrap.wrap("天下", callSide, availPx = 100f)
        assertFalse(ok.invalid)
    }

    @Test
    fun `换行只落整字边界拼回逐字等于原题`() {
        // 45px 宽：两字 38 ≤45，三字 58 >45，每行两字；拼回不得缺字多字。
        val title = "一二三四五六七八九十"
        val result = Wrap.wrap(title, spec(width = 45f), availPx = 100_000f)
        assertFalse(result.invalid)
        assertEquals(title, result.lines.joinToString(""))
        assertEquals(title.length, result.lines.joinToString("").length)
    }

    @Test
    fun `ASCII 单词内不许断`() {
        // 40px 宽放不下 Hello（98px）：整词独占一行溢出，不得拆成 Hel / lo。
        val result = Wrap.wrap("Hello 天下", spec(width = 40f), availPx = 100_000f)
        val joined = result.lines.joinToString("")
        assertTrue(joined.contains("Hello"))
        result.lines.forEach { line ->
            val letters = line.filter { it.code < 128 && it.isLetterOrDigit() }
            assertTrue("词被拆断：$line", letters.isEmpty() || letters == "Hello")
        }
    }

    @Test
    fun `超行数上限标 tooManyLines 且文字全部保留`() {
        // 45px 宽每行两字，十字排 5 行，超默认上限 4 行；不许截尾。
        val title = "一二三四五六七八九十"
        val result = Wrap.wrap(title, spec(width = 45f), availPx = 100_000f)
        assertTrue(result.tooManyLines)
        assertEquals(5, result.lineCount)
        assertEquals(title, result.lines.joinToString(""))
    }

    @Test
    fun `整词宽过可排宽标 overflow 但不拆不截`() {
        val result = Wrap.wrap("Hello", spec(width = 30f), availPx = 100_000f)
        assertTrue(result.overflow)
        assertEquals("Hello", result.lines.joinToString(""))
    }

    @Test
    fun `空题文返空行结果`() {
        val result = Wrap.wrap("", spec(), availPx = 100_000f)
        assertFalse(result.invalid)
        assertEquals(0, result.lineCount)
    }
}
