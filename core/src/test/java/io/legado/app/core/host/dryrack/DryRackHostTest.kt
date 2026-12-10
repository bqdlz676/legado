package io.legado.app.core.host.dryrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序纯 JVM 单测：逐条对照派单判据，得分、贡献分解与 TopK 均断言具体值。
 */
class DryRackHostTest {

    private fun host() = DryRackHost()

    private fun rank(
        h: DryRackHost,
        records: List<BatchRecord>,
        k: Int = 3,
        scheme: RankScheme = RankScheme.BALANCED,
    ) {
        h.dispatch(RankEvent.Rank(records = records, k = k, scheme = scheme, nowMs = 0L))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(RankReason.EMPTY, h.state.reason)
        assertEquals(0, h.stats.eventTotal)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `normal two batches rank higher yield and lower sugar first`() {
        val h = host()
        rank(
            h,
            listOf(
                BatchRecord("A", yieldRate = 0.80, sugarCost = 150.0),
                BatchRecord("B", yieldRate = 0.50, sugarCost = 200.0),
            ),
        )
        assertTrue(h.state.resolved)
        assertEquals(RankReason.RANKED, h.state.reason)
        assertEquals(2, h.state.rankedCount)
        assertEquals("A", h.state.entries[0].batchId)
        assertEquals(1, h.state.entries[0].rank)
        assertEquals("B", h.state.entries[1].batchId)
        assertEquals(2, h.state.entries[1].rank)
        assertEquals("A", h.state.bestBatchId)
        assertEquals("B", h.state.worstBatchId)
        assertEquals("均衡方案", h.state.schemeLabel)
        assertEquals(0.5, h.state.avgScore, 1e-9)
    }

    @Test
    fun `balanced scheme contribution decomposition`() {
        val h = host()
        rank(
            h,
            listOf(
                BatchRecord("A", yieldRate = 0.80, sugarCost = 150.0),
                BatchRecord("B", yieldRate = 0.50, sugarCost = 200.0),
            ),
        )
        val a = h.state.entries[0]
        // A 归一化成双优：成品段 0.5，耗糖段 0.5，总分 1.0。
        assertEquals(0.5, a.yieldContrib, 1e-9)
        assertEquals(0.5, a.sugarContrib, 1e-9)
        assertEquals(1.0, a.score, 1e-9)
        assertEquals(0.5, a.yieldShare, 1e-9)
        assertEquals(0.5, a.sugarShare, 1e-9)
        val b = h.state.entries[1]
        assertEquals(0.0, b.score, 1e-9)
        assertEquals(0.0, b.yieldShare, 1e-9)
        assertEquals(0.0, b.sugarShare, 1e-9)
    }

    @Test
    fun `yield first scheme weights contribution`() {
        val h = host()
        rank(
            h,
            listOf(
                BatchRecord("A", yieldRate = 0.80, sugarCost = 150.0),
                BatchRecord("B", yieldRate = 0.50, sugarCost = 200.0),
            ),
            scheme = RankScheme.YIELD_FIRST,
        )
        val a = h.state.entries[0]
        // 出成优先：成品段 0.7，耗糖段 0.3。
        assertEquals(0.7, a.yieldContrib, 1e-9)
        assertEquals(0.3, a.sugarContrib, 1e-9)
        assertEquals(0.7, a.yieldShare, 1e-9)
        assertEquals(0.3, a.sugarShare, 1e-9)
        assertEquals("出成优先", h.state.schemeLabel)
    }

    @Test
    fun `top k truncates to requested size`() {
        val h = host()
        rank(
            h,
            listOf(
                BatchRecord("A", 0.80, 150.0),
                BatchRecord("B", 0.70, 180.0),
                BatchRecord("C", 0.50, 200.0),
            ),
            k = 2,
        )
        assertEquals(2, h.state.topK.size)
        assertEquals(3, h.state.entries.size)
        assertEquals("A", h.state.topK[0].batchId)
        assertEquals("B", h.state.topK[1].batchId)
    }

    @Test
    fun `k larger than list returns all entries`() {
        val h = host()
        rank(h, listOf(BatchRecord("A", 0.80, 150.0)), k = 10)
        assertEquals(1, h.state.topK.size)
    }

    @Test
    fun `non positive k yields empty top k but keeps entries`() {
        val h = host()
        rank(h, listOf(BatchRecord("A", 0.80, 150.0), BatchRecord("B", 0.50, 200.0)), k = 0)
        assertTrue(h.state.topK.isEmpty())
        assertEquals(2, h.state.entries.size)
    }

    @Test
    fun `empty record list returns empty resolution`() {
        val h = host()
        rank(h, emptyList())
        assertFalse(h.state.resolved)
        assertEquals(RankReason.EMPTY, h.state.reason)
        assertEquals(RankMark.EMPTY, h.lastMark)
        assertEquals(0, h.state.rankedCount)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `all invalid records return invalid resolution`() {
        val h = host()
        rank(
            h,
            listOf(
                BatchRecord("", 0.80, 150.0),
                BatchRecord("B", 1.20, 180.0),
            ),
        )
        assertFalse(h.state.resolved)
        assertEquals(RankReason.INVALID, h.state.reason)
        assertEquals(RankMark.INVALID, h.lastMark)
        assertEquals(2, h.stats.invalidBatchCount)
    }

    @Test
    fun `invalid record excluded and counted separately`() {
        val h = host()
        rank(
            h,
            listOf(
                BatchRecord("A", 0.80, 150.0),
                BatchRecord("B", Double.NaN, 180.0),
                BatchRecord("C", 0.60, -5.0),
            ),
        )
        assertEquals(1, h.state.rankedCount)
        assertEquals(2, h.stats.invalidBatchCount)
        assertEquals("A", h.state.entries[0].batchId)
    }

    @Test
    fun `all equal values use neutral norm without divide by zero`() {
        val h = host()
        rank(
            h,
            listOf(
                BatchRecord("A", 0.60, 100.0),
                BatchRecord("B", 0.60, 100.0),
            ),
        )
        assertEquals(2, h.state.rankedCount)
        // 中性 0.5 下两段各按权重取半，总分 0.5，不出现除零。
        assertEquals(0.5, h.state.entries[0].score, 1e-9)
        assertEquals(0.5, h.state.entries[1].score, 1e-9)
    }

    @Test
    fun `shares sum to one per entry`() {
        val h = host()
        rank(
            h,
            listOf(
                BatchRecord("A", 0.80, 150.0),
                BatchRecord("B", 0.70, 180.0),
                BatchRecord("C", 0.50, 200.0),
            ),
        )
        for (entry in h.state.entries) {
            // 总分非零两段占比互补为一；全零总分（最差双劣）占比按主件口径归零（DryRackHost:134-135）
            val expectedShareSum = if (entry.score > 0.0) 1.0 else 0.0
            assertEquals(expectedShareSum, entry.yieldShare + entry.sugarShare, 1e-9)
        }
    }

    @Test
    fun `same input twice is idempotent`() {
        val h = host()
        val records = listOf(
            BatchRecord("A", 0.80, 150.0),
            BatchRecord("B", 0.50, 200.0),
        )
        rank(h, records)
        val first = h.state.entries
        rank(h, records)
        assertEquals(first, h.state.entries)
        assertEquals(2, h.stats.rankedEventCount)
    }

    @Test
    fun `scheme switch accumulates`() {
        val h = host()
        rank(h, listOf(BatchRecord("A", 0.80, 150.0)), scheme = RankScheme.BALANCED)
        rank(h, listOf(BatchRecord("A", 0.80, 150.0)), scheme = RankScheme.YIELD_FIRST)
        assertEquals(1, h.stats.schemeSwitchCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        rank(h, listOf(BatchRecord("A", 0.80, 150.0)))
        h.dispatch(RankEvent.Reset)
        assertFalse(h.state.resolved)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.rankedEventCount)
    }

    @Test
    fun `blank batch id invalid`() {
        val h = host()
        rank(h, listOf(BatchRecord("   ", 0.80, 150.0)))
        assertEquals(RankReason.INVALID, h.state.reason)
        assertEquals(1, h.stats.invalidBatchCount)
    }

    @Test
    fun `negative sugar cost invalid`() {
        val h = host()
        rank(h, listOf(BatchRecord("A", 0.80, -1.0)))
        assertEquals(RankReason.INVALID, h.state.reason)
    }

    @Test
    fun `yield rate above one invalid`() {
        val h = host()
        rank(h, listOf(BatchRecord("A", 1.01, 150.0)))
        assertEquals(RankReason.INVALID, h.state.reason)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        rank(h, listOf(BatchRecord("A", 0.80, 150.0)))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["rankedEventCount"])
        assertEquals(1, snap["rankedBatchCount"])
        assertEquals(0, snap["invalidBatchCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["schemeSwitchCount"])
        assertEquals(
            setOf("eventTotal", "rankedEventCount", "rankedBatchCount", "invalidBatchCount", "emptyCount", "schemeSwitchCount"),
            snap.keys,
        )
    }

    @Test
    fun `平均每次排序批次与归一化零跨度`() {
        val h = host()
        rank(h, listOf(BatchRecord("A", 0.80, 150.0)))
        assertEquals(1.0, h.stats.avgBatchesPerEvent(), 1e-9)
        assertEquals(0.5, DryRackHost.normalize(0.6, 0.6, 0.6), 1e-9)
        assertEquals(0.5, DryRackHost.normalize(0.5, 0.0, 1.0), 1e-9)
    }
}
