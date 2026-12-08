package io.legado.app.core.host.rinseweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    // 边界值：容水比判定式 `waterRatio in 0.0..1.0`、耗釉 `glazeUse >= 0.0`（Host:18-19），包容性。
    // 手算：lo 容水 0.0/耗釉 0.0、hi 容水 1.0/耗釉 0.0，两条均合法入榜；
    // 耗釉全相等归一回退中性 0.5，hi 容水归一为 1、lo 为 0，故 hi 居首。
    @Test
    fun `容水比 0 与 1、耗釉 0 均为合法记录`() {
        val records = listOf(
            RinseRecord("lo", 0.0, 0.0),
            RinseRecord("hi", 1.0, 0.0)
        )
        val result = RinseWeightHost.rank(records, WeightScheme.BALANCED, 2)
        assertEquals(2, result.entries.size)
        assertEquals("hi", result.entries.first().id)
    }

    // 手算：容水比判定 `in 0.0..1.0`，紧邻界外第一值 1.001>1.0、-0.001<0.0 均非法。
    @Test
    fun `紧邻容水比界外第一值判非法记录`() {
        val over = RinseWeightHost.rank(
            listOf(RinseRecord("over", 1.001, 0.2)), WeightScheme.BALANCED, 2
        )
        assertEquals(WeightErrorCode.INVALID_RECORD, over.errorCode)
        val under = RinseWeightHost.rank(
            listOf(RinseRecord("under", -0.001, 0.2)), WeightScheme.BALANCED, 2
        )
        assertEquals(WeightErrorCode.INVALID_RECORD, under.errorCode)
    }

    // 手算：耗釉判定 `glazeUse >= 0.0`，紧邻零下界外第一值 -0.001<0.0 非法。
    @Test
    fun `紧邻耗釉零下界外第一值判非法记录`() {
        val bad = RinseWeightHost.rank(
            listOf(RinseRecord("neg", 0.5, -0.001)), WeightScheme.BALANCED, 2
        )
        assertEquals(WeightErrorCode.INVALID_RECORD, bad.errorCode)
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

    // 干净双记录：x 容水满 / 耗釉零，y 反之；均衡方案下 x 得分 1.0、y 得分 0.0
    private fun cleanPair() = listOf(
        RinseRecord("x", 1.0, 0.0),
        RinseRecord("y", 0.0, 1.0)
    )

    @Test
    fun `按标识回查条目与榜首标识顺序`() {
        val result = RinseWeightHost.rank(cleanPair(), WeightScheme.BALANCED, 2)
        val hit = RinseWeightHost.findById(result, "x")
        assertEquals("x", hit?.id)
        assertEquals(1, hit?.rank)
        assertNull(RinseWeightHost.findById(result, "z"))
        assertEquals(listOf("x", "y"), RinseWeightHost.topIds(result))
        val empty = RinseRankResult(emptyList(), WeightScheme.BALANCED, 0,
            WeightErrorCode.EMPTY_INPUT, "空")
        assertEquals(emptyList<String>(), RinseWeightHost.topIds(empty))
    }

    @Test
    fun `均值中位极差并列条数取具体值`() {
        val result = RinseWeightHost.rank(cleanPair(), WeightScheme.BALANCED, 2)
        assertEquals(0.5, RinseWeightHost.averageScore(result), 1e-9)
        assertEquals(0.5, RinseWeightHost.averageWaterShare(result), 1e-9)
        assertEquals(0.5, RinseWeightStats.medianScore(result), 1e-9)
        assertEquals(1.0, RinseWeightStats.scoreSpread(result), 1e-9)
        assertEquals(0, RinseWeightHost.tiedCount(result))
        assertEquals(0.5, RinseWeightStats.topKBalance(result), 1e-9)
        val empty = RinseRankResult(emptyList(), WeightScheme.BALANCED, 0,
            WeightErrorCode.EMPTY_INPUT, "空")
        assertEquals(0.0, RinseWeightStats.medianScore(empty), 1e-9)
        assertEquals(0, RinseWeightHost.tiedCount(empty))
    }

    @Test
    fun `主导段方案注记与权重留痕`() {
        val result = RinseWeightHost.rank(cleanPair(), WeightScheme.BALANCED, 2)
        assertFalse(RinseWeightStats.glazeDominated(result))
        assertEquals("均衡方案", RinseWeightStats.schemeName(result))
        val snapshot = RinseWeightStats.coefficientSnapshot(WeightScheme.BALANCED)
        assertEquals(0.5, snapshot["waterWeight"] ?: 0.0, 1e-9)
        assertEquals(0.5, snapshot["glazeWeight"] ?: 0.0, 1e-9)
    }

    @Test
    fun `合法记录过滤与占比`() {
        val mixed = listOf(
            RinseRecord("x", 1.0, 0.0),
            RinseRecord("bad", Double.NaN, 0.2)
        )
        assertEquals(1, RinseWeightHost.validRecords(mixed).size)
        assertEquals(0.5, RinseWeightHost.validRatio(mixed), 1e-9)
        assertEquals(0.0, RinseWeightHost.validRatio(emptyList()), 1e-9)
    }

    @Test
    fun `两方案榜首差取具体值`() {
        val balanced = RinseWeightHost.rank(cleanPair(), WeightScheme.BALANCED, 2)
        val saving = RinseWeightHost.rank(cleanPair(), WeightScheme.GLAZE_SAVING, 2)
        assertEquals(0.0, RinseWeightStats.top1SchemeGap(balanced, saving), 1e-9)
        val empty = RinseRankResult(emptyList(), WeightScheme.BALANCED, 0,
            WeightErrorCode.EMPTY_INPUT, "空")
        assertEquals(0.0, RinseWeightStats.top1SchemeGap(empty, saving), 1e-9)
    }
}
