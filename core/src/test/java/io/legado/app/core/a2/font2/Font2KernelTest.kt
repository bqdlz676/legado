package io.legado.app.core.a2.font2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体度量 / 回退纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：实测量原样保留、缺省按比例回落标 assumed、字号 ≤0 判 invalid、
 * 回退链逐级命中、链空 / 穷尽出豆腐标记且非空白、统计分桶归集。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class Font2KernelTest {

    @Test
    fun `①全量实测量原样保留且不标 assumed`() {
        // 红点：实测量被比例覆盖，或 assumed 误置 true，断言会红。
        val m = Metrics.measure(size = 20f, ascent = 16f, descent = 4f, lineHeight = 24f, charWidth = 11f)
        assertFalse(m.assumed)
        assertFalse(m.invalid)
        assertEquals(16f, m.ascent, 0f)
        assertEquals(4f, m.descent, 0f)
        assertEquals(24f, m.lineHeight, 0f)
        assertEquals(11f, m.charWidth, 0f)
    }

    @Test
    fun `②全缺省按字号比例回落且标 assumed`() {
        // 红点：回落比例用错，或 assumed 未置位，断言会红。
        val m = Metrics.measure(size = 20f)
        assertTrue(m.assumed)
        assertFalse(m.invalid)
        assertEquals(20f * Metrics.RATIO_ASCENT, m.ascent, 1e-6f)
        assertEquals(20f * Metrics.RATIO_DESCENT, m.descent, 1e-6f)
        assertEquals(20f * Metrics.RATIO_LINE_HEIGHT, m.lineHeight, 1e-6f)
        assertEquals(20f * Metrics.RATIO_CHAR_WIDTH, m.charWidth, 1e-6f)
    }

    @Test
    fun `③只缺字宽时其余实测量保留`() {
        // 红点：任一缺省把已给的实测量也冲掉，断言会红。
        val m = Metrics.measure(size = 18f, ascent = 14.4f, descent = 3.6f, lineHeight = 21.6f)
        assertTrue(m.assumed)
        assertEquals(14.4f, m.ascent, 0f)
        assertEquals(3.6f, m.descent, 0f)
        assertEquals(21.6f, m.lineHeight, 0f)
        assertEquals(18f * Metrics.RATIO_CHAR_WIDTH, m.charWidth, 1e-6f)
    }

    @Test
    fun `④字号为零判 invalid 且几何量归零`() {
        // 红点：零字号仍走比例回落，或 invalid 未置位，断言会红。
        val m = Metrics.measure(size = 0f, ascent = 10f)
        assertTrue(m.invalid)
        assertFalse(m.assumed)
        assertEquals(0f, m.ascent, 0f)
        assertEquals(0f, m.descent, 0f)
        assertEquals(0f, m.lineHeight, 0f)
        assertEquals(0f, m.charWidth, 0f)
    }

    @Test
    fun `⑤负字号判 invalid`() {
        // 红点：负字号被当成正常字号度量，断言会红。
        val m = Metrics.measure(size = -3f)
        assertTrue(m.invalid)
        assertEquals(-3f, m.size, 0f)
    }

    @Test
    fun `⑥主字体直接命中记首项下标`() {
        // 红点：命中下标错位，或 exhausted 误置 true，断言会红。
        val r = Fallback.resolve('A', listOf("serif", "sans")) { font, ch -> font == "serif" && ch == 'A' }
        assertFalse(r.exhausted)
        assertEquals("serif", r.font)
        assertEquals(0, r.chainIndex)
        assertEquals("A", r.glyph)
    }

    @Test
    fun `⑦主字体缺字形逐级落到次支`() {
        // 红点：回退顺序反了，或次支命中下标记成 0，断言会红。
        val supports: (String, Char) -> Boolean = { font, _ -> font == "sans" }
        val r = Fallback.resolve('汉', listOf("serif", "sans"), supports)
        assertFalse(r.exhausted)
        assertEquals("sans", r.font)
        assertEquals(1, r.chainIndex)
    }

    @Test
    fun `⑧空链穷尽出豆腐且字体为空`() {
        // 红点：空链仍返回原字符，或 font 留空串，断言会红。
        val r = Fallback.resolve('X', emptyList()) { _, _ -> true }
        assertTrue(r.exhausted)
        assertNull(r.font)
        assertEquals(-1, r.chainIndex)
        assertEquals(Fallback.TOFU, r.glyph)
    }

    @Test
    fun `⑨全链不覆盖穷尽豆腐且字形非空白`() {
        // 红点：穷尽时 glyph 留空串（空白渲染），断言会红。
        val r = Fallback.resolve('字', listOf("a", "b")) { _, _ -> false }
        assertTrue(r.exhausted)
        assertTrue(r.glyph.isNotBlank())
        assertNotEquals("字", r.glyph)
    }

    @Test
    fun `⑩豆腐标记常量本身非空白`() {
        // 红点：TOFU 被改成空串或纯空格，空白渲染闸失效，断言会红。
        assertTrue(Fallback.TOFU.isNotBlank())
    }

    @Test
    fun `⑪统计分桶归集度量与回退回执`() {
        // 红点：计数串桶（assumed / exhausted / invalid 混计），断言会红。
        val recorder = FontStats.Recorder()
        recorder.record(Metrics.measure(size = 20f))
        recorder.record(Metrics.measure(size = 0f))
        recorder.record(Fallback.resolve('A', listOf("x")) { _, _ -> true })
        recorder.record(Fallback.resolve('B', emptyList()) { _, _ -> true })

        val s = recorder.snapshot()
        assertEquals(2, s.metricsCount)
        assertEquals(2, s.fallbackCount)
        assertEquals(1, s.assumedCount)
        assertEquals(1, s.exhaustedCount)
        assertEquals(1, s.invalidCount)
    }

    @Test
    fun `⑫空记录快照归零且等于 Empty`() {
        // 红点：无记录时桶内留残值，或 Empty 口径与快照不一致，断言会红。
        val s = FontStats.Recorder().snapshot()
        assertEquals(FontStats.Empty, s)
        assertEquals(0, s.metricsCount)
        assertEquals(0, s.fallbackCount)
        assertEquals(0, s.assumedCount)
        assertEquals(0, s.exhaustedCount)
        assertEquals(0, s.invalidCount)
    }

    @Test
    fun `⑬兜底行高与字宽比例口径自洽`() {
        // 红点：行高比例小于字宽比例（排版常模倒挂），断言会红。
        assertTrue(Metrics.RATIO_LINE_HEIGHT > Metrics.RATIO_CHAR_WIDTH)
        assertTrue(Metrics.RATIO_ASCENT + Metrics.RATIO_DESCENT <= Metrics.RATIO_LINE_HEIGHT)
    }
}
