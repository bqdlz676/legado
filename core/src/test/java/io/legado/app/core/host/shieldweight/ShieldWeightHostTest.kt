package io.legado.app.core.host.shieldweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shieldweight 单测：覆盖双权重排序、TopK 切片、贡献分解、非法入参剔除、幂等、空态与平局兜底。
 * 断言围绕 Host 排序板与 Stats 聚合板展开。
 */
class ShieldWeightHostTest {

    /** 基准样本：A 片十重五，B 片二十重十五，C 片五重三十；总量片三十五、重五十。 */
    private fun sample(): List<WeightItem> {
        return listOf(
            WeightItem("A", 10.0, 5.0),
            WeightItem("B", 20.0, 15.0),
            WeightItem("C", 5.0, 30.0)
        )
    }

    /** 片数权重：B 片数最多排榜首，名次与片数占比一致。 */
    @Test
    fun `片数权重按片数占比排序`() {
        val board = ShieldWeightHost.rankByCount(sample())
        assertEquals("B", board.ranked.first().id)
        assertEquals(1, board.ranked.first().rank)
        assertEquals(20.0 / 35.0, board.ranked.first().countShare, 1e-9)
    }

    /** 重量权重：C 重量最大排榜首，重量分量独大。 */
    @Test
    fun `重量权重按重量占比排序`() {
        val board = ShieldWeightHost.rankByMass(sample())
        assertEquals("C", board.ranked.first().id)
        assertEquals(30.0 / 50.0, board.ranked.first().massShare, 1e-9)
    }

    /** 混合等权：B 双项居中偏上，折算后仍居首；两套分量同时进总分。 */
    @Test
    fun `混合权重双分量折加`() {
        val board = ShieldWeightHost.rankByBlend(sample())
        assertEquals("B", board.ranked.first().id)
        assertTrue(board.ranked.first().countPart > 0.0)
        assertTrue(board.ranked.first().massPart > 0.0)
    }

    /** TopK 切片：取前二，表长截到二，名次保留原排序。 */
    @Test
    fun `TopK 切片截到指定长度`() {
        val board = ShieldWeightHost.rankByCount(sample())
        val top = ShieldWeightHost.topK(board, 2)
        assertEquals(2, top.size)
        assertEquals("B", top[0].id)
    }

    /** 贡献分解：片数方案重量分量为零，重量方案片数分量为零。 */
    @Test
    fun `单方案另一分量置零`() {
        val countBoard = ShieldWeightHost.rankByCount(sample())
        assertEquals(0.0, countBoard.ranked.first().massPart, 1e-9)
        val massBoard = ShieldWeightHost.rankByMass(sample())
        assertEquals(0.0, massBoard.ranked.first().countPart, 1e-9)
    }

    /** 占比闭合：合格表片数占比和与重量占比和均趋近一。 */
    @Test
    fun `两套占比分别闭合`() {
        val board = ShieldWeightHost.rankByBlend(sample())
        val stats = ShieldWeightStats.tally(board)
        assertTrue(ShieldWeightStats.countShareClosed(stats))
        assertTrue(ShieldWeightStats.massShareClosed(stats))
    }

    /** 负片数被拒：归 NEGATIVE，不进合格表与总量。 */
    @Test
    fun `负片数剔除并记原因`() {
        val items = listOf(WeightItem("X", -4.0, 5.0))
        val board = ShieldWeightHost.rank(items, WeightScheme.COUNT)
        assertEquals(0, board.ranked.size)
        assertEquals(1, board.rejected.size)
        assertEquals(RejectReason.NEGATIVE, board.rejected.first().reason)
    }

    /** NaN 重量被拒：归 NON_FINITE，不进入占比除法。 */
    @Test
    fun `NaN 重量剔除并记非有限`() {
        val items = listOf(WeightItem("X", 4.0, Double.NaN))
        val board = ShieldWeightHost.rank(items, WeightScheme.MASS)
        assertEquals(RejectReason.NON_FINITE, board.rejected.first().reason)
    }

    /** 无穷片数被拒：归 NON_FINITE，与 NaN 同闸。 */
    @Test
    fun `无穷片数剔除并记非有限`() {
        val items = listOf(WeightItem("X", Double.POSITIVE_INFINITY, 5.0))
        val board = ShieldWeightHost.rank(items, WeightScheme.COUNT)
        assertEquals(RejectReason.NON_FINITE, board.rejected.first().reason)
    }

    /** 零值边界收下：判定式为 `< 0.0` 才判负，片数/重量恰为 0 属合法非负有限，不进被拒表。 */
    @Test
    fun `零值边界条目收下不剔除`() {
        // 手算：z 片数 0、重量 0，两条均非 NaN/无穷且不小于 0 → reason=null；
        // 总量片数 10、重量 5，z 两段占比均为 0，仍留在合格表。
        val items = listOf(
            WeightItem("z", 0.0, 0.0),
            WeightItem("p", 10.0, 5.0)
        )
        val board = ShieldWeightHost.rank(items, WeightScheme.BLEND)
        assertEquals(2, board.ranked.size)
        assertTrue(board.rejected.isEmpty())
    }

