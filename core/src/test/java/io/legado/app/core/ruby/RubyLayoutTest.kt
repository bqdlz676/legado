package io.legado.app.core.ruby

import io.legado.app.core.ruby.layout.RubyGlyph
import io.legado.app.core.ruby.layout.RubyLayout
import io.legado.app.core.ruby.layout.RubyLayout.RubyLayoutResult
import io.legado.app.core.ruby.layout.RubyMark
import io.legado.app.core.ruby.layout.RubyWidths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RubyLayout] 注音叠排单测（纯 JVM，只用 org.junit；浮点断言带容差）。
 *
 * 断言回源生产件口径：槽宽取双宽最大值、偏移累加不重叠、比例内原形叠排、超宽压缩系数
 * 区间、压不动按音节换行、行宽折行、几何非法闸、留痕计数、确定性；每条标注红点规则。
 */
class RubyLayoutTest {

    private fun g(char: Char, gw: Float, ruby: String, rw: Float, syl: Int) =
        RubyGlyph(char, gw, ruby, rw, syl)

    @Test
    fun `slotWidthTakesMaxOfGlyphAndRuby`() {
        // 红点：槽宽取小者，邻槽注音被侵占。
        assertEquals(14f, RubyWidths.slotWidth(g('长', 10f, "cháng", 14f, 1)), 1e-6f)
        assertEquals(12f, RubyWidths.slotWidth(g('短', 12f, "duǎn", 8f, 1)), 1e-6f)
    }

    @Test
    fun `offsetsAccumulateWithoutOverlap`() {
        // 红点：后槽偏移未按前槽宽累加，行内重叠。
        val glyphs = listOf(
            g('山', 10f, "shān", 10f, 1),
            g('水', 10f, "shuǐ", 10f, 1),
        )
        val laid = RubyLayout.layout(glyphs, 100f, 1000L) as RubyLayoutResult.Laid
        val slots = laid.arrange.lines.first().slots
        assertEquals(0f, slots[0].offsetX, 1e-6f)
        assertEquals(slots[0].offsetX + slots[0].slotWidth, slots[1].offsetX, 1e-6f)
    }

    @Test
    fun `rubyWithinRatioStaysPlain`() {
        // 红点：略宽于字身的注音被误压 / 误换行。
        val laid = RubyLayout.layout(listOf(g('长', 10f, "cháng", 14f, 1)), 100f, 1000L)
            as RubyLayoutResult.Laid
        val slot = laid.arrange.lines.first().slots.first()
        assertEquals(RubyMark.PLAIN, slot.mark)
    }

    @Test
    fun `overflowTriggersCompressedFactorInRange`() {
        // 红点：超宽未压缩，或系数压出可读下限。
        val laid = RubyLayout.layout(listOf(g('行', 10f, "háng", 20f, 1)), 100f, 1000L)
            as RubyLayoutResult.Laid
        val slot = laid.arrange.lines.first().slots.first()
        assertEquals(RubyMark.COMPRESSED, slot.mark)
        assertTrue(slot.slotWidth in 10f..15f + 1e-6f)
        assertEquals(1, laid.arrange.compressedCount)
    }

    @Test
    fun `compressionBelowFloorTriggersWrapped`() {
        // 红点：压不下去仍硬压，而非按音节两段换行。
        val laid = RubyLayout.layout(listOf(g('长', 10f, "zhǎng shàng", 40f, 2)), 100f, 1000L)
            as RubyLayoutResult.Laid
        val slot = laid.arrange.lines.first().slots.first()
        assertEquals(RubyMark.WRAPPED, slot.mark)
        assertEquals(10f, slot.slotWidth, 1e-6f)
        assertEquals(1, laid.arrange.wrappedCount)
    }

    @Test
    fun `wrappedRubySplitBySyllable`() {
        // 红点：换行切点落在音节中间，或多音节未前后分半。
        val (top, bottom) = RubyWidths.splitRuby(g('长', 10f, "zhǎng shàng", 40f, 2))
        assertEquals("zhǎng", top)
        assertEquals("shàng", bottom)
    }

