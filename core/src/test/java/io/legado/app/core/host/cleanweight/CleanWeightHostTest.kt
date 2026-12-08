package io.legado.app.core.host.cleanweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序宿主单测：覆盖排序、TopK、贡献分解、方案切换、边界与非法入参。 */
class CleanWeightHostTest {

    private val host = CleanWeightHost

    private fun sampleItems() = listOf(
        CleanItem("A", cleanliness = 0.9, stripCost = 2.0),
        CleanItem("B", cleanliness = 0.6, stripCost = 1.0),
        CleanItem("C", cleanliness = 0.8, stripCost = 3.0)
    )

    @Test
    fun `均衡方案首位为低成本样本`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        assertEquals(WEIGHT_OK, ranking.code)
        assertEquals("B", ranking.rows.first().id)
    }

    @Test
    fun `TopK 条数符合截取`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 2)
        assertEquals(2, ranking.topK.size)
    }

    @Test
    fun `逐条两段占比之和归一`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        for (row in ranking.rows) {
            assertEquals(1.0, row.cleanShare + row.costShare, 1e-9)
        }
    }

    @Test
    fun `均衡方案名落结果`() {
        val ranking = host.evaluate(sampleItems(), "均衡", 3)
        assertEquals("均衡", ranking.schemeName)
    }

    @Test
    fun `省篾优先方案可切换不抛异常`() {
        val ranking = host.evaluate(sampleItems(), "省篾优先", 3)
        assertEquals("省篾优先", ranking.schemeName)
        assertEquals(3, ranking.rows.size)
    }

    @Test
    fun `耗篾全体相同不归零除`() {
        val items = listOf(CleanItem("X", 0.7, 2.0), CleanItem("Y", 0.5, 2.0))
        val ranking = host.evaluate(items, WeightSchemeCatalog.BALANCE, 2)
        assertEquals(WEIGHT_OK, ranking.code)
        assertTrue(ranking.rows.all { it.costShare in 0.0..1.0 })
    }

    @Test
    fun `空清单返回 301 空表`() {
        val ranking = host.evaluate(emptyList(), WeightSchemeCatalog.BALANCE, 3)
        assertEquals(WEIGHT_ERR_EMPTY, ranking.code)
        assertTrue(ranking.rows.isEmpty())
        assertTrue(ranking.topK.isEmpty())
    }

    @Test
    fun `单样本名次为 1`() {
        val ranking = host.evaluate(listOf(CleanItem("S", 0.8, 1.5)), WeightSchemeCatalog.BALANCE, 1)
        assertEquals(1, ranking.rows.first().rank)
    }

    @Test
    fun `NaN 清杂率打 302 不抛异常`() {
        val items = listOf(CleanItem("N", Double.NaN, 1.0))
        val ranking = host.evaluate(items, WeightSchemeCatalog.BALANCE, 1)
        assertEquals(WEIGHT_ERR_BAD_VALUE, ranking.code)
        assertEquals(1, ranking.rows.size)
    }

    @Test
    fun `负耗篾打 302 不抛异常`() {
        val items = listOf(CleanItem("N", 0.7, -2.0))
        val ranking = host.evaluate(items, WeightSchemeCatalog.BALANCE, 1)
        assertEquals(WEIGHT_ERR_BAD_VALUE, ranking.code)
    }

    @Test
    fun `重复评分幂等一致`() {
        val a = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        val b = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        assertEquals(a.rows.map { it.id }, b.rows.map { it.id })
    }

    @Test
    fun `平手按 id 字典序排`() {
        val items = listOf(CleanItem("b", 0.7, 2.0), CleanItem("a", 0.7, 2.0))
        val ranking = host.evaluate(items, WeightSchemeCatalog.BALANCE, 2)
        assertEquals("a", ranking.rows.first().id)
    }

    @Test
    fun `汇总分值跨度非负`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        val stats = CleanWeightStats.summarize(ranking)
        assertTrue(stats.scoreSpread >= 0.0)
    }

    @Test
    fun `两段实得分均非负`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 3)
        assertTrue(ranking.rows.all { it.cleanPart >= 0.0 && it.costPart >= 0.0 })
    }

    @Test
    fun `TopK 平均得分可算`() {
        val ranking = host.evaluate(sampleItems(), WeightSchemeCatalog.BALANCE, 2)
        assertTrue(CleanWeightStats.topKMeanScore(ranking) > 0.0)
    }
}
