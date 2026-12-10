package io.legado.app.core.host.resistfoldweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * resistfoldweight 测试：覆盖两套权重、排序方向、TopK 截取、贡献分解、
 * 非法剔除、空态、同值兜底与幂等排序。
 */
class ResistfoldweightHostTest {

    private val host = ResistfoldweightHost()

    /** 均衡方案：深度与省靛权重各半 */
    @Test
    fun `均衡方案权重各半`() {
        val (d, c) = host.weightsOf(WeightScheme.BALANCED)
        assertEquals(0.5, d, 1e-9)
        assertEquals(0.5, c, 1e-9)
    }

    /** 深染优先方案：深度七成五，省靛两成五 */
    @Test
    fun `深染优先权重倾斜深度`() {
        val (d, c) = host.weightsOf(WeightScheme.DEPTH_FIRST)
        assertEquals(0.75, d, 1e-9)
        assertEquals(0.25, c, 1e-9)
    }

    /** 排序方向：深度高、耗靛低的批次排首位 */
    @Test
    fun `优批次排第一`() {
        val batches = listOf(
            DyeBatch("B1", 0.2, 1.0),
            DyeBatch("B2", 0.8, 1.0),
            DyeBatch("B3", 0.5, 0.2)
        )
        val result = host.rank(batches, WeightScheme.BALANCED, 3)
        assertEquals("B3", result.ranked.first().id)
    }

    /** 同深度下耗靛低者靠前：省靛效率拉高分 */
    @Test
    fun `同深度低耗靛靠前`() {
        val batches = listOf(
            DyeBatch("C1", 0.5, 1.0),
            DyeBatch("C2", 0.5, 0.2)
        )
        val result = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals("C2", result.ranked.first().id)
    }

    /** TopK 截取：五条取前两条，名次从 1 起编 */
    @Test
    fun `TopK 截取条数正确`() {
        val batches = listOf(
            DyeBatch("A", 0.9, 0.1),
            DyeBatch("B", 0.7, 0.3),
            DyeBatch("C", 0.5, 0.5),
            DyeBatch("D", 0.3, 0.7),
            DyeBatch("E", 0.1, 0.9)
        )
        val result = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals(2, result.ranked.size)
        assertEquals(1, result.ranked[0].rank)
        assertEquals(2, result.ranked[1].rank)
    }

    /** 贡献分解：正分条目两条线占比之和近似为 1；零分条目占比退化 0 */
    @Test
    fun `贡献占比合计归一`() {
        val batches = listOf(DyeBatch("B3", 0.5, 0.2), DyeBatch("B1", 0.2, 1.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 2)
        for (item in result.ranked) {
            assertTrue(item.depthShare in 0.0..1.0)
            assertTrue(item.consShare in 0.0..1.0)
            if (item.score > 0.0) {
                assertEquals(1.0, item.depthShare + item.consShare, 1e-9)
            }
        }
    }

    /** 深染优先下深度线占比不低于均衡方案（同批次集） */
    @Test
    fun `深染方案深度占比更高`() {
        val batches = listOf(DyeBatch("X", 0.8, 0.3), DyeBatch("Y", 0.2, 0.9))
        val balanced = host.rank(batches, WeightScheme.BALANCED, 2).ranked.first()
        val deep = host.rank(batches, WeightScheme.DEPTH_FIRST, 2).ranked.first()
        assertTrue(deep.depthShare >= balanced.depthShare - 1e-9)
    }

    /** 非法剔除：深度 NaN 的批次计入 dropped，不进排序 */
    @Test
    fun `NaN 批次被剔除`() {
        val batches = listOf(DyeBatch("Z", Double.NaN, 0.5), DyeBatch("A", 0.5, 0.5))
        val result = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals(1, result.dropped)
        assertEquals(1, result.ranked.size)
    }

    /** 非法剔除：耗靛为负不计入排序样本 */
    @Test
    fun `负耗靛批次被剔除`() {
        val batches = listOf(DyeBatch("N", 0.5, -0.4), DyeBatch("A", 0.5, 0.5))
        val result = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals(1, result.dropped)
    }

    /** 非法剔除：深度为负同上处理 */
    @Test
    fun `负深度批次被剔除`() {
        val batches = listOf(DyeBatch("N", -0.1, 0.5), DyeBatch("A", 0.5, 0.5))
        val result = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals(1, result.dropped)
    }

    /** 非法剔除：无穷大耗靛判脏值剔除 */
    @Test
    fun `无穷耗靛批次被剔除`() {
        val batches = listOf(
            DyeBatch("N", 0.5, Double.POSITIVE_INFINITY),
            DyeBatch("A", 0.5, 0.5)
        )
        val result = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals(1, result.dropped)
    }

    /** 空态：无批次时回空排序，不抛异常、不除零 */
    @Test
    fun `空列表排序为空`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertTrue(result.ranked.isEmpty())
        assertEquals(0, result.dropped)
    }

    /** K 兜底：K 小于 1 时至少保留一条合法批次 */
    @Test
    fun `非法 K 值兜底取一`() {
        val batches = listOf(DyeBatch("A", 0.5, 0.5), DyeBatch("B", 0.7, 0.3))
        val result = host.rank(batches, WeightScheme.BALANCED, 0)
        assertEquals(1, result.ranked.size)
    }

    /** 同值兜底：得分相同时按批次号升序，两次排序结果一致 */
    @Test
    fun `同值按编号升序且幂等`() {
        val batches = listOf(DyeBatch("b", 0.5, 0.5), DyeBatch("a", 0.5, 0.5))
        val first = host.rank(batches, WeightScheme.BALANCED, 2)
        val second = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals("a", first.ranked.first().id)
        assertEquals(first.ranked.map { it.id }, second.ranked.map { it.id })
    }

    /** 空态汇总：空条目列表回全零统计 */
    @Test
    fun `空列表汇总为零`() {
        val stats = ResistfoldweightStats().summarize(emptyList())
        assertEquals(0, stats.batchCount)
        assertEquals(0.0, stats.topScore, 1e-9)
    }

    /** 汇总：最高分与平均分按有效条目计算 */
    @Test
    fun `汇总得分统计正确`() {
        val batches = listOf(DyeBatch("A", 0.9, 0.1), DyeBatch("B", 0.1, 0.9))
        val ranked = host.rank(batches, WeightScheme.BALANCED, 2).ranked
        val stats = ResistfoldweightStats().summarize(ranked)
        assertEquals(2, stats.validCount)
        assertTrue(stats.topScore > 0.0)
        assertTrue(stats.meanScore > 0.0)
    }

    /** 同值区间归一化：深度耗靛全同时不取零区间除零，得分落中位 */
    @Test
    fun `同值区间不除零`() {
        val batches = listOf(DyeBatch("A", 0.5, 0.5), DyeBatch("B", 0.5, 0.5))
        val result = host.rank(batches, WeightScheme.BALANCED, 2)
        assertTrue(result.ranked.first().score > 0.0)
    }

    @Test
    fun `zero depth and indigo stay valid at lower bound`() {
        val batches = listOf(DyeBatch("A", 0.0, 0.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 1)
        assertEquals(1, result.ranked.size)
        assertEquals(0, result.dropped)
    }

    @Test
    fun `full depth and indigo stay valid at upper bound`() {
        val batches = listOf(DyeBatch("A", 1.0, 1.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 1)
        assertEquals(1, result.ranked.size)
        assertEquals(0, result.dropped)
    }
}
