package io.legado.app.core.host.srcbudget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** srcbudget 书源预算纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class SrcbudgetHostTest {

    @Test
    fun `light rule lands ready with score formula`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(3, 2)), 1000L))
        assertEquals(SrcbudgetStage.Ready, h.stage)
        assertEquals(7, h.state.entries.first().score)
        assertEquals(7, h.state.totalScore)
    }

    @Test
    fun `score weights fields one and selectors two`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(5, 3)), 1000L))
        assertEquals(11, h.state.entries.first().score)
        assertEquals(5 + 3 * 2, h.state.entries.first().score)
    }

    @Test
    fun `selector over limit records selectors exceeded`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(4, 13)), 1000L))
        assertEquals(listOf("selectors"), h.state.entries.first().exceeded)
        assertEquals(SrcbudgetStage.Degraded, h.stage)
        assertEquals(1, h.stats.overCount)
    }

    @Test
    fun `field over limit records fields exceeded`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(9, 2)), 1000L))
        assertEquals(listOf("fields"), h.state.entries.first().exceeded)
        assertEquals(SrcbudgetStage.Degraded, h.stage)
    }

    @Test
    fun `negative field count fails`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(-1, 2)), 1000L))
        assertEquals(SrcbudgetStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative selector count fails`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(3, -2)), 1000L))
        assertEquals(SrcbudgetStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `empty rule list lands empty`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(emptyList(), 1000L))
        assertEquals(SrcbudgetStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.totalScore)
    }

    @Test
    fun `total over budget degrades though each entry under`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(8, 6), BudgetRule(8, 6)), 1000L))
        assertEquals(SrcbudgetStage.Degraded, h.stage)
        assertTrue(h.state.entries.all { it.exceeded.isEmpty() })
        assertEquals(40, h.state.totalScore)
    }

    @Test
    fun `reset returns to empty`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(3, 2)), 1000L))
        h.dispatch(SrcbudgetEvent.Reset)
        assertEquals(SrcbudgetStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `entry index preserved in order`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(1, 1), BudgetRule(2, 2), BudgetRule(3, 3)), 1000L))
        assertEquals(0, h.state.entries[0].index)
        assertEquals(1, h.state.entries[1].index)
        assertEquals(2, h.state.entries[2].index)
    }

    @Test
    fun `mixed one over one ready keeps degraded`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(2, 2), BudgetRule(10, 2)), 1000L))
        assertEquals(SrcbudgetStage.Degraded, h.stage)
        assertEquals(1, h.stats.overCount)
        assertEquals(SrcbudgetMark.OVER, h.lastMark)
    }

    @Test
    fun `zero count rule scores zero and ready`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(0, 0)), 1000L))
        assertEquals(SrcbudgetStage.Ready, h.stage)
        assertEquals(0, h.state.entries.first().score)
        assertTrue(h.state.entries.first().exceeded.isEmpty())
    }

    @Test
    fun `stats snapshot carries counters and empty baseline zeros`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(4, 13)), 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["overCount"])
        assertEquals(1, snap["successCount"])
        assertTrue(SrcbudgetStats.Empty.snapshot().values.all { it == 0 })
    }

    // 主路径：字段数 8 为单项阈值等号合法，不记 fields 超出。
    @Test
    fun `field count at eight equal not exceeded`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(8, 0)), 1000L))
        val entry = h.state.entries.first()
        assertEquals(8, entry.score)
        assertTrue(entry.exceeded.isEmpty())
        assertEquals(0, h.stats.overCount)
    }

    // 边界：选择器数 12 为单项阈值等号合法，不记 selectors 超出。
    @Test
    fun `selector count at twelve equal not exceeded`() {
        val h = SrcbudgetHost()
        h.dispatch(SrcbudgetEvent.Assess(listOf(BudgetRule(0, 12)), 1000L))
        val entry = h.state.entries.first()
        assertEquals(24, entry.score)
        assertTrue(entry.exceeded.isEmpty())
        assertEquals(0, h.stats.overCount)
    }
}
