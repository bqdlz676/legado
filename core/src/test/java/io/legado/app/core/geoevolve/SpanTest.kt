package io.legado.app.core.geoevolve

import io.legado.app.core.geoevolve.span.EvolveMerger
import io.legado.app.core.geoevolve.span.EvolveOutcome
import io.legado.app.core.geoevolve.span.EvolveSpan
import io.legado.app.core.geoevolve.span.EvolveSpanBoard
import io.legado.app.core.geoevolve.span.EvolveTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 沿革区间（span）子包单测（纯 JVM，只用 org.junit）。
 * 覆盖：重叠归并、标签保序去重、开口末端保留、空表 / 倒置兜底、开口闭合、稳定排序。
 */
class SpanTest {

    @Test
    fun `样本表合并成功出五段`() {
        val outcome = EvolveSpanBoard.board(nowMs = 0L)
        assertTrue(outcome is EvolveOutcome.Merged)
        assertEquals(5, (outcome as EvolveOutcome.Merged).spans.size)
    }

    @Test
    fun `重叠段并入同一并集段`() {
        val outcome = EvolveSpanBoard.board(nowMs = 0L)
        val merged = (outcome as EvolveOutcome.Merged).spans
        val group = merged.first { it.labels.contains("建业") }
        assertEquals(listOf("成都", "建业"), group.labels)
        assertEquals(2, group.sourceCount)
        assertEquals(280, group.endYear)
    }

    @Test
    fun `相接段按起始年归并计数`() {
        val outcome = EvolveSpanBoard.board(nowMs = 0L)
        val merged = (outcome as EvolveOutcome.Merged).spans
        val group = merged.first { it.labels.contains("建康") }
        assertEquals(listOf("太原", "建康"), group.labels)
        assertEquals(2, group.sourceCount)
    }

    @Test
    fun `开口区间末端保留空值`() {
        val outcome = EvolveSpanBoard.board(nowMs = 0L)
        val merged = (outcome as EvolveOutcome.Merged).spans
        val open = merged.first { it.labels.contains("辽东") }
        assertNull(open.endYear)
    }

    @Test
    fun `单段未并入来源计数为一`() {
        val outcome = EvolveSpanBoard.board(nowMs = 0L)
        val merged = (outcome as EvolveOutcome.Merged).spans
        val alone = merged.first { it.labels == listOf("长安") }
        assertEquals(1, alone.sourceCount)
    }

    @Test
    fun `空表出空回执而非崩溃`() {
        val outcome = EvolveMerger.merge(emptyList())
        assertTrue(outcome is EvolveOutcome.Empty)
    }

    @Test
    fun `倒置区间判非法并留痕`() {
        val bad = listOf(EvolveSpan(placeName = "错位", startYear = 300, endYear = 100))
        val outcome = EvolveMerger.merge(bad)
        assertTrue(outcome is EvolveOutcome.Invalid)
        assertTrue((outcome as EvolveOutcome.Invalid).reason.isNotBlank())
    }

    @Test
    fun `开口区间按可考边界闭合`() {
        val open = listOf(EvolveSpan(placeName = "甲", startYear = 100, endYear = null))
        val closed = EvolveMerger.closeOpenEnds(open, closureYear = 150)
        assertEquals(150, closed.first().endYear)
    }

    @Test
    fun `已闭合段闭合时原样保留`() {
        val closed = listOf(EvolveSpan(placeName = "乙", startYear = 100, endYear = 120))
        val kept = EvolveMerger.closeOpenEnds(closed, closureYear = 150)
        assertEquals(120, kept.first().endYear)
    }

    @Test
    fun `边界年早于起始年不强行闭合`() {
        val open = listOf(EvolveSpan(placeName = "丙", startYear = 200, endYear = null))
        val kept = EvolveMerger.closeOpenEnds(open, closureYear = 150)
        assertNull(kept.first().endYear)
    }

    @Test
    fun `稳定排序首段起始年最早`() {
        val ordered = EvolveSpanBoard.ordered(nowMs = 0L)
        assertEquals(-311, ordered.first().startYear)
    }

    @Test
    fun `稳定排序开口段排最后`() {
        val ordered = EvolveSpanBoard.ordered(nowMs = 0L)
        assertNull(ordered.last().endYear)
        assertEquals("辽东", ordered.last().placeName)
    }

    @Test
    fun `排序同输入两次逐位一致`() {
        val a = EvolveSpanBoard.ordered(nowMs = 0L)
        val b = EvolveSpanBoard.ordered(nowMs = 0L)
        assertEquals(a, b)
    }

    @Test
    fun `样本表合并不回写表册`() {
        val before = EvolveTable.SAMPLE.size
        EvolveSpanBoard.board(nowMs = 0L)
        EvolveSpanBoard.ordered(nowMs = 0L)
        assertEquals(before, EvolveTable.SAMPLE.size)
    }
}
