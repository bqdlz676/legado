package io.legado.app.core.host.siftweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序宿主测试：覆盖正常排序、归一化、非法入参、贡献分解与幂等。 */
class SiftWeightHostTest {

    private val host = SiftWeightHost()
    private val stats = SiftWeightStats()

    private fun batch(id: String, net: Double, cost: Double) = SiftBatch(id, net, cost)

    @Test
    fun `有效批次按综合分降序排名次从 1 起编`() {
        val batches = listOf(batch("A", 0.6, 50.0), batch("B", 0.9, 80.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 10)
        assertEquals(2, result.scores.size)
        assertEquals(1, result.scores.first().rank)
        assertTrue(stats.rankingMonotonic(result))
    }

    @Test
    fun `每条得分两段贡献占比之和为一`() {
        val batches = listOf(batch("A", 0.7, 30.0), batch("B", 0.4, 90.0))
        val result = host.rank(batches, WeightScheme.SAVING_FIRST, 10)
        assertTrue(stats.sharesSumToOne(result))
    }

    @Test
    fun `净率越界批次被剔除并记入非法清单`() {
        val batches = listOf(batch("A", 1.2, 30.0), batch("B", 0.6, 40.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 10)
        assertEquals(1, result.scores.size)
        assertEquals(SiftErr.NET_RATE_OUT_OF_RANGE, host.invalidBatches(batches).first().second)
        // 主路径：合法批次校验通过落 OK
        assertEquals(SiftErr.OK, host.validate(batch("B", 0.6, 40.0)))
    }

    @Test
    fun `负耗篾批次落 COST_NEGATIVE 错误码`() {
        val err = host.validate(batch("A", 0.6, -5.0))
        assertEquals(SiftErr.COST_NEGATIVE, err)
    }

    @Test
    fun `空标识批次落 EMPTY_ID 错误码`() {
        val err = host.validate(batch("  ", 0.6, 30.0))
        assertEquals(SiftErr.EMPTY_ID, err)
    }

    @Test
    fun `NaN 批次落 NAN_OR_INFINITE 错误码且不抛异常`() {
        val err = host.validate(batch("A", Double.NaN, 30.0))
        assertEquals(SiftErr.NAN_OR_INFINITE, err)
    }

    // 净率端点包容：判定式 `<0` / `>1` 排他（Host:13），0.0 与 1.0 均落 OK，耗篾非负。
    @Test
    fun `净率零与一为合法端点`() {
        assertEquals(SiftErr.OK, host.validate(batch("lo", 0.0, 30.0)))
        assertEquals(SiftErr.OK, host.validate(batch("hi", 1.0, 30.0)))
    }

    // 特殊值 ±Inf：validate 先过 isFinite（Host:11），无穷不落区间闸，落 NAN_OR_INFINITE。
    @Test
    fun `无穷净率与耗篾判非有限`() {
        assertEquals(SiftErr.NAN_OR_INFINITE, host.validate(batch("A", Double.POSITIVE_INFINITY, 30.0)))
        assertEquals(SiftErr.NAN_OR_INFINITE, host.validate(batch("B", 0.6, Double.NEGATIVE_INFINITY)))
    }

    @Test
    fun `TopK 超过批次规模时截断为全量`() {
        val batches = listOf(batch("A", 0.6, 30.0), batch("B", 0.5, 40.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 50)
        assertEquals(2, result.topK.size)
    }

    @Test
    fun `TopK 为零时切片为空`() {
        val batches = listOf(batch("A", 0.6, 30.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 0)
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun `空批次返回空结果不抛异常`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 10)
        assertTrue(result.scores.isEmpty())
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun `同一批次同方案重复排序结果等值即幂等`() {
        val batches = listOf(batch("A", 0.8, 30.0), batch("B", 0.3, 70.0))
        assertTrue(stats.isIdempotent(host, batches, WeightScheme.BALANCED, 5))
    }

    @Test
    fun `耗篾相等时净率高者居前`() {
        val batches = listOf(batch("A", 0.4, 40.0), batch("B", 0.9, 40.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 10)
        assertEquals("B", result.scores.first().batch.id)
    }

    @Test
    fun `省篾方案耗段权重高于均衡方案`() {
        assertEquals(0.5, WeightScheme.BALANCED.costWeight, 1e-9)
        assertTrue(WeightScheme.SAVING_FIRST.costWeight > WeightScheme.BALANCED.costWeight)
    }

    @Test
    fun `综合分为零时两段占比各记零点五`() {
        val (netShare, costShare) = host.shares(0.0, 0.0, WeightScheme.BALANCED, 0.0)
        assertEquals(0.5, netShare, 1e-9)
        assertEquals(0.5, costShare, 1e-9)
    }

    @Test
    fun `双方案对比统计 TopK 交集与名次变动`() {
        val batches = listOf(batch("A", 0.7, 30.0), batch("B", 0.5, 80.0))
        val balanced = host.rank(batches, WeightScheme.BALANCED, 1)
        val saving = host.rank(batches, WeightScheme.SAVING_FIRST, 1)
        val compare = stats.compareSchemes(balanced, saving)
        assertTrue(compare.overlapTopK >= 0)
        assertTrue(compare.rankSwitchCount >= 0)
    }

    @Test
    fun `单方案汇总返回榜首标识与均分`() {
        val batches = listOf(batch("A", 0.8, 30.0), batch("B", 0.2, 60.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 10)
        val summary = stats.summarize(result)
        assertEquals("A", summary.topId)
        assertEquals(2, summary.scored)
    }

    @Test
    fun `非法批次不计入排序得分`() {
        val batches = listOf(batch("A", 0.9, 20.0), batch("B", -0.1, 20.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 10)
        assertEquals(1, result.scores.size)
        assertEquals("A", result.scores.first().batch.id)
    }

    @Test
    fun `两套方案均可对同一批数据出排名`() {
        val batches = listOf(batch("A", 0.6, 30.0), batch("B", 0.4, 50.0))
        val both = host.rankBoth(batches, 5)
        assertEquals(2, both.size)
        assertTrue(both[WeightScheme.BALANCED]!!.isValid)
        assertTrue(both[WeightScheme.SAVING_FIRST]!!.isValid)
    }

    @Test
    fun `净率归一主路径与越界收敛`() {
        assertEquals(0.8, host.netScore(0.8), 1e-9)
        // 边界：超出 1 钳到 1，NaN 回落零
        assertEquals(1.0, host.netScore(1.7), 1e-9)
        assertEquals(0.0, host.netScore(Double.NaN), 1e-9)
    }

    @Test
    fun `耗篾归一主路径与相等极值不除零`() {
        assertEquals(0.5, host.costScore(60.0, 30.0, 90.0), 1e-9)
        assertEquals(1.0, host.costScore(40.0, 40.0, 40.0), 1e-9)
        // 边界：负成本回落零
        assertEquals(0.0, host.costScore(-1.0, 0.0, 10.0), 1e-9)
    }

    @Test
    fun `综合分按方案权重合成`() {
        assertEquals(0.6, host.composite(0.8, 0.4, WeightScheme.BALANCED), 1e-9)
        assertEquals(0.54, host.composite(0.8, 0.4, WeightScheme.SAVING_FIRST), 1e-9)
    }

    @Test
    fun `料效比主路径与零耗篾兜底`() {
        assertEquals(0.3, host.efficiency(0.6, 2.0), 1e-9)
        // 边界：耗篾为零回落零，禁止除零
        assertEquals(0.0, host.efficiency(0.6, 0.0), 1e-9)
    }

    @Test
    fun `净率分档覆盖优良中差与未知`() {
        assertEquals("优", host.netBand(0.85))
        assertEquals("良", host.netBand(0.65))
        assertEquals("中", host.netBand(0.45))
        assertEquals("差", host.netBand(0.20))
        assertEquals("未知", host.netBand(Double.NaN))
    }

    @Test
    fun `耗篾分档覆盖低中高与相等极值`() {
        assertEquals("低", host.costBand(30.0, 30.0, 90.0))
        assertEquals("中", host.costBand(60.0, 30.0, 90.0))
        assertEquals("高", host.costBand(90.0, 30.0, 90.0))
        assertEquals("中", host.costBand(50.0, 40.0, 40.0))
        assertEquals("未知", host.costBand(Double.NaN, 0.0, 10.0))
    }

    @Test
    fun `TopIds 与 rankedIds 按名次返回`() {
        val batches = listOf(
            batch("A", 0.8, 30.0), batch("B", 0.2, 60.0), batch("C", 0.5, 90.0)
        )
        val result = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals(listOf("A", "B"), host.topIds(result))
        assertEquals(listOf("A", "B", "C"), host.rankedIds(result))
    }

    @Test
    fun `两套方案权重和自检通过`() {
        assertTrue(host.weightSumValid(WeightScheme.BALANCED))
        assertTrue(host.weightSumValid(WeightScheme.SAVING_FIRST))
    }

    @Test
    fun `汇总均分末位与极差`() {
        val batches = listOf(
            batch("A", 0.8, 30.0), batch("B", 0.2, 60.0), batch("C", 0.5, 90.0)
        )
        val result = host.rank(batches, WeightScheme.BALANCED, 10)
        assertEquals(0.5, stats.avgNetScore(result), 1e-9)
        assertEquals(0.5, stats.avgCostScore(result), 1e-9)
        assertEquals("C", stats.bottomBatchId(result))
        assertEquals(0.65, stats.compositeRange(result), 1e-9)
        assertEquals("耗篾驱动", stats.topDriveSegment(result))
    }

    @Test
    fun `非法批次占比与空列表兜底`() {
        val batches = listOf(
            batch("A", 0.8, 30.0), batch("D", -0.1, 20.0)
        )
        assertEquals(0.5, stats.invalidRate(host, batches), 1e-9)
        // 边界：空列表回落零
        assertEquals(0.0, stats.invalidRate(host, emptyList()), 1e-9)
    }

    @Test
    fun `双方案榜首一致`() {
        val batches = listOf(batch("A", 0.8, 30.0), batch("B", 0.2, 60.0))
        val a = host.rank(batches, WeightScheme.BALANCED, 2)
        val b = host.rank(batches, WeightScheme.SAVING_FIRST, 2)
        assertTrue(stats.topConsistent(a, b))
    }

    @Test
    fun `料效比均值只计合法批次`() {
        val batches = listOf(batch("A", 0.6, 2.0), batch("D", -0.1, 20.0))
        assertEquals(0.3, stats.avgEfficiency(host, batches), 1e-9)
    }

    @Test
    fun `空榜单汇总回落零值与空标识`() {
        val empty = SiftRankResult(WeightScheme.BALANCED, emptyList(), emptyList())
        val summary = stats.summarize(empty)
        assertEquals(null, summary.topId)
        assertEquals(0.0, summary.avgComposite, 1e-9)
    }

    @Test
    fun `耗篾极值只取合法批次`() {
        val batches = listOf(batch("A", 0.8, 30.0), batch("C", 0.5, 90.0))
        val (mn, mx) = host.costRange(batches)
        assertEquals(30.0, mn, 1e-9)
        assertEquals(90.0, mx, 1e-9)
        // 边界：空列表回落零
        assertEquals(0.0 to 0.0, host.costRange(emptyList()))
    }
}
