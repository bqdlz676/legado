package io.legado.app.core.host.aromakeepweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试。
 * 覆盖两套方案排序、TopK、贡献占比分解、同耗炭极值、非法入参、NaN 容错、
 * 幂等、空态、单批与汇总。
 */
class AromakeepweightHostTest {

    private val host = AromakeepweightHost()
    private val stats = AromakeepweightStats()

    private fun sampleBatches() = listOf(
        AromakeepweightBatch("A", 90.0, 2.0),
        AromakeepweightBatch("B", 60.0, 1.0),
        AromakeepweightBatch("C", 80.0, 3.0)
    )

    @Test
    fun `均衡方案优先低耗炭批次居首`() {
        val ranked = host.scoreAll(sampleBatches(), AromakeepweightConst.SCHEME_BALANCED)
        assertEquals("B", ranked.first { it.valid }.batchId)
    }

    @Test
    fun `香气优先方案高香气批次居首`() {
        val ranked = host.scoreAll(sampleBatches(), AromakeepweightConst.SCHEME_AROMA_FIRST)
        assertEquals("A", ranked.first { it.valid }.batchId)
    }

    @Test
    fun `TopK 返回指定条数且均有效`() {
        val top = host.topK(sampleBatches(), AromakeepweightConst.SCHEME_BALANCED, 2)
        assertEquals(2, top.size)
        assertTrue(top.all { it.valid })
    }

    @Test
    fun `逐条贡献两段占比之和为一`() {
        val scored = host.scoreAll(sampleBatches(), AromakeepweightConst.SCHEME_BALANCED)
        scored.filter { it.valid }.forEach {
            assertEquals(1.0, it.aromaShare + it.charcoalShare, 1e-9)
        }
    }

    @Test
    fun `两段贡献值均非负`() {
        val scored = host.scoreAll(sampleBatches(), AromakeepweightConst.SCHEME_AROMA_FIRST)
        scored.filter { it.valid }.forEach {
            assertTrue(it.aromaContribution >= 0.0)
            assertTrue(it.charcoalContribution >= 0.0)
        }
    }

    @Test
    fun `各批耗炭相同极差为零不除零`() {
        val same = listOf(
            AromakeepweightBatch("X", 70.0, 2.0),
            AromakeepweightBatch("Y", 80.0, 2.0)
        )
        val scored = host.scoreAll(same, AromakeepweightConst.SCHEME_BALANCED)
        assertEquals(2, scored.count { it.valid })
    }

    @Test
    fun `香气超上限标记无效`() {
        val bad = listOf(AromakeepweightBatch("Z", 120.0, 2.0))
        val scored = host.scoreAll(bad, AromakeepweightConst.SCHEME_BALANCED)
        assertEquals(false, scored.first().valid)
        assertEquals(AromakeepweightConst.RANK_INVALID, scored.first().rank)
    }

    @Test
    fun `负耗炭标记无效`() {
        val bad = listOf(AromakeepweightBatch("Z", 70.0, -1.0))
        val scored = host.scoreAll(bad, AromakeepweightConst.SCHEME_BALANCED)
        assertEquals(false, scored.first().valid)
    }

    @Test
    fun `NaN 入参不抛异常且标记无效`() {
        val bad = listOf(AromakeepweightBatch("Z", Double.NaN, 2.0))
        val scored = host.scoreAll(bad, AromakeepweightConst.SCHEME_BALANCED)
        assertEquals(false, scored.first().valid)
    }

    @Test
    fun `两次打分名次一致幂等`() {
        val first = host.scoreAll(sampleBatches(), AromakeepweightConst.SCHEME_BALANCED)
        val second = host.scoreAll(sampleBatches(), AromakeepweightConst.SCHEME_BALANCED)
        assertEquals(first.map { it.batchId to it.rank }, second.map { it.batchId to it.rank })
    }

    @Test
    fun `香气优先抬高香气段占比`() {
        val balanced = host.scoreAll(sampleBatches(), AromakeepweightConst.SCHEME_BALANCED)
        val aroma = host.scoreAll(sampleBatches(), AromakeepweightConst.SCHEME_AROMA_FIRST)
        val shareBalanced = balanced.first { it.batchId == "A" }.aromaShare
        val shareAroma = aroma.first { it.batchId == "A" }.aromaShare
        assertTrue(shareAroma > shareBalanced)
    }

