package io.legado.app.core.timelinedeepen

import io.legado.app.core.timelinedeepen.split.DynastyRange
import io.legado.app.core.timelinedeepen.split.SplitEngine
import io.legado.app.core.timelinedeepen.split.SplitEvent
import io.legado.app.core.timelinedeepen.split.SplitPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * timelinedeepen/split 单测（纯 JVM，只用 org.junit）。
 * 覆盖：空表、坏 id、朝代倒置 / 重叠冲突、单年不出片、跨年切片、年数守恒、
 * 按年份数值归属朝代、未系朝代留痕、倒置归一、时间戳回传。
 */
class SplitTest {

    private fun ev(id: String, startYear: Int, endYear: Int): SplitEvent =
        SplitEvent(id = id, startYear = startYear, endYear = endYear)

    private fun dynasty(name: String, startYear: Int, endYear: Int): DynastyRange =
        DynastyRange(name = name, startYear = startYear, endYear = endYear)

    @Test
    fun `空表出空回执而非崩溃`() {
        val plan = SplitEngine.split(emptyList(), emptyList(), nowMs = 7)
        assertTrue(plan is SplitEngine.SplitPlan.Empty)
    }

    @Test
    fun `空id与重复id判非法并留痕`() {
        val plan = SplitEngine.split(
            listOf(ev("  ", 722, 722), ev("a", 722, 723), ev("a", 730, 731)),
            emptyList(),
            nowMs = 7,
        )
        assertTrue(plan is SplitEngine.SplitPlan.Invalid)
        val invalid = plan as SplitEngine.SplitPlan.Invalid
        assertEquals(2, invalid.badIds.size)
        assertTrue(invalid.badIds.contains("a"))
    }

    @Test
    fun `朝代自身倒置判冲突`() {
        val plan = SplitEngine.split(
            listOf(ev("a", 722, 722)),
            listOf(dynasty("秦", 226, 221)),
            nowMs = 7,
        )
        assertTrue(plan is SplitEngine.SplitPlan.Conflict)
        val conflict = plan as SplitEngine.SplitPlan.Conflict
        assertEquals(1, conflict.conflicts.size)
    }

    @Test
    fun `两朝年份重叠判冲突并列名`() {
        val plan = SplitEngine.split(
            listOf(ev("a", 722, 722)),
            listOf(dynasty("春秋", 722, 770), dynasty("战国", 760, 800)),
            nowMs = 7,
        )
        val conflict = plan as SplitEngine.SplitPlan.Conflict
        assertEquals(2, conflict.conflicts.first().names.size)
        assertEquals(760, conflict.conflicts.first().overlapStartYear)
        assertEquals(770, conflict.conflicts.first().overlapEndYear)
    }

    @Test
    fun `单年事件出一片且序号为零`() {
        val plan = SplitEngine.split(listOf(ev("a", 722, 722)), emptyList(), nowMs = 7)
        val success = plan as SplitEngine.SplitPlan.Success
        assertEquals(1, success.parts.size)
        assertEquals(722, success.parts.first().year)
        assertEquals(0, success.parts.first().partIndex)
    }

    @Test
    fun `跨年事件按年份逐年切片`() {
        val plan = SplitEngine.split(listOf(ev("a", 722, 725)), emptyList(), nowMs = 7)
        val success = plan as SplitEngine.SplitPlan.Success
        assertEquals(4, success.parts.size)
        assertEquals(listOf(722, 723, 724, 725), success.parts.map { it.year })
        assertEquals(listOf(0, 1, 2, 3), success.parts.map { it.partIndex })
    }

    @Test
    fun `切片年数合计守恒等于入参年数`() {
        val plan = SplitEngine.split(
            listOf(ev("a", 722, 725), ev("b", 730, 730)),
            emptyList(),
            nowMs = 7,
        )
        val success = plan as SplitEngine.SplitPlan.Success
        assertEquals(5, success.parts.size)
        assertEquals(5, success.totalYearCount)
        assertEquals(2, success.eventsProcessed)
    }

    @Test
    fun `朝代归属按年份数值判定`() {
        val plan = SplitEngine.split(
            listOf(ev("a", 769, 772)),
            listOf(dynasty("春秋", 722, 770), dynasty("战国", 771, 800)),
            nowMs = 7,
        )
        val success = plan as SplitEngine.SplitPlan.Success
        val byYear = success.parts.associate { it.year to it.dynastyName }
        assertEquals("春秋", byYear[769])
        assertEquals("春秋", byYear[770])
        assertEquals("战国", byYear[771])
        assertEquals("战国", byYear[772])
    }

    @Test
    fun `未覆盖年份记未系朝代不捏造归属`() {
        val plan = SplitEngine.split(listOf(ev("a", 722, 723)), emptyList(), nowMs = 7)
        val success = plan as SplitEngine.SplitPlan.Success
        assertEquals(2, success.unmatchedCount)
        assertTrue(success.parts.all { it.dynastyName == SplitPart.UNMATCHED })
    }

    @Test
    fun `倒置年份区间归一后逐年切开`() {
        val plan = SplitEngine.split(listOf(ev("a", 725, 722)), emptyList(), nowMs = 7)
        val success = plan as SplitEngine.SplitPlan.Success
        assertEquals(4, success.parts.size)
        assertEquals(listOf(722, 723, 724, 725), success.parts.map { it.year })
    }

    @Test
    fun `回执时间戳原样回传`() {
        val plan = SplitEngine.split(listOf(ev("a", 722, 722)), emptyList(), nowMs = 4242)
        assertEquals(4242L, (plan as SplitEngine.SplitPlan.Success).recordedAtMs)
    }
}
