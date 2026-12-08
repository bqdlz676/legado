package io.legado.app.core.host.depthweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序自测。
 * 覆盖：两套方案打分、TopK 截断、空批、非法样垫底、贡献分解、幂等、统计入账。
 */
class DepthWeightHostTest {

    private val host = DepthWeightHost()

    private fun sampleItems() = listOf(
        DepthWeightItem("A", 0.9, 100.0),
        DepthWeightItem("B", 0.6, 40.0),
        DepthWeightItem("C", 0.3, 90.0),
    )

    @Test
    fun `均衡方案按综合得分降序`() {
        val r = host.rank(sampleItems(), SCHEME_BALANCED, 3)
        assertEquals(3, r.entries.size)
        assertEquals("B", r.entries[0].id)
        assertTrue(r.entries[0].score >= r.entries[1].score)
    }

    @Test
    fun `省硃方案解析到对应权重`() {
        val r = host.rank(sampleItems(), SCHEME_SAVING, 3)
        assertEquals(SCHEME_SAVING, r.scheme)
        assertEquals(SAVING_W_SAT, r.wSat, 1e-12)
        assertEquals(SAVING_W_COST, r.wCost, 1e-12)
    }

    @Test
    fun `均衡方案权重与方案名一致`() {
        val r = host.rank(sampleItems(), SCHEME_BALANCED, 3)
        assertEquals(BALANCED_W_SAT, r.wSat, 1e-12)
        assertEquals(BALANCED_W_COST, r.wCost, 1e-12)
    }

    @Test
    fun `TopK 截断只取前 K 条`() {
        val r = host.rank(sampleItems(), SCHEME_BALANCED, 2)
        assertEquals(2, r.topK.size)
        assertEquals(r.entries[0].id, r.topK[0])
    }

    @Test
    fun `K 大于条数按全量截`() {
        val r = host.rank(sampleItems(), SCHEME_BALANCED, 100)
        assertEquals(3, r.topK.size)
    }

    @Test
    fun `K 为负取空序列`() {
        val r = host.rank(sampleItems(), SCHEME_BALANCED, -3)
        assertTrue(r.topK.isEmpty())
    }

    @Test
    fun `空批返回空结果不抛异常`() {
        val r = host.rank(emptyList(), SCHEME_BALANCED, 5)
        assertTrue(r.entries.isEmpty())
        assertTrue(r.topK.isEmpty())
        assertEquals(0, r.totalItems)
    }

    @Test
    fun `NaN 耗硃样垫底且标记非法`() {
        val items = listOf(
            DepthWeightItem("X", 0.8, 50.0),
            DepthWeightItem("Y", 0.2, Double.NaN),
        )
        val r = host.rank(items, SCHEME_BALANCED, 2)
        val bad = r.entries.first { !it.valid }
        assertEquals("Y", bad.id)
        assertEquals(0.0, bad.score, 1e-12)
    }

    @Test
    fun `负耗硃样判非法垫底`() {
        val items = listOf(
            DepthWeightItem("X", 0.8, 50.0),
            DepthWeightItem("Y", 0.9, -10.0),
        )
        val r = host.rank(items, SCHEME_BALANCED, 2)
        val bad = r.entries.last()
        assertEquals("Y", bad.id)
        assertTrue(!bad.valid)
    }

    @Test
    fun `饱和度越界样判非法`() {
        val items = listOf(DepthWeightItem("X", 1.5, 10.0))
        val r = host.rank(items, SCHEME_BALANCED, 1)
        assertTrue(!r.entries[0].valid)
    }

    @Test
    fun `单条贡献占比之和为一`() {
        val r = host.rank(sampleItems(), SCHEME_BALANCED, 3)
        for (e in r.entries.filter { it.valid }) {
            assertEquals(1.0, e.satShare + e.costShare, 1e-9)
        }
    }

    @Test
    fun `两段加权得分均非负`() {
        val r = host.rank(sampleItems(), SCHEME_SAVING, 3)
        for (e in r.entries) {
            assertTrue(e.satSegment >= 0.0)
            assertTrue(e.costSegment >= 0.0)
        }
    }

    @Test
    fun `未知方案代号回退均衡`() {
        val r = host.rank(sampleItems(), "other", 3)
        assertEquals(SCHEME_BALANCED, r.scheme)
    }

    @Test
    fun `同批两次排序顺序一致幂等`() {
        val first = host.rank(sampleItems(), SCHEME_BALANCED, 3)
        val second = host.rank(sampleItems(), SCHEME_BALANCED, 3)
        assertEquals(first.topK, second.topK)
    }

