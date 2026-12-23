package io.legado.app.core.ruby

import io.legado.app.core.ruby.narrow.NarrowDowngrade
import io.legado.app.core.ruby.narrow.NarrowFallback
import io.legado.app.core.ruby.narrow.NarrowGlyph
import io.legado.app.core.ruby.narrow.NarrowMeasure
import io.legado.app.core.ruby.narrow.NarrowFallback.NarrowResult
import io.legado.app.core.ruby.narrow.NarrowSpec
import io.legado.app.core.ruby.narrow.RubyMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [NarrowFallback] 窄行回退单测（纯 JVM，只用 org.junit；浮点断言带容差）。
 *
 * 断言回源生产件口径：宽行留字上注音、窄行降行末夹批、降级留痕（字数 / 缺口 / 成因）、
 * 夹批串含注音与原字且永不留白、边距余量口径、夹批宽累加、几何非法闸、确定性。
 */
class NarrowFallbackTest {

    private fun n(char: Char, gw: Float, ruby: String, rw: Float) =
        NarrowGlyph(char, gw, ruby, rw)

    private fun spec(lineWidth: Float, reserve: Float = 0.1f) =
        NarrowSpec(lineWidth, reserve, 1000L)

    private fun pair() = listOf(
        n('长', 10f, "cháng", 6f),
        n('短', 10f, "duǎn", 6f),
    )

    @Test
    fun `wideLineStaysAbove`() {
        // 红点：宽行被误降级为夹批，或档位回执错标。
        val result = NarrowFallback.plan(pair(), spec(30f))
        assertTrue(result is NarrowResult.Above)
        assertEquals(RubyMode.RUBY_ABOVE, (result as NarrowResult.Above).decision.mode)
    }

    @Test
    fun `narrowLineDowngradesToNote`() {
        // 红点：窄行硬挤字上注音，未降夹批。
        val result = NarrowFallback.plan(pair(), spec(15f))
        assertTrue(result is NarrowResult.Note)
        assertEquals(RubyMode.INLINE_NOTE, (result as NarrowResult.Note).decision.mode)
    }

    @Test
    fun `downgradeTraceCarriesCountAndGap`() {
        // 红点：降级留痕漏记被降级字数或缺口宽。
        val note = NarrowFallback.plan(pair(), spec(15f)) as NarrowResult.Note
        assertTrue(note.decision.downgraded)
        assertEquals(2, note.decision.downgradedCount)
        assertEquals(5f, note.decision.gapWidth, 1e-6f)
    }

    @Test
    fun `gapWidthIsRequiredMinusLineWidth`() {
        // 红点：缺口宽算成需求宽本身或记负缺口。
        val required = NarrowMeasure.requiredAboveWidth(pair())
        assertEquals(20f, required, 1e-6f)
        assertEquals(5f, NarrowMeasure.gapWidth(spec(15f), required), 1e-6f)
    }

    @Test
    fun `noteTextContainsRubyReadings`() {
        // 红点：夹批串丢注音，或注音未随降级保留。
        val note = NarrowFallback.plan(pair(), spec(15f)) as NarrowResult.Note
        assertTrue(note.decision.noteText.contains("cháng"))
        assertTrue(note.decision.noteText.contains("duǎn"))
    }

    @Test
    fun `noteTextContainsOriginalChars`() {
        // 红点：夹批串只剩注音回查不到原字。
        val note = NarrowFallback.plan(pair(), spec(15f)) as NarrowResult.Note
        assertTrue(note.decision.noteText.contains("长"))
        assertTrue(note.decision.noteText.contains("短"))
    }

    @Test
    fun `noteTextNeverBlankOnDowngrade`() {
        // 红点：降级态夹批串为空，产生留白。
        val note = NarrowFallback.plan(pair(), spec(15f)) as NarrowResult.Note
        assertTrue(note.decision.noteText.isNotBlank())
        assertTrue(note.decision.reason.isNotBlank())
    }

    @Test
    fun `nonPositiveLineWidthIsInsufficientData`() {
        // 红点：非正行宽被按 0 宽静默兜底。
        val result = NarrowFallback.plan(pair(), spec(0f))
        assertTrue(result is NarrowResult.InsufficientData)
    }

    @Test
    fun `emptyGlyphsAreInsufficientData`() {
        // 红点：空序列产空夹批占位而非数据不足留痕。
        val result = NarrowFallback.plan(emptyList(), spec(30f))
        assertTrue(result is NarrowResult.InsufficientData)
    }

    @Test
    fun `reserveRatioMarginForcesDowngrade`() {
        // 红点：安全边距余量未计入，需求宽略超行宽时误留字上档。
        val result = NarrowFallback.plan(pair(), spec(22f))
        assertTrue(result is NarrowResult.Note)
    }

    @Test
    fun `noteWidthSumsRubyWidths`() {
        // 红点：夹批需求宽误按字身宽累加。
        assertEquals(12f, NarrowMeasure.noteWidth(pair()), 1e-6f)
    }

    @Test
    fun `deterministicTwoRunsIdentical`() {
        // 红点：同输入两次决策档位 / 夹批串 / 缺口不一致。
        val first = NarrowFallback.plan(pair(), spec(15f))
        val second = NarrowFallback.plan(pair(), spec(15f))
        assertEquals(first::class, second::class)
        val f = (first as NarrowResult.Note).decision
        val s = (second as NarrowResult.Note).decision
        assertEquals(f.noteText, s.noteText)
        assertEquals(f.gapWidth, s.gapWidth, 1e-6f)
    }

    @Test
    fun `aboveModeNoteTextBlankAndNotDowngraded`() {
        // 红点：字上档残留夹批串，或误标降级。
        val above = NarrowFallback.plan(pair(), spec(30f)) as NarrowResult.Above
        assertEquals("", above.decision.noteText)
        assertFalse(above.decision.downgraded)
        assertEquals(0, above.decision.downgradedCount)
    }

    @Test
    fun `decisionCarriesInjectedTimestamp`() {
        // 红点：回执时间戳被系统钟覆盖，或未回传规格注入值。
        val above = NarrowFallback.plan(pair(), spec(30f)) as NarrowResult.Above
        val note = NarrowFallback.plan(pair(), spec(15f)) as NarrowResult.Note
        assertEquals(1000L, above.decision.recordedAtMs)
        assertEquals(1000L, note.decision.recordedAtMs)
    }

    @Test
    fun `negativeRubyWidthIsInsufficientData`() {
        // 红点：负注音宽进入度量。
        val bad = listOf(n('山', 10f, "shān", -1f))
        assertTrue(NarrowFallback.plan(bad, spec(30f)) is NarrowResult.InsufficientData)
    }

    @Test
    fun `glyphWithoutRubyFallsBackToOriginalChar`() {
        // 红点：无注音字在夹批串中丢失，或落空括号。
        val glyphs = listOf(n('的', 10f, "", 0f))
        val note = NarrowDowngrade.buildNote(glyphs)
        assertEquals("的", note)
        assertFalse(note.contains("("))
    }
}
