package io.legado.app.core.host.flexweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序纯 JVM 单测：逐条对照派单判据，分解值与名次断言具体值——改坏权重即变红。
 */
class FlexweightHostTest {

    private fun host() = FlexweightHost()

    private fun rank(
        h: FlexweightHost,
        entries: List<WeightEntry>,
        topK: Int,
        scheme: WeightScheme = WeightScheme.BALANCED,
        nowMs: Long = 0L,
    ) {
        h.dispatch(WeightEvent.Rank(entries = entries, topK = topK, scheme = scheme, nowMs = nowMs))
    }

    private fun sample() = listOf(
        WeightEntry("A", 80.0, 20.0),
        WeightEntry("B", 60.0, 40.0),
        WeightEntry("C", 90.0, 60.0),
    )

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `balanced ranking orders by total`() {
        val h = host()
        rank(h, sample(), 3)
        assertTrue(h.state.resolved)
        assertEquals(listOf("A", "C", "B"), h.state.rows.map { it.id })
        assertEquals(1, h.state.rows[0].rank)
        assertEquals(2, h.state.rows[1].rank)
        assertEquals(3, h.state.rows[2].rank)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `decomposition splits even and wear parts`() {
        val h = host()
        rank(h, sample(), 3)
        val a = h.state.rows.first { it.id == "A" }
        assertEquals(40.0, a.evenPart, 1e-9)
        assertEquals(40.0, a.wearPart, 1e-9)
        assertEquals(80.0, a.total, 1e-9)
        val c = h.state.rows.first { it.id == "C" }
        assertEquals(45.0, c.evenPart, 1e-9)
        assertEquals(20.0, c.wearPart, 1e-9)
        assertEquals(65.0, c.total, 1e-9)
    }

    @Test
    fun `topK slice keeps leading rows`() {
        val h = host()
        rank(h, sample(), 2)
        assertEquals(2, h.state.effectiveK)
        assertEquals(listOf("A", "C"), h.state.topRows.map { it.id })
        assertEquals(3, h.state.rows.size)
    }

    @Test
    fun `thrift scheme reorders toward low wear`() {
        val h = host()
        rank(h, sample(), 3, WeightScheme.THRIFT)
        assertEquals(listOf("A", "B", "C"), h.state.rows.map { it.id })
        assertEquals(0.3, h.state.evenWeight, 1e-9)
        assertEquals(0.7, h.state.wearWeight, 1e-9)
        val b = h.state.rows.first { it.id == "B" }
        assertEquals(18.0, b.evenPart, 1e-9)
        assertEquals(42.0, b.wearPart, 1e-9)
    }

    @Test
    fun `average total spans full list`() {
        val h = host()
        rank(h, sample(), 3)
        assertEquals((80.0 + 60.0 + 65.0) / 3.0, h.state.averageTotal, 1e-9)
    }

    @Test
    fun `empty list reports empty`() {
        val h = host()
        rank(h, emptyList(), 3)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.EMPTY_LIST, h.state.reason)
        assertEquals(WeightMark.EMPTY_LIST, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.state.reasonCode)
        assertEquals(0, h.state.effectiveK)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `invalid top k fails`() {
        val h = host()
        rank(h, sample(), 0)
        assertEquals(WeightMark.INVALID_K, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(3, h.state.reasonCode)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `nan entry fails deterministically`() {
        val h = host()
        rank(h, listOf(WeightEntry("X", Double.NaN, 20.0)), 1)
        assertEquals(WeightMark.INVALID_ITEM, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(4, h.state.reasonCode)
    }

    @Test
    fun `out of range wear fails`() {
        val h = host()
        rank(h, listOf(WeightEntry("X", 80.0, 120.0)), 1)
        assertEquals(WeightReason.INVALID_ITEM, h.state.reason)
        assertEquals(WeightStage.Failed, h.stage)
    }

    @Test
    fun `top k beyond size clamps and degrades`() {
        val h = host()
        rank(h, sample(), 5)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.DEGRADED_CLAMP, h.state.reason)
        assertEquals(WeightMark.DEGRADED_CLAMP, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
        assertEquals(3, h.state.effectiveK)
        assertEquals(3, h.state.topRows.size)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tie breaks by id ascending`() {
        val h = host()
        val tied = listOf(
            WeightEntry("E", 70.0, 30.0),
            WeightEntry("D", 70.0, 30.0),
        )
        rank(h, tied, 2)
        assertEquals(listOf("D", "E"), h.state.rows.map { it.id })
    }

    @Test
    fun `repeat rank is idempotent`() {
        val h = host()
        rank(h, sample(), 3)
        val first = h.state.rows.map { it.id }
        rank(h, sample(), 3)
        assertEquals(first, h.state.rows.map { it.id })
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        rank(h, sample(), 3)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `scheme counters accumulate`() {
        val h = host()
        rank(h, sample(), 3, WeightScheme.BALANCED)
        rank(h, sample(), 3, WeightScheme.THRIFT)
        assertEquals(1, h.stats.balancedCount)
        assertEquals(1, h.stats.thriftCount)
        assertEquals(6, h.stats.rankedItemCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        rank(h, sample(), 3)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(3, snap["rankedItemCount"])
    }

    @Test
    fun `综合批次各计数与快照九键`() {
        val h = host()
        rank(h, sample(), 3, WeightScheme.BALANCED)
        rank(h, emptyList(), 3)
        rank(h, sample(), 5)
        rank(h, sample(), 0)
        rank(h, listOf(WeightEntry("X", Double.NaN, 20.0)), 1)
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.degradedCount)
        assertEquals(2, s.failedCount)
        // balancedCount 按方案累计：#1 与 #3 均走 BALANCED，共 2 次
        assertEquals(2, s.balancedCount)
        assertEquals(0, s.thriftCount)
        assertEquals(6, s.rankedItemCount)
        assertEquals(1, s.clampedCount)
        val snap = s.snapshot()
        assertEquals(9, snap.size)
        assertTrue(snap.containsKey("balancedCount"))
        assertTrue(snap.containsKey("rankedItemCount"))
    }

    @Test
    fun `均匀度越界判废失败榜单留空边界满分条目`() {
        val h = host()
        rank(h, listOf(WeightEntry("X", 120.0, 20.0)), 1)
        assertEquals(WeightReason.INVALID_ITEM, h.state.reason)
        assertTrue(h.state.rows.isEmpty())
        assertTrue(h.state.topRows.isEmpty())

        val edge = host()
        rank(edge, listOf(WeightEntry("Z", 100.0, 0.0)), 1)
        val z = edge.state.rows.first()
        assertEquals(50.0, z.evenPart, 1e-9)
        assertEquals(50.0, z.wearPart, 1e-9)
        assertEquals(100.0, z.total, 1e-9)
    }
}
