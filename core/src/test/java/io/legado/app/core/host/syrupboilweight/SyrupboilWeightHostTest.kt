package io.legado.app.core.host.syrupboilweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖打分排序、两套方案切换、TopK 截断、非法剔除、
 * 贡献分解、除零兜底与汇总口径。
 */
class SyrupboilWeightHostTest {

    private companion object {
        const val DELTA = 1e-9
    }

    private fun batch(id: String, yield: Double, cost: Double) =
        SyrupboilWeightBatch(id, yield, cost)

    @Test
    fun `高出糖批次排在前面`() {
        val batches = listOf(batch("b1", 0.3, 5.0), batch("b2", 0.8, 5.0))
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        assertEquals("b2", result.ranks.first().batch.batchId)
    }

    @Test
    fun `均衡方案两段权重各半`() {
        assertEquals(0.5, SyrupboilScheme.BALANCED.yieldWeight, DELTA)
        assertEquals(0.5, SyrupboilScheme.BALANCED.firewoodWeight, DELTA)
    }

    @Test
    fun `出糖优先方案出糖权重八成`() {
        assertEquals(0.8, SyrupboilScheme.YIELD_FIRST.yieldWeight, DELTA)
        assertEquals(0.2, SyrupboilScheme.YIELD_FIRST.firewoodWeight, DELTA)
    }

    @Test
    fun `TopK 只截取前 K 条`() {
        val batches = (1..5).map { batch("b$it", it / 5.0, it.toDouble()) }
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 3)
        assertEquals(3, result.topK.size)
        assertEquals(5, result.ranks.size)
    }

    @Test
    fun `空列表返回空结果不抛异常`() {
        val result = SyrupboilWeightHost.rank(emptyList(), SyrupboilScheme.BALANCED, 5)
        assertTrue(result.ranks.isEmpty())
        assertTrue(result.topK.isEmpty())
        assertTrue(result.droppedIds.isEmpty())
    }

    @Test
    fun `全零出糖归一不除零`() {
        val batches = listOf(batch("z1", 0.0, 2.0), batch("z2", 0.0, 4.0))
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        assertEquals(2, result.ranks.size)
        assertTrue(result.ranks.all { it.score >= 0.0 })
    }

    @Test
    fun `全零耗柴省柴偏好统一取一`() {
        val batches = listOf(batch("z1", 0.4, 0.0), batch("z2", 0.2, 0.0))
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        assertEquals(2, result.ranks.size)
    }

    @Test
    fun `NaN 批次剔除进 dropped`() {
        val batches = listOf(
            batch("ok", 0.5, 3.0),
            batch("nan", Double.NaN, 3.0)
        )
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        assertEquals(1, result.ranks.size)
        assertEquals(listOf("nan"), result.droppedIds)
    }

    @Test
    fun `负耗柴批次被剔除`() {
        val batches = listOf(batch("ok", 0.5, 3.0), batch("neg", 0.5, -2.0))
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        assertEquals(listOf("neg"), result.droppedIds)
    }

    @Test
    fun `贡献分解两段占比之和接近一`() {
        val batches = listOf(batch("a", 0.6, 2.0), batch("b", 0.4, 6.0))
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        result.ranks.forEach { rank ->
            if (rank.decomposed) {
                assertEquals(1.0, rank.yieldShare + rank.firewoodShare, DELTA)
            }
        }
    }

    @Test
    fun `出糖优先方案抬高高出糖批次名次`() {
        val batches = listOf(batch("rich", 0.9, 10.0), batch("lean", 0.3, 1.0))
        val balanced = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        val yieldFirst = SyrupboilWeightHost.rank(batches, SyrupboilScheme.YIELD_FIRST, 10)
        assertEquals("lean", balanced.ranks.first().batch.batchId)
        assertEquals("rich", yieldFirst.ranks.first().batch.batchId)
    }

    @Test
    fun `同一入参两次排序一致幂等`() {
        val batches = listOf(batch("a", 0.5, 3.0), batch("b", 0.7, 2.0))
        val first = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        val second = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        assertEquals(first.ranks.map { it.batch.batchId }, second.ranks.map { it.batch.batchId })
    }

    @Test
    fun `汇总记录队列极值`() {
        val batches = listOf(batch("a", 0.4, 2.0), batch("b", 0.8, 6.0))
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        val stats = SyrupboilWeightStats.summarize(result)
        assertEquals(0.8, stats.maxYield, DELTA)
        assertEquals(6.0, stats.maxCost, DELTA)
        assertEquals(2, stats.validCount)
    }

    @Test
    fun `K 大于队列长度时全部返回`() {
        val batches = listOf(batch("a", 0.5, 2.0), batch("b", 0.6, 3.0))
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 99)
        assertEquals(2, result.topK.size)
    }

    @Test
    fun `K 为零时 TopK 为空`() {
        val batches = listOf(batch("a", 0.5, 2.0), batch("b", 0.6, 3.0))
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 0)
        assertTrue(result.topK.isEmpty())
        assertEquals(2, result.ranks.size)
    }

    @Test
    fun `同分批次按批次号升序稳定排列`() {
        val batches = listOf(batch("b", 0.5, 2.0), batch("a", 0.5, 2.0))
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        assertEquals("a", result.ranks.first().batch.batchId)
        assertEquals("b", result.ranks[1].batch.batchId)
    }

    @Test
    fun `空白批次号批次被剔除`() {
        val batches = listOf(batch(" ", 0.5, 2.0), batch("ok", 0.5, 2.0))
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        assertEquals(1, result.ranks.size)
    }

    // 主路径：TopK 取 1 为合法下限等号，榜单只留首名一条。
    @Test
    fun `topK one lower bound returns single`() {
        val batches = listOf(batch("a", 0.5, 2.0), batch("b", 0.6, 3.0))
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 1)
        assertEquals(1, result.topK.size)
        assertEquals(2, result.ranks.size)
    }

    // 边界：出糖与耗柴同为 0.0 等号非负下限，合法入排，得分非负有限。
    @Test
    fun `zero yield and cost accepted lower bound`() {
        val batches = listOf(batch("z", 0.0, 0.0))
        val result = SyrupboilWeightHost.rank(batches, SyrupboilScheme.BALANCED, 10)
        assertEquals(1, result.ranks.size)
        assertTrue(result.ranks.first().score >= 0.0)
    }
}
