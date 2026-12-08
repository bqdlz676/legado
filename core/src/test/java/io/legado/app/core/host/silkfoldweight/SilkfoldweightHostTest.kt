package io.legado.app.core.host.silkfoldweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * silkfoldweight 双权重排序测试：覆盖两套方案排名、TopK 收口、
 * 贡献分解、脏数据清洗、空批次、幂等与方案对照。
 */
class SilkfoldweightHostTest {

    private val host = SilkfoldweightHost()

    private fun sample() = listOf(
        SilkfoldItem("A", 10000.0, 10.0),
        SilkfoldItem("B", 5000.0, 20.0),
        SilkfoldItem("C", 8000.0, 15.0),
    )

    @Test
    fun `均衡方案榜单条数等于批次`() {
        val board = host.rank(sample(), WeightScheme.BALANCED)
        assertEquals(3, board.total)
        assertEquals(3, board.all.size)
    }

    @Test
    fun `均衡方案工时料 C 居首`() {
        val board = host.rank(sample(), WeightScheme.BALANCED)
        assertEquals("C", board.top[0].item.id)
    }

    @Test
    fun `面积优先方案大料 A 居首`() {
        val board = host.rank(sample(), WeightScheme.AREA_FIRST)
        assertEquals("A", board.top[0].item.id)
    }

    @Test
    fun `非零分条目两段贡献占比和为一`() {
        val board = host.rank(sample(), WeightScheme.BALANCED)
        for (r in board.all) {
            if (!r.scoreIsZero) {
                assertEquals(1.0, r.areaShare + r.hourShare, 1e-9)
            }
        }
    }

    @Test
    fun `面积优先方案 A 的面积段占比高于均衡方案`() {
        val balanced = host.rank(sample(), WeightScheme.BALANCED)
        val areaFirst = host.rank(sample(), WeightScheme.AREA_FIRST)
        val aBalanced = balanced.all.first { it.item.id == "A" }
        val aAreaFirst = areaFirst.all.first { it.item.id == "A" }
        assertTrue(aAreaFirst.areaShare > aBalanced.areaShare)
    }

    @Test
    fun `TopK 取一条时榜单只留一条`() {
        val board = host.rank(sample(), WeightScheme.BALANCED, topK = 1)
        assertEquals(1, board.top.size)
    }

    @Test
    fun `TopK 取零时 Top 为空全量仍在`() {
        val board = host.rank(sample(), WeightScheme.BALANCED, topK = 0)
        assertTrue(board.top.isEmpty())
        assertEquals(3, board.all.size)
    }

    // 手算：清洗判定为 `!finite || value <= 0.0`，等于 0.0 命中非正清洗归零；
    // 归零后 usableArea 为 false，工时 5.0 为正保留。
    @Test
    fun `面积恰为零清洗归零且不可用`() {
        val cleaned = host.cleanedItems(listOf(SilkfoldItem("Z", 0.0, 5.0)))
        assertEquals(0.0, cleaned[0].areaSqMm, 1e-9)
        assertFalse(cleaned[0].usableArea)
        assertEquals(5.0, cleaned[0].workHours, 1e-9)
    }

    // 手算：TopK 收口判定为 `topK <= 0` 回 0，负一与零同口径；
    // Top 为空，全量榜单仍保留三条。
    @Test
    fun `TopK 负一收口为空全量仍在`() {
        val board = host.rank(sample(), WeightScheme.BALANCED, topK = -1)
        assertTrue(board.top.isEmpty())
        assertEquals(3, board.all.size)
    }

    @Test
    fun `TopK 大于批次时取全量`() {
        val board = host.rank(sample(), WeightScheme.BALANCED, topK = 50)
        assertEquals(3, board.top.size)
    }

    @Test
    fun `面积 NaN 清洗为零分不抛异常`() {
        val items = listOf(SilkfoldItem("X", Double.NaN, 5.0))
        val board = host.rank(items, WeightScheme.BALANCED)
        // 面积 NaN 清洗归 0、工时 5.0 归一 1.0，BALANCED 权重 0.5/0.5 → score=0.5，非零分
        assertFalse(board.all[0].scoreIsZero)
        assertEquals(0.0, board.all[0].areaNorm, 1e-9)
    }

    @Test
    fun `负工时清洗为零不参与归一`() {
        val items = listOf(
            SilkfoldItem("Y", 6000.0, -3.0),
            SilkfoldItem("Z", 4000.0, 8.0),
        )
        val board = host.rank(items, WeightScheme.AREA_FIRST)
        val y = board.all.first { it.item.id == "Y" }
        assertEquals(0.0, y.hourNorm, 1e-9)
    }

    @Test
    fun `空批次回空榜单不抛异常`() {
        val board = host.rank(emptyList(), WeightScheme.BALANCED)
        assertTrue(board.empty)
        assertEquals(0, board.total)
    }

    @Test
    fun `面积工时双零落零分且占比回零`() {
        val items = listOf(SilkfoldItem("Z", 0.0, 0.0))
        val board = host.rank(items, WeightScheme.BALANCED)
        assertTrue(board.all[0].scoreIsZero)
        assertEquals(0.0, board.all[0].areaShare, 1e-9)
        assertEquals(0.0, board.all[0].hourShare, 1e-9)
    }

    @Test
    fun `同一批次两次排名顺序一致幂等`() {
        val first = host.rank(sample(), WeightScheme.AREA_FIRST)
        val second = host.rank(sample(), WeightScheme.AREA_FIRST)
        assertEquals(first.all.map { it.item.id }, second.all.map { it.item.id })
    }

    @Test
    fun `两套方案并排返回各一份榜单`() {
        val both = host.rankBoth(sample())
        assertEquals(2, both.size)
        assertTrue(both.containsKey(WeightScheme.BALANCED))
        assertTrue(both.containsKey(WeightScheme.AREA_FIRST))
    }

    @Test
    fun `汇总统计得分均摊与离散度`() {
        val board = host.rank(sample(), WeightScheme.BALANCED)
        val report = SilkfoldweightStats().summarize(board)
        assertEquals(3, report.total)
        assertTrue(report.averageScore > 0.0)
        assertTrue(report.scoreSpread >= 0.0)
    }

    @Test
    fun `按名次回取条目`() {
        val board = host.rank(sample(), WeightScheme.AREA_FIRST)
        val first = SilkfoldweightStats().byRank(board, 1)
        assertEquals("A", first?.item?.id)
    }

    @Test
    fun `方案对照给出两套名次`() {
        val balanced = host.rank(sample(), WeightScheme.BALANCED)
        val areaFirst = host.rank(sample(), WeightScheme.AREA_FIRST)
        val compare = SilkfoldweightStats().compareSchemes(balanced, areaFirst)
        assertEquals(3, compare.size)
        assertTrue(compare.getValue("A").second == 1)
    }

    @Test
    fun `同分按编号升序破并列保证确定`() {
        val items = listOf(
            SilkfoldItem("B", 5000.0, 20.0),
            SilkfoldItem("A", 10000.0, 10.0),
        )
        val board = host.rank(items, WeightScheme.BALANCED)
        assertEquals("A", board.all[0].item.id)
    }
}
