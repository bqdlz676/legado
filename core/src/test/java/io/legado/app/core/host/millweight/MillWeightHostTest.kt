package io.legado.app.core.host.millweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地块双权重排序测试：覆盖降序名次、两套权重切换、TopK 截取、贡献分解、
 * 非法地块剔除、空态与幂等。
 */
class MillWeightHostTest {

    private val host = MillWeightHost()
    private val stats = MillWeightStats()

    private val plots = listOf(
        MillWeightPlot("A", 100.0, 200.0),
        MillWeightPlot("B", 20.0, 900.0),
        MillWeightPlot("C", 50.0, 500.0)
    )

    @Test
    fun `榜单按总分降序排列`() {
        val ranking = host.rank(plots, MillWeightScheme.AREA_FIRST, 10)
        val scores = ranking.scores
        for (i in 1 until scores.size) {
            assertTrue(scores[i - 1].totalScore >= scores[i].totalScore)
        }
    }

    @Test
    fun `面积优先方案大片地居首`() {
        val ranking = host.rank(plots, MillWeightScheme.AREA_FIRST, 10)
        assertEquals("A", ranking.scores.first().plotId)
    }

    @Test
    fun `单产优先方案高产地块居首`() {
        val ranking = host.rank(plots, MillWeightScheme.YIELD_FIRST, 10)
        assertEquals("B", ranking.scores.first().plotId)
    }

    @Test
    fun `TopK 截取指定条数`() {
        val ranking = host.rank(plots, MillWeightScheme.AREA_FIRST, 2)
        assertEquals(2, ranking.scores.size)
    }

    @Test
    fun `TopK 超过参评数返回全量`() {
        val ranking = host.rank(plots, MillWeightScheme.AREA_FIRST, 10)
        assertEquals(3, ranking.scores.size)
    }

    @Test
    fun `TopK 非正返回空榜`() {
        val ranking = host.rank(plots, MillWeightScheme.AREA_FIRST, 0)
        assertTrue(ranking.scores.isEmpty())
    }

    @Test
    fun `单地块两路贡献占比合计百分`() {
        val ranking = host.rank(plots, MillWeightScheme.AREA_FIRST, 10)
        ranking.scores.forEach { score ->
            assertEquals(100.0, score.areaSharePct + score.yieldSharePct, 1.0e-6)
        }
    }

    @Test
    fun `失实地块被剔除出榜并计数`() {
        val dirty = plots + MillWeightPlot("D", -5.0, 100.0)
        val ranking = host.rank(dirty, MillWeightScheme.AREA_FIRST, 10)
        assertEquals(3, ranking.scored)
        assertEquals(1, ranking.rejected)
        assertTrue(ranking.scores.none { it.plotId == "D" })
    }

    @Test
    fun `空清单返回空榜且不崩`() {
        val ranking = host.rank(emptyList(), MillWeightScheme.AREA_FIRST, 5)
        assertEquals(0, ranking.scored)
        assertEquals(0, ranking.rejected)
        assertTrue(ranking.scores.isEmpty())
    }

    @Test
    fun `同一清单两次排名次序一致（幂等）`() {
        val first = host.rank(plots, MillWeightScheme.YIELD_FIRST, 10).scores
        val second = host.rank(plots, MillWeightScheme.YIELD_FIRST, 10).scores
        assertEquals(first.map { it.plotId }, second.map { it.plotId })
    }

    @Test
    fun `两套方案权重均已配平`() {
        MillWeightScheme.values().forEach { scheme ->
            assertEquals(1.0, scheme.weightSum(), 1.0e-9)
        }
    }

    @Test
    fun `贡献分解两路均非负`() {
        val ranking = host.rank(plots, MillWeightScheme.AREA_FIRST, 10)
        ranking.scores.forEach { score ->
            assertTrue(score.areaContrib >= 0.0)
            assertTrue(score.yieldContrib >= 0.0)
        }
    }

    @Test
    fun `全部同值地块不除零可出榜`() {
        val same = listOf(
            MillWeightPlot("X", 30.0, 300.0),
            MillWeightPlot("Y", 30.0, 300.0),
            MillWeightPlot("Z", 30.0, 300.0)
        )
        val ranking = host.rank(same, MillWeightScheme.AREA_FIRST, 10)
        assertEquals(3, ranking.scored)
        assertTrue(ranking.scores.all { it.totalScore > 0.0 })
    }

    @Test
    fun `单产为负地块被剔除`() {
        val dirty = plots + MillWeightPlot("E", 30.0, -10.0)
        val ranking = host.rank(dirty, MillWeightScheme.YIELD_FIRST, 10)
        assertEquals(1, ranking.rejected)
    }

    @Test
    fun `空清单入榜率为零`() {
        assertEquals(0.0, stats.admitRate(emptyList()), 1.0e-9)
    }
}
