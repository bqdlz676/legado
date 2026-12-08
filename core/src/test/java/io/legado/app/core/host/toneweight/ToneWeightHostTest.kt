package io.legado.app.core.host.toneweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序包测试（JUnit4）。
 * 覆盖排序、TopK、贡献分解、两套方案、非法候选剔除、空态、幂等与档位判语。
 */
class ToneWeightHostTest {

    private val host = ToneWeightHost()
    private val stats = ToneWeightStats()

    @Test
    fun `候选按总分降序排列`() {
        val list = listOf(
            ToneCandidate("a", 60.0, 60.0),
            ToneCandidate("b", 90.0, 30.0)
        )
        val result = host.rank(list, WeightScheme.BALANCED, 2)
        assertEquals("b", result.entries.first().id)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val list = listOf(
            ToneCandidate("a", 60.0, 60.0),
            ToneCandidate("b", 90.0, 30.0),
            ToneCandidate("c", 70.0, 50.0)
        )
        val result = host.rank(list, WeightScheme.BALANCED, 1)
        assertEquals(1, result.entries.size)
    }

    @Test
    fun `逐条两段占比之和接近一`() {
        val list = listOf(ToneCandidate("a", 80.0, 40.0))
        val result = host.rank(list, WeightScheme.BALANCED, 1)
        val entry = result.entries.first()
        val sum = entry.brightnessShare + entry.woodShare
        assertTrue(kotlin.math.abs(sum - 1.0) < 1e-6)
    }

    @Test
    fun `省木优先方案偏向低耗木候选`() {
        val list = listOf(
            ToneCandidate("bright", 90.0, 80.0),
            ToneCandidate("saving", 60.0, 10.0)
        )
        val result = host.rank(list, WeightScheme.WOOD_SAVING, 1)
        assertEquals("saving", result.entries.first().id)
    }

    @Test
    fun `NaN 评分候选被剔除`() {
        val list = listOf(ToneCandidate("x", Double.NaN, 40.0))
        val result = host.rank(list, WeightScheme.BALANCED, 5)
        assertTrue(result.entries.isEmpty())
        assertEquals(1, result.rejected.size)
    }

    @Test
    fun `负评分候选被剔除`() {
        val list = listOf(ToneCandidate("x", -5.0, 40.0))
        val result = host.rank(list, WeightScheme.BALANCED, 5)
        assertEquals(1, result.rejected.size)
    }

    @Test
    fun `超百分制候选被剔除`() {
        val list = listOf(ToneCandidate("x", 120.0, 40.0))
        val result = host.rank(list, WeightScheme.BALANCED, 5)
        assertEquals(1, result.rejected.size)
    }

    @Test
    fun `空标识候选被剔除`() {
        val list = listOf(ToneCandidate("  ", 80.0, 40.0))
        val result = host.rank(list, WeightScheme.BALANCED, 5)
        assertEquals(1, result.rejected.size)
    }

    @Test
    fun `空候选列表返回空榜单`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 5)
        assertTrue(result.entries.isEmpty())
        assertTrue(result.rejected.isEmpty())
    }

    @Test
    fun `同一列表两次排序结果一致幂等`() {
        val list = listOf(
            ToneCandidate("a", 60.0, 60.0),
            ToneCandidate("b", 90.0, 30.0)
        )
        val first = host.rank(list, WeightScheme.BALANCED, 2)
        val second = host.rank(list, WeightScheme.BALANCED, 2)
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
    }

    @Test
    fun `高分判优档`() {
        assertEquals("优", host.scoreBand(0.9))
    }

    @Test
    fun `音色占优判音色主导`() {
        val entry = RankedEntry("a", 0.8, 0.7, 0.3, 1, WeightScheme.BALANCED)
        assertEquals("音色主导", host.dominanceLabel(entry))
    }

    @Test
    fun `剔除原因可分组计数`() {
        val list = listOf(
            ToneCandidate("x", Double.NaN, 1.0),
            ToneCandidate("y", -1.0, 1.0)
        )
        val result = host.rank(list, WeightScheme.BALANCED, 5)
        val counts = host.rejectReasonCounts(result)
        assertEquals(2, counts.size)
    }

    @Test
    fun `汇总榜首标识`() {
        val list = listOf(ToneCandidate("top", 90.0, 20.0))
        val result = host.rank(list, WeightScheme.BALANCED, 1)
        val summary = stats.summarize(result)
        assertEquals("top", summary.topId)
    }

    @Test
    fun `两条榜单有分差`() {
        val list = listOf(
            ToneCandidate("a", 90.0, 20.0),
            ToneCandidate("b", 50.0, 80.0)
        )
        val result = host.rank(list, WeightScheme.BALANCED, 2)
        assertTrue(host.topScoreGap(result) > 0.0)
    }

    @Test
    fun `未知方案标识回退均衡`() {
        assertEquals(WeightScheme.BALANCED, WeightScheme.fromCode("nope"))
    }

    @Test
    fun `入选率计算`() {
        val list = listOf(
            ToneCandidate("a", 80.0, 20.0),
            ToneCandidate("b", -1.0, 20.0)
        )
        val result = host.rank(list, WeightScheme.BALANCED, 5)
        assertEquals(0.5, stats.acceptanceRate(result), 1e-9)
    }
}
