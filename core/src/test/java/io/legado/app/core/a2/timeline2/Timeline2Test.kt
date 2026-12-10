package io.legado.app.core.a2.timeline2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 时间轴归并与网格吸附单测：锁定非交叠保留、交叠压后者、零长度、起止倒置归一、
 * 半开相接不压、半格边界吸附、超半格保留、非法网格、批量混排、统计对账与空集归零。
 * 纯 JVM，无 android / ui 依赖。
 */
class Timeline2Test {

    @Test
    fun `non-overlapping slots all retained`() {
        // 断言①：互不交叠的条目全部进入保留集，overlap 为 false。
        val plan = TimelineSlots.align(
            listOf(
                RawSlot(0.0, 2.0, SlotType.RANGE),
                RawSlot(3.0, 5.0, SlotType.RANGE),
            ),
        )
        assertEquals(2, plan.slots.size)
        assertTrue(plan.slots.all { it.retained && !it.overlap })
        assertEquals(0, plan.overlapCount)
    }

    @Test
    fun `overlapping later slot flagged and former kept`() {
        // 断言②：后到条目与已保留条目交叠，标 overlap 且 retained 为 false；前者保留。
        val plan = TimelineSlots.align(
            listOf(
                RawSlot(0.0, 2.0, SlotType.RANGE),
                RawSlot(1.0, 3.0, SlotType.RANGE),
                RawSlot(5.0, 6.0, SlotType.EVENT),
            ),
        )
        assertEquals(3, plan.slots.size)
        assertTrue(plan.slots[0].retained)
        assertTrue(plan.slots[1].overlap)
        assertFalse(plan.slots[1].retained)
        assertTrue(plan.slots[2].retained)
        assertEquals(1, plan.overlapCount)
    }

    @Test
    fun `zero length slot flagged zeroLen`() {
        // 断言③：起止相等的零长度条目标 zeroLen；点标记不参与时长累计。
        val plan = TimelineSlots.align(listOf(RawSlot(4.0, 4.0, SlotType.MARK)))
        assertTrue(plan.slots.first().zeroLen)
        assertEquals(1, plan.zeroLenCount)
    }

    @Test
    fun `reversed bounds normalized to lo and hi`() {
        // 断言④：起点大于终点时交换归一；归并后 start <= end。
        val plan = TimelineSlots.align(listOf(RawSlot(5.0, 2.0, SlotType.RANGE)))
        val slot = plan.slots.first()
        assertEquals(2.0, slot.start, 1e-9)
        assertEquals(5.0, slot.end, 1e-9)
    }

    @Test
    fun `touching ends do not overlap`() {
        // 断言⑤：半开区间口径下首尾相接不算交叠；两段都保留。
        val plan = TimelineSlots.align(
            listOf(
                RawSlot(0.0, 2.0, SlotType.RANGE),
                RawSlot(2.0, 4.0, SlotType.RANGE),
            ),
        )
        assertEquals(0, plan.overlapCount)
        assertTrue(plan.slots.all { it.retained })
    }

    @Test
    fun `lower half snaps to anchor`() {
        // 断言⑥：时刻在所在格下半格，吸附到下沿刻度。
        val outcome = SnapGrid.snap(3.0, grid = 10.0)
        val aligned = requireNotNull(outcome as? SnapOutcome.Aligned)
        assertEquals(0.0, aligned.snapped, 1e-9)
        assertEquals(3.0, aligned.offset, 1e-9)
    }

    @Test
    fun `upper half keeps original value`() {
        // 断言⑦：时刻在所在格上半格，超半格不吸，保留原值。
        val outcome = SnapGrid.snap(8.0, grid = 10.0)
        val kept = requireNotNull(outcome as? SnapOutcome.Kept)
        assertEquals(8.0, kept.original, 1e-9)
        assertEquals(8.0, kept.offset, 1e-9)
    }

    @Test
    fun `half grid tie aligns to anchor`() {
        // 断言⑧：偏移恰为半格按 <= 口径吸附；边界不保留，避免同一点两可。
        val outcome = SnapGrid.snap(5.0, grid = 10.0)
        assertTrue(outcome is SnapOutcome.Aligned)
        assertEquals(0.0, (outcome as SnapOutcome.Aligned).snapped, 1e-9)
    }

    @Test
    fun `zero grid is invalid`() {
        // 断言⑨：网格间距为 0 判 Invalid；无法定刻度。
        assertTrue(SnapGrid.snap(3.0, grid = 0.0) is SnapOutcome.Invalid)
    }

    @Test
    fun `negative grid is invalid`() {
        // 断言⑩：负网格同判 Invalid；堵住脏间距把吸附方向反转。
        assertTrue(SnapGrid.snap(3.0, grid = -4.0) is SnapOutcome.Invalid)
    }

    @Test
    fun `batch snap mixes aligned and kept`() {
        // 断言⑪：批量吸附逐条独立；下半格 Aligned、上半格 Kept 混排。
        val batch = SnapGrid.snapAll(listOf(3.0, 8.0, 12.0), grid = 10.0)
        assertFalse(batch.invalid)
        assertTrue(batch.results[0] is SnapOutcome.Aligned)
        assertTrue(batch.results[1] is SnapOutcome.Kept)
        assertTrue(batch.results[2] is SnapOutcome.Aligned)
    }

    @Test
    fun `batch invalid when grid illegal`() {
        // 断言⑫：网格非法时整批标 invalid，逐条同为 Invalid，不部分吸附。
        val batch = SnapGrid.snapAll(listOf(3.0, 8.0), grid = 0.0)
        assertTrue(batch.invalid)
        assertTrue(batch.results.all { it is SnapOutcome.Invalid })
    }

    @Test
    fun `recorder reconciles counts and span`() {
        // 断言⑬：归并计划的条目/交叠/零长度，吸附的保留/非法，与总跨度逐项对账。
        val recorder = TimelineStatsRecorder()
        val plan = TimelineSlots.align(
            listOf(
                RawSlot(0.0, 2.0, SlotType.RANGE),
                RawSlot(1.0, 3.0, SlotType.RANGE),
                RawSlot(5.0, 6.0, SlotType.EVENT),
            ),
        )
        recorder.addPlan(plan)
        SnapGrid.snapAll(listOf(3.0, 8.0, 12.0), grid = 10.0).results.forEach(recorder::addSnap)
        recorder.addInvalid()
        val stats = recorder.snapshot()
        assertEquals(3, stats.slotCount)
        assertEquals(1, stats.overlapCount)
        assertEquals(0, stats.zeroLenCount)
        assertEquals(1, stats.keptCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(6.0, stats.totalSpan, 1e-9)
    }

    @Test
    fun `empty stats snapshot is zero`() {
        // 断言⑭：空累加器快照全归零；空集跨度为 0，不取空序列极值。
        val stats = TimelineStatsRecorder().snapshot()
        assertEquals(TimelineStats.Empty, stats)
        assertEquals(0, stats.slotCount)
        assertEquals(0.0, stats.totalSpan, 1e-9)
    }
}
