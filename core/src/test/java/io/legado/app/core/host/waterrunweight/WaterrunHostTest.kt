package io.legado.app.core.host.waterrunweight

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/**
 * 双权重排序测试。
 * 覆盖：两套方案排序方向、份额与贡献分解、TopK 切片、坏条目剔除、
 * 空批与零总量、同分兜底、幂等、汇总统计。
 */
class WaterrunHostTest {

    private val host = WaterrunHost()

    private val items = listOf(
        WaterrunItem("A", 100.0, 10.0),
        WaterrunItem("B", 50.0, 30.0),
        WaterrunItem("C", 50.0, 10.0)
    )

    /** 均衡方案：工时偏高的 B 综合居首，A 次之，C 末位。 */
    @Test
    fun `均衡方案 排序为 B A C`() {
        val r = host.rank(items, WeightScheme.BALANCED, 10)
        assertEquals(listOf("B", "A", "C"), r.scores.map { it.id })
    }

    /** 面积优先方案：面积最大的 A 居首，B 次之，C 末位。 */
    @Test
    fun `面积优先方案 排序为 A B C`() {
        val r = host.rank(items, WeightScheme.AREA_FIRST, 10)
        assertEquals(listOf("A", "B", "C"), r.scores.map { it.id })
    }

    /** 两条线份额各自合计回到 1。 */
    @Test
    fun `份额合计 面积工时均归一`() {
        val r = host.rank(items, WeightScheme.BALANCED, 10)
        val areaSum = r.scores.sumOf { it.areaShare }
        val hourSum = r.scores.sumOf { it.hourShare }
        assertTrue(kotlin.math.abs(areaSum - 1.0) < 1e-9)
        assertTrue(kotlin.math.abs(hourSum - 1.0) < 1e-9)
    }

    /** TopK 切片只取前两条。 */
    @Test
    fun `TopK 切片 只留前两条`() {
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(2, r.topK.size)
        assertEquals(listOf("B", "A"), r.topK.map { it.id })
    }

    /** 负面积条目被剔除，并计入坏条目数。 */
    @Test
    fun `负面积条目剔除并计数`() {
        val bad = WaterrunItem("X", -10.0, 5.0)
        val r = host.rank(items + bad, WeightScheme.BALANCED, 10)
        assertEquals(3, r.validCount)
        assertEquals(1, r.invalidCount)
        assertTrue(r.scores.none { it.id == "X" })
    }

    /** NaN 条目被剔除。 */
    @Test
    fun `NaN 条目剔除`() {
        val bad = WaterrunItem("Y", Double.NaN, 5.0)
        val r = host.rank(items + bad, WeightScheme.BALANCED, 10)
        assertEquals(3, r.validCount)
        assertEquals(1, r.invalidCount)
    }

    /** 空列表：返回确定空结果，不抛异常。 */
    @Test
    fun `空列表 空结果不抛异常`() {
        val r = host.rank(emptyList(), WeightScheme.BALANCED, 10)
        assertTrue(r.isEmpty)
        assertEquals(0, r.validCount)
    }

    /** 零总量条目：份额与得分兜底为 0，不产生无穷大。 */
    @Test
    fun `零总量条目 得分归零`() {
        val r = host.rank(listOf(WaterrunItem("Z", 0.0, 0.0)), WeightScheme.BALANCED, 10)
        assertEquals(1, r.validCount)
        assertEquals(0.0, r.scores[0].score, 1e-9)
        assertEquals(0.0, r.scores[0].areaShare, 1e-9)
    }

    /** 同分按 id 升序兜底，保证名次确定性。 */
    @Test
    fun `同分 按 id 升序`() {
        val tied = listOf(
            WaterrunItem("D2", 10.0, 5.0),
            WaterrunItem("D1", 10.0, 5.0)
        )
        val r = host.rank(tied, WeightScheme.BALANCED, 10)
        assertEquals(listOf("D1", "D2"), r.scores.map { it.id })
    }