    @Test
    fun `空批次列表返回空结果`() {
        val scored = host.scoreAll(emptyList(), AromakeepweightConst.SCHEME_BALANCED)
        assertTrue(scored.isEmpty())
    }

    @Test
    fun `单批次排名为首名`() {
        val scored = host.scoreAll(listOf(AromakeepweightBatch("S", 75.0, 1.5)),
            AromakeepweightConst.SCHEME_BALANCED)
        assertEquals(1, scored.first().rank)
    }

    @Test
    fun `汇总记录首名与有效占比`() {
        val scored = host.scoreAll(sampleBatches(), AromakeepweightConst.SCHEME_BALANCED)
        val summary = stats.summarize(scored)
        assertEquals(3, summary.validCount)
        assertEquals("B", summary.topBatchId)
        assertEquals(1.0, stats.validRatio(scored), 1e-9)
    }

    @Test
    fun `按批次编号取名次`() {
        val scored = host.scoreAll(sampleBatches(), AromakeepweightConst.SCHEME_BALANCED)
        assertEquals(1, host.rankOf("B", scored))
        assertEquals(AromakeepweightConst.RANK_INVALID, host.rankOf("缺失", scored))
    }

    @Test
    fun `两套方案首名不一致时给出否定结论`() {
        val balanced = host.scoreAll(sampleBatches(), AromakeepweightConst.SCHEME_BALANCED)
        val aroma = host.scoreAll(sampleBatches(), AromakeepweightConst.SCHEME_AROMA_FIRST)
        assertFalse(host.topBatchAgree(balanced, aroma))
    }

    @Test
    fun `非法原因逐条可读合法返回空串`() {
        assertEquals("", host.invalidReason(AromakeepweightBatch("ok", 70.0, 2.0)))
        assertTrue(host.invalidReason(AromakeepweightBatch("bad", 120.0, 2.0)).isNotEmpty())
    }

    @Test
    fun `未知方案键回退均衡方案且登记两套方案`() {
        val scheme = host.schemeByKey("not_exists")
        assertEquals(AromakeepweightConst.SCHEME_BALANCED, scheme.key)
        assertEquals(2, host.schemes().size)
    }

    // 手算：合法性判定为 `<AROMA_MIN` 或 `>AROMA_MAX` 才非法，等于边界不越界；
    // 香气 0.0（下限）与 100.0（上限）配中段耗炭 2.0，两条均应判有效。
    @Test
    fun `香气留存恰好等于上下限仍判有效`() {
        val edge = listOf(
            AromakeepweightBatch("aromaMin", 0.0, 2.0),
            AromakeepweightBatch("aromaMax", 100.0, 2.0)
        )
        val scored = host.scoreAll(edge, AromakeepweightConst.SCHEME_BALANCED)
        assertEquals(2, scored.count { it.valid })
    }

    // 手算：耗炭判定为 `<CHARCOAL_MIN` 或 `>CHARCOAL_MAX` 才非法，等于边界不越界；
    // 耗炭 0.0（下限）与 10000.0（上限）配中段香气 70.0，两条均应判有效。
    @Test
    fun `耗炭量恰好等于上下限仍判有效`() {
        val edge = listOf(
            AromakeepweightBatch("charMin", 70.0, 0.0),
            AromakeepweightBatch("charMax", 70.0, 10000.0)
        )
        val scored = host.scoreAll(edge, AromakeepweightConst.SCHEME_BALANCED)
        assertEquals(2, scored.count { it.valid })
    }

    // 手算：紧邻上界外第一值——香气 100.1 > 100.0、耗炭 10000.1 > 10000.0，
    // 判定式为 `> MAX` 排他，落非法；+∞ 非有限，先被 isFinite 拦下，不被静默夹紧。
    @Test
    fun `紧邻上界外第一值与正无穷均判无效`() {
        val edge = listOf(
            AromakeepweightBatch("aromaOver", 100.1, 2.0),
            AromakeepweightBatch("charOver", 70.0, 10000.1),
            AromakeepweightBatch("inf", 70.0, Double.POSITIVE_INFINITY)
        )
        val scored = host.scoreAll(edge, AromakeepweightConst.SCHEME_BALANCED)
        assertEquals(3, scored.count { !it.valid })
    }
}