    @Test
    fun `同分样按编号升序排列`() {
        val items = listOf(
            DepthWeightItem("b", 0.5, 50.0),
            DepthWeightItem("a", 0.5, 50.0),
        )
        val r = host.rank(items, SCHEME_BALANCED, 2)
        assertEquals("a", r.entries[0].id)
    }

    @Test
    fun `统计入账合法与非法条数`() {
        val stats = DepthWeightStats()
        stats.record(host.rank(sampleItems(), SCHEME_BALANCED, 2))
        stats.record(host.rank(listOf(DepthWeightItem("Z", 2.0, -1.0)), SCHEME_SAVING, 1))
        val s = stats.snapshot()
        assertEquals(2, s.batches)
        assertEquals(4, s.itemCount)
        assertEquals(3, s.validCount)
        assertEquals(1, stats.invalidCount())
    }

    @Test
    fun `统计空态均分记零`() {
        val stats = DepthWeightStats()
        assertEquals(0.0, stats.snapshot().lastAvgScore, 1e-12)
    }

    @Test
    fun `方案说明按代号取权重未知回退均衡`() {
        val saving = host.schemeInfo(SCHEME_SAVING)
        assertEquals(SAVING_W_SAT, saving.wSat, 1e-12)
        assertEquals(SAVING_W_COST, saving.wCost, 1e-12)
        val fallback = host.schemeInfo("other")
        assertEquals(SCHEME_BALANCED, fallback.code)
    }

    @Test
    fun `得分分解文案与非法占位`() {
        val r = host.rank(sampleItems(), SCHEME_BALANCED, 3)
        val b = r.entries.first { it.id == "B" }
        val text = host.explain(b)
        assertTrue(text.contains("0.60"))
        assertTrue(text.contains("0.50"))
        val bad = DepthWeightEntry("Y", 0.0, 0.0, 0.0, 0.0, 0.0, valid = false)
        assertTrue(host.explain(bad).contains("入参非法"))
    }

    @Test
    fun `批次均分与得分区间`() {
        assertEquals(0.416667, host.batchAverage(sampleItems(), SCHEME_BALANCED), 1e-6)
        assertEquals(0.0, host.batchAverage(emptyList(), SCHEME_BALANCED), 1e-12)
        val span = host.scoreSpan(sampleItems(), SCHEME_BALANCED)
        assertEquals(0.20, span.first, 1e-9)
        assertEquals(0.60, span.second, 1e-9)
        assertEquals(0.0 to 0.0, host.scoreSpan(emptyList(), SCHEME_BALANCED))
    }

    @Test
    fun `最优盒次与合法样存在判定`() {
        assertEquals("B", host.topOne(sampleItems(), SCHEME_BALANCED).id)
        val emptyTop = host.topOne(emptyList(), SCHEME_BALANCED)
        assertEquals("-", emptyTop.id)
        assertFalse(emptyTop.valid)
        assertTrue(host.hasValidItem(sampleItems(), SCHEME_BALANCED))
        assertFalse(host.hasValidItem(listOf(DepthWeightItem("Z", 2.0, -1.0)), SCHEME_BALANCED))
        assertFalse(host.hasValidItem(emptyList(), SCHEME_BALANCED))
    }

    @Test
    fun `统计批次占比成色分档与复位`() {
        val stats = DepthWeightStats()
        stats.record(host.rank(sampleItems(), SCHEME_BALANCED, 2))
        stats.record(host.rank(listOf(DepthWeightItem("Z", 2.0, -1.0)), SCHEME_SAVING, 1))
        val s = stats.snapshot()
        assertEquals(1, s.balancedBatches)
        assertEquals(1, s.savingBatches)
        // lastTopK 按最近一批覆盖：第二批仅 1 条（非法样垫底），快照记 1（DepthWeightStats:61）
        assertEquals(1, s.lastTopK)
        assertEquals(0.416667, s.lastAvgScore, 1e-6)
        assertEquals(1, s.highCount)
        assertEquals(1, s.midCount)
        assertEquals(1, s.lowCount)
        assertEquals(0.5, stats.balancedRatio(), 1e-9)
        assertEquals(0.5, stats.savingRatio(), 1e-9)
        assertEquals(0.75, stats.validRatio(), 1e-9)
        stats.reset()
        val cleared = stats.snapshot()
        assertEquals(0, cleared.batches)
        assertEquals(0, cleared.validCount)
        assertEquals(0.0, stats.validRatio(), 1e-12)
    }
}