    @Test
    fun `lineWrapWhenSlotExceedsLineWidth`() {
        // 红点：行内容不下仍挤入同行，重叠越界。
        val glyphs = listOf(
            g('天', 12f, "tiān", 6f, 1),
            g('地', 12f, "dì", 6f, 1),
        )
        val laid = RubyLayout.layout(glyphs, 20f, 1000L) as RubyLayoutResult.Laid
        assertEquals(2, laid.arrange.lines.size)
    }

    @Test
    fun `nonPositiveLineWidthIsInsufficientData`() {
        // 红点：非正行宽被按 0 宽静默兜底。
        val result = RubyLayout.layout(listOf(g('天', 10f, "tiān", 6f, 1)), 0f, 1000L)
        assertTrue(result is RubyLayoutResult.InsufficientData)
    }

    @Test
    fun `emptyGlyphsAreInsufficientData`() {
        // 红点：空序列产空行占位而非数据不足留痕。
        val result = RubyLayout.layout(emptyList(), 100f, 1000L)
        assertTrue(result is RubyLayoutResult.InsufficientData)
    }

    @Test
    fun `overflowCountIsTraced`() {
        // 红点：超宽计数漏记，压缩 / 换行留痕对不上账。
        val glyphs = listOf(
            g('一', 10f, "yī", 10f, 1),
            g('二', 10f, "èr", 40f, 1),
        )
        val laid = RubyLayout.layout(glyphs, 100f, 1000L) as RubyLayoutResult.Laid
        assertEquals(1, laid.arrange.overflowCount)
    }

    @Test
    fun `compressedRubyFitsWithinRatioCeiling`() {
        // 红点：压缩后注音仍超比例上限，槽宽越界。
        val laid = RubyLayout.layout(listOf(g('行', 10f, "háng", 20f, 1)), 100f, 1000L)
            as RubyLayoutResult.Laid
        val slot = laid.arrange.lines.first().slots.first()
        assertTrue(slot.slotWidth <= 10f * RubyWidths.MAX_RUBY_RATIO + 1e-6f)
    }

    @Test
    fun `deterministicTwoRunsIdentical`() {
        // 红点：同输入两次排布槽序 / 偏移 / 状态不一致。
        val glyphs = listOf(
            g('风', 10f, "fēng", 18f, 1),
            g('雅', 10f, "yǎ", 10f, 1),
        )
        val first = RubyLayout.layout(glyphs, 100f, 2000L) as RubyLayoutResult.Laid
        val second = RubyLayout.layout(glyphs, 100f, 2000L) as RubyLayoutResult.Laid
        assertEquals(first.arrange.lines.size, second.arrange.lines.size)
        assertEquals(first.arrange.compressedCount, second.arrange.compressedCount)
        assertEquals(
            first.arrange.lines.first().slots.map { it.offsetX },
            second.arrange.lines.first().slots.map { it.offsetX },
        )
    }

    @Test
    fun `singleSyllableWrapKeepsWholeText`() {
        // 红点：单音节被折成空下段或截断。
        val (top, bottom) = RubyWidths.splitRuby(g('山', 10f, "shān", 10f, 1))
        assertEquals("shān", top)
        assertEquals("", bottom)
    }

    @Test
    fun `negativeRubyWidthIsInsufficientData`() {
        // 红点：负注音宽进入宽度折算。
        val result = RubyLayout.layout(listOf(g('山', 10f, "shān", -1f, 1)), 100f, 1000L)
        assertTrue(result is RubyLayoutResult.InsufficientData)
    }

    @Test
    fun `arrangeResultCarriesInjectedTimestamp`() {
        // 红点：回执时间戳被系统钟覆盖，或未回传注入值。
        val laid = RubyLayout.layout(listOf(g('山', 10f, "shān", 10f, 1)), 100f, 777L)
            as RubyLayoutResult.Laid
        assertEquals(777L, laid.arrange.recordedAtMs)
    }
}