    /** 幂等：同输入排两次，名次与得分一致。 */
    @Test
    fun `重复排序 结果一致`() {
        val a = host.rank(items, WeightScheme.BALANCED, 10)
        val b = host.rank(items, WeightScheme.BALANCED, 10)
        assertEquals(a.scores, b.scores)
    }

    /** 贡献分解：A 均衡方案面积段贡献 = 0.5 × 0.5 = 0.25。 */
    @Test
    fun `面积段贡献 等于权重乘份额`() {
        val r = host.rank(items, WeightScheme.BALANCED, 10)
        val a = r.scores.first { it.id == "A" }
        assertEquals(0.25, a.areaContrib, 1e-9)
        // A 工时份额=10/(10+30+10)=0.2，hourContrib=0.5×0.2=0.1（主件 39,41）。
        assertEquals(0.1, a.hourContrib, 1e-9)
    }

    /** 结果保留所用方案标识。 */
    @Test
    fun `结果记录权重方案`() {
        val r = host.rank(items, WeightScheme.AREA_FIRST, 10)
        assertEquals(WeightScheme.AREA_FIRST, r.scheme)
        assertEquals("面积优先", r.scheme.label)
    }

    /** 汇总：最高、最低、中位数与份额偏差。 */
    @Test
    fun `汇总 极值中位数与份额偏差`() {
        val r = host.rank(items, WeightScheme.BALANCED, 10)
        val stats = WaterrunStatsHost().summarize(r)
        assertEquals(3, stats.validCount)
        assertTrue(kotlin.math.abs(stats.maxScore - 0.425) < 1e-9)
        assertTrue(kotlin.math.abs(stats.minScore - 0.225) < 1e-9)
        assertTrue(kotlin.math.abs(stats.medianScore - 0.35) < 1e-9)
        assertTrue(stats.shareDrift() < 1e-9)
    }

    /** 单条目：面积与工时份额均为 1。 */
    @Test
    fun `单条目 份额为一`() {
        val r = host.rank(listOf(WaterrunItem("S", 80.0, 8.0)), WeightScheme.BALANCED, 10)
        assertEquals(1.0, r.scores[0].areaShare, 1e-9)
        assertEquals(1.0, r.scores[0].hourShare, 1e-9)
    }

    /** 坏条目计数与有效条数互补。 */
    @Test
    fun `有效数与坏条数互补`() {
        val bad = listOf(
            WaterrunItem("P", -1.0, 1.0),
            WaterrunItem("Q", 2.0, Double.NaN)
        )
        val r = host.rank(items + bad, WeightScheme.BALANCED, 10)
        assertEquals(3, r.validCount)
        assertEquals(2, r.invalidCount)
        assertEquals(5, r.validCount + r.invalidCount)
    }

    @Test
    fun `空批汇总归零份额偏差记一`() {
        val r = host.rank(emptyList(), WeightScheme.BALANCED, 10)
        val stats = WaterrunStatsHost().summarize(r)
        assertEquals(0, stats.validCount)
        assertEquals(0.0, stats.maxScore, 1e-9)
        assertEquals(1.0, stats.shareDrift(), 1e-9)
    }

    @Test
    fun `空批可上报比例与尾部比例归零`() {
        val r = host.rank(emptyList(), WeightScheme.BALANCED, 10)
        val stats = WaterrunStatsHost().summarize(r)
        assertEquals(0.0, stats.reportableRatio(), 1e-9)
        assertEquals(0.0, stats.tailRatio(), 1e-9)
    }

    @Test
    fun `档位条数合计等于有效条数`() {
        val r = host.rank(items, WeightScheme.BALANCED, 10)
        val breakdown = host.tierBreakdown(r)
        assertEquals(3, breakdown.values.sum())
    }

    @Test
    fun `两套方案榜首对照均非空`() {
        val (bTop, aTop) = host.switchTopIds(items)
        assertTrue(bTop.isNotBlank())
        assertTrue(aTop.isNotBlank())
    }

    @Test
    fun `头部标识按名次取前三`() {
        val r = host.rank(items, WeightScheme.BALANCED, 10)
        assertEquals(3, host.headIdsOf(r).size)
    }
}
