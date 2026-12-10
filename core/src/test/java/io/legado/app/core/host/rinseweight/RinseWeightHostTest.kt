package io.legado.app.core.host.rinseweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序宿主单测：覆盖排序顺序、TopK 截断、贡献分解、方案切换、空态与非法入参、幂等。
 */
class RinseWeightHostTest {

    private fun sampleRecords() = listOf(
        RinseRecord("a", 1.0, 0.1),
        RinseRecord("b", 0.5, 0.5),
        RinseRecord("c", 0.0, 1.0)
    )

    @Test
    fun `均衡方案按综合得分降序`() {
        val result = RinseWeightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertEquals(WeightErrorCode.OK, result.errorCode)
        assertEquals("a", result.entries.first().id)
        assertEquals("c", result.entries.last().id)
    }

    @Test
    fun `省釉优先方案向低耗釉洗次倾斜`() {
        val records = listOf(
            RinseRecord("x", 1.0, 0.8),
            RinseRecord("y", 0.2, 0.0)
        )
        val saving = RinseWeightHost.rank(records, WeightScheme.GLAZE_SAVING, 2)
        assertEquals("y", saving.entries.first().id)
    }

    @Test
    fun `TopK 截断到请求条数`() {
        val result = RinseWeightHost.rank(sampleRecords(), WeightScheme.BALANCED, 2)
        assertEquals(2, result.entries.size)
        assertEquals(1, result.entries.first().rank)
    }

    @Test
    fun `逐条贡献两段占比之和为一`() {
        val result = RinseWeightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        result.entries.forEach {
            assertEquals(1.0, it.waterShare + it.glazeShare, 1e-9)
        }
    }

    @Test
    fun `空记录列表返回空输入错误码`() {
        val result = RinseWeightHost.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(WeightErrorCode.EMPTY_INPUT, result.errorCode)
        assertTrue(result.entries.isEmpty())
    }

    @Test
    fun `全等值记录回退中性分值不崩`() {
        val records = listOf(
            RinseRecord("p", 0.5, 0.5),
            RinseRecord("q", 0.5, 0.5)
        )
        val result = RinseWeightHost.rank(records, WeightScheme.BALANCED, 2)
        assertEquals(WeightErrorCode.ALL_EQUAL, result.errorCode)
        assertEquals(2, result.entries.size)
    }

    @Test
    fun `负 TopK 返回非法 K 错误码`() {
        val result = RinseWeightHost.rank(sampleRecords(), WeightScheme.BALANCED, -1)
        assertEquals(WeightErrorCode.INVALID_K, result.errorCode)
    }

    @Test
    fun `全非法记录返回记录非法错误码`() {
        val records = listOf(
            RinseRecord("bad", Double.NaN, 0.2),
            RinseRecord("bad2", 0.3, -1.0)
        )
        val result = RinseWeightHost.rank(records, WeightScheme.BALANCED, 2)
        assertEquals(WeightErrorCode.INVALID_RECORD, result.errorCode)
    }

    @Test
    fun `同输入两次排序幂等一致`() {
        val first = RinseWeightHost.rank(sampleRecords(), WeightScheme.GLAZE_SAVING, 3)
        val second = RinseWeightHost.rank(sampleRecords(), WeightScheme.GLAZE_SAVING, 3)
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
    }

    @Test
    fun `容水段加权得分可分解回查`() {
        val result = RinseWeightHost.rank(sampleRecords(), WeightScheme.BALANCED, 1)
        val top = result.entries.first()
        assertTrue(top.waterSegment >= 0.0)
        assertTrue(top.glazeSegment >= 0.0)
        assertEquals(top.score, top.waterSegment + top.glazeSegment, 1e-9)
    }

    @Test
    fun `耗釉段取反向归一化`() {
        val result = RinseWeightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val lowGlaze = result.entries.first()
        assertTrue(lowGlaze.glazeSegment > 0.0)
    }

    @Test
    fun `空结果统计返回零值中性占位`() {
        val empty = RinseRankResult(emptyList(), WeightScheme.BALANCED, 0,
            WeightErrorCode.EMPTY_INPUT, "空")
        val stats = RinseWeightStats.summarize(empty)
        assertEquals(0, stats.entryCount)
        assertEquals(0.0, stats.top1Score, 1e-9)
        assertEquals(0.5, stats.avgWaterShare, 1e-9)
    }

    @Test
    fun `批次统计平均分与榜首得分`() {
        val result = RinseWeightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val stats = RinseWeightStats.summarize(result)
        assertEquals(3, stats.entryCount)
        assertTrue(stats.avgScore > 0.0)
        assertEquals(result.entries.first().score, stats.top1Score, 1e-9)
    }

    @Test
    fun `K 超大时钳到条目数`() {
        val result = RinseWeightHost.rank(sampleRecords(), WeightScheme.BALANCED, 100)
        assertEquals(3, result.entries.size)
    }

    @Test
    fun `两套方案榜首标识可分别回查`() {
        val balanced = RinseWeightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val saving = RinseWeightHost.rank(sampleRecords(), WeightScheme.GLAZE_SAVING, 3)
        assertTrue(RinseWeightStats.top1Id(balanced).isNotBlank())
        assertTrue(RinseWeightStats.top1Id(saving).isNotBlank())
    }

    @Test
    fun `得分极差在空结果下为零`() {
        val empty = RinseRankResult(emptyList(), WeightScheme.BALANCED, 0,
            WeightErrorCode.EMPTY_INPUT, "空")
        assertEquals(0.0, RinseWeightStats.scoreSpread(empty), 1e-9)
    }
}
