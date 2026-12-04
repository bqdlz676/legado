package io.legado.app.core.text.layout.ruby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行内注音尺寸与落位内核单测（纯 JVM，只用 org.junit 与 kotlin 标准库）。
 *
 * 断言回源生产件 KDoc 口径：半开字位序、比例钳制留 clamped、空串 / 倒挂判 invalid、
 * 宽于正文按比例压缩、低于下限标 tight、窄于正文居中、重叠后者右移标 shifted、
 * 超行宽截断标 truncated、统计逐条对账。每条用例标注「改坏哪条生产规则会让它红」。
 */
class RubyLayoutTest {

    /** 夹具：正文字身宽 20px，注音单字前进量 10px。 */
    private val bodyWidth = 20f
    private val rubyChar = 10f

    // ① rubySize 按比例：正文字号 30、比例 0.5 → 注音 15，未越界不标 clamped。
    @Test
    fun `rubySize scales by ratio`() {
        val spec = RubySpec(baseCharSizePx = 30f, rubyScale = 0.5f, maxRubyLiftPx = 4f)
        assertEquals(15f, spec.rubySizePx, 1e-6f)
        assertFalse(spec.clamped)
    }

    // ② 比例越界钳制并标 clamped：>1 压回上界，≤0 落到可读下限。
    @Test
    fun `outOfRangeRatio clamped and flagged`() {
        val over = RubySpec(baseCharSizePx = 30f, rubyScale = 1.5f, maxRubyLiftPx = 4f)
        assertTrue(over.clamped)
        assertEquals(30f, over.rubySizePx, 1e-6f)

        val under = RubySpec(baseCharSizePx = 30f, rubyScale = -0.2f, maxRubyLiftPx = 4f)
        assertTrue(under.clamped)
        assertEquals(30f * RubySpec.MIN_SCALE_FLOOR, under.rubySizePx, 1e-6f)

        val zero = RubySpec(baseCharSizePx = 30f, rubyScale = 0f, maxRubyLiftPx = 4f)
        assertTrue(zero.clamped)
    }

    // ③ end ≤ start 判 invalid：倒挂与空区间都不落位，baseLength 记 0。
    @Test
    fun `endAtOrBeforeStart is invalid`() {
        val reversed = RubySpan(baseStart = 2, baseEnd = 1, rubyText = "ab")
        assertTrue(reversed.invalid)
        assertEquals(0, reversed.baseLength)

        val emptyRange = RubySpan(baseStart = 1, baseEnd = 1, rubyText = "x")
        assertTrue(emptyRange.invalid)
    }

    // ④ 空注音判 invalid：空串与纯空白都算空，不进拟合。
    @Test
    fun `blankRubyText is invalid`() {
        assertTrue(RubySpan(0, 1, "").invalid)
        assertTrue(RubySpan(0, 1, "   ").invalid)
        assertFalse(RubySpan(0, 1, "あ").invalid)
    }

    // ⑤ 注音宽于正文按比例压缩：自然 40、正文 20 → 压到 20，比 0.5，未触下限。
    @Test
    fun `widerThanBody compressed proportionally`() {
        val span = RubySpan(0, 1, "abcd")
        val fit = RubyFit.fit(span, listOf(bodyWidth), rubyChar)
        assertTrue(fit.compressed)
        assertFalse(fit.tight)
        assertEquals(bodyWidth, fit.placedWidthPx, 1e-6f)
        assertEquals(0.5f, fit.compressRatio, 1e-6f)
        assertEquals(0f, fit.leftOffsetPx, 1e-6f)
    }

    // ⑥ 压缩低于下限标 tight：正文 10、自然 40、下限 0.5 → 停在 0.5 比、宽 20。
    @Test
    fun `belowLowerBound flagged tight`() {
        val span = RubySpan(0, 1, "abcd")
        val fit = RubyFit.fit(span, listOf(10f), rubyChar, minRatio = 0.5f)
        assertTrue(fit.compressed)
        assertTrue(fit.tight)
        assertEquals(20f, fit.placedWidthPx, 1e-6f)
        assertEquals(0.5f, fit.compressRatio, 1e-6f)
    }

    // ⑦ 注音窄于正文居中：自然 10、正文 30 → 左偏移 10，两侧留白均分。
    @Test
    fun `narrowerThanBody centered with offset`() {
        val span = RubySpan(0, 1, "あ")
        val fit = RubyFit.fit(span, listOf(30f), rubyChar)
        assertFalse(fit.compressed)
        assertEquals(10f, fit.placedWidthPx, 1e-6f)
        assertEquals(10f, fit.leftOffsetPx, 1e-6f)
    }

