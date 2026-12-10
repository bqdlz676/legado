package io.legado.app.core.host.gritweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序 Host 单测：覆盖排序、TopK、贡献分解、方案切换、除零防护、非法入参、幂等与聚合。
 */
class GritWeightHostTest {

    private val host = GritWeightHost()

    private fun sampleRecords() = listOf(
        GrindRecord("A", powderRateKgPerH = 10.0, stoneCostKg = 2.0),
        GrindRecord("B", powderRateKgPerH = 8.0, stoneCostKg = 1.0),
        GrindRecord("C", powderRateKgPerH = 6.0, stoneCostKg = 3.0)
    )

    @Test
    fun `均衡方案按总分降序排列`() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertEquals(WeightError.OK, result.code)
        assertEquals(listOf("B", "A", "C"), result.entries.map { it.id })
    }

    @Test
    fun `TopK 截取前两条`() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 2)
        assertEquals(2, result.topK.size)
        assertEquals(listOf("B", "A"), result.topK.map { it.id })
    }

    @Test
    fun `磨粉段占比落在 0 到 1`() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        result.entries.forEach { entry ->
            assertTrue(entry.ratePart in 0.0..1.0)
        }
    }

    @Test
    fun `耗石段占比落在 0 到 1`() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        result.entries.forEach { entry ->
            assertTrue(entry.stonePart in 0.0..1.0)
        }
    }

    @Test
    fun `切换省石优先方案记录方案标识`() {
        val result = host.rank(sampleRecords(), WeightScheme.STONE_FIRST, 3)
        assertEquals(WeightScheme.STONE_FIRST, result.scheme)
        assertTrue(result.entries.isNotEmpty())
    }

    @Test
    fun `低耗石记录耗石段占比更高`() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val lowStone = result.entries.first { it.id == "B" }
        val highStone = result.entries.first { it.id == "C" }
        assertTrue(lowStone.stonePart > highStone.stonePart)
    }

    @Test
    fun `空记录返回确定空结果不抛异常`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(WeightError.ERR_EMPTY, result.code)
        assertTrue(result.entries.isEmpty())
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun `单条记录名次为 1`() {
        val result = host.rank(
            listOf(GrindRecord("X", 7.0, 1.0)),
            WeightScheme.BALANCED,
            3
        )
        assertEquals(1, result.entries.first().rank)
    }

    @Test
    fun `磨粉率全为零不除零占比记零`() {
        val records = listOf(
            GrindRecord("A", 0.0, 1.0),
            GrindRecord("B", 0.0, 2.0)
        )
        val result = host.rank(records, WeightScheme.BALANCED, 3)
        assertEquals(WeightError.OK, result.code)
        result.entries.forEach { assertTrue(it.ratePart == 0.0) }
    }

    @Test
    fun `耗石全为零不除零占比记一`() {
        val records = listOf(
            GrindRecord("A", 5.0, 0.0),
            GrindRecord("B", 4.0, 0.0)
        )
        val result = host.rank(records, WeightScheme.BALANCED, 3)
        result.entries.forEach { assertTrue(it.stonePart == 1.0) }
    }

    @Test
    fun `磨粉率 NaN 判非有限值`() {
        val records = listOf(GrindRecord("A", Double.NaN, 1.0))
        val result = host.rank(records, WeightScheme.BALANCED, 3)
        assertEquals(WeightError.ERR_NON_FINITE, result.code)
    }

    @Test
    fun `负耗石判非法`() {
        val records = listOf(GrindRecord("A", 5.0, -1.0))
        val result = host.rank(records, WeightScheme.BALANCED, 3)
        assertEquals(WeightError.ERR_NEGATIVE, result.code)
    }

    @Test
    fun `K 大于条数返回全量`() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 10)
        assertEquals(3, result.topK.size)
    }

    @Test
    fun `K 为零返回空 TopK`() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 0)
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun `负 K 判非法`() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, -1)
        assertEquals(WeightError.ERR_INVALID_K, result.code)
    }

    @Test
    fun `同一批记录两次排序一致（幂等）`() {
        val first = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val second = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
    }

    @Test
    fun `并列得分按 id 稳定排序`() {
        val records = listOf(
            GrindRecord("Z", 5.0, 1.0),
            GrindRecord("A", 5.0, 1.0)
        )
        val result = host.rank(records, WeightScheme.BALANCED, 2)
        assertEquals(listOf("A", "Z"), result.entries.map { it.id })
    }

    @Test
    fun `聚合器空态无最优条目`() {
        val stats = WeightStatsAggregator().summarize()
        assertEquals(0, stats.total)
        assertTrue(stats.bestId == null)
    }

    @Test
    fun `聚合器记录最优条目`() {
        val aggregator = WeightStatsAggregator()
        aggregator.add(host.rank(sampleRecords(), WeightScheme.BALANCED, 3))
        val stats = aggregator.summarize()
        assertEquals(3, stats.total)
        assertEquals("B", stats.bestId)
    }

    // 对账 · 两方案权重互补为 1；方案名未命中回 null。
    @Test
    fun `weight sum complements to one and by name misses null`() {
        assertEquals(1.0, WeightScheme.BALANCED.weightSum(), 1e-9)
        assertEquals(1.0, WeightScheme.STONE_FIRST.weightSum(), 1e-9)
        assertEquals(WeightScheme.BALANCED, WeightScheme.byName("均衡"))
        assertTrue(WeightScheme.byName("不存在") == null)
    }

    // 对账 · 聚合器记录最差条目且样本数守恒。
    @Test
    fun `aggregator records worst entry and sample count`() {
        val aggregator = WeightStatsAggregator()
        aggregator.add(host.rank(sampleRecords(), WeightScheme.BALANCED, 3))
        val stats = aggregator.summarize()
        assertEquals("C", stats.worstId)
        assertEquals(3, aggregator.sampleCount())
    }
}
