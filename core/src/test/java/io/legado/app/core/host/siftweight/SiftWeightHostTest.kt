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
    fun `耗篾相等时两批耗段得分均为满分不除零`() {
        val batches = listOf(batch("A", 0.8, 40.0), batch("B", 0.5, 40.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 10)
        assertEquals(1.0, result.scores[0].costScore, 1e-9)
        assertEquals(1.0, result.scores[1].costScore, 1e-9)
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
}
