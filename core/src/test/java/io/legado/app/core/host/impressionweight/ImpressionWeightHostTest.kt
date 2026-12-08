package io.legado.app.core.host.impressionweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖正常排序、TopK、贡献分解、两套方案切换、边界与非法入参、幂等、空态。
 */
class ImpressionWeightHostTest {

    private val host = ImpressionWeightHost

    private fun samplePlates(): List<ImpressionPlate> {
        return listOf(
            ImpressionPlate("a", 100.0, 0.90),
            ImpressionPlate("b", 200.0, 0.60),
            ImpressionPlate("c", 150.0, 0.80),
            ImpressionPlate("d", 120.0, 1.00)
        )
    }

    @Test
    fun `均衡方案 榜首为印张与成品率兼顾的 b`() {
        val ranking = host.rankAll(samplePlates(), WeightScheme.BALANCED)
        assertEquals(ImpressionWeightCode.OK, ranking.code)
        assertEquals("b", ranking.entries.first().id)
        assertEquals(1, ranking.entries.first().rank)
    }

    @Test
    fun `TopK 截取条数等于 K`() {
        val ranking = host.rank(samplePlates(), WeightScheme.BALANCED, 2)
        assertEquals(2, ranking.topK.size)
        assertEquals("b", ranking.topK.first().id)
    }

    @Test
    fun `逐条得分等于两段贡献之和`() {
        val ranking = host.rankAll(samplePlates(), WeightScheme.BALANCED)
        for (item in ranking.entries) {
            assertEquals(item.score, item.impressionShare + item.yieldShare, 1e-9)
        }
    }

    @Test
    fun `均衡方案两段权重各占一半`() {
        val ranking = host.rankAll(samplePlates(), WeightScheme.BALANCED)
        val top = ranking.entries.first()
        assertTrue(top.impressionShare <= 0.5 + 1e-9)
        assertTrue(top.yieldShare <= 0.5 + 1e-9)
    }

    @Test
    fun `成品率优先方案 高成品率 d 反超 c`() {
        val balanced = host.rankAll(samplePlates(), WeightScheme.BALANCED)
        val yieldFirst = host.rankAll(samplePlates(), WeightScheme.YIELD_FIRST)
        val balancedOrder = balanced.entries.map { it.id }
        val yieldOrder = yieldFirst.entries.map { it.id }
        assertTrue(balancedOrder.indexOf("c") < balancedOrder.indexOf("d"))
        assertTrue(yieldOrder.indexOf("d") < yieldOrder.indexOf("c"))
    }

    @Test
    fun `最大印张的印张段贡献等于印张权重`() {
        val ranking = host.rankAll(samplePlates(), WeightScheme.BALANCED)
        val b = ranking.entries.first { it.id == "b" }
        assertEquals(0.5, b.impressionShare, 1e-9)
    }

    @Test
    fun `印张数全相同 归一化除零防护不产生 NaN`() {
        val plates = listOf(
            ImpressionPlate("x", 100.0, 0.5),
            ImpressionPlate("y", 100.0, 0.8)
        )
        val ranking = host.rankAll(plates, WeightScheme.BALANCED)
        for (item in ranking.entries) {
            assertEquals(0.0, item.impressionShare, 1e-9)
            assertTrue(item.score.isFinite())
        }
    }

    @Test
    fun `NaN 成品率条目剔除并记部分非法`() {
        val plates = samplePlates() + ImpressionPlate("e", 90.0, Double.NaN)
        val ranking = host.rankAll(plates, WeightScheme.BALANCED)
        assertEquals(ImpressionWeightCode.PARTIAL_INVALID, ranking.code)
        assertFalse(ranking.entries.any { it.id == "e" })
    }

    @Test
    fun `负印张条目剔除`() {
        val plates = listOf(ImpressionPlate("x", -10.0, 0.5))
        val ranking = host.rankAll(plates, WeightScheme.BALANCED)
        assertEquals(ImpressionWeightCode.ALL_INVALID, ranking.code)
    }

    @Test
    fun `成品率越界大于 1 剔除`() {
        val plates = listOf(ImpressionPlate("x", 100.0, 1.2))
        val ranking = host.rankAll(plates, WeightScheme.YIELD_FIRST)
        assertTrue(ranking.entries.isEmpty())
    }

    @Test
    fun `K 为零 返回空 TopK 不抛异常`() {
        val ranking = host.rank(samplePlates(), WeightScheme.BALANCED, 0)
        assertTrue(ranking.topK.isEmpty())
        assertEquals(4, ranking.entries.size)
    }

    @Test
    fun `K 超规模 TopK 取全量`() {
        val ranking = host.rank(samplePlates(), WeightScheme.BALANCED, 99)
        assertEquals(4, ranking.topK.size)
    }

    @Test
    fun `空列表排序为空且错误码明确`() {
        val ranking = host.rankAll(emptyList(), WeightScheme.BALANCED)
        assertEquals(ImpressionWeightCode.ALL_INVALID, ranking.code)
        assertTrue(ranking.entries.isEmpty())
    }

    @Test
    fun `同一批次两次排序幂等一致`() {
        val first = host.rankAll(samplePlates(), WeightScheme.YIELD_FIRST)
        val second = host.rankAll(samplePlates(), WeightScheme.YIELD_FIRST)
        assertEquals(first.entries, second.entries)
    }

    @Test
    fun `同分时按编号升序确定并列`() {
        val plates = listOf(
            ImpressionPlate("y", 100.0, 0.5),
            ImpressionPlate("x", 100.0, 0.5)
        )
        val ranking = host.rankAll(plates, WeightScheme.BALANCED)
        assertEquals("x", ranking.entries.first().id)
        assertEquals("y", ranking.entries.last().id)
    }

    @Test
    fun `两套方案榜首一致时统计 sameWinner 为真`() {
        val balanced = host.rankAll(samplePlates(), WeightScheme.BALANCED)
        val yieldFirst = host.rankAll(samplePlates(), WeightScheme.YIELD_FIRST)
        val stats = ImpressionWeightStats.summarize(samplePlates(), balanced, yieldFirst)
        assertEquals("b", stats.balancedBestId)
        assertTrue(stats.sameWinner)
    }

    @Test
    fun `空样本统计返回 Empty 口径`() {
        val emptyRanking = host.rankAll(emptyList(), WeightScheme.BALANCED)
        val stats = ImpressionWeightStats.summarize(emptyList(), emptyRanking, emptyRanking)
        assertEquals(ImpressionWeightStats.Empty, stats)
        assertEquals(0, stats.totalPlates)
    }

    @Test
    fun `rankIds returns ordered id sequence`() {
        val ids = host.rankIds(samplePlates(), WeightScheme.BALANCED)
        assertEquals(host.rankAll(samplePlates(), WeightScheme.BALANCED).entries.map { it.id }, ids)
        assertEquals("b", ids.first())
    }

    @Test
    fun `winnerUnder returns top id and empty for blank`() {
        assertEquals("b", host.winnerUnder(samplePlates(), WeightScheme.BALANCED))
        assertEquals("", host.winnerUnder(emptyList(), WeightScheme.YIELD_FIRST))
    }

    @Test
    fun `scheme catalog and count match schemes`() {
        assertEquals(listOf("均衡", "成品率优先"), host.schemeCatalog())
        assertEquals(2, host.schemeCount())
    }
}