    // ⑧ 两块重叠后者右移并标 shifted：前块右沿 40，后块标称左沿 20，顺延到 40。
    @Test
    fun `overlap shifts later block right`() {
        val widths = listOf(20f, 20f)
        val first = RubySpan(0, 2, "abcd")
        val second = RubySpan(1, 2, "abc")
        val placement = RubyPlace.place(listOf(first, second), widths, lineWidthPx = 200f, rubyCharSizePx = rubyChar)

        val a = placement.entries[0]
        val b = placement.entries[1]
        assertFalse(a.shifted)
        assertEquals(40f, a.rubyRightPx, 1e-6f)
        assertTrue(b.shifted)
        assertEquals(40f, b.rubyLeftPx, 1e-6f)
        assertEquals(60f, b.rubyRightPx, 1e-6f)
    }

    // ⑨ 超出行宽截断标 truncated：自然 50、正文 50、行宽 30 → 右沿扣到 30，宽记截断后宽。
    @Test
    fun `beyondLineWidth flagged truncated`() {
        val span = RubySpan(0, 1, "abcde")
        val placement = RubyPlace.place(listOf(span), listOf(50f), lineWidthPx = 30f, rubyCharSizePx = rubyChar)
        val entry = placement.entries[0]
        assertTrue(entry.truncated)
        assertEquals(30f, entry.rubyRightPx, 1e-6f)
        assertEquals(30f, entry.rubyWidthPx, 1e-6f)
    }

    // ⑩ 统计与输入一致：无效 1、钳制 1、过紧 1、顺延 2、截断 1，均值按有效块比算。
    @Test
    fun `stats match input`() {
        val widths = listOf(20f, 20f, 20f)
        val spans = listOf(
            RubySpan(0, 1, ""),
            RubySpan(0, 2, "abcd"),
            RubySpan(1, 2, "abcd"),
            RubySpan(2, 3, "abcde"),
        )
        val placement = RubyPlace.place(spans, widths, lineWidthPx = 80f, rubyCharSizePx = rubyChar)
        val spec = RubySpec(baseCharSizePx = 30f, rubyScale = 1.5f, maxRubyLiftPx = 4f)
        val stats = RubyStats.summarize(placement, spec)

        assertEquals(4, stats.spanCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.tightCount)
        assertEquals(2, stats.shiftedCount)
        assertEquals(1, stats.truncatedCount)
        assertEquals((1f + 0.5f + 0.5f) / 3f, stats.avgCompressRatio, 1e-4f)
    }

    // ⑪ 正常单块落位无任何标记：不无效、不顺延、不截断、不过紧、不压缩。
    @Test
    fun `normalSingleBlock carries no marks`() {
        val span = RubySpan(0, 1, "ab")
        val placement = RubyPlace.place(listOf(span), listOf(24f), lineWidthPx = 100f, rubyCharSizePx = rubyChar)
        val entry = placement.entries[0]
        assertFalse(entry.invalid)
        assertFalse(entry.shifted)
        assertFalse(entry.truncated)
        assertFalse(entry.tight)
        assertFalse(entry.fit.compressed)
        assertEquals(2f, entry.fit.leftOffsetPx, 1e-6f)

        val spec = RubySpec(baseCharSizePx = 30f, rubyScale = 0.5f, maxRubyLiftPx = 4f)
        val stats = RubyStats.summarize(placement, spec)
        assertEquals(0, stats.clampedCount)
        assertEquals(0, stats.tightCount)
        assertEquals(0, stats.shiftedCount)
        assertEquals(0, stats.truncatedCount)
    }

    // 附：空输入统计全零、均值记 1，不抛空指针。
    @Test
    fun `emptyInput yields zeroStats`() {
        val placement = RubyPlace.place(emptyList(), emptyList(), lineWidthPx = 100f, rubyCharSizePx = rubyChar)
        val spec = RubySpec(baseCharSizePx = 30f, rubyScale = 0.5f, maxRubyLiftPx = 4f)
        val stats = RubyStats.summarize(placement, spec)
        assertEquals(RubyStats.Empty, stats)
        assertEquals(1f, stats.avgCompressRatio, 1e-6f)
    }
}