    /** 幂等：同一批样本连排两次，编号次序逐项一致。 */
    @Test
    fun `重复排序次序一致`() {
        val first = ShieldWeightHost.rankByBlend(sample()).ranked.map { it.id }
        val second = ShieldWeightHost.rankByBlend(sample()).ranked.map { it.id }
        assertEquals(first, second)
    }

    /** 空态：空条目板合格表被拒表均空，总量为零，不返 null。 */
    @Test
    fun `空条目板全空且不返 null`() {
        val board = ShieldWeightHost.rank(emptyList(), WeightScheme.COUNT)
        assertTrue(ShieldWeightHost.isEmptyBoard(board))
        assertEquals(0.0, board.totalCount, 1e-9)
        assertNull(ShieldWeightHost.firstPlace(board))
    }

    /** 全拒批次：合格表空、总量零，被拒表保留原条目留痕。 */
    @Test
    fun `全拒批次总量归零`() {
        val items = listOf(
            WeightItem("X", -1.0, 5.0),
            WeightItem("Y", 4.0, Double.NaN)
        )
        val board = ShieldWeightHost.rank(items, WeightScheme.BLEND)
        assertEquals(0, board.ranked.size)
        assertEquals(2, board.rejected.size)
        val stats = ShieldWeightStats.tally(board)
        assertEquals(2, stats.rejected)
        assertEquals(1.0, ShieldWeightStats.rejectedRate(stats), 1e-9)
    }

    /** 平局兜底：总分相同时按编号升序，次序确定可复现。 */
    @Test
    fun `平局按编号升序兜底`() {
        val items = listOf(
            WeightItem("B", 10.0, 10.0),
            WeightItem("A", 10.0, 10.0)
        )
        val board = ShieldWeightHost.rankByCount(items)
        assertEquals("A", board.ranked.first().id)
    }

    /** 按编号查名次：命中返回名次记录，未命中返回 null。 */
    @Test
    fun `按编号查名次命中与落空`() {
        val board = ShieldWeightHost.rankByCount(sample())
        assertEquals("B", ShieldWeightHost.rankOf(board, "B")?.id)
        assertNull(ShieldWeightHost.rankOf(board, "Z"))
        assertTrue(ShieldWeightHost.validRank(board, 1))
        assertTrue(!ShieldWeightHost.validRank(board, 9))
    }

    /** 统计板：榜首编号、均分、离散度与中位分均可取；空板均值记 NaN。 */
    @Test
    fun `统计板榜首与离散度落位`() {
        val board = ShieldWeightHost.rankByCount(sample())
        val stats = ShieldWeightStats.tally(board)
        assertEquals("B", stats.topId)
        assertEquals(3, stats.accepted)
        assertTrue(stats.maxScore > 0.0)
        assertTrue(stats.scoreSpread >= 0.0)
        assertTrue(!stats.medianScore.isNaN())
    }

    /** 方案中文名反查：知名方案命中，未知名返回 null。 */
    @Test
    fun `方案按中文名反查`() {
        assertEquals(WeightScheme.MASS, ShieldWeightHost.schemeByLabel("重量权重"))
        assertNull(ShieldWeightHost.schemeByLabel("不存在方案"))
    }

    /** 混合权重归一：传入 0.7 比 0.3，内部归一后仍合计为一。 */
    @Test
    fun `混合权重内部归一`() {
        val board = ShieldWeightHost.rankWithBlend(sample(), WeightScheme.BLEND, 0.7, 0.3)
        assertEquals(0.7, board.blendCountWeight, 1e-9)
        assertEquals(0.3, board.blendMassWeight, 1e-9)
    }

    // 手算：负值判定 `count < 0.0 || mass < 0.0`，重量 -2 紧邻下界之外，归 NEGATIVE 剔除。
    @Test
    fun `负重量剔除记原因`() {
        val items = listOf(WeightItem("X", 4.0, -2.0))
        val board = ShieldWeightHost.rank(items, WeightScheme.MASS)
        assertEquals(0, board.ranked.size)
        assertEquals(RejectReason.NEGATIVE, board.rejected.first().reason)
    }

    // 手算：权重归一 `sum <= 0.0` 回退等权；传 0.0/0.0 权重和为零，两段权重各回 0.5，合计为一。
    @Test
    fun `混合权重和非正回退等权`() {
        val board = ShieldWeightHost.rankWithBlend(sample(), WeightScheme.BLEND, 0.0, 0.0)
        assertEquals(0.5, board.blendCountWeight, 1e-9)
        assertEquals(0.5, board.blendMassWeight, 1e-9)
    }

    /** 分量占比分解：总分大于零时片数分量与重量分量占比互补。 */
    @Test
    fun `分量占比互补`() {
        val board = ShieldWeightHost.rankByBlend(sample())
        val row = board.ranked.first()
        val (c, m) = ShieldWeightHost.splitShare(row)
        assertEquals(1.0, c + m, 1e-9)
    }
}
